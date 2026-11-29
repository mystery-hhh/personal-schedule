package com.personal.schedule.data.import

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.serialization.json.Json

class ScheduleParserTest {
    @Test
    fun `parses common Chinese JSON course fields`() {
        val body = """{"rows":[{"kcmc":"高等数学","xm":"张老师","cdmc":"A101","xq":1,"djjc":"1-2","zcd":"1,2,3,5,6"}]}"""
        val capture = CaptureResult(responses = listOf(CapturedResponse(contentType = "application/json", body = body)))
        val result = ScheduleParser.parse(capture, com.personal.schedule.data.settings.TermSettings())
        assertEquals(1, result.courses.size)
        val course = result.courses.single()
        assertEquals("高等数学", course.name)
        assertEquals(1, course.dayOfWeek)
        assertEquals(2, course.endSection)
        assertEquals(listOf(1, 2, 3, 5, 6), course.weeks)
    }

    @Test
    fun `expands odd and even week ranges`() {
        assertEquals(listOf(1, 3, 5), ScheduleParser.parseWeeks("1-5(单)"))
        assertEquals(listOf(2, 4, 6), ScheduleParser.parseWeeks("2-6双周"))
    }

    @Test
    fun `empty capture reports useful warning`() {
        val result = ScheduleParser.parse(CaptureResult(), com.personal.schedule.data.settings.TermSettings())
        assertTrue(result.courses.isEmpty())
        assertTrue(result.warnings.isNotEmpty())
    }
}
