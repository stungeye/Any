package com.stungeye.any.runtime

import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.NoRouteToHostException
import java.net.Proxy
import java.net.Socket
import java.net.SocketAddress
import java.net.UnknownHostException
import javax.net.SocketFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.X509TrustManager
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink

/** One `any.fetch`, as the app asked for it. [body] is null when the app sent none. */
data class FetchRequest(
    val url: String,
    val method: String,
    val headers: Map<String, String>,
    val body: String?,
)

sealed interface FetchResult {
    /** The server's answer. Header names are in lower case, and repeated ones joined by ", ". */
    data class Done(val status: Int, val headers: Map<String, String>, val text: String) :
        FetchResult

    data class Failed(val error: BridgeError, val message: String) : FetchResult
}

/**
 * Makes one `any.fetch`. [homeNetwork] is true when the user marked the request's host as on their
 * home network. Never throws.
 */
fun interface FetchClient {
    suspend fun fetch(request: FetchRequest, homeNetwork: Boolean): FetchResult
}

/**
 * Makes `any.fetch` calls with the rules in `docs/spec/bridge.md`: HTTPS only, no proxy, no
 * cookies, no redirects, no retries, and only to addresses that [addressAllowed], or, for a host on
 * the home network, [homeAddressAllowed]. Never throws. [trustManager] is for tests, to trust a
 * test server. Without it, the phone's trust is used.
 */
class BridgeHttp(
    addressAllowed: (InetAddress) -> Boolean = ::isPublicAddress,
    homeAddressAllowed: (InetAddress) -> Boolean = ::isNotThisDevice,
    dns: Dns = Dns.SYSTEM,
    connectTimeout: Duration = 15.seconds,
    private val callTimeout: Duration = 30.seconds,
    trustManager: X509TrustManager? = null,
) : FetchClient {
    private val client =
        OkHttpClient.Builder()
            .apply { if (trustManager != null) trusting(trustManager) }
            .proxy(Proxy.NO_PROXY)
            .socketFactory(CheckedSocketFactory(addressAllowed))
            .dns(dns)
            .cookieJar(CookieJar.NO_COOKIES)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .addNetworkInterceptor { chain ->
                val response = chain.proceed(chain.request())
                if (response.code == 503 && response.header("Retry-After").troublesForOkHttp()) {
                    response.newBuilder().removeHeader("Retry-After").build()
                } else {
                    response
                }
            }
            .connectTimeout(connectTimeout.toJavaDuration())
            // [callTimeout] covers reading and writing.
            .readTimeout(java.time.Duration.ZERO)
            .writeTimeout(java.time.Duration.ZERO)
            .build()

    /**
     * For hosts on the home network. Its own pool, so a connection it made to a private address
     * never serves a call to a host that is not marked.
     */
    private val homeClient =
        client
            .newBuilder()
            .socketFactory(CheckedSocketFactory(homeAddressAllowed))
            .connectionPool(ConnectionPool())
            .build()

    override suspend fun fetch(request: FetchRequest, homeNetwork: Boolean): FetchResult {
        val httpRequest =
            when (val checked = checkFetch(request)) {
                is CheckedFetch.Bad -> return checked.failure
                is CheckedFetch.Good -> checked.request
            }
        val host = httpRequest.url.host
        // Not OkHttp's call timeout: that starts only once a call leaves OkHttp's queue, and a
        // lookup cannot be stopped.
        val client = if (homeNetwork) homeClient else client
        return withTimeoutOrNull(callTimeout) { call(client.newCall(httpRequest), host) }
            ?: timedOut(host)
    }

    private suspend fun call(call: Call, host: String): FetchResult =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onResponse(call: Call, response: Response) {
                        // Anything thrown here would leave the call unanswered.
                        val result =
                            try {
                                response.use { read(it, host) }
                            } catch (e: IOException) {
                                failure(e, host)
                            } catch (_: RuntimeException) {
                                FetchResult.Failed(BridgeError.FAILED, "Could not read the reply.")
                            }
                        continuation.resume(result)
                    }

                    override fun onFailure(call: Call, e: IOException) {
                        continuation.resume(failure(e, host))
                    }
                }
            )
        }

    private fun read(response: Response, host: String): FetchResult {
        if (response.body.source().request(MAX_REPLY_BYTES + 1)) {
            return FetchResult.Failed(BridgeError.TOO_BIG, "The reply from $host is over 5 MB.")
        }
        val headers = response.headers
        return FetchResult.Done(
            response.code,
            headers
                .names()
                .filterNot { it.lowercase() in HIDDEN_HEADERS }
                .associate { it.lowercase() to headers.values(it).joinToString(", ") },
            response.body.string(),
        )
    }

    /**
     * OkHttp tries each address of a host, and throws the first failure with the rest suppressed. A
     * blocked address or a failed handshake on any of them says more than the others.
     */
    private fun failure(e: IOException, host: String): FetchResult.Failed {
        val all = listOf(e) + e.suppressed
        val telling = all.find { it is NotPublicException } ?: all.find { it is SSLException } ?: e
        return failureOf(telling, host)
    }

    private fun failureOf(e: Throwable, host: String): FetchResult.Failed =
        when (e) {
            is NotPublicException ->
                FetchResult.Failed(
                    BridgeError.PRIVATE_ADDRESS,
                    "$host is on a private network, or is this device.",
                )
            // A connect timeout (SocketTimeoutException).
            is InterruptedIOException -> timedOut(host)
            is UnknownHostException,
            is ConnectException,
            is NoRouteToHostException ->
                FetchResult.Failed(BridgeError.OFFLINE, "Could not reach $host.")
            is SSLException ->
                FetchResult.Failed(
                    BridgeError.FAILED,
                    "Could not make a secure connection to $host.",
                )
            else -> FetchResult.Failed(BridgeError.FAILED, "The call to $host failed: ${e.message}")
        }

    private fun timedOut(host: String) =
        FetchResult.Failed(BridgeError.TIMEOUT, "$host took too long to answer.")

    private companion object {
        val HIDDEN_HEADERS = setOf("set-cookie", "set-cookie2")
        const val MAX_REPLY_BYTES = 5L * 1024 * 1024
        val DIGITS = Regex("[0-9]+")

        /**
         * OkHttp sends a call again after a 503 whose `Retry-After` is 0 seconds, and throws on its
         * own thread, which ends Any, for one too big for an `Int`.
         */
        fun String?.troublesForOkHttp() =
            this != null && matches(DIGITS) && toIntOrNull().let { it == null || it == 0 }
    }
}

