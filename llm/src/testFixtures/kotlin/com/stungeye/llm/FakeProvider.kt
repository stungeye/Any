package com.stungeye.llm

import java.io.Closeable
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate

/**
 * A Chat Completions provider on this machine, over HTTPS. It is saved in [settings] with one
 * [model] and the key [KEY], and [client] is the library's real client, which calls it. For tests
 * outside this library that must show what the client lets through. Settings are kept in [folder].
 */
public class FakeProvider(folder: File) : Closeable {
    private val certificate =
        HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()

    public val server: MockWebServer =
        MockWebServer().apply {
            useHttps(
                HandshakeCertificates.Builder()
                    .heldCertificate(certificate)
                    .build()
                    .sslSocketFactory()
            )
            start()
        }

    private val vault = MemoryKeyVault()
    private val fileSettings = FileLlmSettings(folder, vault, Dispatchers.IO)

    public val settings: LlmSettings = fileSettings

    public val client: LlmClient =
        HttpLlmClient(fileSettings, vault, trustingClient(), Dispatchers.IO)

    public val model: SavedModel =
        SavedModel(
            SavedModelId("m1"),
            ProviderId("p1"),
            "fake-model",
            "Fake",
            Effort.MODEL_DEFAULT,
            SavedModel.DEFAULT_TOKEN_LIMIT,
        )

    init {
        val provider =
            Provider(
                model.providerId,
                "Fake",
                ProviderType.OPENAI_COMPATIBLE,
                server.url("/v1").toString(),
            )
        runBlocking {
            settings.saveProvider(provider)
            settings.saveModel(model)
        }
        vault.write(provider.id, "localhost", KEY)
    }

    override fun close() {
        server.close()
    }

    private fun trustingClient(): OkHttpClient {
        val trusted =
            HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
        return llmHttpClient(
            OkHttpClient.Builder()
                .sslSocketFactory(trusted.sslSocketFactory(), trusted.trustManager)
        )
    }

    public companion object {
        public const val KEY: String = "made-up-key-1234567890"
    }
}

private class MemoryKeyVault : KeyVault {
    private val keys = mutableMapOf<ProviderId, Pair<String, String>>()

    override fun write(id: ProviderId, host: String, key: String) {
        keys[id] = host to key
    }

    override fun read(id: ProviderId, host: String): String? =
        keys[id]?.takeIf { it.first == host }?.second

    override fun delete(id: ProviderId) {
        keys.remove(id)
    }
}
