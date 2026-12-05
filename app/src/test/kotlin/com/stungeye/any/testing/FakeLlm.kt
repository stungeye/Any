package com.stungeye.any.testing

import com.stungeye.llm.ApiKeys
import com.stungeye.llm.Effort
import com.stungeye.llm.LlmClient
import com.stungeye.llm.LlmEvent
import com.stungeye.llm.LlmRequest
import com.stungeye.llm.LlmSettings
import com.stungeye.llm.Provider
import com.stungeye.llm.ProviderId
import com.stungeye.llm.ProviderType
import com.stungeye.llm.SavedModel
import com.stungeye.llm.SavedModelId
import com.stungeye.llm.SettingsSnapshot
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Settings and keys that fail or wait on demand. Like the real ones, a new host loses the key, and
 * a saved provider's type and a saved model's provider cannot change. A client that streams what
 * the test sends.
 */
class FakeLlm {
    val snapshot = MutableStateFlow(SettingsSnapshot())
    val savedKeys = mutableMapOf<ProviderId, String>()

    var readFails = false
    var saveProviderFails = false
    var deleteProviderFails = false
    var saveKeyFails = false
    var deleteKeyFails = false
    var saveModelFails = false
    var deleteModelFails = false
    var chooseDefaultFails = false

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
                require(old == null || old.type == provider.type)
                if (old?.host != provider.host) savedKeys.remove(provider.id)
                failIf(saveProviderFails)
                val saved =
                    if (old == null) providers + provider
                    else providers.map { if (it.id == provider.id) provider else it }
                snapshot.value = snapshot.value.copy(providers = saved)
            }

            override suspend fun deleteProvider(id: ProviderId) {
                startChange()
                savedKeys.remove(id)
                failIf(deleteProviderFails)
                val old = snapshot.value
                snapshot.value =
                    old.copy(providers = old.providers.filter { it.id != id })
                        .withModels(old.models.filter { it.providerId != id })
            }

            override suspend fun saveModel(model: SavedModel) {
                startChange()
                require(model.problems().isEmpty())
                val old = snapshot.value.models.find { it.id == model.id }
                require(old == null || old.providerId == model.providerId)
                val provider = snapshot.value.providers.single { it.id == model.providerId }
                require(model.effort in provider.type.effortChoices)
                failIf(saveModelFails)
                addModel(model)
            }

            override suspend fun deleteModel(id: SavedModelId) {
                startChange()
                failIf(deleteModelFails)
                snapshot.value =
                    snapshot.value.withModels(snapshot.value.models.filter { it.id != id })
            }

            override suspend fun chooseDefaultModel(id: SavedModelId) {
                startChange()
                require(snapshot.value.models.any { it.id == id })
                failIf(chooseDefaultFails)
                snapshot.value = snapshot.value.copy(defaultModelId = id)
            }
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

    /** Each call to [client] streams from here until it sends Done or Failed. */
    val replies = Channel<LlmEvent>(Channel.UNLIMITED)
    val requests = mutableListOf<LlmRequest>()

    /** Calls that have started and not yet ended or been cancelled. */
    var openCalls = 0
        private set

    val client: LlmClient =
        object : LlmClient {
            override fun stream(request: LlmRequest): Flow<LlmEvent> = flow {
                requests += request
                openCalls++
                try {
                    for (event in replies) {
                        emit(event)
                        if (event is LlmEvent.Done || event is LlmEvent.Failed) break
                    }
                } finally {
                    openCalls--
                }
            }
        }

    fun add(provider: Provider, key: String? = null) {
        snapshot.value = snapshot.value.copy(providers = snapshot.value.providers + provider)
        if (key != null) savedKeys[provider.id] = key
    }

    /**
     * Saves or replaces [model]. Like the real one, a model saved when there are none becomes the
     * default.
     */
    fun addModel(model: SavedModel) {
        val old = snapshot.value
        val models =
            if (old.models.any { it.id == model.id }) {
                old.models.map { if (it.id == model.id) model else it }
            } else {
                old.models + model
            }
        val first = model.id.takeIf { old.models.isEmpty() }
        snapshot.value = old.copy(models = models, defaultModelId = old.defaultModelId ?: first)
    }

    private suspend fun startChange() {
        changes++
        gate?.await()
    }

    private fun failIf(fails: Boolean) {
        if (fails) throw IOException("made-up failure")
    }
}

private fun SettingsSnapshot.withModels(models: List<SavedModel>) =
    copy(
        models = models,
        defaultModelId = defaultModelId?.takeIf { id -> models.any { it.id == id } },
    )

/** As the library reads it: the host as OkHttp, which makes the calls, reads it. */
private val Provider.host: String?
    get() = baseUrl.toHttpUrlOrNull()?.host

fun testProvider(
    id: String = "p1",
    name: String = "Gemini",
    type: ProviderType = ProviderType.OPENAI_COMPATIBLE,
    baseUrl: String = "https://example.com/v1",
): Provider = Provider(ProviderId(id), name, type, baseUrl)

fun testModel(
    id: String = "m1",
    providerId: String = "p1",
    name: String = "Fast",
    providerModelId: String = "gemini-flash",
    effort: Effort = Effort.MODEL_DEFAULT,
    tokenLimit: Int = SavedModel.DEFAULT_TOKEN_LIMIT,
): SavedModel =
    SavedModel(SavedModelId(id), ProviderId(providerId), providerModelId, name, effort, tokenLimit)

const val TEST_KEY = "made-up-key-1234567890"
