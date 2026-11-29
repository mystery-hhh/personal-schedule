package com.personal.schedule.domain

import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.settings.TermSettings
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class CourseOccurrence(
    val course: Course,
    val date: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
) {
    val startMillis: Long
        get() = date.atTime(startTime).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val endMillis: Long
        get() = date.atTime(endTime).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

object TermCalculator {
    fun weekForDate(date: LocalDate, settings: TermSettings): Int {
        val days = ChronoUnit.DAYS.between(settings.firstWeekMonday, date)
        if (days < 0) return 0
        return (days / 7 + 1).toInt().coerceAtMost(settings.totalWeeks + 1)
    }

    fun isCourseInWeek(course: Course, week: Int): Boolean =
        course.weeks.split(',').map(String::trim).any { it.toIntOrNull() == week }

    fun occurrenceDate(settings: TermSettings, week: Int, dayOfWeek: Int): LocalDate =
        settings.firstWeekMonday.plusDays((week - 1) * 7L + dayOfWeek - 1L)

    fun occurrencesForDate(
        courses: List<Course>,
        settings: TermSettings,
        date: LocalDate,
    ): List<CourseOccurrence> {
        val week = weekForDate(date, settings)
        if (week !in 1..settings.totalWeeks) return emptyList()
        return courses.filter { it.dayOfWeek == date.dayOfWeek.value && isCourseInWeek(it, week) }
            .sortedWith(compareBy({ it.startTime }, { it.startSection }))
            .map { CourseOccurrence(it, date, it.startTime, it.endTime) }
    }

    fun upcomingOccurrences(
        courses: List<Course>,
        settings: TermSettings,
        fromDate: LocalDate,
        throughDate: LocalDate,
    ): List<CourseOccurrence> {
        val result = mutableListOf<CourseOccurrence>()
        var date = fromDate
        while (!date.isAfter(throughDate)) {
            result += occurrencesForDate(courses, settings, date)
            date = date.plusDays(1)
        }
        return result.sortedBy { it.startMillis }
    }
}
