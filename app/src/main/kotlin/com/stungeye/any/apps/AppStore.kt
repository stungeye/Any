package com.stungeye.any.apps

import java.io.IOException

interface AppStore {
    /** Every app that can be read, sorted by name. An app that cannot be read is left out. */
    suspend fun list(): List<AppInfo>

    /** Null if there is no such app, or it cannot be read. */
    suspend fun read(id: AppId): App?

    /** Adds the app, or replaces the one with its ID. Throws [IOException] if it fails. */
    suspend fun save(app: App)

    /** Does nothing if there is no such app. */
    suspend fun delete(id: AppId)
}
