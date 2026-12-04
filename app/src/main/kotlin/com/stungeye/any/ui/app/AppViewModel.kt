package com.stungeye.any.ui.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppStore
import com.stungeye.any.runtime.NetworkLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AppViewModel(id: AppId, apps: AppStore, networkLock: NetworkLock) : ViewModel() {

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
}
