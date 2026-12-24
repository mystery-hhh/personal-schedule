package com.personal.schedule.reminder

import com.personal.schedule.data.db.dao.CourseDao
import com.personal.schedule.data.db.dao.ReminderDao
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.db.entity.ReminderRecord
import com.personal.schedule.data.settings.SectionTime
import com.personal.schedule.data.settings.TermSettings
import com.personal.schedule.data.settings.belongsToTerm
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ReminderSchedulerTest {
    private val zone = ZoneId.systemDefault()
    private val firstMonday = LocalDate.of(2026, 3, 2)

    private fun millisAt(date: LocalDate, time: LocalTime): Long =
        date.atTime(time).atZone(zone).toInstant().toEpochMilli()

    private fun eveningCourse(
        id: Long = 1L,
        dayOfWeek: Int = 1,
        weeks: String = "1,2",
        reminderEnabled: Boolean = true,
        isManual: Boolean = false,
        termId: String = "default",
        storedStart: LocalTime = LocalTime.of(8, 0),
        storedEnd: LocalTime = LocalTime.of(8, 45),
    ) = Course(
        id = id,
        name = "大学音乐鉴赏",
        teacher = "周老师",
        location = "报告厅",
        dayOfWeek = dayOfWeek,
        startSection = 11,
        endSection = 12,
        startTime = storedStart,
        endTime = storedEnd,
        weeks = weeks,
        color = 0,
        termId = termId,
        sourceKey = "evening-$id",
        isManual = isManual,
        reminderEnabled = reminderEnabled,
    )

    @Test
    fun `reconcile schedules upcoming 14-day alarms with configured evening times and skips disabled courses`() = runTest {
        val courseDao = InMemoryCourseDao(
            listOf(
                eveningCourse(id = 1L, dayOfWeek = 1, weeks = "1,2,3", reminderEnabled = true),
                eveningCourse(id = 2L, dayOfWeek = 2, weeks = "1,2", reminderEnabled = false),
            ),
        )
        val reminderDao = InMemoryReminderDao()
        val alarms = RecordingAlarmDriver()
        val settings = TermSettings(firstWeekMonday = firstMonday, totalWeeks = 20, reminderMinutes = 15)
        val scheduler = ReminderScheduler(
            courseDao = courseDao,
            reminderDao = reminderDao,
            readSettings = { settings },
            alarmDriver = alarms,
            notifierProvider = { ReminderNotifier { _, _ -> true } },
            zoneId = zone,
        )

        val now = millisAt(firstMonday, LocalTime.of(7, 0))
        scheduler.reconcile(now)

        // From 2026-03-02 through 2026-03-16 (14 days inclusive) covers Week 1 (Mar 2), Week 2 (Mar 9), Week 3 (Mar 16).
        assertEquals(3, alarms.scheduled.size)
        assertEquals(millisAt(firstMonday, LocalTime.of(18, 45)), alarms.scheduled[0].triggerAtMillis)
        assertEquals(millisAt(firstMonday.plusDays(7), LocalTime.of(18, 45)), alarms.scheduled[1].triggerAtMillis)
        assertEquals(millisAt(firstMonday.plusDays(14), LocalTime.of(18, 45)), alarms.scheduled[2].triggerAtMillis)
        assertTrue(alarms.scheduled.all { it.courseId == 1L })
    }

    @Test
    fun `reconcile cancels obsolete alarms when course is deleted and does not reschedule notified records`() = runTest {
        val courseDao = InMemoryCourseDao(
            listOf(eveningCourse(id = 1L, dayOfWeek = 1, weeks = "1,2")),
        )
        val reminderDao = InMemoryReminderDao()
        val alarms = RecordingAlarmDriver()
        val settings = TermSettings(firstWeekMonday = firstMonday, totalWeeks = 20, reminderMinutes = 15)
        val scheduler = ReminderScheduler(
            courseDao = courseDao,
            reminderDao = reminderDao,
            readSettings = { settings },
            alarmDriver = alarms,
            notifierProvider = { ReminderNotifier { _, _ -> true } },
            zoneId = zone,
        )

        val now = millisAt(firstMonday, LocalTime.of(7, 0))
        scheduler.reconcile(now)
        assertEquals(2, alarms.scheduled.size)

        val firstRecordId = alarms.scheduled.first().id
        reminderDao.markNotified(firstRecordId)
        alarms.scheduled.clear()
        alarms.cancelled.clear()

        scheduler.reconcile(now)
        assertEquals(2, alarms.cancelled.size)
        // First record is already notified, so only second week's record should be scheduled.
        assertEquals(1, alarms.scheduled.size)
        assertEquals(firstMonday.plusDays(7).toEpochDay(), alarms.scheduled.single().occurrenceDate)

        // Deleting the course removes remaining future records and schedules nothing.
        courseDao.deleteById(1L)
        alarms.scheduled.clear()
        scheduler.reconcile(now)
        assertTrue(alarms.scheduled.isEmpty())
        assertTrue(reminderDao.allRecords().none { it.triggerAtMillis >= now })
    }

    @Test
    fun `deliverDue sends updated configured times and prevents duplicate delivery`() = runTest {
        val courseDao = InMemoryCourseDao(
            listOf(
                eveningCourse(
                    id = 1L,
                    dayOfWeek = 1,
                    weeks = "1",
                    isManual = false,
                    storedStart = LocalTime.of(8, 0),
                    storedEnd = LocalTime.of(8, 45),
                ),
            ),
        )
        val reminderDao = InMemoryReminderDao()
        val alarms = RecordingAlarmDriver()
        val delivered = mutableListOf<Pair<Int, Course>>()
        val updatedSettings = TermSettings(
            firstWeekMonday = firstMonday,
            totalWeeks = 20,
            reminderMinutes = 15,
            sectionTimes = TermSettings.defaultSectionTimes.map {
                when (it.section) {
                    11 -> SectionTime(11, LocalTime.of(19, 10), LocalTime.of(19, 55))
                    12 -> SectionTime(12, LocalTime.of(20, 5), LocalTime.of(20, 50))
                    else -> it
                }
            },
        )
        val scheduler = ReminderScheduler(
            courseDao = courseDao,
            reminderDao = reminderDao,
            readSettings = { updatedSettings },
            alarmDriver = alarms,
            notifierProvider = {
                ReminderNotifier { recordId, course ->
                    delivered += recordId to course
                    true
                }
            },
            zoneId = zone,
        )

        scheduler.reconcile(millisAt(firstMonday, LocalTime.of(12, 0)))
        val triggerTime = millisAt(firstMonday, LocalTime.of(18, 55))

        scheduler.deliverDue(triggerTime)
        scheduler.deliverDue(triggerTime + 1_000L)

        assertEquals(1, delivered.size)
        val notifiedCourse = delivered.single().second
        assertEquals(LocalTime.of(19, 10), notifiedCourse.startTime)
        assertEquals(LocalTime.of(20, 50), notifiedCourse.endTime)
    }

    @Test
    fun `deliverDue releases claim on notify failure so retry succeeds later`() = runTest {
        val courseDao = InMemoryCourseDao(listOf(eveningCourse(id = 1L, dayOfWeek = 1, weeks = "1")))
        val reminderDao = InMemoryReminderDao()
        var allowNotify = false
        var notifyCount = 0
        val settings = TermSettings(firstWeekMonday = firstMonday, totalWeeks = 20, reminderMinutes = 15)
        val scheduler = ReminderScheduler(
            courseDao = courseDao,
            reminderDao = reminderDao,
            readSettings = { settings },
            alarmDriver = RecordingAlarmDriver(),
            notifierProvider = {
                ReminderNotifier { _, _ ->
                    if (!allowNotify) return@ReminderNotifier false
                    notifyCount++
                    true
                }
            },
            zoneId = zone,
        )

        scheduler.reconcile(millisAt(firstMonday, LocalTime.of(12, 0)))
        val dueAt = millisAt(firstMonday, LocalTime.of(18, 45))

        scheduler.deliverDue(dueAt)
        assertEquals(0, notifyCount)
        assertFalse(reminderDao.allRecords().single().notified)
        assertEquals(0L, reminderDao.allRecords().single().claimedAt)

        allowNotify = true
        scheduler.deliverDue(dueAt + 60_000L)
        assertEquals(1, notifyCount)
        assertTrue(reminderDao.allRecords().single().notified)
    }

    @Test
    fun `deliverDue suppresses notifications for ended, disabled, or deleted courses`() = runTest {
        val courseDao = InMemoryCourseDao(
            listOf(
                eveningCourse(id = 1L, dayOfWeek = 1, weeks = "1", reminderEnabled = true),
                eveningCourse(id = 2L, dayOfWeek = 1, weeks = "1", reminderEnabled = false),
            ),
        )
        val reminderDao = InMemoryReminderDao()
        val settings = TermSettings(firstWeekMonday = firstMonday, totalWeeks = 20, reminderMinutes = 15)
        var notifyCount = 0
        val scheduler = ReminderScheduler(
            courseDao = courseDao,
            reminderDao = reminderDao,
            readSettings = { settings },
            alarmDriver = RecordingAlarmDriver(),
            notifierProvider = {
                ReminderNotifier { _, _ ->
                    notifyCount++
                    true
                }
            },
            zoneId = zone,
        )

        val dueTrigger = millisAt(firstMonday, LocalTime.of(18, 45))
        reminderDao.insert(ReminderRecord(courseId = 1L, occurrenceDate = firstMonday.toEpochDay(), triggerAtMillis = dueTrigger))
        reminderDao.insert(ReminderRecord(courseId = 2L, occurrenceDate = firstMonday.toEpochDay(), triggerAtMillis = dueTrigger))
        reminderDao.insert(ReminderRecord(courseId = 999L, occurrenceDate = firstMonday.toEpochDay(), triggerAtMillis = dueTrigger))

        // After class end time (20:40): all three should be marked notified without sending any notification.
        scheduler.deliverDue(millisAt(firstMonday, LocalTime.of(21, 0)))
        assertEquals(0, notifyCount)
        assertTrue(reminderDao.allRecords().all { it.notified })
    }

    @Test
    fun `reconcile and deliverDue isolate reminders strictly to active term including legacy empty termId`() = runTest {
        val courseDao = InMemoryCourseDao(
            listOf(
                eveningCourse(id = 1L, dayOfWeek = 1, weeks = "1", termId = ""),
                eveningCourse(id = 2L, dayOfWeek = 1, weeks = "1", termId = "2026-fall"),
            ),
        )
        val reminderDao = InMemoryReminderDao()
        val alarms = RecordingAlarmDriver()
        var activeSettings = TermSettings(termId = TermSettings.DEFAULT_TERM_ID, firstWeekMonday = firstMonday)
        val deliveredCourseIds = mutableListOf<Long>()
        val scheduler = ReminderScheduler(
            courseDao = courseDao,
            reminderDao = reminderDao,
            readSettings = { activeSettings },
            alarmDriver = alarms,
            notifierProvider = {
                ReminderNotifier { _, course ->
                    deliveredCourseIds += course.id
                    true
                }
            },
            zoneId = zone,
        )

        val morning = millisAt(firstMonday, LocalTime.of(7, 0))
        scheduler.reconcile(morning)
        // Active "default" term includes legacy empty termId (course 1), excludes "2026-fall" (course 2).
        assertEquals(listOf(1L), alarms.scheduled.map { it.courseId })

        // Switch active term to 2026-fall BEFORE delivering: stale record for course 1 must not notify.
        activeSettings = TermSettings(termId = "2026-fall", firstWeekMonday = firstMonday)
        scheduler.deliverDue(millisAt(firstMonday, LocalTime.of(18, 45)))
        assertTrue(deliveredCourseIds.isEmpty())

        // Reconciling under 2026-fall schedules only course 2 and cancels/removes old term future alarms.
        alarms.scheduled.clear()
        scheduler.reconcile(morning)
        assertEquals(listOf(2L), alarms.scheduled.map { it.courseId })
    }
}

