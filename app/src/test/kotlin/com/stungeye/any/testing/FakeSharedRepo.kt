package com.stungeye.any.testing

import com.stungeye.any.apps.GitHubFolder
import com.stungeye.any.apps.GitHubToken
import com.stungeye.any.apps.SavedRepo
import com.stungeye.any.apps.SharedRepo
import com.stungeye.llm.Secrets
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred

/** Keeps the shared repo in memory, and fails or waits on demand. */
class FakeSharedRepo : SharedRepo {
    var folder: GitHubFolder? = null
    var token: String? = null

    var saveFolderFails = false

    /** Like the real one, a failed save loses the old token. */
    var saveTokenFails = false
    var deleteTokenFails = false

    /** Like the real one, the token is gone by the time the folder fails. */
    var deleteFolderFails = false

    /** If set, every change waits for it. */
    var gate: CompletableDeferred<Unit>? = null

    /** How many changes were asked for, whether or not they worked. */
    var changes = 0
        private set

    override suspend fun read() = SavedRepo(folder, hasToken = token != null)

    override suspend fun readToken() = token?.let(::GitHubToken)

    override suspend fun saveFolder(folder: GitHubFolder) {
        startChange()
        failIf(saveFolderFails)
        this.folder = folder
    }

    override suspend fun saveToken(token: GitHubToken) {
        startChange()
        this.token = null
        failIf(saveTokenFails)
        this.token = token.value
    }

    override suspend fun deleteToken() {
        startChange()
        failIf(deleteTokenFails)
        token = null
    }

    override suspend fun remove() {
        deleteToken()
        failIf(deleteFolderFails)
        folder = null
    }

    private suspend fun startChange() {
        changes++
        gate?.await()
    }

    private fun failIf(fails: Boolean) {
        if (fails) throw IOException("made-up failure")
    }
}

/** Keeps secrets in memory, and fails on demand. */
class FakeSecrets : Secrets {
    val saved = mutableMapOf<String, String>()
    var deleteFails = false

    override suspend fun save(name: String, secret: String) {
        saved[name] = secret
    }

    override suspend fun read(name: String): String? = saved[name]

    override suspend fun delete(name: String) {
        if (deleteFails) throw IOException("made-up failure")
        saved.remove(name)
    }
}

const val TEST_REPO_URL = "https://github.com/owner/repo/tree/main/apps"
const val TEST_TOKEN = "made-up-token-1234567890"
val TEST_REPO = GitHubFolder("owner", "repo", "main", listOf("apps"))
