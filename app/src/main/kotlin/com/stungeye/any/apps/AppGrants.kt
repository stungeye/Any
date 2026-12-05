package com.stungeye.any.apps

import com.stungeye.llm.SavedModelId
import java.io.IOException
import kotlinx.serialization.Serializable

/**
 * What the user let one app use: its [model], which is null until the user picks one, and the
 * [hosts] it asked to reach, by name in lower case, with the user's answer for each.
 */
@Serializable
data class AppGrants(
    val model: SavedModelId? = null,
    val hosts: Map<String, HostGrant> = emptyMap(),
)

/**
 * The user's answer for one host, and whether they marked it as on their [homeNetwork], which lets
 * it reach private addresses.
 */
@Serializable data class HostGrant(val allowed: Boolean, val homeNetwork: Boolean = false)

/** Each app's grants, kept with the app and deleted with it. */
interface AppGrantsStore {
    /** Empty if the app has none, or they cannot be read. */
    suspend fun readGrants(id: AppId): AppGrants

    /**
     * Saves what [change] makes of the app's grants. Updates run one at a time, so none undoes
     * another. Throws [IOException] if it fails. Does nothing if there is no such app.
     */
    suspend fun updateGrants(id: AppId, change: (AppGrants) -> AppGrants)
}