private class RecordingAlarmDriver : ReminderAlarmDriver {
    val scheduled = mutableListOf<ReminderRecord>()
    val cancelled = mutableListOf<ReminderRecord>()

    override fun schedule(record: ReminderRecord) {
        scheduled += record
    }

    override fun cancel(record: ReminderRecord) {
        cancelled += record
    }
}

private class InMemoryCourseDao(initial: List<Course> = emptyList()) : CourseDao {
    private val items = initial.associateBy { it.id }.toMutableMap()
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

    override fun observeCoursesByTerm(termId: String): Flow<List<Course>> =
        flowOf(items.values.filter { belongsToTerm(it.termId, termId) })

    override suspend fun getCoursesByTerm(termId: String): List<Course> =
        items.values
            .filter { belongsToTerm(it.termId, termId) }
            .sortedWith(compareBy({ it.dayOfWeek }, { it.startTime }, { it.startSection }))

    override suspend fun getCourseById(id: Long): Course? = items[id]

    override suspend fun getImportedBySourceKeys(termId: String, sourceKeys: List<String>): List<Course> =
        items.values.filter { belongsToTerm(it.termId, termId) && it.sourceKey in sourceKeys }

    override suspend fun upsert(course: Course) {
        val assigned = if (course.id == 0L) course.copy(id = nextId++) else course
        items[assigned.id] = assigned
    }

