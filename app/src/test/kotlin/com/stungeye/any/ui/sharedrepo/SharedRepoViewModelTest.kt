package com.stungeye.any.ui.sharedrepo

import androidx.lifecycle.ViewModelStore
import com.stungeye.any.apps.SavedRepo
import com.stungeye.any.testing.FakeSharedRepo
import com.stungeye.any.testing.MainDispatcherRule
import com.stungeye.any.testing.TEST_REPO
import com.stungeye.any.testing.TEST_REPO_URL
import com.stungeye.any.testing.TEST_TOKEN
import com.stungeye.any.ui.common.TypedKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SharedRepoViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val repo = FakeSharedRepo()

    // Opening

    @Test
    fun beforeTheRepoIsRead_isLoading() = runTest {
        assertEquals(SharedRepoUiState.Loading, SharedRepoViewModel(repo).state.value)
    }

    @Test
    fun withNoRepo_startsWithAnEmptyForm() = runTest {
        assertEquals(SharedRepoUiState.Form(), opened().state.value)
    }

    @Test
    fun withASavedRepo_fillsInTheUrl_butNeverTheToken() = runTest {
        saveRepoAndToken()

        assertEquals(
            SharedRepoUiState.Form(
                saved = SavedRepo(TEST_REPO, hasToken = true),
                url = TEST_REPO_URL,
                token = TypedKey(""),
            ),
            opened().form,
        )
    }

    // Saving

    @Test
    fun save_storesTheFolderAndTheToken_andIsDone() = runTest {
        val viewModel = filledIn()

        save(viewModel)

        assertEquals(TEST_REPO, repo.folder)
        assertEquals(TEST_TOKEN, repo.token)
        assertEquals(SharedRepoUiState.Done, viewModel.state.value)
    }

    @Test
    fun save_withAnEmptyToken_keepsTheSavedOne() = runTest {
        saveRepoAndToken()
        val viewModel = opened()
        viewModel.changeUrl("https://github.com/owner/other/tree/main")

        save(viewModel)

        assertEquals("other", repo.folder?.repo)
        assertEquals(TEST_TOKEN, repo.token)
    }

    @Test
    fun save_withANewToken_replacesTheSavedOne() = runTest {
        saveRepoAndToken()
        val viewModel = opened()
        viewModel.changeToken(TypedKey("new-made-up-token"))

        save(viewModel)

        assertEquals("new-made-up-token", repo.token)
    }

    @Test
    fun save_trimsTheEndsOfTheUrlAndTheToken() = runTest {
        val viewModel = opened()
        viewModel.changeUrl(" $TEST_REPO_URL\n")
        viewModel.changeToken(TypedKey(" $TEST_TOKEN\n"))

        save(viewModel)

        assertEquals(TEST_REPO, repo.folder)
        assertEquals(TEST_TOKEN, repo.token)
    }

    // Back can be pressed in the same frame as Save, before the screen knows it is busy.
    @Test
    fun leaving_whileSaving_stillSavesTheToken() = runTest {
        repo.gate = CompletableDeferred()
        val store = ViewModelStore()
        val viewModel = filledIn().also { store.put("form", it) }
        save(viewModel)

        store.clear()
        repo.gate?.complete(Unit)
        runCurrent()

        assertEquals(TEST_TOKEN, repo.token)
    }

    // Invalid input

    @Test
    fun save_withAUrlThatIsNotAGitHubFolder_saysSo_andStoresNothing() = runTest {
        listOf("", "https://github.com/owner/repo", "https://example.com/o/r/tree/main").forEach {
            val viewModel = filledIn()
            viewModel.changeUrl(it)

            save(viewModel)

            assertTrue(it, viewModel.form.urlIsNotAFolder)
        }
        assertEquals(0, repo.changes)
    }

    @Test
    fun save_withATokenOfOnlySpaces_saysSo_andStoresNothing() = runTest {
        val viewModel = filledIn(token = "  ")

        save(viewModel)

        assertTrue(viewModel.form.tokenIsBlank)
        assertEquals(0, repo.changes)
    }

    @Test
    fun save_withASpaceOrLineBreakInsideTheToken_saysSo_andStoresNothing() = runTest {
        listOf("made-up token", "made-up\ntoken").forEach {
            val viewModel = filledIn(token = it)

            save(viewModel)

            assertTrue(it, viewModel.form.tokenHasSpace)
        }
        assertEquals(0, repo.changes)
    }

    @Test
    fun changingAField_clearsOnlyItsProblem() = runTest {
        val viewModel = opened()
        viewModel.changeUrl("not a folder")
        viewModel.changeToken(TypedKey("made-up token"))
        save(viewModel)

        viewModel.changeUrl(TEST_REPO_URL)
        assertFalse(viewModel.form.urlIsNotAFolder)
        assertTrue(viewModel.form.tokenHasSpace)

        viewModel.changeToken(TypedKey(TEST_TOKEN))
        assertFalse(viewModel.form.tokenHasSpace)
    }

    // The token field may report the same text twice.
    @Test
    fun reportingTheSameTokenAgain_keepsItsProblem() = runTest {
        val viewModel = filledIn(token = "  ")
        save(viewModel)

        viewModel.changeToken(TypedKey("  "))

        assertTrue(viewModel.form.tokenIsBlank)
    }

    // Failed saves

    @Test
    fun save_whenTheFolderCannotBeStored_saysSo_andKeepsWhatWasTyped() = runTest {
        repo.saveFolderFails = true
        val viewModel = filledIn()

        save(viewModel)

        assertEquals(SharedRepoFailure.REPO_NOT_SAVED, viewModel.form.failure)
        assertEquals(TEST_REPO_URL, viewModel.form.url)
        assertEquals(TypedKey(TEST_TOKEN), viewModel.form.token)
        assertNull(repo.token)
        assertFalse(viewModel.form.isBusy)
    }

    @Test
    fun save_whenTheTokenCannotBeStored_saysSo_andSeesWhatIsStoredNow() = runTest {
        repo.token = "old-made-up-token"
        repo.saveTokenFails = true
        val viewModel = filledIn()

        save(viewModel)

        assertEquals(SharedRepoFailure.TOKEN_NOT_SAVED, viewModel.form.failure)
        assertEquals(SavedRepo(TEST_REPO, hasToken = false), viewModel.form.saved)
    }

    @Test
    fun save_again_clearsTheOldFailure() = runTest {
        repo.saveFolderFails = true
        val viewModel = filledIn()
        save(viewModel)

        viewModel.changeUrl("")
        save(viewModel)

        assertNull(viewModel.form.failure)
    }

    // While busy

    @Test
    fun whileSaving_isBusy_andNothingElseHappens() = runTest {
        repo.gate = CompletableDeferred()
        val viewModel = filledIn()
        save(viewModel)
        val before = viewModel.form
        assertTrue(before.isBusy)

        viewModel.changeUrl("other")
        viewModel.changeToken(TypedKey("other"))
        viewModel.ask(SharedRepoQuestion.REMOVE_REPO)
        save(viewModel)

        assertEquals(before, viewModel.form)
        assertEquals(1, repo.changes)
    }

    // Deleting

    @Test
    fun deleting_asksFirst_andNoDeletesNothing() = runTest {
        saveRepoAndToken()
        val viewModel = opened()

        SharedRepoQuestion.entries.forEach { question ->
            viewModel.ask(question)
            assertEquals(question, viewModel.form.asking)
            viewModel.answerNo()
            runCurrent()
            assertNull(viewModel.form.asking)
        }

        assertEquals(0, repo.changes)
    }

    @Test
    fun answerYes_whenNothingWasAsked_doesNothing() = runTest {
        saveRepoAndToken()
        val viewModel = opened()

        viewModel.answerYes()
        runCurrent()

        assertEquals(0, repo.changes)
    }

    @Test
    fun removeRepo_deletesTheFolderAndTheToken_andIsDone() = runTest {
        saveRepoAndToken()
        val viewModel = opened()

        answerYes(viewModel, SharedRepoQuestion.REMOVE_REPO)

        assertNull(repo.folder)
        assertNull(repo.token)
        assertEquals(SharedRepoUiState.Done, viewModel.state.value)
    }

    @Test
    fun removeRepo_whenItFailsPartway_saysSo_andSeesThatTheTokenIsGone() = runTest {
        saveRepoAndToken()
        repo.deleteFolderFails = true
        val viewModel = opened()

        answerYes(viewModel, SharedRepoQuestion.REMOVE_REPO)

        assertEquals(SharedRepoFailure.REPO_NOT_REMOVED, viewModel.form.failure)
        assertEquals(SavedRepo(TEST_REPO, hasToken = false), viewModel.form.saved)
        assertFalse(viewModel.form.isBusy)
    }

    @Test
    fun deleteToken_deletesOnlyTheToken_andKeepsWhatWasTyped() = runTest {
        saveRepoAndToken()
        val viewModel = opened()
        viewModel.changeUrl("typed")

        answerYes(viewModel, SharedRepoQuestion.DELETE_TOKEN)

        assertNull(repo.token)
        assertEquals(
            SharedRepoUiState.Form(saved = SavedRepo(TEST_REPO), url = "typed"),
            viewModel.form,
        )
    }

    @Test
    fun deleteToken_whenItFails_saysSo() = runTest {
        saveRepoAndToken()
        repo.deleteTokenFails = true
        val viewModel = opened()

        answerYes(viewModel, SharedRepoQuestion.DELETE_TOKEN)

        assertEquals(SharedRepoFailure.TOKEN_NOT_DELETED, viewModel.form.failure)
        assertTrue(viewModel.form.saved.hasToken)
    }

    // Core rule: tokens are stored encrypted, and appear in no toString()

    @Test
    fun state_withATypedToken_leavesItOutOfToString() = runTest {
        val viewModel = filledIn()

        assertFalse(TEST_TOKEN in viewModel.state.value.toString())
    }

    private fun saveRepoAndToken() {
        repo.folder = TEST_REPO
        repo.token = TEST_TOKEN
    }

    private fun TestScope.opened() = SharedRepoViewModel(repo).also { runCurrent() }

    private fun TestScope.filledIn(token: String = TEST_TOKEN) =
        opened().apply {
            changeUrl(TEST_REPO_URL)
            changeToken(TypedKey(token))
        }

    private fun TestScope.save(viewModel: SharedRepoViewModel) {
        viewModel.save()
        runCurrent()
    }

    private fun TestScope.answerYes(
        viewModel: SharedRepoViewModel,
        question: SharedRepoQuestion,
    ) {
        viewModel.ask(question)
        viewModel.answerYes()
        runCurrent()
    }

    private val SharedRepoViewModel.form
        get() = state.value as SharedRepoUiState.Form
}