/** A fetch as OkHttp will make it, or why it cannot be made. */
sealed interface CheckedFetch {
    /** [request]'s URL host is what a grant names: lower case, and IPv6 without brackets. */
    data class Good(val request: Request) : CheckedFetch

    data class Bad(val failure: FetchResult.Failed) : CheckedFetch
}

/** Checks the rules a request breaks on its own, before any question or connection. */
fun checkFetch(request: FetchRequest): CheckedFetch {
    fun bad(message: String) =
        CheckedFetch.Bad(FetchResult.Failed(BridgeError.BAD_REQUEST, message))
    val url =
        request.url.toHttpUrlOrNull()?.takeIf { it.isHttps }
            ?: return bad("Only HTTPS URLs can be fetched: ${request.url}")
    val method = request.method.uppercase()
    if (method !in METHODS) {
        return bad("${request.method} is not allowed. Use ${METHODS.joinToString()}.")
    }
    request.headers.keys
        .find {
            it.lowercase().let { name ->
                name in FORBIDDEN_HEADERS || name.startsWith("proxy-")
            }
        }
        ?.let {
            return bad("The $it header is not allowed.")
        }
    val headers =
        try {
            Headers.Builder().apply { request.headers.forEach { add(it.key, it.value) } }.build()
        } catch (_: IllegalArgumentException) {
            return bad("A header name or value has a character that is not allowed.")
        }
    val bytes = request.body?.toByteArray()
    if (bytes != null && bytes.size > MAX_BODY_BYTES) {
        return CheckedFetch.Bad(FetchResult.Failed(BridgeError.TOO_BIG, "The body is over 1 MB."))
    }
    val body =
        when {
            bytes == null && method in NEEDS_BODY -> ByteArray(0).toRequestBody()
            bytes == null -> null
            method in NO_BODY -> return bad("A $method request cannot have a body.")
            else -> bytes.toRequestBody()
        }
    return CheckedFetch.Good(
        Request.Builder().url(url).headers(headers).method(method, body).build()
    )
}

private val METHODS = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD")
private val NO_BODY = setOf("GET", "HEAD")
// OkHttp refuses these without a body.
private val NEEDS_BODY = setOf("POST", "PUT", "PATCH")
// Cookies are never sent. The rest are OkHttp's: they frame the request on a connection
// other calls may reuse, or say how the reply is packed.
private val FORBIDDEN_HEADERS =
    setOf(
        "cookie",
        "host",
        "content-length",
        "transfer-encoding",
        "connection",
        "keep-alive",
        "upgrade",
        "te",
        "expect",
        "accept-encoding",
    )

private const val MAX_BODY_BYTES = 1024 * 1024

/**
 * False for private and loopback addresses, in any form. `0.0.0.0/8`, `::`, and this device's own
 * addresses count as loopback, because connecting to them reaches this device.
 */
fun isPublicAddress(address: InetAddress): Boolean =
    isNotThisDevice(address) && !address.isIn(PRIVATE)

/**
 * False for loopback, in any form, with `0.0.0.0/8`, `::`, and this device's own addresses counted
 * as loopback. The rule for a host the user marked as on their home network.
 */
