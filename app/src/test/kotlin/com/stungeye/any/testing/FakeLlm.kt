package com.stungeye.any.testing

import com.stungeye.llm.ApiKeys
import com.stungeye.llm.LlmSettings
import com.stungeye.llm.Provider
import com.stungeye.llm.ProviderId
import com.stungeye.llm.ProviderType
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.SettingsSnapshot
import java.io.IOException
import java.net.URI
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** Settings and keys that fail or wait on demand. Like the real ones, a new host loses the key. */
class FakeLlm {
    val snapshot = MutableStateFlow(SettingsSnapshot())
    val savedKeys = mutableMapOf<ProviderId, String>()

    var readFails = false
    var saveProviderFails = false
    var deleteProviderFails = false
    var saveKeyFails = false
    var deleteKeyFails = false

    /** If set, every change waits for it. */
    var gate: CompletableDeferred<Unit>? = null

    /** How many changes were asked for, whether or not they worked. */
    var changes = 0
        private set

    val settings: LlmSettings =
        object : LlmSettings {
            override val snapshots: Flow<SettingsSnapshot> = flow {
                failIf(readFails)
                emitAll(snapshot)
            }

            override suspend fun saveProvider(provider: Provider) {
                startChange()
                require(provider.problems().isEmpty())
                val providers = snapshot.value.providers
                val old = providers.find { it.id == provider.id }
                if (old?.host != provider.host) savedKeys.remove(provider.id)
                failIf(saveProviderFails)
                val saved =
                    if (old == null) providers + provider
                    else providers.map { if (it.id == provider.id) provider else it }
                snapshot.value = SettingsSnapshot(saved)
            }

            override suspend fun deleteProvider(id: ProviderId) {
                startChange()
                savedKeys.remove(id)
                failIf(deleteProviderFails)
                snapshot.value = SettingsSnapshot(snapshot.value.providers.filter { it.id != id })
            }

            override suspend fun saveModel(model: SavedModel) = error("not faked")

            override suspend fun deleteModel(id: SavedModelId) = error("not faked")

            override suspend fun chooseDefaultModel(id: SavedModelId) = error("not faked")
        }

    val keys: ApiKeys =
        object : ApiKeys {
            override suspend fun save(providerId: ProviderId, key: String) {
                startChange()
                require(key.isNotBlank())
                require(snapshot.value.providers.any { it.id == providerId })
                savedKeys.remove(providerId)
                failIf(saveKeyFails)
                savedKeys[providerId] = key
            }

            override suspend fun delete(providerId: ProviderId) {
                startChange()
                failIf(deleteKeyFails)
                savedKeys.remove(providerId)
            }

            override suspend fun has(providerId: ProviderId): Boolean {
                failIf(readFails)
                return providerId in savedKeys
            }
        }

    fun add(provider: Provider, key: String? = null) {
        snapshot.value = snapshot.value.copy(providers = snapshot.value.providers + provider)
        if (key != null) savedKeys[provider.id] = key
    }

    private suspend fun startChange() {
        changes++
        gate?.await()
    }

    private fun failIf(fails: Boolean) {
        if (fails) throw IOException("made-up failure")
    }
}

private val Provider.host: String?
    get() = runCatching { URI(baseUrl).host?.lowercase() }.getOrNull()

fun testProvider(
    id: String = "p1",
    name: String = "Gemini",
    type: ProviderType = ProviderType.OPENAI_COMPATIBLE,
    baseUrl: String = "https://example.com/v1",
): Provider = Provider(ProviderId(id), name, type, baseUrl)

const val TEST_KEY = "made-up-key-1234567890"
