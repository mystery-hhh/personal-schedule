package com.personal.schedule.ui.imports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.schedule.data.AppContainer
import com.personal.schedule.data.import.CaptureResult
import com.personal.schedule.data.import.GenericSchoolScheduleAdapter
import com.personal.schedule.data.import.ParseResult
import com.personal.schedule.data.import.ScheduleImportRepository
import com.personal.schedule.data.import.SchoolScheduleAdapter
import com.personal.schedule.data.settings.TermSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

data class ImportUiState(
    val settings: TermSettings = TermSettings(),
    val adapter: SchoolScheduleAdapter = GenericSchoolScheduleAdapter,
    val result: ParseResult? = null,
    val parsing: Boolean = false,
    val importing: Boolean = false,
    val imported: Boolean = false,
    val error: String? = null,
)

class ImportViewModel(private val container: AppContainer) : ViewModel() {
    private val repository = ScheduleImportRepository(container.courseRepository)
    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(ImportUiState())
    val state = _state.asStateFlow()
    private var parseJob: Job? = null

    init {
        viewModelScope.launch {
            val loadedSettings = container.settingsRepository.settings.first()
            _state.value = _state.value.copy(
                settings = loadedSettings,
                adapter = repository.adapterFor(loadedSettings.schoolUrl),
            )
        }
    }

    fun parseEncodedCapture(encoded: String, adapter: SchoolScheduleAdapter? = null) {
        parseJob?.cancel()
        val settings = _state.value.settings
        val selectedAdapter = adapter ?: _state.value.adapter
        _state.value = _state.value.copy(parsing = true, error = null)
        parseJob = viewModelScope.launch {
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    val raw = json.decodeFromString<String>(encoded)
                    val capture = json.decodeFromString<CaptureResult>(raw)
                    repository.preview(capture, settings, selectedAdapter)
                }
            }
            outcome
                .onSuccess { result ->
                    _state.value = _state.value.copy(parsing = false, result = result, error = null)
                }
                .onFailure { error ->
                    _state.value = _state.value.copy(parsing = false, error = "无法解析页面数据：${error.message}")
                }
        }
    }

    fun error(message: String) {
        _state.value = _state.value.copy(error = message)
    }

    fun clearResult() {
        parseJob?.cancel()
        _state.value = _state.value.copy(result = null, parsing = false, error = null)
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
