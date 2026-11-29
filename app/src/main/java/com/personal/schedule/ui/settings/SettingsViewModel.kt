package com.personal.schedule.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.schedule.data.AppContainer
import com.personal.schedule.data.settings.TermSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    val state = container.settingsRepository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TermSettings())
    private val _saved = MutableStateFlow(false)
    val saved = _saved.asStateFlow()

    fun save(settings: TermSettings) {
        viewModelScope.launch {
            container.settingsRepository.save(settings)
            container.refreshReminders()
            _saved.value = true
        }
    }
}
