package com.stungeye.llm

import java.io.Closeable
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockResponseBody
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.BufferedSink

/** HTTPS for a fake provider on this machine. */
internal object TestTls {
    private val localhost = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
    val server: HandshakeCertificates =
        HandshakeCertificates.Builder().heldCertificate(localhost).build()
    val client: HandshakeCertificates =
        HandshakeCertificates.Builder().addTrustedCertificate(localhost.certificate).build()
}

internal fun httpsServer(): MockWebServer =
    MockWebServer().apply {
        useHttps(TestTls.server.sslSocketFactory())
        start()
    }

/** A client that trusts [TestTls], with the library's HTTP rules. */
internal fun testHttpClient(readTimeout: Duration = 10.seconds): OkHttpClient =
    llmHttpClient(
        OkHttpClient.Builder()
            .sslSocketFactory(TestTls.client.sslSocketFactory(), TestTls.client.trustManager),
        readTimeout = readTimeout,
    )

/** A fake provider, saved in settings with a model and a key, and a client to call it. */
internal class ClientHarness(
    private val folder: File,
    type: ProviderType,
    readTimeout: Duration = 10.seconds,
    basePath: String = "/v1",
) : Closeable {
    val server = httpsServer()
    val vault = FakeKeyVault()
    val http = testHttpClient(readTimeout)
    private val settings = FileLlmSettings(folder, vault, Dispatchers.IO)
    private val client = HttpLlmClient(settings, vault, http, Dispatchers.IO)
    private val stall = CountDownLatch(1)

    val provider = Provider(ProviderId("p1"), "Fake", type, server.url(basePath).toString())

    fun saveModel(effort: Effort = Effort.MODEL_DEFAULT, key: String? = KEY): SavedModel =
        runBlocking {
            val model = testModel(effort = effort, tokenLimit = 900)
            settings.saveProvider(provider)
            settings.saveModel(model)
            if (key != null) vault.write(provider.id, "localhost", key)
            model
        }

    /**
     * Writes the settings file as it is, without the checks a save makes. Call it before anything
     * else, because the settings are read once.
     */
    fun saveModelUnchecked(baseUrl: String): SavedModel {
        val model = testModel(tokenLimit = 900)
        SettingsFile(folder)
            .write(SettingsSnapshot(listOf(provider.copy(baseUrl = baseUrl)), listOf(model)))
        vault.write(provider.id, "localhost", KEY)
        return model
    }

    fun stream(model: SavedModel): Flow<LlmEvent> =
        client.stream(LlmRequest(model.id, "Be brief.", listOf(LlmMessage(LlmRole.USER, "Hi"))))

    /** Every event of the call, or a failure after 20 seconds. */
    fun events(model: SavedModel): List<LlmEvent> = runBlocking {
        withTimeout(20.seconds) { stream(model).toList() }
    }

    /** The next request the server got, or a failure after 5 seconds. */
    fun takeRequest(): RecordedRequest =
        checkNotNull(server.takeRequest(5, TimeUnit.SECONDS)) { "The server got no request." }

    fun enqueue(body: String, code: Int = 200) {
        server.enqueue(MockResponse.Builder().code(code).body(body).build())
    }

    /** Sends [parts] one at a time, then sends nothing more until [close]. */
    fun enqueueThenStall(vararg parts: String) {
        val body =
            object : MockResponseBody {
                override val contentLength = -1L

                override fun writeTo(sink: BufferedSink) {
                    parts.forEach {
                        sink.writeUtf8(it)
                        sink.flush()
                    }
                    stall.await()
                }
            }
        server.enqueue(MockResponse.Builder().body(body).build())
    }

    override fun close() {
        stall.countDown()
        server.close()
    }

    companion object {
        const val KEY = "made-up-key-1234567890"
    }
}
