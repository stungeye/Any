package com.stungeye.any.testing

import com.stungeye.any.apps.GitHubRepo
import com.stungeye.any.apps.gitHash
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest

/** Answers as GitHub's API does for [TEST_REPO]'s repo, and keeps what it was asked. */
class FakeGitHub : AutoCloseable {
    /** What the repo holds, by path from its top folder. */
    val files = sortedMapOf<String, String>()

    /** When set, the repo is private, and only this token can read it. */
    var token: String? = null

    var truncated = false

    /** Changes the answer to a request, such as to make it fail. */
    var change: (RecordedRequest, MockResponse) -> MockResponse = { _, answer -> answer }

    val requests = mutableListOf<RecordedRequest>()

    /** The files that were downloaded, by path. */
    val downloaded: List<String>
        get() = requests.mapNotNull { pathOf(it.url.pathSegments.last()) }

    val server =
        MockWebServer().apply {
            dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        requests += request
                        return change(request, answer(request))
                    }
                }
            start()
        }

    val repo = GitHubRepo(apiBase = server.url("/"))

    override fun close() = server.close()

    private fun answer(request: RecordedRequest): MockResponse {
        val sent = request.headers["Authorization"]
        val file = pathOf(request.url.pathSegments.last())
        return when {
            sent != null && sent != "Bearer $token" -> error(401, "Bad credentials")
            token != null && sent == null -> error(404, "Not Found")
            request.target == "/repos/owner/repo/git/trees/main?recursive=1" ->
                MockResponse.Builder().body(tree()).build()
            request.target.startsWith("/repos/owner/repo/git/blobs/") && file != null ->
                if (request.headers["Accept"] == "application/vnd.github.raw+json") {
                    MockResponse.Builder().body(files.getValue(file)).build()
                } else {
                    error(500, "The fake only sends raw files.")
                }
            else -> error(404, "Not Found")
        }
    }

    private fun pathOf(hash: String): String? =
        files.entries.firstOrNull { gitHash(it.value.toByteArray()) == hash }?.key

    /** With the folders, and the fields Any does not read, as GitHub sends them. */
    private fun tree(): String {
        val folders = files.keys.filter { "/" in it }.map { it.substringBeforeLast("/") }.toSet()
        val entries =
            folders.map {
                """{"path":"$it","mode":"040000","type":"tree","sha":"f0","url":"u"}"""
            } +
                files.map { (path, text) ->
                    val bytes = text.toByteArray()
                    """{"path":"$path","mode":"100644","type":"blob","sha":"${gitHash(bytes)}",""" +
                        """"size":${bytes.size},"url":"u"}"""
                }
        return """{"sha":"t0","url":"u","tree":[${entries.joinToString()}],"truncated":$truncated}"""
    }

    companion object {
        fun error(code: Int, message: String): MockResponse =
            MockResponse.Builder()
                .code(code)
                .body("""{"message":"$message","status":"$code"}""")
                .build()
    }
}
