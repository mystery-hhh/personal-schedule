package com.personal.schedule.ui.imports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.schedule.data.AppContainer
import com.personal.schedule.data.import.CaptureResult
import com.personal.schedule.data.import.ParseResult
import com.personal.schedule.data.import.ScheduleImportRepository
import com.personal.schedule.data.settings.TermSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class ImportUiState(
    val settings: TermSettings = TermSettings(),
    val result: ParseResult? = null,
    val importing: Boolean = false,
    val imported: Boolean = false,
    val error: String? = null,
)

class ImportViewModel(private val container: AppContainer) : ViewModel() {
    private val repository = ScheduleImportRepository(container.courseRepository)
    private val _state = MutableStateFlow(ImportUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch { _state.value = _state.value.copy(settings = container.settingsRepository.settings.first()) }
    }

    fun preview(capture: CaptureResult) {
        _state.value = _state.value.copy(result = repository.preview(capture, _state.value.settings), error = null)
    }

    fun error(message: String) {
        _state.value = _state.value.copy(error = message)
    }

    fun clearResult() {
        _state.value = _state.value.copy(result = null, error = null)
    }

    fun commit() {
        val courses = _state.value.result?.courses.orEmpty()
        if (courses.isEmpty() || _state.value.result?.complete == false) return
        _state.value = _state.value.copy(importing = true, error = null)
        viewModelScope.launch {
            runCatching { repository.commit(courses, _state.value.settings) }
                .onSuccess {
                    container.refreshReminders()
                    _state.value = _state.value.copy(importing = false, imported = true)
                }
                .onFailure { _state.value = _state.value.copy(importing = false, error = it.message ?: "导入失败") }
        }
    }
}
