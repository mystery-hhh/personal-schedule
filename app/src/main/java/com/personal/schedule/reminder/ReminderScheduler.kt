package com.personal.schedule.reminder

import com.personal.schedule.data.db.AppDatabase
import com.personal.schedule.data.db.dao.CourseDao
import com.personal.schedule.data.db.dao.ReminderDao
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.db.entity.ReminderRecord
import com.personal.schedule.data.settings.SettingsRepository
import com.personal.schedule.data.settings.TermSettings
import com.personal.schedule.data.settings.belongsToTerm
import com.personal.schedule.data.settings.withConfiguredTimes
import com.personal.schedule.domain.TermCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

fun interface ReminderNotifier {
    fun notify(recordId: Int, course: Course): Boolean
}

class ReminderScheduler internal constructor(
    private val courseDao: CourseDao,
    private val reminderDao: ReminderDao,
    private val readSettings: suspend () -> TermSettings,
    private val alarmDriver: ReminderAlarmDriver,
    private val notifierProvider: () -> ReminderNotifier,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    constructor(
        database: AppDatabase,
        settingsRepository: SettingsRepository,
        alarmScheduler: AlarmScheduler,
        foregroundTracker: AppForegroundTracker? = null,
    ) : this(
        courseDao = database.courseDao(),
        reminderDao = database.reminderDao(),
        readSettings = { settingsRepository.settings.first() },
        alarmDriver = alarmScheduler,
        notifierProvider = {
            val helper = NotificationHelper(alarmScheduler.context)
            ReminderAlertDispatcher(
                isAppInForeground = { foregroundTracker?.isAppInForeground(alarmScheduler.context) == true },
                onForegroundAlert = ReminderAlertBus::enqueue,
                onBackgroundNotify = { alert, course -> helper.notify(alert.recordId, course) },
            )
        },
    )

    private val mutex = Mutex()

    suspend fun reconcile(now: Long = System.currentTimeMillis()) = mutex.withLock {
        val settings = readSettings()
        reminderDao.deleteOldRecords(now - DAY_MILLIS)
        val courses = courseDao.getCoursesByTerm(settings.termId).map { it.withConfiguredTimes(settings) }
        val today = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        val horizonMillis = today.plusDays(15).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val existing = reminderDao.getRecordsBetween(now - DAY_MILLIS, horizonMillis)
        val desired = TermCalculator.upcomingOccurrences(
            courses.filter { it.reminderEnabled },
            settings,
            today,
            today.plusDays(14),
        ).filter { it.startMillis > now }
            .map { occurrence ->
                val trigger = occurrence.startMillis - settings.reminderMinutes * 60_000L
                val previous = existing.firstOrNull { it.courseId == occurrence.course.id && it.occurrenceDate == occurrence.date.toEpochDay() }
                ReminderRecord(
                    id = previous?.id ?: 0,
                    courseId = occurrence.course.id,
                    occurrenceDate = occurrence.date.toEpochDay(),
                    triggerAtMillis = trigger,
                    notified = previous?.notified == true,
                )
            }
        existing.filter { it.triggerAtMillis >= now }.forEach(alarmDriver::cancel)
        val scheduled = desired.map { reminderDao.ensure(it) }
        reminderDao.deleteStaleFutureRecords(now, scheduled.map { it.id })
        scheduled.filter { !it.notified && it.triggerAtMillis > now }.forEach(alarmDriver::schedule)
    }

    suspend fun deliverDue(now: Long = System.currentTimeMillis()) = mutex.withLock {
        val notifier = notifierProvider()
        val settings = readSettings()
        reminderDao.getDueRecords(now).forEach { record ->
            if (reminderDao.claim(record.id, now, now - CLAIM_LEASE_MILLIS) == 0) return@forEach
            val course = courseDao.getCourseById(record.courseId)
            if (course == null || !course.reminderEnabled || !belongsToTerm(course.termId, settings.termId)) {
                reminderDao.markNotified(record.id)
                return@forEach
            }
            val effectiveCourse = course.withConfiguredTimes(settings)
            val endMillis = LocalDate.ofEpochDay(record.occurrenceDate).atTime(effectiveCourse.endTime)
                .atZone(zoneId).toInstant().toEpochMilli()
            if (now > endMillis) {
                reminderDao.markNotified(record.id)
                return@forEach
            }
            if (notifier.notify(record.id, effectiveCourse)) {
                reminderDao.markNotified(record.id)
            } else {
                reminderDao.releaseClaim(record.id)
            }
        }
    }

    companion object {
        private const val DAY_MILLIS = 86_400_000L
        private const val CLAIM_LEASE_MILLIS = 300_000L
    }
}
