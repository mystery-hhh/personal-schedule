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
import java.time.LocalDate

class SettingsViewModel(private val container: AppContainer) : ViewModel() {
    val state = container.settingsRepository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TermSettings())
    private val _saved = MutableStateFlow(0)
    val saved = _saved.asStateFlow()

    fun save(settings: TermSettings) {
        viewModelScope.launch {
            container.settingsRepository.save(settings)
            container.refreshReminders()
            _saved.value += 1
        }
    }

    fun switchTerm(termId: String) {
        viewModelScope.launch {
            container.settingsRepository.switchTerm(termId)
            container.refreshReminders()
        }
    }

    fun createTerm(name: String, firstWeekMonday: LocalDate, totalWeeks: Int) {
        viewModelScope.launch {
            container.settingsRepository.createTerm(name, firstWeekMonday, totalWeeks)
            container.refreshReminders()
            _saved.value += 1
        }
    }
}
