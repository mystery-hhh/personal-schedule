package com.personal.schedule.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MultiTermSettingsTest {
    @Test
    fun `legacy empty termId belongs to default term only`() {
        assertTrue(belongsToTerm("", TermSettings.DEFAULT_TERM_ID))
        assertTrue(belongsToTerm(TermSettings.DEFAULT_TERM_ID, TermSettings.DEFAULT_TERM_ID))
        assertFalse(belongsToTerm("2026-fall", TermSettings.DEFAULT_TERM_ID))
        assertFalse(belongsToTerm("", "2026-fall"))
        assertTrue(belongsToTerm("2026-fall", "2026-fall"))
    }

    @Test
    fun `create and switch terms preserve per-term calendar and shared school settings`() {
        val springMonday = LocalDate.of(2026, 2, 23)
        val fallMonday = LocalDate.of(2026, 9, 7)
        val initial = normalizeTermSettings(
            TermSettings(
                termId = TermSettings.DEFAULT_TERM_ID,
                termName = TermSettings.DEFAULT_TERM_NAME,
                firstWeekMonday = springMonday,
                totalWeeks = 18,
                reminderMinutes = 20,
                schoolUrl = "https://jw.example.edu.cn",
            ),
        )
        assertNull(initial.displayTermLabel())

        val fall = initial.createAndSelectTerm(
            name = "2026 秋季",
            firstWeekMonday = fallMonday,
            totalWeeks = 20,
            newId = "term-2026-fall",
        )
        assertEquals("term-2026-fall", fall.termId)
        assertEquals("2026 秋季", fall.termName)
        assertEquals(fallMonday, fall.firstWeekMonday)
        assertEquals(20, fall.totalWeeks)
        assertEquals("2026 秋季", fall.displayTermLabel())
        assertEquals(2, fall.terms.size)
        // Shared configs survive switching/creation.
        assertEquals(20, fall.reminderMinutes)
        assertEquals("https://jw.example.edu.cn", fall.schoolUrl)

        val backToDefault = fall.switchToTerm(TermSettings.DEFAULT_TERM_ID)
        assertEquals(TermSettings.DEFAULT_TERM_ID, backToDefault.termId)
        assertEquals(TermSettings.DEFAULT_TERM_NAME, backToDefault.termName)
        assertEquals(springMonday, backToDefault.firstWeekMonday)
        assertEquals(18, backToDefault.totalWeeks)
        // Label stays visible when multiple terms exist.
        assertEquals(TermSettings.DEFAULT_TERM_NAME, backToDefault.displayTermLabel())
    }

    @Test
    fun `normalizeTermSettings seeds active term when decoding legacy settings without terms list`() {
        val monday = LocalDate.of(2026, 3, 2)
        val legacy = TermSettings(
            termId = TermSettings.DEFAULT_TERM_ID,
            termName = "",
            firstWeekMonday = monday,
            totalWeeks = 16,
            terms = emptyList(),
        )
        val normalized = normalizeTermSettings(legacy)
        assertEquals(TermSettings.DEFAULT_TERM_NAME, normalized.termName)
        assertEquals(1, normalized.terms.size)
        assertEquals(TermProfile(TermSettings.DEFAULT_TERM_ID, TermSettings.DEFAULT_TERM_NAME, monday, 16), normalized.terms.single())
    }
}
