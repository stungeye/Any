package com.stungeye.any.apps

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** A folder in a GitHub repo. [path] is empty for the repo's top folder. */
data class GitHubFolder(
    val owner: String,
    val repo: String,
    val branch: String,
    val path: List<String>,
) {
    /** The folder's URL, written one way, with the owner and repo in the case they were typed. */
    val url: String
        get() = gitHubUrl(listOf(owner, repo, "tree", branch) + path)

    /** True if [url], written as [GitHubFolder.url] is, is this folder's. */
    fun isAt(url: String?): Boolean = url?.inOurCase() == this.url

    /** True if [url] is this folder's, or that of a folder inside it. */
    fun holds(url: String?): Boolean =
        isAt(url) || url?.inOurCase()?.startsWith("${this.url}/") == true

    /**
     * GitHub ignores case in the names of owners and repos, so a URL in this folder's repo gets
     * them as this folder has them. Case matters in the rest, the branch and path.
     */
    private fun String.inOurCase(): String {
        val repoUrl = gitHubUrl(listOf(owner, repo)) + "/"
        return if (startsWith(repoUrl, ignoreCase = true)) repoUrl + drop(repoUrl.length) else this
    }

    /** The URL of the file [name] in this folder, as GitHub serves its raw content. */
    fun fileUrl(name: String, rawBase: HttpUrl = RAW_BASE): HttpUrl =
        rawBase.newBuilder().addPathSegments(listOf(owner, repo, branch) + path + name).build()

    companion object {
        val RAW_BASE = "https://raw.githubusercontent.com/".toHttpUrl()

        /**
         * Reads `github.com/<owner>/<repo>/tree/<branch>/<path>`. Null for anything else. A branch
         * name cannot hold `/`, because the URL does not say where the branch name ends.
         */
        fun parse(text: String): GitHubFolder? {
            val trimmed = text.trim()
            val url =
                (if ("://" in trimmed) trimmed else "https://$trimmed").toHttpUrlOrNull()
                    ?: return null
            if (url.host != "github.com" && url.host != "www.github.com") return null
            val segments = url.pathSegments.dropLastWhile { it.isEmpty() }
            if (segments.size < 4 || segments[2] != "tree" || segments.any { it.isBlank() }) {
                return null
            }
            return GitHubFolder(segments[0], segments[1], segments[3], segments.drop(4))
        }
    }
}

private fun gitHubUrl(segments: List<String>): String =
    HttpUrl.Builder()
        .scheme("https")
        .host("github.com")
        .addPathSegments(segments)
        .build()
        .toString()

private fun HttpUrl.Builder.addPathSegments(segments: List<String>) = apply {
    segments.forEach { addPathSegment(it) }
}
