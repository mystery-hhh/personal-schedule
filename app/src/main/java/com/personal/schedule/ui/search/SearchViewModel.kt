package com.personal.schedule.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.personal.schedule.data.AppContainer
import com.personal.schedule.data.db.entity.Course
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

class SearchViewModel(container: AppContainer) : ViewModel() {
    val query = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    val results = query.flatMapLatest { keyword ->
        if (keyword.isBlank()) flowOf(emptyList()) else container.courseRepository.search(keyword.trim())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<Course>())
}
