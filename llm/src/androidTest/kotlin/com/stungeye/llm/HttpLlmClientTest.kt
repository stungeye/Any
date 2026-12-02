package com.stungeye.llm

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** The client on real Android networking, with real key storage. Run for each wire format. */
@RunWith(Parameterized::class)
class HttpLlmClientTest(private val type: ProviderType) {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.cacheDir, "llm-client-test")
    private val certificate =
        HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
    private val serverTls = HandshakeCertificates.Builder().heldCertificate(certificate).build()
    private val clientTls =
        HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
    private val vault = EncryptedKeyFiles(File(folder, "keys"), KeystoreCipher())
    private val providerId = ProviderId.random()
    private val provider = MockWebServer()
    private val other = MockWebServer()

    @Before
    fun start() {
        listOf(provider, other).forEach {
            it.useHttps(serverTls.sslSocketFactory())
            it.start()
        }
    }

    @After
    fun stop() {
        listOf(provider, other).forEach { it.close() }
        // Also deletes the provider's AES key from Keystore.
        vault.delete(providerId)
        folder.deleteRecursively()
    }

    // Groundwork for the core rule: generated apps never see API keys.

    @Test
    fun redirect_isNotFollowed_soTheOtherServerGetsNothing() = runBlocking {
        val settings = FileLlmSettings(File(folder, "settings"), vault, Dispatchers.IO)
        val http =
            llmHttpClient(
                OkHttpClient.Builder()
                    .sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager)
            )
        val client = HttpLlmClient(settings, vault, http, Dispatchers.IO)
        val saved =
            Provider(
                providerId,
                "Fake",
                type,
                "${provider.url("/v1")}",
            )
        val model =
            SavedModel(
                SavedModelId.random(),
                saved.id,
                "fake-model",
                "Fake",
                Effort.MODEL_DEFAULT,
                100,
            )
        settings.saveProvider(saved)
        settings.saveModel(model)
        StoredApiKeys(settings, vault).save(saved.id, "made-up-key-1234567890")
        provider.enqueue(
            MockResponse.Builder()
                .code(307)
                .setHeader("Location", other.url("/v1/elsewhere"))
                .build()
        )

        val events =
            client.stream(LlmRequest(model.id, "", listOf(LlmMessage(LlmRole.USER, "Hi")))).toList()

        assertEquals(listOf(LlmEvent.Failed(LlmError.OTHER)), events)
        assertEquals(1, provider.requestCount)
        assertEquals(0, other.requestCount)
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun types(): List<ProviderType> =
            listOf(
                ProviderType.OPENAI_COMPATIBLE,
                ProviderType.CLAUDE,
                ProviderType.OPENAI,
                ProviderType.GEMINI,
            )
    }
}
