package com.stungeye.any.apps

import com.stungeye.llm.Secrets
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The one GitHub folder that holds the user's apps, and the token for it if it is private. */
interface SharedRepo {
    suspend fun read(): SavedRepo

    /** Only for calls to GitHub. Null if there is none, or it cannot be decrypted. */
    suspend fun readToken(): GitHubToken?

    /** Keeps the token. Throws [IOException] if the folder cannot be stored. */
    suspend fun saveFolder(folder: GitHubFolder)

    /** Throws [IOException] if the token cannot be stored. The old one may then be lost. */
    suspend fun saveToken(token: GitHubToken)

    /** Throws [IOException] if the token cannot be deleted. */
    suspend fun deleteToken()

    /**
     * Deletes the token, then the folder. Throws [IOException] if it cannot, and the token may then
     * be gone.
     */
    suspend fun remove()
}

/** [folder] is null if none is set. Says only whether there is a token, never what it is. */
data class SavedRepo(val folder: GitHubFolder? = null, val hasToken: Boolean = false)

/** Its toString leaves the token out. */
@JvmInline
value class GitHubToken(val value: String) {
    override fun toString(): String = "GitHubToken(hidden)"
}

/**
 * Keeps the folder's URL in [file], which is backed up, and the token in [secrets], which are not.
 */
class FileSharedRepo(
    private val file: File,
    private val secrets: Secrets,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SharedRepo {

    override suspend fun read(): SavedRepo =
        SavedRepo(withContext(dispatcher) { readFolder() }, secrets.read(TOKEN) != null)

    override suspend fun readToken(): GitHubToken? = secrets.read(TOKEN)?.let(::GitHubToken)

    /** [GitHubFolder.url] leaves out a user name or query, which could hold a secret. */
    override suspend fun saveFolder(folder: GitHubFolder) =
        withContext(dispatcher) { replaceFile(file, folder.url.toByteArray()) }

    override suspend fun saveToken(token: GitHubToken) = secrets.save(TOKEN, token.value)

    override suspend fun deleteToken() = secrets.delete(TOKEN)

    override suspend fun remove() {
        deleteToken()
        withContext(dispatcher) {
            listOf(tempFileOf(file), file).forEach { Files.deleteIfExists(it.toPath()) }
        }
    }

    /** Null if the file is missing, damaged, or cannot be read. */
    private fun readFolder(): GitHubFolder? =
        try {
            GitHubFolder.parse(file.readText())
        } catch (_: IOException) {
            null
        }

    private companion object {
        /** Changing it loses the saved token. */
        const val TOKEN = "github-token"
    }
}
