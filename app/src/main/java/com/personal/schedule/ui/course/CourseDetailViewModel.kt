package com.personal.schedule.ui.course

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.schedule.data.AppContainer
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.import.ScheduleParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalTime

data class DetailUiState(
    val loading: Boolean = true,
    val course: Course? = null,
    val saved: Boolean = false,
    val error: String? = null,
)

class CourseDetailViewModel(
    private val container: AppContainer,
    private val courseId: Long,
) : ViewModel() {
    private val _state = MutableStateFlow(DetailUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val settings = container.settingsRepository.settings.first()
            val course = if (courseId == 0L) Course(
                name = "", teacher = "", location = "", dayOfWeek = 1,
                startSection = 1, endSection = 2, startTime = LocalTime.of(8, 0),
                endTime = LocalTime.of(9, 40), weeks = "1-${settings.totalWeeks}",
                color = ScheduleParser.colorFor(System.nanoTime().toString()), termId = settings.termId,
            ) else container.courseRepository.getById(courseId)
            _state.value = DetailUiState(loading = false, course = course, error = if (course == null) "课程不存在" else null)
        }
    }

    fun update(transform: (Course) -> Course) {
        _state.value = _state.value.copy(course = _state.value.course?.let(transform), error = null)
    }

    fun save() {
        val course = _state.value.course ?: return
        if (course.name.isBlank()) {
            _state.value = _state.value.copy(error = "请输入课程名")
            return
        }
        if (course.dayOfWeek !in 1..7 || course.startSection !in 1..20 || course.endSection !in course.startSection..20) {
            _state.value = _state.value.copy(error = "请检查星期和节次")
            return
        }
        if (!course.endTime.isAfter(course.startTime)) {
            _state.value = _state.value.copy(error = "结束时间必须晚于开始时间")
            return
        }
        val weeks = ScheduleParser.parseWeeks(course.weeks)
        if (weeks == null) {
            _state.value = _state.value.copy(error = "周次格式应为 1,2,3 或 1-20")
            return
        }
        viewModelScope.launch {
            runCatching { container.courseRepository.save(course.copy(weeks = weeks.joinToString(","), isManual = true)) }
                .onSuccess {
                    container.refreshReminders()
                    _state.value = _state.value.copy(saved = true)
                }
                .onFailure { _state.value = _state.value.copy(error = it.message ?: "保存失败") }
        }
    }

    fun delete() {
        val id = courseId.takeIf { it != 0L } ?: return
        viewModelScope.launch {
            container.courseRepository.delete(id)
            container.refreshReminders()
            _state.value = _state.value.copy(saved = true)
        }
    }
}
