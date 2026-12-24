package com.personal.schedule.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.personal.schedule.data.db.entity.Course
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

private val Context.scheduleDataStore by preferencesDataStore(name = "schedule_settings")

data class SectionTime(val section: Int, val start: LocalTime, val end: LocalTime)

data class TermProfile(
    val id: String,
    val name: String,
    val firstWeekMonday: LocalDate,
    val totalWeeks: Int = 20,
)

data class TermSettings(
    val termId: String = DEFAULT_TERM_ID,
    val termName: String = DEFAULT_TERM_NAME,
    val firstWeekMonday: LocalDate = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
    val totalWeeks: Int = 20,
    val reminderMinutes: Int = 15,
    val sectionTimes: List<SectionTime> = defaultSectionTimes,
    val schoolUrl: String = "",
    val termConfigured: Boolean = false,
    val terms: List<TermProfile> = listOf(TermProfile(termId, termName, firstWeekMonday, totalWeeks)),
) {
    fun displayTermLabel(): String? =
        termName.takeIf { terms.size > 1 || termId != DEFAULT_TERM_ID || it != DEFAULT_TERM_NAME }

    companion object {
        const val DEFAULT_TERM_ID = "default"
        const val DEFAULT_TERM_NAME = "默认学期"
        const val MAX_SECTIONS = 20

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
            SectionTime(11, LocalTime.of(19, 0), LocalTime.of(19, 45)),
            SectionTime(12, LocalTime.of(19, 55), LocalTime.of(20, 40)),
        )
    }
}

@Serializable
private data class StoredSectionTime(val section: Int, val start: String, val end: String)

@Serializable
private data class StoredTermProfile(
    val id: String,
    val name: String,
    val firstWeekMonday: String,
    val totalWeeks: Int,
)

@Serializable
private data class StoredSettings(
    val termId: String,
    val termName: String = "",
    val firstWeekMonday: String,
    val totalWeeks: Int,
    val reminderMinutes: Int,
    val sectionTimes: List<StoredSectionTime>,
    val schoolUrl: String,
    val termConfigured: Boolean = true,
    val terms: List<StoredTermProfile> = emptyList(),
)

class SettingsRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val key = stringPreferencesKey("term_settings_json")

    val settings: Flow<TermSettings> = context.scheduleDataStore.data.map { preferences ->
        preferences[key]?.let { stored ->
            runCatching {
                val value = json.decodeFromString<StoredSettings>(stored)
                val loadedTerms = value.terms.map {
                    TermProfile(
                        id = it.id,
                        name = it.name,
                        firstWeekMonday = LocalDate.parse(it.firstWeekMonday),
                        totalWeeks = it.totalWeeks,
                    )
                }
                normalizeTermSettings(
                    TermSettings(
                        termId = value.termId,
                        termName = value.termName,
                        firstWeekMonday = LocalDate.parse(value.firstWeekMonday),
                        totalWeeks = value.totalWeeks,
                        reminderMinutes = value.reminderMinutes,
                        sectionTimes = normalizeSectionTimes(
                            value.sectionTimes.map { SectionTime(it.section, LocalTime.parse(it.start), LocalTime.parse(it.end)) },
                        ),
                        schoolUrl = value.schoolUrl,
                        termConfigured = value.termConfigured,
                        terms = loadedTerms,
                    ),
                )
            }.getOrNull()
        } ?: TermSettings()
    }

    suspend fun save(settings: TermSettings) {
        val normalized = normalizeTermSettings(
            settings.copy(
                reminderMinutes = settings.reminderMinutes.coerceIn(0, 120),
                sectionTimes = normalizeSectionTimes(settings.sectionTimes),
                schoolUrl = settings.schoolUrl.trim(),
                termConfigured = true,
            ),
        )
        val stored = StoredSettings(
            termId = normalized.termId,
            termName = normalized.termName,
            firstWeekMonday = normalized.firstWeekMonday.toString(),
            totalWeeks = normalized.totalWeeks,
            reminderMinutes = normalized.reminderMinutes,
            sectionTimes = normalized.sectionTimes.map { StoredSectionTime(it.section, it.start.toString(), it.end.toString()) },
            schoolUrl = normalized.schoolUrl,
            termConfigured = true,
            terms = normalized.terms.map {
                StoredTermProfile(
                    id = it.id,
                    name = it.name,
                    firstWeekMonday = it.firstWeekMonday.toString(),
                    totalWeeks = it.totalWeeks,
                )
            },
        )
        context.scheduleDataStore.edit { it[key] = json.encodeToString(stored) }
    }

    suspend fun switchTerm(targetTermId: String) {
        val current = settings.first()
        val updated = current.switchToTerm(targetTermId)
        if (updated.termId != current.termId || !current.termConfigured) {
            save(updated)
        }
    }

    suspend fun createTerm(name: String, firstWeekMonday: LocalDate, totalWeeks: Int) {
        val current = settings.first()
        save(current.createAndSelectTerm(name, firstWeekMonday, totalWeeks))
    }
}

