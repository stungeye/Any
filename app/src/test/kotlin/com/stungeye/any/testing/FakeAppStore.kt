package com.stungeye.any.testing

import com.stungeye.any.apps.App
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppInfo
import com.stungeye.any.apps.AppStore
import java.io.IOException

/** Keeps apps in memory, in the order they were first saved. */
class FakeAppStore : AppStore {
    val apps = linkedMapOf<AppId, App>()

    /** When set, [save] throws it and saves nothing. */
    var saveFailure: IOException? = null

    override suspend fun list(): List<AppInfo> = apps.values.map { it.info }

    override suspend fun read(id: AppId): App? = apps[id]

    override suspend fun save(app: App) {
        saveFailure?.let { throw it }
        apps[app.info.id] = app
    }

    override suspend fun delete(id: AppId) {
        apps.remove(id)
    }
}
