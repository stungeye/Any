package com.stungeye.any.apps

import com.stungeye.llm.SavedModelId
import java.io.IOException
import kotlinx.serialization.Serializable

/** What the user let one app use: its [model], which is null until the user picks one. */
@Serializable data class AppGrants(val model: SavedModelId? = null)

/** Each app's grants, kept with the app and deleted with it. */
interface AppGrantsStore {
    /** Empty if the app has none, or they cannot be read. */
    suspend fun readGrants(id: AppId): AppGrants

    /** Throws [IOException] if it fails. Does nothing if there is no such app. */
    suspend fun saveGrants(id: AppId, grants: AppGrants)
}
