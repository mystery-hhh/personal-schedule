package com.personal.schedule.ui.week

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.schedule.data.AppContainer
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.settings.TermSettings
import com.personal.schedule.data.settings.withConfiguredTimes
import com.personal.schedule.domain.TermCalculator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class WeekUiState(
    val settings: TermSettings = TermSettings(),
    val week: Int = 1,
    val termLabel: String? = null,
    val courses: List<Course> = emptyList(),
    val today: LocalDate = LocalDate.now(),
)

class WeekViewModel(container: AppContainer) : ViewModel() {
    val selectedWeek = MutableStateFlow<Int?>(null)
    private var previousTermId: String? = null
    private var previousFirstWeekMonday: LocalDate? = null
    private var previousTotalWeeks: Int? = null
    private val settings = container.settingsRepository.settings.onEach { updated ->
        val termIdChanged = previousTermId != null && previousTermId != updated.termId
        val termChanged = previousFirstWeekMonday != null && previousFirstWeekMonday != updated.firstWeekMonday
        val weeksChanged = previousTotalWeeks != null && previousTotalWeeks != updated.totalWeeks
        if (termIdChanged || termChanged || weeksChanged) selectedWeek.value = null
        previousTermId = updated.termId
        previousFirstWeekMonday = updated.firstWeekMonday
        previousTotalWeeks = updated.totalWeeks
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val state = settings
        .flatMapLatest { termSettings ->
            combine(container.courseRepository.observeByTerm(termSettings.termId), selectedWeek) { courses, requestedWeek ->
                val current = TermCalculator.weekForDate(LocalDate.now(), termSettings)
                    .takeIf { it in 1..termSettings.totalWeeks } ?: 1
                val week = requestedWeek ?: current
                WeekUiState(
                    settings = termSettings,
                    week = week,
                    termLabel = termSettings.displayTermLabel(),
                    courses = courses.map { it.withConfiguredTimes(termSettings) }
                        .filter { TermCalculator.isCourseInWeek(it, week) },
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeekUiState())
}
