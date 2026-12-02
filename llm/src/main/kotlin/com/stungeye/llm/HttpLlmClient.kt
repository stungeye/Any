package com.stungeye.llm

import com.stungeye.llm.LlmError.OTHER
import com.stungeye.llm.LlmEvent.Failed
import com.stungeye.llm.LlmEvent.Text
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/**
 * Calls a saved model over HTTPS in its provider's [WireFormat]. The only code that puts a key in a
 * request, and it takes the key out of everything the provider sends back.
 */
internal class HttpLlmClient(
    private val settings: FileLlmSettings,
    private val vault: KeyVault,
    private val http: OkHttpClient,
    private val ioDispatcher: CoroutineDispatcher,
) : LlmClient {

    override fun stream(request: LlmRequest): Flow<LlmEvent> =
        streamOrThrow(request).catch { emit(Failed(OTHER)) }

    private fun streamOrThrow(request: LlmRequest): Flow<LlmEvent> = callbackFlow {
        val prepared = settings.withSnapshot { prepare(it, request) }
        when (prepared) {
            is Prepared.Failure -> {
                send(prepared.event)
                close()
            }
            is Prepared.Ready ->
                launch(ioDispatcher) {
                    read(prepared) { send(it) }
                    close()
                }
        }
        // Reading blocks, so only cancelling the call can stop it.
        awaitClose { (prepared as? Prepared.Ready)?.call?.cancel() }
    }

    private sealed interface Prepared {
        data class Failure(val event: Failed) : Prepared

        class Ready(val call: Call, val format: WireFormat, val scrubber: KeyScrubber) : Prepared
    }

    /** Takes the settings and the key at one moment, so none changes in between. Blocking. */
    private fun prepare(snapshot: SettingsSnapshot, request: LlmRequest): Prepared {
        fun failure(error: LlmError) = Prepared.Failure(Failed(error))
        val model = snapshot.models.find { it.id == request.modelId } ?: return failure(OTHER)
        val provider =
            snapshot.providers.find { it.id == model.providerId } ?: return failure(OTHER)
        // The file may have been changed by hand, for example to plain HTTP.
        if (provider.problems().isNotEmpty()) return failure(OTHER)
        val format = formatOf(provider.type)
        val host = provider.host ?: return failure(OTHER)
        val url =
            "${provider.baseUrl.trimEnd('/')}/${format.path}".toHttpUrlOrNull()
                ?: return failure(OTHER)
        val key = vault.read(provider.id, host)?.trim() ?: return failure(LlmError.NO_KEY)
        // A header holds only visible ASCII, and OkHttp's error for the rest would quote the key.
        if (key.any { it !in '!'..'~' }) return failure(LlmError.BAD_KEY)
        val httpRequest =
            Request.Builder()
                .url(url)
                .apply { format.headers.forEach { (name, value) -> header(name, value) } }
                .header(format.keyHeader, format.keyPrefix + key)
                .post(format.requestBody(model, request).toRequestBody(JSON))
                .build()
        return Prepared.Ready(http.newCall(httpRequest), format, KeyScrubber(key))
    }

    /** Blocking. */
    private suspend fun read(ready: Prepared.Ready, emit: suspend (LlmEvent) -> Unit) {
        val scrubber = ready.scrubber
        val end =
            try {
                ready.call.execute().use { response ->
                    if (response.isSuccessful) {
                        readStream(response, ready.format, scrubber, emit)
                    } else {
                        failureOf(response, ready.format)
                    }
                }
            } catch (e: IOException) {
                Failed(errorOf(e))
            }
        scrubber.flush().takeIf { it.isNotEmpty() }?.let { emit(Text(it)) }
        emit(
            when (end) {
                is Failed if end.error == LlmError.BAD_KEY -> end.copy(providerMessage = null)
                is Failed -> end.copy(providerMessage = end.providerMessage?.let(scrubber::scrub))
                else -> end
            }
        )
    }

    /** Emits the text, and returns the event that ends the reply. */
    private suspend fun readStream(
        response: Response,
        format: WireFormat,
        scrubber: KeyScrubber,
        emit: suspend (LlmEvent) -> Unit,
    ): LlmEvent {
        val events = ServerSentEventReader(response.body.source())
        val reply = format.replyReader()
        while (true) {
            val event = events.next() ?: return reply.streamEnded()
            for (read in reply.read(event)) {
                if (read !is Text) return read
                scrubber.add(read.text).takeIf { it.isNotEmpty() }?.let { emit(Text(it)) }
            }
        }
    }

    private fun failureOf(response: Response, format: WireFormat): Failed {
        val body = response.peekBody(MAX_ERROR_BYTES).string()
        return Failed(format.errorOf(response.code, body), format.errorMessage(body))
    }

    private fun errorOf(e: IOException): LlmError =
        when (e) {
            is SocketTimeoutException -> LlmError.TIMEOUT
            is UnknownHostException,
            is ConnectException,
            is NoRouteToHostException -> LlmError.OFFLINE
            else -> LlmError.OTHER
        }

    private companion object {
        val JSON = "application/json".toMediaType()
        const val MAX_ERROR_BYTES = 64L * 1024
    }
}

/**
 * The HTTP rules for every call: no redirects, so a key never goes to another host, and no retries,
 * so a call is never sent twice.
 */
internal fun llmHttpClient(
    builder: OkHttpClient.Builder = OkHttpClient.Builder(),
    readTimeout: Duration = 2.minutes,
): OkHttpClient =
    builder
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        // OkHttp sends a call again after a 503 that asks to wait 0 seconds.
        .addNetworkInterceptor { chain ->
            chain.proceed(chain.request()).newBuilder().removeHeader("Retry-After").build()
        }
        .connectTimeout(15.seconds.toJavaDuration())
        .readTimeout(readTimeout.toJavaDuration())
        .build()
