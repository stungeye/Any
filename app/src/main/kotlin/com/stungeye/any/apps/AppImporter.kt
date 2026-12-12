package com.stungeye.any.apps

import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/** Imports the app in a public GitHub folder. Never uses the shared repo's token. */
class AppImporter(
    private val installer: AppInstaller,
    private val http: OkHttpClient,
    private val rawBase: HttpUrl = GitHubFolder.RAW_BASE,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun import(url: String): ImportResult {
        val folder =
            GitHubFolder.parse(url) ?: return ImportResult.Failed(ImportProblem.NOT_A_GITHUB_FOLDER)
        return installer.install(folder) { name, maxBytes ->
            fetch(folder.fileUrl(name, rawBase), maxBytes)
        }
    }

    private suspend fun fetch(url: HttpUrl, maxBytes: Int): ByteArray? =
        withContext(dispatcher) {
            try {
                http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    when {
                        response.code == 404 -> throw ImportFailure(ImportProblem.NOT_FOUND)
                        !response.isSuccessful -> throw ImportFailure(ImportProblem.GITHUB_ERROR)
                    }
                    response.body.byteStream().readNBytes(maxBytes + 1).takeIf {
                        it.size <= maxBytes
                    }
                }
            } catch (_: IOException) {
                throw ImportFailure(ImportProblem.OFFLINE)
            }
        }
}
