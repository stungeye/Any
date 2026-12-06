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

    /** The version each app's last replacing save replaced. */
    val previous = mutableMapOf<AppId, App>()

    /** When set, [readGrants] throws it. */
    var readGrantsFailure: Exception? = null

    /** When set, [updateGrants] throws it and saves nothing. */
    var updateGrantsFailure: IOException? = null

    /** When set, [save] throws it and saves nothing. */
    var saveFailure: IOException? = null

    /** When set, [undo] throws it and changes nothing. */
    var undoFailure: IOException? = null

    override suspend fun list(): List<AppInfo> = apps.values.map { it.info }

    override suspend fun read(id: AppId): App? = apps[id]

    override suspend fun save(app: App) {
        saveFailure?.let { throw it }
        apps.put(app.info.id, app)?.let { previous[app.info.id] = it }
    }

    override suspend fun hasPrevious(id: AppId): Boolean = id in previous

    override suspend fun undo(id: AppId) {
        undoFailure?.let { throw it }
        previous.remove(id)?.let { apps[id] = it }
    }

    override suspend fun delete(id: AppId) {
        apps.remove(id)
        grants.remove(id)
        previous.remove(id)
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
