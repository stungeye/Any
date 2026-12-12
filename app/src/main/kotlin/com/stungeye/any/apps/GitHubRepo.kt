package com.stungeye.any.apps

import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** Why a sync stopped. */
enum class SyncProblem {
    /** None is set in Settings. */
    NO_REPO,
    /** The token is wrong, has expired, or may not read the repo. */
    TOKEN_REFUSED,
    /** No such repo or branch. GitHub says the same for a private repo the token cannot see. */
    NOT_FOUND,
    /** The shared folder holds no app, or is not there. */
    NO_APPS,
    /** GitHub lists only part of a repo this big. */
    TOO_MANY_FILES,
    OFFLINE,
    GITHUB_ERROR,
}

/** Stops a sync. Holds nothing GitHub said. */
class SyncFailure(val problem: SyncProblem) : Exception()

/** A file in a repo: where it is from the top folder down, and the hash git names it by. */
data class RepoFile(val path: List<String>, val hash: String)

/**
 * Reads a GitHub repo through GitHub's API. The only code that sends the shared repo's token, and
 * only to [apiBase]: redirects are never followed.
 */
class GitHubRepo(
    http: OkHttpClient = OkHttpClient(),
    private val apiBase: HttpUrl = API_BASE,
) {
    private val http = http.newBuilder().followRedirects(false).followSslRedirects(false).build()

    /** Every file in [folder] and the folders under it. Throws [SyncFailure]. */
    suspend fun listFiles(folder: GitHubFolder, token: GitHubToken?): List<RepoFile> {
        val url = folder.api("trees", folder.branch).addQueryParameter("recursive", "1").build()
        val answer =
            fetch(url, "application/vnd.github+json", MAX_LIST_BYTES, token)
                ?: throw SyncFailure(SyncProblem.TOO_MANY_FILES)
        val list =
            try {
                LIST_JSON.decodeFromString<FileList>(answer.decodeToString())
            } catch (_: SerializationException) {
                throw SyncFailure(SyncProblem.GITHUB_ERROR)
            }
        if (list.truncated) throw SyncFailure(SyncProblem.TOO_MANY_FILES)
        return list.tree
            .filter { it.type == "blob" }
            .map { RepoFile(it.path.split("/"), it.sha) }
            .filter { it.path.size > folder.path.size && it.path.startsWith(folder.path) }
    }

    /** The file [hash] names, or null if it is over [maxBytes]. Throws [SyncFailure]. */
    suspend fun readFile(
        folder: GitHubFolder,
        hash: String,
        maxBytes: Int,
        token: GitHubToken?,
    ): ByteArray? =
        fetch(
            folder.api("blobs", hash).build(),
            "application/vnd.github.raw+json",
            maxBytes,
            token,
        )

    private fun GitHubFolder.api(kind: String, name: String): HttpUrl.Builder {
        val builder = apiBase.newBuilder()
        listOf("repos", owner, repo, "git", kind, name).forEach { builder.addPathSegment(it) }
        return builder
    }

    /** Null if the answer is over [maxBytes]. */
    private suspend fun fetch(
        url: HttpUrl,
        accept: String,
        maxBytes: Int,
        token: GitHubToken?,
    ): ByteArray? {
        // Checked first, because OkHttp throws on such a header, and its message could quote it.
        if (token != null && !token.fitsInAHeader()) throw SyncFailure(SyncProblem.TOKEN_REFUSED)
        val request = Request.Builder().url(url).header("Accept", accept)
        if (token != null) request.header("Authorization", "Bearer ${token.value}")
        val call = http.newCall(request.build())
        return answer(call, maxBytes, token).takeIf { it.size <= maxBytes }
    }

    /** Runs on OkHttp's threads, so cancelling never waits, not even for a name lookup. */
    private suspend fun answer(call: Call, maxBytes: Int, token: GitHubToken?): ByteArray =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onResponse(call: Call, response: Response) {
                        continuation.resumeWith(
                            runCatching { response.use { read(it, maxBytes, token) } }
                        )
                    }

                    override fun onFailure(call: Call, e: IOException) {
                        continuation.resumeWithException(SyncFailure(SyncProblem.OFFLINE))
                    }
                }
            )
        }

    /** At most one byte over [maxBytes], so a large answer is never held whole. */
    private fun read(response: Response, maxBytes: Int, token: GitHubToken?): ByteArray {
        problemIn(response, token)?.let { throw SyncFailure(it) }
        val bytes =
            try {
                response.body.byteStream().readNBytes(maxBytes + 1)
            } catch (_: IOException) {
                throw SyncFailure(SyncProblem.OFFLINE)
            }
        // GitHub never sends it back. If something does, it must not reach an app or the screen.
        if (token != null && token.value in bytes.toString(Charsets.ISO_8859_1)) {
            throw SyncFailure(SyncProblem.GITHUB_ERROR)
        }
        return bytes
    }

    private fun problemIn(response: Response, token: GitHubToken?): SyncProblem? =
        when (response.code) {
            in 200..299 -> null
            401 -> SyncProblem.TOKEN_REFUSED
            403 ->
                if (token == null || response.isRateLimit()) SyncProblem.GITHUB_ERROR
                else SyncProblem.TOKEN_REFUSED
            // A redirect means the repo was renamed or moved.
            in 300..399,
            404 -> SyncProblem.NOT_FOUND
            // Nothing has been pushed to the repo yet.
            409 -> SyncProblem.NO_APPS
            else -> SyncProblem.GITHUB_ERROR
        }

    /** GitHub answers 403 for this too. */
    private fun Response.isRateLimit() =
        header("x-ratelimit-remaining") == "0" || header("Retry-After") != null

    private fun GitHubToken.fitsInAHeader() = value.isNotEmpty() && value.all { it in '!'..'~' }

    private fun List<String>.startsWith(start: List<String>) = take(start.size) == start

    /** What GitHub calls a tree. */
    @Serializable private class FileList(val tree: List<Entry>, val truncated: Boolean = false)

    @Serializable private class Entry(val path: String, val type: String, val sha: String)

    companion object {
        val API_BASE = "https://api.github.com/".toHttpUrl()

        /** GitHub cuts a list short at 7 MB. */
        private const val MAX_LIST_BYTES = 10 * 1024 * 1024

        private val LIST_JSON = Json { ignoreUnknownKeys = true }
    }
}
