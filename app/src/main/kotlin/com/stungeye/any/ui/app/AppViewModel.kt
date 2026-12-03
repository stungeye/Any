package com.stungeye.any.ui.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stungeye.any.apps.AppId
import com.stungeye.any.apps.AppStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AppViewModel(id: AppId, apps: AppStore) : ViewModel() {

    private val mutableState = MutableStateFlow<AppUiState>(AppUiState.Loading)
    val state: StateFlow<AppUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            mutableState.value =
                apps.read(id)?.let { AppUiState.Running(it) } ?: AppUiState.CouldNotOpen
        }
    }
}
