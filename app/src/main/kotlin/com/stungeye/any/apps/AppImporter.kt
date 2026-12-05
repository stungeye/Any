package com.stungeye.any.apps

import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface ImportResult {
    /** [isUpdate] is true when the folder was imported before, so that app was updated. */
    data class Imported(val info: AppInfo, val isUpdate: Boolean) : ImportResult

    data class Failed(val problem: ImportProblem) : ImportResult
}

enum class ImportProblem {
    NOT_A_GITHUB_FOLDER,
    /** No such folder or file. GitHub says the same for a private repo. */
    NOT_FOUND,
    OFFLINE,
    GITHUB_ERROR,
    HTML_TOO_BIG,
    SPEC_TOO_BIG,
    /** `app.json` does not parse, or has no name. */
    BAD_MANIFEST,
    /** `app.html` is a whole page, not a body fragment. */
    WHOLE_PAGE,
    NOT_SAVED,
}

/**
 * Imports the app in a public GitHub folder. Importing a folder again updates the app it made, so
 * the app keeps its ID, and so its saved data.
 */
class AppImporter(
    private val store: AppStore,
    private val http: OkHttpClient,
    private val rawBase: HttpUrl = GitHubFolder.RAW_BASE,
    private val now: () -> Instant = { Clock.System.now() },
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun import(url: String): ImportResult {
        val folder = GitHubFolder.parse(url) ?: return failed(ImportProblem.NOT_A_GITHUB_FOLDER)
        return try {
            val manifest =
                parseManifest(fetch(folder, "app.json") ?: fail(ImportProblem.BAD_MANIFEST))
            val html = fetch(folder, "app.html") ?: fail(ImportProblem.HTML_TOO_BIG)
            if (WHOLE_PAGE.containsMatchIn(html)) fail(ImportProblem.WHOLE_PAGE)
            val spec = fetchSpec(folder)
            save(folder, manifest, html, spec)
        } catch (e: ImportFailure) {
            failed(e.problem)
        }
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
            return failed(ImportProblem.NOT_SAVED)
        }
        return ImportResult.Imported(info, isUpdate = earlier != null)
    }

    /** `spec.md`'s text, or null if the folder has none. */
    private suspend fun fetchSpec(folder: GitHubFolder): String? =
        try {
            fetch(folder, "spec.md", MAX_SPEC_BYTES) ?: fail(ImportProblem.SPEC_TOO_BIG)
        } catch (e: ImportFailure) {
            if (e.problem == ImportProblem.NOT_FOUND) null else throw e
        }

    /** The file's text, or null if it is over [maxBytes]. */
    private suspend fun fetch(
        folder: GitHubFolder,
        name: String,
        maxBytes: Int = MAX_HTML_BYTES,
    ): String? =
        withContext(dispatcher) {
            val request = Request.Builder().url(folder.fileUrl(name, rawBase)).build()
            try {
                http.newCall(request).execute().use { response ->
                    when {
                        response.code == 404 -> fail(ImportProblem.NOT_FOUND)
                        !response.isSuccessful -> fail(ImportProblem.GITHUB_ERROR)
                    }
                    val bytes = response.body.byteStream().readNBytes(maxBytes + 1)
                    if (bytes.size > maxBytes) null
                    else bytes.decodeToString().removePrefix(BYTE_ORDER_MARK)
                }
            } catch (_: IOException) {
                fail(ImportProblem.OFFLINE)
            }
        }

    private fun parseManifest(text: String): AppManifest {
        val manifest =
            try {
                MANIFEST_JSON.decodeFromString<AppManifest>(text)
            } catch (_: IllegalArgumentException) {
                fail(ImportProblem.BAD_MANIFEST)
            }
        if (manifest.name.isBlank()) fail(ImportProblem.BAD_MANIFEST)
        return manifest
    }

    private class ImportFailure(val problem: ImportProblem) : Exception()

    private fun fail(problem: ImportProblem): Nothing = throw ImportFailure(problem)

    private fun failed(problem: ImportProblem) = ImportResult.Failed(problem)

    companion object {
        const val MAX_HTML_BYTES = 1024 * 1024
        const val MAX_SPEC_BYTES = 100 * 1024

        /** Other fields, such as an `id`, are ignored: only Any assigns IDs. */
        private val MANIFEST_JSON = Json { ignoreUnknownKeys = true }

        /** Windows tools often start UTF-8 files with one, and the JSON parser rejects it. */
        private const val BYTE_ORDER_MARK = "\uFEFF"

        private val WHOLE_PAGE = Regex("<!doctype|<html[\\s>]", RegexOption.IGNORE_CASE)
    }
}
