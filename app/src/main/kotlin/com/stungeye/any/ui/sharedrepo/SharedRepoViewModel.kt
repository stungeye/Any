package com.stungeye.any.ui.sharedrepo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.apps.GitHubFolder
import com.stungeye.any.apps.GitHubToken
import com.stungeye.any.apps.SharedRepo
import com.stungeye.any.ui.common.TypedKey
import com.stungeye.any.ui.sharedrepo.SharedRepoUiState.Form
import java.io.IOException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Nothing typed is kept outside this ViewModel. */
class SharedRepoViewModel(private val sharedRepo: SharedRepo) : ViewModel() {

    private val mutableState = MutableStateFlow<SharedRepoUiState>(SharedRepoUiState.Loading)

    val state: StateFlow<SharedRepoUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = sharedRepo.read()
            mutableState.value = Form(saved = saved, url = saved.folder?.url.orEmpty())
        }
    }

    fun changeUrl(url: String) = edit { form ->
        if (url == form.url) form else form.copy(url = url, urlIsNotAFolder = false)
    }

    fun changeToken(token: TypedKey) = edit { form ->
        if (token == form.token) form
        else form.copy(token = token, tokenIsBlank = false, tokenHasSpace = false)
    }

    fun ask(question: SharedRepoQuestion) = edit { form -> form.copy(asking = question) }

    fun answerNo() = edit { form -> form.copy(asking = null) }

    fun answerYes() {
        when (idleForm()?.asking) {
            SharedRepoQuestion.REMOVE_REPO -> removeRepo()
            SharedRepoQuestion.DELETE_TOKEN -> deleteToken()
            null -> {}
        }
    }

    fun save() {
        val form = idleForm() ?: return
        val folder = GitHubFolder.parse(form.url)
        if (folder == null || form.token.isBlank || form.token.hasSpace) {
            mutableState.value =
                form.copy(
                    urlIsNotAFolder = folder == null,
                    tokenIsBlank = form.token.isBlank,
                    tokenHasSpace = form.token.hasSpace,
                    failure = null,
                )
            return
        }
        change(SharedRepoFailure.REPO_NOT_SAVED) { busy ->
            sharedRepo.saveFolder(folder)
            saveToken(busy)
        }
    }

    private suspend fun saveToken(form: Form): SharedRepoUiState {
        if (form.token.value.isEmpty()) return SharedRepoUiState.Done
        return try {
            sharedRepo.saveToken(GitHubToken(form.token.value.trim()))
            SharedRepoUiState.Done
        } catch (_: IOException) {
            form.failedWith(SharedRepoFailure.TOKEN_NOT_SAVED)
        }
    }

    private fun removeRepo() =
        change(SharedRepoFailure.REPO_NOT_REMOVED) {
            sharedRepo.remove()
            SharedRepoUiState.Done
        }

    private fun deleteToken() =
        change(SharedRepoFailure.TOKEN_NOT_DELETED) { busy ->
            sharedRepo.deleteToken()
            busy.copy(saved = sharedRepo.read(), isBusy = false)
        }

    /** Null unless the form is showing and nothing is being saved or deleted. */
    private fun idleForm(): Form? = (mutableState.value as? Form)?.takeIf { !it.isBusy }

    private fun edit(change: (Form) -> Form) {
        mutableState.value = change(idleForm() ?: return)
    }

    /** [failure] is what to report if [action] cannot be stored. */
    private fun change(failure: SharedRepoFailure, action: suspend (Form) -> SharedRepoUiState) {
        val form = idleForm() ?: return
        val busy = form.copy(isBusy = true, asking = null, failure = null)
        mutableState.value = busy
        // Finishes even if the user leaves, so a repo is never saved without its typed token.
        viewModelScope.launch {
            mutableState.value =
                withContext(NonCancellable) {
                    try {
                        action(busy)
                    } catch (_: IOException) {
                        busy.failedWith(failure)
                    }
                }
        }
    }

    /** Reads what is stored again, because a failed change can lose the token. */
    private suspend fun Form.failedWith(failure: SharedRepoFailure): Form =
        copy(saved = sharedRepo.read(), isBusy = false, failure = failure)
}