    override suspend fun upsertAll(courses: List<Course>) {
        courses.forEach { upsert(it) }
    }

    override suspend fun deleteById(id: Long) {
        items.remove(id)
    }

    override suspend fun getManualSourceKeys(termId: String): List<String> =
        items.values.filter { belongsToTerm(it.termId, termId) && it.isManual && it.sourceKey != null }.mapNotNull { it.sourceKey }

    override suspend fun deleteMissingImportedCourses(termId: String, sourceKeys: List<String>) {
        val toRemove = items.values.filter { belongsToTerm(it.termId, termId) && !it.isManual && it.sourceKey !in sourceKeys }.map { it.id }
        toRemove.forEach { items.remove(it) }
    }
}

private class InMemoryReminderDao : ReminderDao {
    private val items = mutableMapOf<Int, ReminderRecord>()
    private var nextId = 1

    fun allRecords(): List<ReminderRecord> = items.values.sortedBy { it.id }

    override suspend fun insert(record: ReminderRecord): Long {
        val id = nextId++
        items[id] = record.copy(id = id)
        return id.toLong()
    }

    override suspend fun update(record: ReminderRecord) {
        items[record.id] = record
    }

    override suspend fun find(courseId: Long, occurrenceDate: Long): ReminderRecord? =
        items.values.firstOrNull { it.courseId == courseId && it.occurrenceDate == occurrenceDate }

