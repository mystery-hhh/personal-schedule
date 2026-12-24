package com.personal.schedule.ui.week

import com.personal.schedule.data.db.entity.Course
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class WeekGridLayoutTest {
    private fun sampleCourse(id: Long, name: String, startSection: Int, endSection: Int) = Course(
        id = id,
        name = name,
        teacher = "教师",
        location = "A101",
        dayOfWeek = 1,
        startSection = startSection,
        endSection = endSection,
        startTime = LocalTime.of(8, 0),
        endTime = LocalTime.of(9, 40),
        weeks = "1,2,3",
        color = 0,
    )

    @Test
    fun `day column width enforces readable minimum on narrow phones and expands on wide screens`() {
        assertEquals(76f, computeDayColumnWidthDp(360f), 0.01f)
        assertEquals(76f, computeDayColumnWidthDp(411f), 0.01f)
        assertEquals(100f, computeDayColumnWidthDp(742f), 0.01f)
    }

    @Test
    fun `max section respects configured sections and higher course end sections`() {
        assertEquals(12, computeWeekMaxSection(listOf(sampleCourse(1, "英语", 1, 2)), configuredMaxSection = 12))
        assertEquals(14, computeWeekMaxSection(listOf(sampleCourse(1, "晚课", 13, 14)), configuredMaxSection = 12))
        assertEquals(10, computeWeekMaxSection(emptyList(), configuredMaxSection = 8))
    }

    @Test
    fun `non-overlapping courses each use full column width`() {
        val placed = layoutDayCourses(
            listOf(
                sampleCourse(1, "高数", 1, 2),
                sampleCourse(2, "线代", 3, 4),
                sampleCourse(3, "选修", 11, 12),
            ),
        )
        assertEquals(3, placed.size)
        assertTrue(placed.all { it.laneIndex == 0 && it.laneCount == 1 })
    }

    @Test
    fun `same-slot conflicting courses are both kept side by side`() {
        val placed = layoutDayCourses(
            listOf(
                sampleCourse(1, "实验A", 1, 2),
                sampleCourse(2, "实验B", 1, 2),
            ),
        )
        assertEquals(2, placed.size)
        assertEquals(listOf(0, 1), placed.map { it.laneIndex })
        assertTrue(placed.all { it.laneCount == 2 })
    }

    @Test
    fun `partial and chained overlaps reuse freed lanes while keeping independent clusters full width`() {
        val placed = layoutDayCourses(
            listOf(
                sampleCourse(1, "课程A", 1, 2),
                sampleCourse(2, "课程B", 1, 4),
                sampleCourse(3, "课程C", 3, 4),
                sampleCourse(4, "下午课", 7, 8),
            ),
        )
        val byId = placed.associateBy { it.course.id }
        assertEquals(0, byId.getValue(1).laneIndex)
        assertEquals(2, byId.getValue(1).laneCount)
        assertEquals(1, byId.getValue(2).laneIndex)
        assertEquals(2, byId.getValue(2).laneCount)
        assertEquals(0, byId.getValue(3).laneIndex)
        assertEquals(2, byId.getValue(3).laneCount)
        assertEquals(0, byId.getValue(4).laneIndex)
        assertEquals(1, byId.getValue(4).laneCount)
    }

    @Test
    fun `three-way conflict allocates three distinct lanes and clamps invalid section bounds`() {
        val placed = layoutDayCourses(
            listOf(
                sampleCourse(1, "A", 2, 3),
                sampleCourse(2, "B", 2, 4),
                sampleCourse(3, "C", 3, 5),
                sampleCourse(4, "异常", 0, -1),
            ),
        )
        val byId = placed.associateBy { it.course.id }
        assertEquals(1, byId.getValue(4).startSection)
        assertEquals(1, byId.getValue(4).endSection)
        assertEquals(1, byId.getValue(4).laneCount)

        val conflictCourses = listOf(byId.getValue(1), byId.getValue(2), byId.getValue(3))
        assertTrue(conflictCourses.all { it.laneCount == 3 })
        assertEquals(setOf(0, 1, 2), conflictCourses.map { it.laneIndex }.toSet())
    }
}