fun belongsToTerm(courseTermId: String, activeTermId: String): Boolean =
    courseTermId == activeTermId || (activeTermId == TermSettings.DEFAULT_TERM_ID && courseTermId.isBlank())

internal fun normalizeTermSettings(settings: TermSettings): TermSettings {
    val activeId = settings.termId.trim().ifBlank { TermSettings.DEFAULT_TERM_ID }
    val activeWeeks = settings.totalWeeks.coerceIn(1, 30)
    val sanitizedTerms = settings.terms
        .mapNotNull { profile ->
            val id = profile.id.trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val name = profile.name.trim().ifBlank {
                if (id == TermSettings.DEFAULT_TERM_ID) TermSettings.DEFAULT_TERM_NAME else id
            }
            TermProfile(
                id = id,
                name = name,
                firstWeekMonday = profile.firstWeekMonday,
                totalWeeks = profile.totalWeeks.coerceIn(1, 30),
            )
        }
        .distinctBy { it.id }
    val existingActive = sanitizedTerms.firstOrNull { it.id == activeId }
    val activeName = settings.termName.trim().ifBlank {
        existingActive?.name ?: if (activeId == TermSettings.DEFAULT_TERM_ID) TermSettings.DEFAULT_TERM_NAME else activeId
    }
    val activeProfile = TermProfile(
        id = activeId,
        name = activeName,
        firstWeekMonday = settings.firstWeekMonday,
        totalWeeks = activeWeeks,
    )
    val mergedTerms = if (existingActive != null) {
        sanitizedTerms.map { if (it.id == activeId) activeProfile else it }
    } else {
        sanitizedTerms + activeProfile
    }
    return settings.copy(
        termId = activeId,
        termName = activeName,
        totalWeeks = activeWeeks,
        terms = mergedTerms,
    )
}

internal fun TermSettings.switchToTerm(targetTermId: String): TermSettings {
    val normalized = normalizeTermSettings(this)
    val target = normalized.terms.firstOrNull { it.id == targetTermId } ?: return normalized
    return normalizeTermSettings(
        normalized.copy(
            termId = target.id,
            termName = target.name,
            firstWeekMonday = target.firstWeekMonday,
            totalWeeks = target.totalWeeks,
            termConfigured = true,
        ),
    )
}

internal fun TermSettings.createAndSelectTerm(
    name: String,
    firstWeekMonday: LocalDate,
    totalWeeks: Int,
    newId: String = "term-${System.currentTimeMillis()}",
): TermSettings {
    val trimmedName = name.trim()
    require(trimmedName.isNotEmpty()) { "学期名称不能为空" }
    val normalized = normalizeTermSettings(this)
    var candidateId = newId.trim().ifBlank { "term-${System.currentTimeMillis()}" }
    var suffix = 1
    while (normalized.terms.any { it.id == candidateId }) {
        candidateId = "$newId-${suffix++}"
    }
    val created = TermProfile(
        id = candidateId,
        name = trimmedName,
        firstWeekMonday = firstWeekMonday,
        totalWeeks = totalWeeks.coerceIn(1, 30),
    )
    return normalizeTermSettings(
        normalized.copy(
            termId = created.id,
            termName = created.name,
            firstWeekMonday = created.firstWeekMonday,
            totalWeeks = created.totalWeeks,
            termConfigured = true,
            terms = normalized.terms + created,
        ),
    )
}

private const val DEFAULT_SECTION_DURATION_MINUTES = 45
private const val DEFAULT_SECTION_BREAK_MINUTES = 10
private const val DEFAULT_SECTION_STEP_MINUTES = DEFAULT_SECTION_DURATION_MINUTES + DEFAULT_SECTION_BREAK_MINUTES
private const val MAX_DAY_MINUTES = 23 * 60 + 59
private const val MAX_EXTRAPOLATED_START_MINUTES = MAX_DAY_MINUTES - 15

