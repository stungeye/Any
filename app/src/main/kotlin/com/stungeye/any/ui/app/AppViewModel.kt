package com.stungeye.any.ui.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppStore
import com.stungeye.any.runtime.NetworkLock
import com.stungeye.any.runtime.PageDialog
import com.stungeye.any.runtime.PageError
import com.stungeye.any.runtime.PageListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AppViewModel(id: AppId, apps: AppStore, networkLock: NetworkLock) :
    ViewModel(), PageListener {

    private val mutableState = MutableStateFlow<AppUiState>(AppUiState.Loading)
    val state: StateFlow<AppUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            mutableState.value =
                if (!networkLock.lock()) {
                    AppUiState.CannotKeepOffline
                } else {
                    apps.read(id)?.let { AppUiState.Running(it) } ?: AppUiState.CouldNotOpen
                }
        }
    }

    /** Answers the open dialog. Called once at most, and only from the main thread. */
    private var answerOpenDialog: ((String?) -> Unit)? = null

    override fun onDialog(dialog: PageDialog, answer: (String?) -> Unit) {
        answerOpenDialog?.invoke(null)
        answerOpenDialog = answer
        updateRunning { it.copy(dialog = dialog) }
    }

    override fun onError(error: PageError) {
        updateRunning {
            val errors = it.errors
            it.copy(errors = errors?.copy(count = errors.count + 1) ?: PageErrors(error, count = 1))
        }
    }

    override fun onCrash() {
        answerOpenDialog = null
        mutableState.value = AppUiState.Stopped
    }

    fun answerDialog(text: String?) {
        val answer = answerOpenDialog ?: return
        answerOpenDialog = null
        answer(text)
        updateRunning { it.copy(dialog = null) }
    }

    fun dismissErrors() {
        updateRunning { it.copy(errors = null) }
    }

    override fun onClosed() {
        answerOpenDialog?.invoke(null)
        answerOpenDialog = null
        updateRunning { it.copy(dialog = null, errors = null) }
    }

    private fun updateRunning(change: (AppUiState.Running) -> AppUiState.Running) {
        mutableState.update { if (it is AppUiState.Running) change(it) else it }
    }
}
