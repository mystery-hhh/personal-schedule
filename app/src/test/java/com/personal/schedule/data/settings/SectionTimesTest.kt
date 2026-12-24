package com.personal.schedule.data.settings

import com.personal.schedule.data.db.entity.Course
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class SectionTimesTest {
    @Test
    fun `default settings include evening sections 11 and 12`() {
        val sections = TermSettings().sectionTimes
        assertEquals(12, sections.size)
        assertEquals(SectionTime(11, LocalTime.of(19, 0), LocalTime.of(19, 45)), sections[10])
        assertEquals(SectionTime(12, LocalTime.of(19, 55), LocalTime.of(20, 40)), sections[11])
    }

    @Test
    fun `legacy 10-section settings still resolve 11-12 evening course without falling back to 08_00`() {
        val legacySettings = TermSettings(sectionTimes = TermSettings.defaultSectionTimes.take(10))
        val legacyImportedCourse = Course(
            name = "晚间公选课",
            teacher = "王老师",
            location = "教301",
            dayOfWeek = 2,
            startSection = 11,
            endSection = 12,
            startTime = LocalTime.of(8, 0),
            endTime = LocalTime.of(8, 45),
            weeks = "1,2,3",
            color = 0,
            isManual = false,
        )

        val resolved = legacyImportedCourse.withConfiguredTimes(legacySettings)
        assertEquals(LocalTime.of(19, 0), resolved.startTime)
        assertEquals(LocalTime.of(20, 40), resolved.endTime)
    }

    @Test
    fun `unconfigured sections beyond 12 extrapolate sequentially and stay within same day`() {
        val settings = TermSettings()

        val (start13, end14) = sectionTimesFor(13, 14, settings)
        assertEquals(LocalTime.of(20, 50), start13)
        assertEquals(LocalTime.of(22, 30), end14)

        val (start19, end20) = sectionTimesFor(19, 20, settings)
        assertTrue(end20.isAfter(start19))
        assertTrue(!end20.isAfter(LocalTime.of(23, 59)))
    }

    @Test
    fun `cross-boundary section 10 to 11 preserves chronological order under 10-section settings`() {
        val legacySettings = TermSettings(sectionTimes = TermSettings.defaultSectionTimes.take(10))

        val (start, end) = sectionTimesFor(10, 11, legacySettings)
        assertEquals(LocalTime.of(17, 5), start)
        assertEquals(LocalTime.of(19, 45), end)
        assertTrue(end.isAfter(start))
    }

    @Test
    fun `manual course keeps custom times when withConfiguredTimes is called`() {
        val manual = Course(
            name = "自定义研讨",
            teacher = "李老师",
            location = "A202",
            dayOfWeek = 3,
            startSection = 11,
            endSection = 12,
            startTime = LocalTime.of(18, 30),
            endTime = LocalTime.of(20, 10),
            weeks = "1,2",
            color = 0,
            isManual = true,
        )

        val resolved = manual.withConfiguredTimes(TermSettings())
        assertEquals(LocalTime.of(18, 30), resolved.startTime)
        assertEquals(LocalTime.of(20, 10), resolved.endTime)
    }

    @Test
    fun `suggestNextSectionTime suggests evening defaults after 10 sections and enforces cap`() {
        val tenSections = TermSettings.defaultSectionTimes.take(10)
        assertEquals(
            SectionTime(11, LocalTime.of(19, 0), LocalTime.of(19, 45)),
            suggestNextSectionTime(tenSections),
        )

        val customLateTenth = tenSections.dropLast(1) + SectionTime(10, LocalTime.of(18, 30), LocalTime.of(19, 15))
        assertEquals(
            SectionTime(11, LocalTime.of(19, 25), LocalTime.of(20, 10)),
            suggestNextSectionTime(customLateTenth),
        )

        assertNull(suggestNextSectionTime(TermSettings.defaultSectionTimes, nextSection = TermSettings.MAX_SECTIONS + 1))
    }

    @Test
    fun `normalizeSectionTimes removes invalid sections and sorts ascending`() {
        val normalized = normalizeSectionTimes(
            listOf(
                SectionTime(2, LocalTime.of(9, 0), LocalTime.of(9, 45)),
                SectionTime(1, LocalTime.of(8, 0), LocalTime.of(8, 45)),
                SectionTime(1, LocalTime.of(8, 10), LocalTime.of(8, 55)),
                SectionTime(3, LocalTime.of(11, 0), LocalTime.of(10, 0)),
                SectionTime(21, LocalTime.of(22, 0), LocalTime.of(22, 45)),
            ),
        )
        assertEquals(
            listOf(
                SectionTime(1, LocalTime.of(8, 0), LocalTime.of(8, 45)),
                SectionTime(2, LocalTime.of(9, 0), LocalTime.of(9, 45)),
            ),
            normalized,
        )
    }
}
