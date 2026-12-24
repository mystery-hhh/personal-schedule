package com.personal.schedule.domain

import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.settings.TermSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TermCalculatorTest {
    private val settings = TermSettings(firstWeekMonday = LocalDate.of(2026, 2, 23), totalWeeks = 20)

    @Test
    fun `week is calculated from first Monday`() {
        assertEquals(1, TermCalculator.weekForDate(LocalDate.of(2026, 2, 23), settings))
        assertEquals(2, TermCalculator.weekForDate(LocalDate.of(2026, 3, 2), settings))
        assertEquals(3, TermCalculator.weekForDate(LocalDate.of(2026, 3, 9), settings))
    }

    @Test
    fun `changing first Monday changes the calculated week`() {
        val date = LocalDate.of(2026, 3, 2)
        val laterTerm = settings.copy(firstWeekMonday = LocalDate.of(2026, 3, 2))
        assertEquals(2, TermCalculator.weekForDate(date, settings))
        assertEquals(1, TermCalculator.weekForDate(date, laterTerm))
    }

    @Test
    fun `dates before term and after term have no current week`() {
        assertEquals(0, TermCalculator.weekForDate(LocalDate.of(2026, 2, 22), settings))
        assertEquals(21, TermCalculator.weekForDate(LocalDate.of(2026, 7, 13), settings))
    }

    @Test
    fun `week one does not match week ten`() {
        val course = Course(
            name = "数学", teacher = "张老师", location = "A101", dayOfWeek = 1,
            startSection = 1, endSection = 2, startTime = LocalTime.of(8, 0),
            endTime = LocalTime.of(9, 40), weeks = "1,10,11", color = 0,
        )
        assertTrue(TermCalculator.isCourseInWeek(course, 1))
        assertFalse(TermCalculator.isCourseInWeek(course, 2))
        assertTrue(TermCalculator.isCourseInWeek(course, 10))
    }
}
