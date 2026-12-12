package com.stungeye.any.ui.provider

import androidx.lifecycle.ViewModelStore
import com.stungeye.any.testing.FakeLlm
import com.stungeye.any.testing.MainDispatcherRule
import com.stungeye.any.testing.TEST_KEY
import com.stungeye.any.testing.testProvider
import com.stungeye.any.ui.common.TypedKey
import com.stungeye.llm.ProviderId
import com.stungeye.llm.ProviderProblem
import com.stungeye.llm.ProviderType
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
class ProviderViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val llm = FakeLlm()
    private val gemini = testProvider()

    // Opening

    @Test
    fun newProvider_startsWithAnEmptyForm() = runTest {
        assertEquals(ProviderUiState.Form(), adding().state.value)
    }

    @Test
    fun newProvider_beforeItIsRead_isLoading() = runTest {
        val viewModel = ProviderViewModel(ProviderId.random(), isNew = true, llm.settings, llm.keys)

        assertEquals(ProviderUiState.Loading, viewModel.state.value)
    }

    @Test
    fun newProvider_whenSettingsCannotBeRead_isLoadFailed() = runTest {
        llm.readFails = true

        assertEquals(ProviderUiState.LoadFailed, adding().state.value)
    }

    @Test
    fun savedProvider_beforeItIsRead_isLoading() = runTest {
        llm.add(gemini)

        val viewModel = ProviderViewModel(gemini.id, isNew = false, llm.settings, llm.keys)

        assertEquals(ProviderUiState.Loading, viewModel.state.value)
    }

    @Test
    fun savedProvider_fillsInTheForm_withNoKey() = runTest {
        llm.add(gemini, key = TEST_KEY)

        val form = editing().form

        assertEquals(
            ProviderUiState.Form(
                saved = gemini,
                name = gemini.name,
                type = gemini.type,
                baseUrl = gemini.baseUrl,
                key = TypedKey(""),
                hasKey = true,
            ),
            form,
        )
    }

    @Test
    fun savedProvider_withNoKey_hasNoKey() = runTest {
        llm.add(gemini)

        assertFalse(editing().form.hasKey)
    }

    @Test
    fun savedProvider_whenSettingsCannotBeRead_isLoadFailed() = runTest {
        llm.add(gemini)
        llm.readFails = true

        assertEquals(ProviderUiState.LoadFailed, editing().state.value)
    }

    @Test
    fun savedProvider_noLongerThere_isDone() = runTest {
        assertEquals(ProviderUiState.Done, editing().state.value)
    }

    // Typing

    @Test
    fun typing_changesTheForm() = runTest {
        val viewModel = adding()

        viewModel.changeName("Claude")
        viewModel.changeBaseUrl("https://example.com/v1")
        viewModel.changeKey(TypedKey(TEST_KEY))

        assertEquals("Claude", viewModel.form.name)
        assertEquals("https://example.com/v1", viewModel.form.baseUrl)
        assertEquals(TypedKey(TEST_KEY), viewModel.form.key)
    }

    @Test
    fun pickingClaude_fillsInItsUrl() = runTest {
        val viewModel = adding()

        viewModel.changeType(ProviderType.CLAUDE)

        assertEquals(ProviderType.CLAUDE, viewModel.form.type)
        assertEquals("https://api.anthropic.com/v1", viewModel.form.baseUrl)
    }

    @Test
    fun pickingOpenRouter_fillsInItsUrl() = runTest {
        val viewModel = adding()

        viewModel.changeType(ProviderType.OPENROUTER)

        assertEquals("https://openrouter.ai/api/v1", viewModel.form.baseUrl)
    }

    @Test
    fun pickingOpenAi_fillsInItsUrl() = runTest {
        val viewModel = adding()

        viewModel.changeType(ProviderType.OPENAI)

        assertEquals("https://api.openai.com/v1", viewModel.form.baseUrl)
    }

    @Test
    fun pickingGemini_fillsInItsUrl() = runTest {
        val viewModel = adding()

        viewModel.changeType(ProviderType.GEMINI)

        assertEquals("https://generativelanguage.googleapis.com/v1", viewModel.form.baseUrl)
    }

    @Test
    fun pickingAnotherType_replacesAFilledInUrl() = runTest {
        val viewModel = adding()

        viewModel.changeType(ProviderType.CLAUDE)
        viewModel.changeType(ProviderType.OPENROUTER)

        assertEquals("https://openrouter.ai/api/v1", viewModel.form.baseUrl)
    }

    @Test
    fun pickingOpenAiCompatible_clearsAFilledInUrl() = runTest {
        val viewModel = adding()

        viewModel.changeType(ProviderType.CLAUDE)
        viewModel.changeType(ProviderType.OPENAI_COMPATIBLE)

        assertEquals("", viewModel.form.baseUrl)
    }

    @Test
    fun pickingAType_keepsATypedUrl() = runTest {
        val viewModel = adding()

        viewModel.changeBaseUrl("https://api.anthropic.com/v1")
        viewModel.changeType(ProviderType.OPENROUTER)

        assertEquals("https://api.anthropic.com/v1", viewModel.form.baseUrl)
    }

    @Test
    fun pickingAType_afterTheTypedUrlIsCleared_fillsInTheUrl() = runTest {
        val viewModel = adding()

        viewModel.changeBaseUrl("https://example.com/v1")
        viewModel.changeBaseUrl("")
        viewModel.changeType(ProviderType.CLAUDE)

        assertEquals("https://api.anthropic.com/v1", viewModel.form.baseUrl)
    }

    @Test
    fun savedProvider_keepsItsType() = runTest {
        llm.add(gemini)
        val viewModel = editing()

        viewModel.changeType(ProviderType.CLAUDE)

        assertEquals(gemini.type, viewModel.form.type)
        assertEquals(gemini.baseUrl, viewModel.form.baseUrl)
    }

    // The URL field reports what it shows, including a URL the form filled in.
    @Test
    fun reportingTheSameUrlAgain_keepsItFilledIn() = runTest {
        val viewModel = adding()
        viewModel.changeType(ProviderType.CLAUDE)

        viewModel.changeBaseUrl("https://api.anthropic.com/v1")
        viewModel.changeType(ProviderType.OPENROUTER)

        assertEquals("https://openrouter.ai/api/v1", viewModel.form.baseUrl)
    }

    // Saving

    @Test
    fun save_newProvider_storesIt_andIsDone() = runTest {
        val viewModel = adding()
        viewModel.changeType(ProviderType.CLAUDE)
        viewModel.changeName("Claude")

        save(viewModel)

        val stored = llm.snapshot.value.providers.single()
        assertEquals("Claude", stored.name)
        assertEquals(ProviderType.CLAUDE, stored.type)
        assertEquals("https://api.anthropic.com/v1", stored.baseUrl)
        assertEquals(ProviderUiState.Done, viewModel.state.value)
    }

    @Test
    fun save_withNoTypedKey_storesNoKey() = runTest {
        save(addingValid())

        assertEquals(emptyMap<ProviderId, String>(), llm.savedKeys)
    }

    @Test
    fun save_withATypedKey_storesItForTheProvider() = runTest {
        val viewModel = addingValid()
        viewModel.changeKey(TypedKey(TEST_KEY))

        save(viewModel)

        val id = llm.snapshot.value.providers.single().id
        assertEquals(mapOf(id to TEST_KEY), llm.savedKeys)
        assertEquals(ProviderUiState.Done, viewModel.state.value)
    }

    // A new provider whose key failed is saved, but its form reopens with isNew after the app is
    // killed.
    @Test
    fun newProvider_alreadyStored_opensAsSaved_withItsTypeFixed() = runTest {
        val claude =
            testProvider(type = ProviderType.CLAUDE, baseUrl = "https://api.anthropic.com/v1")
        llm.add(claude)
        val viewModel =
            ProviderViewModel(claude.id, isNew = true, llm.settings, llm.keys).also { runCurrent() }
        assertEquals(claude, viewModel.form.saved)

        viewModel.changeType(ProviderType.GEMINI)
        viewModel.changeName("Claude again")
        save(viewModel)

        assertEquals(listOf(claude.copy(name = "Claude again")), llm.snapshot.value.providers)
        assertEquals(ProviderUiState.Done, viewModel.state.value)
    }

    @Test
    fun save_savedProvider_withOnlyANewPath_keepsItsKey() = runTest {
        llm.add(gemini, key = TEST_KEY)
        val viewModel = editing()
        viewModel.changeBaseUrl("https://example.com/v2")

        save(viewModel)

        assertEquals(mapOf(gemini.id to TEST_KEY), llm.savedKeys)
    }

    @Test
    fun save_savedProvider_keepsItsPlaceInTheList() = runTest {
        llm.add(gemini)
        llm.add(testProvider(id = "p2", name = "Claude"))
        val viewModel = editing()
        viewModel.changeName("Gemini at work")

        save(viewModel)

        assertEquals(
            listOf("Gemini at work", "Claude"),
            llm.snapshot.value.providers.map { it.name },
        )
    }

    // Back can be pressed in the same frame as Save, before the screen knows it is busy.
    @Test
    fun leaving_whileSaving_stillSavesTheKey() = runTest {
        llm.gate = CompletableDeferred()
        val store = ViewModelStore()
        val viewModel = adding().also { store.put("form", it) }
        viewModel.changeName("Gemini")
        viewModel.changeBaseUrl("https://example.com/v1")
        viewModel.changeKey(TypedKey(TEST_KEY))
        save(viewModel)

        store.clear()
        llm.gate?.complete(Unit)
        runCurrent()

        val id = llm.snapshot.value.providers.single().id
        assertEquals(mapOf(id to TEST_KEY), llm.savedKeys)
    }

    @Test
    fun save_savedProvider_replacesIt_andKeepsItsKey() = runTest {
        llm.add(gemini, key = TEST_KEY)
        val viewModel = editing()
        viewModel.changeName("Gemini at work")

        save(viewModel)

        assertEquals(listOf(gemini.copy(name = "Gemini at work")), llm.snapshot.value.providers)
        assertEquals(mapOf(gemini.id to TEST_KEY), llm.savedKeys)
    }

    @Test
    fun save_savedProvider_replacesItsKey() = runTest {
        llm.add(gemini, key = "old-made-up-key")
        val viewModel = editing()
        viewModel.changeKey(TypedKey(TEST_KEY))

        save(viewModel)

        assertEquals(mapOf(gemini.id to TEST_KEY), llm.savedKeys)
    }

    // The library deletes a key when the host changes, so the typed one must be saved after that.
    @Test
    fun save_newHostAndNewKey_endsWithTheNewKey() = runTest {
        llm.add(gemini, key = "old-made-up-key")
        val viewModel = editing()
        viewModel.changeBaseUrl("https://other.example.com/v1")
        viewModel.changeKey(TypedKey(TEST_KEY))

        save(viewModel)

        assertEquals(mapOf(gemini.id to TEST_KEY), llm.savedKeys)
    }

    @Test
    fun save_trimsTheEndsOfNameUrlAndKey() = runTest {
        val viewModel = adding()
        viewModel.changeName(" Claude ")
        viewModel.changeBaseUrl(" https://example.com/v1\n")
        viewModel.changeKey(TypedKey(" $TEST_KEY\n"))

        save(viewModel)

        val stored = llm.snapshot.value.providers.single()
        assertEquals("Claude", stored.name)
        assertEquals("https://example.com/v1", stored.baseUrl)
        assertEquals(mapOf(stored.id to TEST_KEY), llm.savedKeys)
    }

    // Invalid input

    @Test
    fun save_withEmptyFields_saysWhy_andStoresNothing() = runTest {
        val viewModel = adding()

        save(viewModel)

        assertEquals(
            setOf(ProviderProblem.NAME_EMPTY, ProviderProblem.BASE_URL_EMPTY),
            viewModel.form.problems,
        )
        assertEquals(0, llm.changes)
    }

    @Test
    fun save_withAUrlThatIsNotHttps_saysWhy() = runTest {
        val viewModel = addingValid()
        viewModel.changeBaseUrl("http://example.com/v1")

        save(viewModel)

        assertEquals(setOf(ProviderProblem.BASE_URL_NOT_HTTPS), viewModel.form.problems)
    }

    @Test
    fun save_withAKeyOfOnlySpaces_saysWhy_andStoresNothing() = runTest {
        val viewModel = addingValid()
        viewModel.changeKey(TypedKey("  "))

        save(viewModel)

        assertTrue(viewModel.form.keyIsBlank)
        assertEquals(0, llm.changes)
    }

    // A key pasted from a wrapped terminal can hold a line break. The library would never send it.
    @Test
    fun save_withAKeyWithASpaceInside_saysWhy_andStoresNothing() = runTest {
        val viewModel = addingValid()
        viewModel.changeKey(TypedKey("made-up key-1234567890"))

        save(viewModel)

        assertTrue(viewModel.form.keyHasSpace)
        assertEquals(0, llm.changes)
    }

    @Test
    fun save_withAKeyWithALineBreakInside_saysWhy_andStoresNothing() = runTest {
        val viewModel = addingValid()
        viewModel.changeKey(TypedKey("made-up-key\n1234567890"))

        save(viewModel)

        assertTrue(viewModel.form.keyHasSpace)
        assertEquals(0, llm.changes)
    }

    @Test
    fun changingTheKey_clearsTheSpaceProblem() = runTest {
        val viewModel = addingValid()
        viewModel.changeKey(TypedKey("made-up key"))
        save(viewModel)

        viewModel.changeKey(TypedKey(TEST_KEY))

        assertFalse(viewModel.form.keyHasSpace)
    }

    @Test
    fun changingTheName_clearsOnlyItsProblem() = runTest {
        val viewModel = adding()
        save(viewModel)

        viewModel.changeName("Claude")

        assertEquals(setOf(ProviderProblem.BASE_URL_EMPTY), viewModel.form.problems)
    }

    @Test
    fun changingTheUrl_clearsOnlyItsProblem() = runTest {
        val viewModel = adding()
        save(viewModel)

        viewModel.changeBaseUrl("https://example.com/v1")

        assertEquals(setOf(ProviderProblem.NAME_EMPTY), viewModel.form.problems)
    }

    @Test
    fun pickingAType_thatFillsInTheUrl_clearsItsProblem() = runTest {
        val viewModel = adding()
        save(viewModel)

        viewModel.changeType(ProviderType.CLAUDE)

        assertEquals(setOf(ProviderProblem.NAME_EMPTY), viewModel.form.problems)
    }

    @Test
    fun changingTheKey_clearsItsProblem() = runTest {
        val viewModel = addingValid()
        viewModel.changeKey(TypedKey("  "))
        save(viewModel)

        viewModel.changeKey(TypedKey(TEST_KEY))

        assertFalse(viewModel.form.keyIsBlank)
    }

    // The key field may report the same text twice.
    @Test
    fun reportingTheSameKeyAgain_keepsItsProblem() = runTest {
        val viewModel = addingValid()
        viewModel.changeKey(TypedKey("  "))
        save(viewModel)

        viewModel.changeKey(TypedKey("  "))

        assertTrue(viewModel.form.keyIsBlank)
    }

    // Failed saves

    @Test
    fun save_whenTheProviderCannotBeStored_saysSo_andKeepsWhatWasTyped() = runTest {
        llm.saveProviderFails = true
        val viewModel = addingValid()
        viewModel.changeKey(TypedKey(TEST_KEY))

        save(viewModel)

        assertEquals(ProviderFailure.PROVIDER_NOT_SAVED, viewModel.form.failure)
        assertEquals(TypedKey(TEST_KEY), viewModel.form.key)
        assertNull(viewModel.form.saved)
        assertFalse(viewModel.form.isBusy)
    }

    @Test
    fun save_whenANewHostCannotBeStored_seesThatTheKeyIsGone() = runTest {
        llm.add(gemini, key = TEST_KEY)
        llm.saveProviderFails = true
        val viewModel = editing()
        viewModel.changeBaseUrl("https://other.example.com/v1")

        save(viewModel)

        assertFalse(viewModel.form.hasKey)
    }

    @Test
    fun save_whenTheKeyCannotBeStored_saysSo_andSeesThatTheOldKeyIsGone() = runTest {
        llm.add(gemini, key = "old-made-up-key")
        llm.saveKeyFails = true
        val viewModel = editing()
        viewModel.changeKey(TypedKey(TEST_KEY))

        save(viewModel)

        assertEquals(ProviderFailure.KEY_NOT_SAVED, viewModel.form.failure)
        assertFalse(viewModel.form.hasKey)
    }

    @Test
    fun save_whenANewProvidersKeyCannotBeStored_theProviderIsNowASavedOne() = runTest {
        llm.saveKeyFails = true
        val viewModel = addingValid()
        viewModel.changeKey(TypedKey(TEST_KEY))

        save(viewModel)

        assertEquals(llm.snapshot.value.providers.single(), viewModel.form.saved)
    }

    @Test
    fun save_againAfterAFailedKey_savesTheSameProvider() = runTest {
        llm.saveKeyFails = true
        val viewModel = addingValid()
        viewModel.changeKey(TypedKey(TEST_KEY))
        save(viewModel)

        llm.saveKeyFails = false
        save(viewModel)

        val id = llm.snapshot.value.providers.single().id
        assertEquals(mapOf(id to TEST_KEY), llm.savedKeys)
        assertEquals(ProviderUiState.Done, viewModel.state.value)
    }

    @Test
    fun save_again_clearsTheOldFailure() = runTest {
        llm.saveProviderFails = true
        val viewModel = addingValid()
        save(viewModel)

        viewModel.changeName("")
        save(viewModel)

        assertNull(viewModel.form.failure)
    }

    @Test
    fun save_whenEvenTheKeyCheckFails_countsAsNoKey() = runTest {
        llm.add(gemini, key = TEST_KEY)
        val viewModel = editing()
        llm.saveProviderFails = true
        llm.readFails = true

        save(viewModel)

        assertFalse(viewModel.form.hasKey)
        assertEquals(ProviderFailure.PROVIDER_NOT_SAVED, viewModel.form.failure)
    }

    // While busy

    @Test
    fun whileSaving_isBusy_andASecondSaveDoesNothing() = runTest {
        llm.gate = CompletableDeferred()
        val viewModel = addingValid()
        save(viewModel)
        assertTrue(viewModel.form.isBusy)

        save(viewModel)

        assertEquals(1, llm.changes)
    }

    @Test
    fun whileSaving_typingDoesNothing() = runTest {
        llm.gate = CompletableDeferred()
        val viewModel = addingValid()
        save(viewModel)
        val before = viewModel.form

        viewModel.changeName("Other")
        viewModel.changeBaseUrl("https://other.example.com/v1")
        viewModel.changeType(ProviderType.CLAUDE)
        viewModel.changeKey(TypedKey(TEST_KEY))

        assertEquals(before, viewModel.form)
    }

    // Deleting

    @Test
    fun deleteProvider_asksFirst() = runTest {
        llm.add(gemini)
        val viewModel = editing()

        viewModel.ask(ProviderQuestion.DELETE_PROVIDER)
        runCurrent()

        assertEquals(ProviderQuestion.DELETE_PROVIDER, viewModel.form.asking)
        assertEquals(listOf(gemini), llm.snapshot.value.providers)
    }

    @Test
    fun deleteProvider_answerNo_deletesNothing() = runTest {
        llm.add(gemini)
        val viewModel = editing()

        viewModel.ask(ProviderQuestion.DELETE_PROVIDER)
        viewModel.answerNo()
        runCurrent()

        assertNull(viewModel.form.asking)
        assertEquals(0, llm.changes)
    }

    @Test
    fun deleteProvider_answerYes_deletesIt_andIsDone() = runTest {
        llm.add(gemini, key = TEST_KEY)
        llm.add(testProvider(id = "p2"))
        val viewModel = editing()

        answerYes(viewModel, ProviderQuestion.DELETE_PROVIDER)

        assertEquals(listOf("p2"), llm.snapshot.value.providers.map { it.id.value })
        assertEquals(ProviderUiState.Done, viewModel.state.value)
    }

    @Test
    fun deleteProvider_whenItFails_saysSo_andSeesThatTheKeyIsGone() = runTest {
        llm.add(gemini, key = TEST_KEY)
        llm.deleteProviderFails = true
        val viewModel = editing()

        answerYes(viewModel, ProviderQuestion.DELETE_PROVIDER)

        assertEquals(ProviderFailure.PROVIDER_NOT_DELETED, viewModel.form.failure)
        assertFalse(viewModel.form.hasKey)
        assertFalse(viewModel.form.isBusy)
    }

    @Test
    fun deleteKey_asksFirst() = runTest {
        llm.add(gemini, key = TEST_KEY)
        val viewModel = editing()

        viewModel.ask(ProviderQuestion.DELETE_KEY)
        runCurrent()

        assertEquals(ProviderQuestion.DELETE_KEY, viewModel.form.asking)
        assertEquals(mapOf(gemini.id to TEST_KEY), llm.savedKeys)
    }

    @Test
    fun deleteKey_answerYes_deletesOnlyTheKey_andKeepsWhatWasTyped() = runTest {
        llm.add(gemini, key = TEST_KEY)
        val viewModel = editing()
        viewModel.changeName("Typed")

        answerYes(viewModel, ProviderQuestion.DELETE_KEY)

        assertEquals(emptyMap<ProviderId, String>(), llm.savedKeys)
        assertEquals(listOf(gemini), llm.snapshot.value.providers)
        assertEquals(
            ProviderUiState.Form(
                saved = gemini,
                name = "Typed",
                type = gemini.type,
                baseUrl = gemini.baseUrl,
                hasKey = false,
            ),
            viewModel.form,
        )
    }

    @Test
    fun deleteKey_whenItFails_saysSo() = runTest {
        llm.add(gemini, key = TEST_KEY)
        llm.deleteKeyFails = true
        val viewModel = editing()

        answerYes(viewModel, ProviderQuestion.DELETE_KEY)

        assertEquals(ProviderFailure.KEY_NOT_DELETED, viewModel.form.failure)
        assertTrue(viewModel.form.hasKey)
    }

    @Test
    fun answerYes_whenNothingWasAsked_doesNothing() = runTest {
        llm.add(gemini)
        val viewModel = editing()

        viewModel.answerYes()
        runCurrent()

        assertEquals(0, llm.changes)
    }

    // Core rule: keys are stored encrypted, and appear in no toString()

    @Test
    fun state_withATypedKey_leavesItOutOfToString() = runTest {
        val viewModel = adding()

        viewModel.changeKey(TypedKey(TEST_KEY))

        assertFalse(TEST_KEY in viewModel.state.value.toString())
    }

    private fun TestScope.adding() =
        ProviderViewModel(ProviderId.random(), isNew = true, llm.settings, llm.keys).also {
            runCurrent()
        }

    private fun TestScope.addingValid() =
        adding().apply {
            changeName("Gemini")
            changeBaseUrl("https://example.com/v1")
        }

    private fun TestScope.editing() =
        ProviderViewModel(gemini.id, isNew = false, llm.settings, llm.keys).also { runCurrent() }

    private fun TestScope.save(viewModel: ProviderViewModel) {
        viewModel.save()
        runCurrent()
    }

    private fun TestScope.answerYes(viewModel: ProviderViewModel, question: ProviderQuestion) {
        viewModel.ask(question)
        viewModel.answerYes()
        runCurrent()
    }

    private val ProviderViewModel.form
        get() = state.value as ProviderUiState.Form
}
