package com.stungeye.any.apps

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubFolderTest {

    @Test
    fun parse_aFolderUrl_givesItsParts() {
        assertEquals(
            GitHubFolder("stungeye", "Any", "main", listOf("apps", "tally")),
            GitHubFolder.parse("https://github.com/stungeye/Any/tree/main/apps/tally"),
        )
    }

    @Test
    fun parse_theRepoRoot_hasNoPath() {
        assertEquals(
            GitHubFolder("owner", "repo", "main", emptyList()),
            GitHubFolder.parse("https://github.com/owner/repo/tree/main"),
        )
    }

    @Test
    fun parse_withSpacesATrailingSlashAQueryOrAFragment_givesTheSameFolder() {
        val folder = GitHubFolder("owner", "repo", "main", listOf("tally"))

        assertEquals(
            folder,
            GitHubFolder.parse("  https://github.com/owner/repo/tree/main/tally/ "),
        )
        assertEquals(
            folder,
            GitHubFolder.parse("https://github.com/owner/repo/tree/main/tally?a=1"),
        )
        assertEquals(folder, GitHubFolder.parse("https://github.com/owner/repo/tree/main/tally#x"))
    }

    @Test
    fun parse_withoutHttpsOrWithWww_givesTheSameFolder() {
        val folder = GitHubFolder("owner", "repo", "main", listOf("tally"))

        assertEquals(folder, GitHubFolder.parse("github.com/owner/repo/tree/main/tally"))
        assertEquals(folder, GitHubFolder.parse("http://github.com/owner/repo/tree/main/tally"))
        assertEquals(
            folder,
            GitHubFolder.parse("https://www.github.com/owner/repo/tree/main/tally"),
        )
    }

    @Test
    fun parse_decodesEscapedCharacters() {
        assertEquals(
            listOf("my apps", "tally"),
            GitHubFolder.parse("https://github.com/owner/repo/tree/main/my%20apps/tally")?.path,
        )
    }

    // Only branch names without "/" work: the rest of the name is read as part of the path.
    @Test
    fun parse_aBranchWithASlash_takesItsFirstPartAsTheBranch() {
        val folder = GitHubFolder.parse("https://github.com/owner/repo/tree/feature/new/tally")

        assertEquals("feature", folder?.branch)
        assertEquals(listOf("new", "tally"), folder?.path)
    }

    @Test
    fun parse_anotherHost_isNull() {
        assertNull(GitHubFolder.parse("https://gitlab.com/owner/repo/tree/main/tally"))
        assertNull(GitHubFolder.parse("https://raw.githubusercontent.com/owner/repo/main/tally"))
        assertNull(GitHubFolder.parse("https://github.com.example.com/owner/repo/tree/main/a"))
    }

    @Test
    fun parse_aUrlThatIsNotAFolder_isNull() {
        assertNull(GitHubFolder.parse("https://github.com/owner/repo"))
        assertNull(GitHubFolder.parse("https://github.com/owner/repo/tree"))
        assertNull(GitHubFolder.parse("https://github.com/owner/repo/blob/main/tally/app.json"))
        assertNull(GitHubFolder.parse("https://github.com/owner"))
    }

    @Test
    fun parse_junk_isNull() {
        assertNull(GitHubFolder.parse(""))
        assertNull(GitHubFolder.parse("   "))
        assertNull(GitHubFolder.parse("not a url"))
        assertNull(GitHubFolder.parse("ftp://github.com/owner/repo/tree/main/tally"))
        assertNull(GitHubFolder.parse("https://"))
    }

    @Test
    fun url_isTheSameForEachWayOfWritingTheFolder() {
        val expected = "https://github.com/owner/repo/tree/main/my%20apps"

        assertEquals(
            expected,
            GitHubFolder.parse("github.com/owner/repo/tree/main/my%20apps/")?.url,
        )
        assertEquals(
            expected,
            GitHubFolder.parse("https://www.github.com/owner/repo/tree/main/my%20apps?x#y")?.url,
        )
    }

    // GitHub ignores case in the names of owners and repos, but not of branches and folders.
    @Test
    fun isAt_ignoresCase_inTheOwnerAndRepoOnly() {
        val folder = GitHubFolder("owner", "repo", "main", listOf("tally"))

        assertTrue(folder.isAt("https://github.com/owner/repo/tree/main/tally"))
        assertTrue(folder.isAt("https://github.com/Owner/REPO/tree/main/tally"))
        assertFalse(folder.isAt("https://github.com/owner/repo/tree/Main/tally"))
        assertFalse(folder.isAt("https://github.com/owner/repo/tree/main/Tally"))
        assertFalse(folder.isAt("https://github.com/owner/repo2/tree/main/tally"))
        assertFalse(folder.isAt(null))
    }

    @Test
    fun holds_ignoresCase_inTheOwnerAndRepoOnly() {
        val folder = GitHubFolder("owner", "repo", "main", listOf("apps"))

        assertTrue(folder.holds("https://github.com/Owner/REPO/tree/main/apps"))
        assertTrue(folder.holds("https://github.com/Owner/REPO/tree/main/apps/tally"))
        assertFalse(folder.holds("https://github.com/owner/repo/tree/main/Apps/tally"))
        assertFalse(folder.holds("https://github.com/owner/repo/tree/main/apps-old/tally"))
        assertFalse(folder.holds(null))
    }

    @Test
    fun fileUrl_isTheFileOnRawGitHubusercontent() {
        val folder = GitHubFolder("owner", "repo", "main", listOf("my apps", "tally"))

        assertEquals(
            "https://raw.githubusercontent.com/owner/repo/main/my%20apps/tally/app.json",
            folder.fileUrl("app.json").toString(),
        )
    }

    @Test
    fun fileUrl_withAnotherBase_isUnderThatBase() {
        val folder = GitHubFolder("owner", "repo", "main", emptyList())

        assertEquals(
            "http://localhost:8080/files/owner/repo/main/app.html",
            folder.fileUrl("app.html", "http://localhost:8080/files/".toHttpUrl()).toString(),
        )
    }
}
