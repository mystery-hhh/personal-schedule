package com.personal.schedule.ui.week

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.schedule.data.AppContainer
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.settings.TermSettings
import com.personal.schedule.data.settings.withConfiguredTimes
import com.personal.schedule.domain.TermCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class WeekUiState(
    val settings: TermSettings = TermSettings(),
    val week: Int = 1,
    val courses: List<Course> = emptyList(),
    val today: LocalDate = LocalDate.now(),
)

class WeekViewModel(container: AppContainer) : ViewModel() {
    val selectedWeek = MutableStateFlow<Int?>(null)
    val state = combine(container.courseRepository.observeAll(), container.settingsRepository.settings, selectedWeek) { courses, settings, requestedWeek ->
        val current = TermCalculator.weekForDate(LocalDate.now(), settings).takeIf { it in 1..settings.totalWeeks } ?: 1
        val week = requestedWeek ?: current
        WeekUiState(
            settings = settings,
            week = week,
            courses = courses.map { it.withConfiguredTimes(settings) }.filter { TermCalculator.isCourseInWeek(it, week) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeekUiState())
}
