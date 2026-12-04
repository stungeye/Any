package com.stungeye.any.testing

import com.stungeye.any.apps.App
import com.stungeye.any.apps.AppGrants
import com.stungeye.any.apps.AppGrantsStore
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppInfo
import com.stungeye.any.apps.AppStore
import java.io.IOException

/** Keeps apps and their grants in memory, apps in the order they were first saved. */
class FakeAppStore : AppStore, AppGrantsStore {
    val apps = linkedMapOf<AppId, App>()
    val grants = mutableMapOf<AppId, AppGrants>()

    /** When set, [readGrants] throws it. */
    var readGrantsFailure: Exception? = null

    /** When set, [updateGrants] throws it and saves nothing. */
    var updateGrantsFailure: IOException? = null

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
        grants.remove(id)
    }

    override suspend fun readGrants(id: AppId): AppGrants {
        readGrantsFailure?.let { throw it }
        return grants[id] ?: AppGrants()
    }

    override suspend fun updateGrants(id: AppId, change: (AppGrants) -> AppGrants) {
        updateGrantsFailure?.let { throw it }
        if (id in apps) grants[id] = change(grants[id] ?: AppGrants())
    }
}
