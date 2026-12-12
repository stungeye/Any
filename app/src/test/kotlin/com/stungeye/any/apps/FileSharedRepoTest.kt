package com.stungeye.any.apps

import com.stungeye.any.testing.FakeSecrets
import com.stungeye.any.testing.TEST_REPO
import com.stungeye.any.testing.TEST_REPO_URL
import com.stungeye.any.testing.TEST_TOKEN
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileSharedRepoTest {

    @get:Rule val temp = TemporaryFolder()

    private val file by lazy { File(temp.root, "shared-repo.txt") }
    private val secrets = FakeSecrets()
    private val repo by lazy { FileSharedRepo(file, secrets) }

    @Test fun read_withNothingSaved_isNoRepo() = runTest { assertEquals(SavedRepo(), repo.read()) }

    @Test
    fun saveFolder_lastsAcrossRestarts() = runTest {
        repo.saveFolder(TEST_REPO)

        assertEquals(SavedRepo(TEST_REPO), FileSharedRepo(file, secrets).read())
    }

    @Test
    fun saveFolder_again_replacesIt_andKeepsTheToken() = runTest {
        repo.saveFolder(TEST_REPO)
        repo.saveToken(GitHubToken(TEST_TOKEN))
        val other = TEST_REPO.copy(repo = "other")

        repo.saveFolder(other)

        assertEquals(SavedRepo(other, hasToken = true), repo.read())
    }

    @Test
    fun readToken_givesTheSavedToken_orNullIfThereIsNone() = runTest {
        assertEquals(null, repo.readToken())

        repo.saveToken(GitHubToken(TEST_TOKEN))

        assertEquals(GitHubToken(TEST_TOKEN), repo.readToken())
    }

    // A token pasted into the URL must not reach the file, which is plain text and backed up.
    @Test
    fun saveFolder_writesTheUrlOneWay_withNothingElseThatWasInIt() = runTest {
        val typed = "https://$TEST_TOKEN@www.github.com/owner/repo/tree/main/apps/?t=$TEST_TOKEN"

        repo.saveFolder(checkNotNull(GitHubFolder.parse(typed)))

        assertEquals(TEST_REPO_URL, file.readText())
    }

    @Test
    fun read_withADamagedFile_isNoRepo_andStillSaysThereIsAToken() = runTest {
        repo.saveToken(GitHubToken(TEST_TOKEN))

        listOf("", "{ not a url", "\u0000\u0000").forEach { damaged ->
            file.writeText(damaged)
            assertEquals(SavedRepo(folder = null, hasToken = true), repo.read())
        }
    }

    @Test
    fun read_withAFileThatCannotBeRead_isNoRepo() = runTest {
        // A folder in the file's place is one thing that cannot be read.
        file.mkdirs()

        assertEquals(SavedRepo(), repo.read())
    }

    @Test
    fun deleteToken_keepsTheFolder() = runTest {
        repo.saveFolder(TEST_REPO)
        repo.saveToken(GitHubToken(TEST_TOKEN))

        repo.deleteToken()

        assertEquals(SavedRepo(TEST_REPO), repo.read())
    }

    @Test
    fun remove_deletesTheFolderAndTheToken() = runTest {
        repo.saveFolder(TEST_REPO)
        repo.saveToken(GitHubToken(TEST_TOKEN))

        repo.remove()

        assertEquals(SavedRepo(), repo.read())
        assertFalse(file.exists())
        assertEquals(emptyMap<String, String>(), secrets.saved)
    }

    // So the form still shows the repo, and the user can try again.
    @Test
    fun remove_whenTheTokenCannotBeDeleted_keepsTheFolder() = runTest {
        repo.saveFolder(TEST_REPO)
        repo.saveToken(GitHubToken(TEST_TOKEN))
        secrets.deleteFails = true

        val thrown = runCatching { repo.remove() }.exceptionOrNull()

        assertTrue("$thrown", thrown is IOException)
        assertEquals(SavedRepo(TEST_REPO, hasToken = true), repo.read())
    }

    @Test
    fun remove_whenTheFolderCannotBeDeleted_throws() = runTest {
        // A folder with something in it cannot be deleted like a file.
        File(file, "full").mkdirs()

        val thrown = runCatching { repo.remove() }.exceptionOrNull()

        assertTrue("$thrown", thrown is IOException)
    }

    // The dialog says Any forgets the URL, and this folder is backed up.
    @Test
    fun remove_alsoDeletesWhatACrashDuringASaveLeft() = runTest {
        repo.saveFolder(TEST_REPO)
        file.copyTo(File("${file.path}.tmp"))

        repo.remove()

        assertEquals(emptyList<File>(), temp.root.listFiles().orEmpty().toList())
    }

    // Core rule: tokens are stored encrypted

    @Test
    fun saveToken_putsItOnlyInTheSecretStore() = runTest {
        repo.saveFolder(TEST_REPO)

        repo.saveToken(GitHubToken(TEST_TOKEN))

        assertEquals(listOf(TEST_TOKEN), secrets.saved.values.toList())
        val holdingIt = temp.root.walk().filter { it.isFile && TEST_TOKEN in it.readText() }
        assertEquals(emptyList<File>(), holdingIt.toList())
    }

    @Test
    fun toString_neverShowsTheToken() = runTest {
        val token = GitHubToken(TEST_TOKEN)
        repo.saveToken(token)

        listOf(token, listOf(token), repo, repo.read(), repo.readToken()).forEach {
            assertFalse("$it", TEST_TOKEN in "$it")
        }
    }
}