fun isNotThisDevice(address: InetAddress): Boolean =
    !address.isIn(THIS_DEVICE) &&
        !address.isOwn() &&
        address.address.ipv4Inside()?.let { InetAddress.getByAddress(it).isOwn() } != true

/**
 * Whether one of this device's network interfaces has this address. If it cannot tell, yes. Nothing
 * thrown may escape, because it would end Any on OkHttp's thread.
 */
private fun InetAddress.isOwn(): Boolean =
    try {
        NetworkInterface.getByInetAddress(this) != null
    } catch (_: Exception) {
        true
    }

private fun InetAddress.isIn(ranges: List<AddressRange>): Boolean {
    val bytes = address
    val ipv4 = bytes.ipv4Inside()
    return ranges.any { it.contains(bytes) || ipv4 != null && it.contains(ipv4) }
}

private class AddressRange(first: String, private val bits: Int) {
    private val start = InetAddress.getByName(first).address

    fun contains(bytes: ByteArray): Boolean {
        if (bytes.size != start.size) return false
        return (0 until bits).all { bit ->
            val mask = 0x80 ushr (bit % 8)
            bytes[bit / 8].toInt() and mask == start[bit / 8].toInt() and mask
        }
    }
}

/** Connecting to these reaches this device. */
private val THIS_DEVICE =
    listOf(
        AddressRange("0.0.0.0", 8),
        AddressRange("127.0.0.0", 8),
        AddressRange("::", 128),
        AddressRange("::1", 128),
    )

private val PRIVATE =
    listOf(
        AddressRange("10.0.0.0", 8),
        AddressRange("100.64.0.0", 10),
        AddressRange("169.254.0.0", 16),
        AddressRange("172.16.0.0", 12),
        AddressRange("192.168.0.0", 16),
        AddressRange("64:ff9b:1::", 48), // NAT64 for local use
        AddressRange("fc00::", 7),
        AddressRange("fe80::", 10),
        AddressRange("fec0::", 10), // The old site-local
    )

/** IPv6 forms that carry an IPv4 address, and the byte it starts at. Mapped is apart. */
private val IPV4_INSIDE =
    listOf(
        AddressRange("::", 96) to 12, // IPv4-compatible
        AddressRange("64:ff9b::", 96) to 12, // NAT64
        AddressRange("2002::", 16) to 2, // 6to4
    )

/** The IPv4 address an IPv6 address carries, if it is one of the forms that carry one. */
private fun ByteArray.ipv4Inside(): ByteArray? {
    if (isIpv4Mapped()) return copyOfRange(12, 16)
    val start = IPV4_INSIDE.find { it.first.contains(this) }?.second ?: return null
    return copyOfRange(start, start + 4)
}

/** `::ffff:a.b.c.d`. Not an [AddressRange], because Java reads it as IPv4. */
private fun ByteArray.isIpv4Mapped(): Boolean =
    size == 16 &&
        (0 until 10).all { this[it] == 0.toByte() } &&
        this[10] == 0xff.toByte() &&
        this[11] == 0xff.toByte()

/**
 * Makes sockets that check the address just before they connect. Every connection goes through
 * here, whether the URL holds a name or an address, so nothing can change in between.
 */
private class CheckedSocketFactory(private val allowed: (InetAddress) -> Boolean) :
    SocketFactory() {
    override fun createSocket(): Socket = CheckedSocket(allowed)

    // OkHttp only creates unconnected sockets, and connects them itself.
    override fun createSocket(host: String?, port: Int): Socket = unsupported()

    override fun createSocket(host: String?, port: Int, local: InetAddress?, localPort: Int) =
        unsupported()

    override fun createSocket(host: InetAddress?, port: Int): Socket = unsupported()

    override fun createSocket(
        address: InetAddress?,
        port: Int,
        local: InetAddress?,
        localPort: Int,
    ): Socket = unsupported()

    private fun unsupported(): Nothing =
        throw UnsupportedOperationException("Only unconnected sockets.")
}

private class CheckedSocket(private val allowed: (InetAddress) -> Boolean) : Socket() {
    override fun connect(endpoint: SocketAddress?, timeout: Int) {
        val address = (endpoint as? InetSocketAddress)?.address
        if (address == null || !allowed(address)) throw NotPublicException()
        super.connect(endpoint, timeout)
    }
}

private class NotPublicException : IOException("The address is not allowed.")

/** One-shot, so OkHttp never sends it again, such as after a 421. */
private fun ByteArray.toRequestBody(): RequestBody {
    val bytes = this
    return object : RequestBody() {
        override fun contentType(): MediaType? = null

        override fun contentLength() = bytes.size.toLong()

        override fun writeTo(sink: BufferedSink) {
            sink.write(bytes)
        }

        override fun isOneShot() = true
    }
}

private fun OkHttpClient.Builder.trusting(trustManager: X509TrustManager) {
    val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }
    sslSocketFactory(context.socketFactory, trustManager)
}
