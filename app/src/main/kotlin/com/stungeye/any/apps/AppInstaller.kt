package com.stungeye.any.apps

import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Instant

/** The files of one app's folder on GitHub. */
fun interface FolderFiles {
    /**
     * The bytes of the file [name], or null if it is over [maxBytes]. Throws [ImportFailure] if
     * there is no such file, or it cannot be fetched.
     */
    suspend fun read(name: String, maxBytes: Int): ByteArray?
}

/** Why one app could not be imported. */
class ImportFailure(val problem: ImportProblem) : Exception()

/**
 * Checks the app in a GitHub folder, and saves it. A folder that was imported before updates the
 * app it made, so the app keeps its ID, and so its saved data.
 */
class AppInstaller(
    private val store: AppStore,
    private val now: () -> Instant = { Clock.System.now() },
) {
    suspend fun install(folder: GitHubFolder, files: FolderFiles): ImportResult =
        try {
            val json = files.read("app.json", MAX_HTML_BYTES) ?: fail(ImportProblem.BAD_MANIFEST)
            val manifest = AppManifest.parse(json.text()) ?: fail(ImportProblem.BAD_MANIFEST)
            val html = files.read("app.html", MAX_HTML_BYTES) ?: fail(ImportProblem.HTML_TOO_BIG)
            if (isWholePage(html.text())) fail(ImportProblem.WHOLE_PAGE)
            val spec = readSpec(files)
            save(folder, manifest, html.text(), spec?.text())
        } catch (e: ImportFailure) {
            ImportResult.Failed(e.problem)
        }

    /** Null if the folder has no `spec.md`. */
    private suspend fun readSpec(files: FolderFiles): ByteArray? =
        try {
            files.read("spec.md", MAX_SPEC_BYTES) ?: fail(ImportProblem.SPEC_TOO_BIG)
        } catch (e: ImportFailure) {
            if (e.problem == ImportProblem.NOT_FOUND) null else throw e
        }

    private suspend fun save(
        folder: GitHubFolder,
        manifest: AppManifest,
        html: String,
        spec: String?,
    ): ImportResult {
        val earlier = store.list().firstOrNull { it.sourceUrl == folder.url }
        val time = now()
        val info =
            manifest.toInfo(
                id = earlier?.id ?: AppId.random(),
                created = earlier?.created ?: time,
                updated = time,
                sourceUrl = folder.url,
            )
        try {
            store.save(App(info, html, spec))
        } catch (_: IOException) {
            fail(ImportProblem.NOT_SAVED)
        }
        return ImportResult.Imported(info, isUpdate = earlier != null)
    }

    private fun fail(problem: ImportProblem): Nothing = throw ImportFailure(problem)

    private fun ByteArray.text() = decodeToString().removePrefix(BYTE_ORDER_MARK)

    private companion object {
        /** Windows tools often start UTF-8 files with one, and the JSON parser rejects it. */
        const val BYTE_ORDER_MARK = "\uFEFF"
    }
}
