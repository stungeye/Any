package com.stungeye.llm

import kotlinx.coroutines.flow.Flow

/**
 * The user's providers and saved models. Saving one with an ID already in use replaces it. A change
 * that cannot be stored throws [java.io.IOException].
 */
public interface LlmSettings {
    /**
     * The settings now, then again after every change. Throws [java.io.IOException] if the settings
     * file cannot be read. Collecting again tries again.
     */
    public val snapshots: Flow<SettingsSnapshot>

    /**
     * A new host deletes the provider's key first. If the save then fails, the key is gone. Throws
     * [IllegalArgumentException] if the provider has any [Provider.problems], or is saved with
     * another type.
     */
    public suspend fun saveProvider(provider: Provider)

    /** Also deletes the provider's key, and its models. If this fails, the key may be gone. */
    public suspend fun deleteProvider(id: ProviderId)

    /**
     * The first saved model becomes the default. Throws [IllegalArgumentException] if the model has
     * any [SavedModel.problems], is saved with another provider, its provider is not saved, or its
     * effort is not one of the provider's [ProviderType.effortChoices].
     */
    public suspend fun saveModel(model: SavedModel)

    /** Deleting the default leaves none. */
    public suspend fun deleteModel(id: SavedModelId)

    /** Throws [IllegalArgumentException] if the model is not saved. */
    public suspend fun chooseDefaultModel(id: SavedModelId)
}

/**
 * [startedOver] is true when the settings file was damaged or from another version and was set
 * aside, until something is saved.
 */
public data class SettingsSnapshot(
    val providers: List<Provider> = emptyList(),
    val models: List<SavedModel> = emptyList(),
    val defaultModelId: SavedModelId? = null,
    val startedOver: Boolean = false,
)
