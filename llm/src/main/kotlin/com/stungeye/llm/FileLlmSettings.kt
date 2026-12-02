package com.stungeye.llm

import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Keeps settings in one JSON file. Create one per folder, because it caches what it reads. */
internal class FileLlmSettings(
    folder: File,
    private val vault: KeyVault,
    private val ioDispatcher: CoroutineDispatcher,
) : LlmSettings {

    private val file = SettingsFile(folder)
    private val mutex = Mutex()
    private val cached = MutableStateFlow<SettingsSnapshot?>(null)

    override val snapshots: Flow<SettingsSnapshot> = flow {
        mutex.withLock { withContext(ioDispatcher) { load() } }
        emitAll(cached.filterNotNull())
    }

    override suspend fun saveProvider(provider: Provider) {
        val problems = provider.problems()
        require(problems.isEmpty()) { "The provider cannot be saved: $problems" }
        change { old ->
            val saved = old.provider(provider.id)
            require(saved == null || saved.type == provider.type) {
                "A saved provider's type cannot change."
            }
            // Also true for a new provider, so it never starts with a key left under its ID.
            if (saved?.host != provider.host) vault.delete(provider.id)
            old.copy(providers = old.providers.saving(provider) { it.id })
        }
    }

    override suspend fun deleteProvider(id: ProviderId) = change { old ->
        vault.delete(id)
        old.copy(providers = old.providers.filter { it.id != id })
            .withModels(old.models.filter { it.providerId != id })
    }

    override suspend fun saveModel(model: SavedModel) {
        val problems = model.problems()
        require(problems.isEmpty()) { "The model cannot be saved: $problems" }
        change { old ->
            val saved = old.models.find { it.id == model.id }
            require(saved == null || saved.providerId == model.providerId) {
                "A saved model's provider cannot change."
            }
            val provider =
                requireNotNull(old.provider(model.providerId)) {
                    "The model's provider is not saved."
                }
            require(model.effort in provider.type.effortChoices) {
                "The provider's type does not offer that effort."
            }
            val first = model.id.takeIf { old.models.isEmpty() }
            old.copy(
                models = old.models.saving(model) { it.id },
                defaultModelId = old.defaultModelId ?: first,
            )
        }
    }

    override suspend fun deleteModel(id: SavedModelId) = change { old ->
        old.withModels(old.models.filter { it.id != id })
    }

    override suspend fun chooseDefaultModel(id: SavedModelId) = change { old ->
        require(old.models.any { it.id == id }) { "The model is not saved." }
        old.copy(defaultModelId = id)
    }

    /** Gives [action] the saved provider, or null, and no change happens until it is done. */
    suspend fun <T> withProvider(id: ProviderId, action: (Provider?) -> T): T = mutex.withLock {
        withContext(ioDispatcher) { action(load().provider(id)) }
    }

    /** Gives [action] the settings, and no change happens until it is done. */
    suspend fun <T> withSnapshot(action: (SettingsSnapshot) -> T): T = mutex.withLock {
        withContext(ioDispatcher) { action(load()) }
    }

    /** Writes before it updates the cache, so a failed write changes no settings. */
    private suspend fun change(edit: (SettingsSnapshot) -> SettingsSnapshot) {
        mutex.withLock {
            withContext(ioDispatcher) {
                val edited = edit(load()).copy(startedOver = false)
                file.write(edited)
                cached.value = edited
            }
        }
    }

    private fun load(): SettingsSnapshot = cached.value ?: file.read().also { cached.value = it }
}

private fun SettingsSnapshot.provider(id: ProviderId) = providers.find { it.id == id }

private fun SettingsSnapshot.withModels(models: List<SavedModel>) =
    copy(
        models = models,
        defaultModelId = defaultModelId?.takeIf { default -> models.any { it.id == default } },
    )

/** Replaces the item with the same ID in place, or adds it at the end. */
private fun <T, K> List<T>.saving(item: T, idOf: (T) -> K): List<T> =
    if (any { idOf(it) == idOf(item) }) map { if (idOf(it) == idOf(item)) item else it }
    else this + item
