package com.stungeye.any.apps

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * What a sync did, by the names of the apps. [skipped] changed both in the repo and on the phone.
 * [gone] counts the apps that came from the shared folder and are no longer in it. [stopped] is why
 * the sync ended early, if it did. The apps named were still saved.
 */
data class SyncResult(
    val installed: List<String> = emptyList(),
    val updated: List<String> = emptyList(),
    val skipped: List<String> = emptyList(),
    val failed: List<FailedApp> = emptyList(),
    val gone: Int = 0,
    val stopped: SyncProblem? = null,
) {
    /** True if the sync ran to its end and found nothing to do. */
    val isUpToDate: Boolean
        get() =
            stopped == null &&
                installed.isEmpty() &&
                updated.isEmpty() &&
                skipped.isEmpty() &&
                failed.isEmpty()
}

data class FailedApp(val name: String, val problem: ImportProblem)

/** Installs and updates the apps in the shared repo. Never sends anything from the phone. */
class AppSync(
    private val sharedRepo: SharedRepo,
    private val gitHub: GitHubRepo,
    private val store: AppStore,
    private val installer: AppInstaller,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Two at once could both install the same app. */
    private val oneAtATime = Mutex()

    /**
     * Cancelling stops it, and keeps the apps already saved. Waits for any other sync to end, a
     * cancelled one that is still saving included.
     */
    suspend fun sync(): SyncResult = oneAtATime.withLock { withContext(dispatcher) { syncAll() } }

    private suspend fun syncAll(): SyncResult {
        val shared = sharedRepo.read().folder ?: return SyncResult(stopped = SyncProblem.NO_REPO)
        val token = sharedRepo.readToken()
        var result = SyncResult()
        try {
            val repoApps = appsIn(shared, gitHub.listFiles(shared, token))
            result = result.copy(gone = countGone(shared, repoApps, store.list()))
            if (repoApps.isEmpty()) throw SyncFailure(SyncProblem.NO_APPS)
            repoApps.forEach { app ->
                // Read again for each app, so a change saved while the last one came is seen.
                val here = store.list().firstOrNull { it.sourceUrl == app.folder.url }
                result =
                    when {
                        here?.sourceHashes == app.hashes -> result
                        here != null && here.mayHoldAPhoneChange ->
                            result.copy(skipped = result.skipped + here.name)
                        else -> result.with(install(app, token), here?.name ?: app.nameIn(shared))
                    }
            }
        } catch (e: SyncFailure) {
            result = result.copy(stopped = e.problem)
        }
        return result
    }

    /** An app in the repo, and the hash of each of its files, by name. */
    private class RepoApp(val folder: GitHubFolder, val hashes: Map<String, String>) {
        /** For an app that cannot be read, so it has no better name. */
        fun nameIn(shared: GitHubFolder) =
            folder.path.drop(shared.path.size).joinToString("/").ifEmpty { folder.repo }
    }

    /** Every folder with an `app.json` is an app. */
    private fun appsIn(shared: GitHubFolder, files: List<RepoFile>): List<RepoApp> =
        files
            .filter { it.path.last() in APP_FILES }
            .groupBy { it.path.dropLast(1) }
            .map { (path, files) ->
                RepoApp(shared.copy(path = path), files.associate { it.path.last() to it.hash })
            }
            .filter { APP_JSON in it.hashes }

    private fun countGone(
        shared: GitHubFolder,
        repoApps: List<RepoApp>,
        phoneApps: List<AppInfo>,
    ): Int {
        val inRepo = repoApps.map { it.folder.url }.toSet()
        return phoneApps
            .mapNotNull { it.sourceUrl }
            .count { it !in inRepo && (it == shared.url || it.startsWith("${shared.url}/")) }
    }

    private suspend fun install(app: RepoApp, token: GitHubToken?): ImportResult =
        installer.install(app.folder) { name, maxBytes ->
            val hash = app.hashes[name] ?: throw ImportFailure(ImportProblem.NOT_FOUND)
            gitHub.readFile(app.folder, hash, maxBytes, token)
        }

    /** [name] is what to call the app if it failed. */
    private fun SyncResult.with(install: ImportResult, name: String): SyncResult =
        when (install) {
            is ImportResult.Imported ->
                if (install.isUpdate) copy(updated = updated + install.info.name)
                else copy(installed = installed + install.info.name)
            is ImportResult.Failed -> copy(failed = failed + FailedApp(name, install.problem))
        }
}
