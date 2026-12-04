package com.chaosnoteviewer.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chaosnoteviewer.ChaosApp
import com.chaosnoteviewer.update.UpdateState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

// The update check for the screens: the notice in the notes list and Settings, Updates (update/Updates.kt).
class UpdateViewModel(app: ChaosApp) : ViewModel() {
    private val updates = app.updates
    val state: StateFlow<UpdateState> = updates.state

    fun checkNow() = viewModelScope.launch { updates.checkNow() }
    fun setCheck(on: Boolean) = viewModelScope.launch { updates.setCheck(on) }
    fun setNightly(on: Boolean) = viewModelScope.launch { updates.setNightly(on) }
    fun dismiss() = viewModelScope.launch { updates.dismiss() }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { UpdateViewModel(this[APPLICATION_KEY] as ChaosApp) }
        }
    }
}