internal fun normalizeSectionTimes(sectionTimes: List<SectionTime>): List<SectionTime> =
    sectionTimes
        .filter { it.section in 1..TermSettings.MAX_SECTIONS && it.end.isAfter(it.start) }
        .distinctBy { it.section }
        .sortedBy { it.section }
        .ifEmpty { TermSettings.defaultSectionTimes }

fun resolveSectionTime(section: Int, configured: List<SectionTime>): SectionTime {
    val targetSection = section.coerceIn(1, TermSettings.MAX_SECTIONS)
    configured.firstOrNull { it.section == targetSection }?.let { return it }

    val sorted = configured.sortedBy { it.section }
    val prev = sorted.lastOrNull { it.section < targetSection }
    val next = sorted.firstOrNull { it.section > targetSection }

    val defaultCandidate = TermSettings.defaultSectionTimes.firstOrNull { it.section == targetSection }
    if (
        defaultCandidate != null &&
        (prev == null || !defaultCandidate.start.isBefore(prev.end)) &&
        (next == null || !defaultCandidate.end.isAfter(next.start))
    ) {
        return defaultCandidate
    }

    val anchorPrev = prev ?: if (next == null) TermSettings.defaultSectionTimes.last() else null
    if (anchorPrev != null) {
        val delta = (targetSection - anchorPrev.section).coerceAtLeast(1)
        val anchorEndMinutes = anchorPrev.end.hour * 60 + anchorPrev.end.minute
        val startMinutes = (anchorEndMinutes + (delta - 1) * DEFAULT_SECTION_STEP_MINUTES + DEFAULT_SECTION_BREAK_MINUTES)
            .coerceIn(0, MAX_EXTRAPOLATED_START_MINUTES)
        val endMinutes = (startMinutes + DEFAULT_SECTION_DURATION_MINUTES).coerceAtMost(MAX_DAY_MINUTES)
        return SectionTime(
            section = targetSection,
            start = LocalTime.of(startMinutes / 60, startMinutes % 60),
            end = LocalTime.of(endMinutes / 60, endMinutes % 60),
        )
    }

    val anchorNext = next!!
    val delta = (anchorNext.section - targetSection).coerceAtLeast(1)
    val anchorStartMinutes = anchorNext.start.hour * 60 + anchorNext.start.minute
    val endMinutes = (anchorStartMinutes - (delta - 1) * DEFAULT_SECTION_STEP_MINUTES - DEFAULT_SECTION_BREAK_MINUTES)
        .coerceIn(15, MAX_DAY_MINUTES)
    val startMinutes = (endMinutes - DEFAULT_SECTION_DURATION_MINUTES).coerceAtLeast(0)
    return SectionTime(
        section = targetSection,
        start = LocalTime.of(startMinutes / 60, startMinutes % 60),
        end = LocalTime.of(endMinutes / 60, endMinutes % 60),
    )
}

fun suggestNextSectionTime(existing: List<SectionTime>, nextSection: Int? = null): SectionTime? {
    val targetSection = nextSection ?: ((existing.maxOfOrNull { it.section } ?: 0) + 1)
    if (targetSection !in 1..TermSettings.MAX_SECTIONS) return null
    return resolveSectionTime(targetSection, existing)
}

fun sectionTimesFor(startSection: Int, endSection: Int, settings: TermSettings): Pair<LocalTime, LocalTime> {
    val start = resolveSectionTime(startSection, settings.sectionTimes).start
    val resolvedEnd = resolveSectionTime(endSection.coerceAtLeast(startSection), settings.sectionTimes).end
    val end = if (resolvedEnd.isAfter(start)) {
        resolvedEnd
    } else {
        val startMinutes = start.hour * 60 + start.minute
        val fallbackEndMinutes = (startMinutes + DEFAULT_SECTION_DURATION_MINUTES).coerceAtMost(MAX_DAY_MINUTES)
        if (fallbackEndMinutes > startMinutes) {
            LocalTime.of(fallbackEndMinutes / 60, fallbackEndMinutes % 60)
        } else {
            LocalTime.of(23, 59)
        }
    }
    return start to end
}

fun sectionTimesFor(course: Course, settings: TermSettings): Pair<LocalTime, LocalTime> =
    sectionTimesFor(course.startSection, course.endSection, settings)

fun Course.withConfiguredTimes(settings: TermSettings): Course {
    if (isManual) return this
    val (start, end) = sectionTimesFor(this, settings)
    return copy(startTime = start, endTime = end)
}
