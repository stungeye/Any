package com.stungeye.any.apps

import java.io.IOException

interface AppStore {
    /** Every app that can be read, sorted by name. An app that cannot be read is left out. */
    suspend fun list(): List<AppInfo>

    /** Null if there is no such app, or it cannot be read. */
    suspend fun read(id: AppId): App?

    /**
     * Adds the app, or replaces the one with its ID, keeping the replaced version for [undo].
     * Throws [IOException] if it fails.
     */
    suspend fun save(app: App)

    /** True if the app has a version that [undo] can put back. */
    suspend fun hasPrevious(id: AppId): Boolean

    /**
     * Puts back the version the last [save] replaced, and forgets it, so there is none left to
     * undo. Leaves the app's saved data and grants alone. Does nothing if there is none. Throws
     * [IOException] if it fails.
     */
    suspend fun undo(id: AppId)

    /** Does nothing if there is no such app. */
    suspend fun delete(id: AppId)
}
