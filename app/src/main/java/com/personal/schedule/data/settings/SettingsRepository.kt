package com.personal.schedule.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalTime

private val Context.scheduleDataStore by preferencesDataStore(name = "schedule_settings")

data class SectionTime(val section: Int, val start: LocalTime, val end: LocalTime)

data class TermSettings(
    val termId: String = "default",
    val firstWeekMonday: LocalDate = LocalDate.now().with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)),
    val totalWeeks: Int = 20,
    val firstWeekOdd: Boolean = true,
    val reminderMinutes: Int = 15,
    val sectionTimes: List<SectionTime> = defaultSectionTimes,
    val schoolUrl: String = "",
) {
    companion object {
        val defaultSectionTimes = listOf(
            SectionTime(1, LocalTime.of(8, 0), LocalTime.of(8, 45)),
            SectionTime(2, LocalTime.of(8, 55), LocalTime.of(9, 40)),
            SectionTime(3, LocalTime.of(10, 0), LocalTime.of(10, 45)),
            SectionTime(4, LocalTime.of(10, 55), LocalTime.of(11, 40)),
            SectionTime(5, LocalTime.of(12, 30), LocalTime.of(13, 15)),
            SectionTime(6, LocalTime.of(13, 25), LocalTime.of(14, 10)),
            SectionTime(7, LocalTime.of(14, 20), LocalTime.of(15, 5)),
            SectionTime(8, LocalTime.of(15, 15), LocalTime.of(16, 0)),
            SectionTime(9, LocalTime.of(16, 10), LocalTime.of(16, 55)),
            SectionTime(10, LocalTime.of(17, 5), LocalTime.of(17, 50)),
        )
    }
}

@Serializable
private data class StoredSectionTime(val section: Int, val start: String, val end: String)

@Serializable
private data class StoredSettings(
    val termId: String,
    val firstWeekMonday: String,
    val totalWeeks: Int,
    val firstWeekOdd: Boolean,
    val reminderMinutes: Int,
    val sectionTimes: List<StoredSectionTime>,
    val schoolUrl: String,
)

class SettingsRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val key = stringPreferencesKey("term_settings_json")

    val settings: Flow<TermSettings> = context.scheduleDataStore.data.map { preferences ->
        preferences[key]?.let { stored ->
            runCatching {
                val value = json.decodeFromString<StoredSettings>(stored)
                TermSettings(
                    termId = value.termId,
                    firstWeekMonday = LocalDate.parse(value.firstWeekMonday),
                    totalWeeks = value.totalWeeks,
                    firstWeekOdd = value.firstWeekOdd,
                    reminderMinutes = value.reminderMinutes,
                    sectionTimes = value.sectionTimes.map { SectionTime(it.section, LocalTime.parse(it.start), LocalTime.parse(it.end)) },
                    schoolUrl = value.schoolUrl,
                )
            }.getOrNull()
        } ?: TermSettings()
    }

    suspend fun save(settings: TermSettings) {
        val normalized = settings.copy(
            totalWeeks = settings.totalWeeks.coerceIn(1, 30),
            reminderMinutes = settings.reminderMinutes.coerceIn(0, 120),
            schoolUrl = settings.schoolUrl.trim(),
        )
        val stored = StoredSettings(
            termId = normalized.termId,
            firstWeekMonday = normalized.firstWeekMonday.toString(),
            totalWeeks = normalized.totalWeeks,
            firstWeekOdd = normalized.firstWeekOdd,
            reminderMinutes = normalized.reminderMinutes,
            sectionTimes = normalized.sectionTimes.map { StoredSectionTime(it.section, it.start.toString(), it.end.toString()) },
            schoolUrl = normalized.schoolUrl,
        )
        context.scheduleDataStore.edit { it[key] = json.encodeToString(stored) }
    }
}

fun sectionTimesFor(course: com.personal.schedule.data.db.entity.Course, settings: TermSettings): Pair<LocalTime, LocalTime> {
    val start = settings.sectionTimes.firstOrNull { it.section == course.startSection }?.start ?: course.startTime
    val end = settings.sectionTimes.firstOrNull { it.section == course.endSection }?.end ?: course.endTime
    return start to end
}

fun com.personal.schedule.data.db.entity.Course.withConfiguredTimes(settings: TermSettings): com.personal.schedule.data.db.entity.Course {
    if (isManual) return this
    val (start, end) = sectionTimesFor(this, settings)
    return copy(startTime = start, endTime = end)
}
