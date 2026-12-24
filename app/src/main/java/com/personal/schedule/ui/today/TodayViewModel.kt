package com.personal.schedule.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.schedule.data.AppContainer
import com.personal.schedule.data.settings.withConfiguredTimes
import com.personal.schedule.domain.CourseOccurrence
import com.personal.schedule.domain.TermCalculator
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.LocalTime

data class TodayUiState(
    val loading: Boolean = true,
    val date: LocalDate = LocalDate.now(),
    val week: Int = 0,
    val totalWeeks: Int = 20,
    val termConfigured: Boolean = true,
    val courses: List<CourseOccurrence> = emptyList(),
)

class TodayViewModel(container: AppContainer) : ViewModel() {
    val state = combine(
        container.courseRepository.observeAll(),
        container.settingsRepository.settings,
    ) { courses, settings ->
        val date = LocalDate.now()
        TodayUiState(
            loading = false,
            date = date,
            week = TermCalculator.weekForDate(date, settings),
            totalWeeks = settings.totalWeeks,
            termConfigured = settings.termConfigured,
            courses = TermCalculator.occurrencesForDate(courses.map { it.withConfiguredTimes(settings) }, settings, date),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())
}