    override suspend fun getDueRecords(now: Long): List<ReminderRecord> =
        items.values.filter { it.triggerAtMillis <= now && !it.notified }.sortedBy { it.triggerAtMillis }

    override suspend fun getRecordsBetween(from: Long, to: Long): List<ReminderRecord> =
        items.values.filter { it.triggerAtMillis in from..to }

    override suspend fun claim(id: Int, now: Long, expiresAt: Long): Int {
        val record = items[id] ?: return 0
        if (record.notified) return 0
        if (record.claimedAt != 0L && record.claimedAt >= expiresAt) return 0
        items[id] = record.copy(claimedAt = now)
        return 1
    }

    override suspend fun releaseClaim(id: Int) {
        val record = items[id] ?: return
        items[id] = record.copy(claimedAt = 0L)
    }

    override suspend fun deleteOldRecords(cutoff: Long) {
        items.entries.removeIf { it.value.triggerAtMillis < cutoff }
    }

    override suspend fun markNotified(id: Int) {
        val record = items[id] ?: return
        items[id] = record.copy(notified = true)
    }

    override suspend fun deleteStaleFutureRecords(now: Long, keepIds: List<Int>) {
        items.entries.removeIf { it.value.triggerAtMillis >= now && it.key !in keepIds }
    }
}
