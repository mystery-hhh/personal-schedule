package com.personal.schedule.reminder

import com.personal.schedule.data.db.AppDatabase
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.db.entity.ReminderRecord
import com.personal.schedule.data.settings.SettingsRepository
import com.personal.schedule.data.settings.withConfiguredTimes
import com.personal.schedule.domain.TermCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId

class ReminderScheduler(
    private val database: AppDatabase,
    private val settingsRepository: SettingsRepository,
    private val alarmScheduler: AlarmScheduler,
) {
    private val mutex = Mutex()

    suspend fun reconcile(now: Long = System.currentTimeMillis()) = mutex.withLock {
        val settings = settingsRepository.settings.first()
        database.reminderDao().deleteOldRecords(now - DAY_MILLIS)
        val courses = database.courseDao().getAllCourses().map { it.withConfiguredTimes(settings) }
        val zone = ZoneId.systemDefault()
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val horizonMillis = today.plusDays(15).atStartOfDay(zone).toInstant().toEpochMilli()
        val existing = database.reminderDao().getRecordsBetween(now - DAY_MILLIS, horizonMillis)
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
        existing.filter { it.triggerAtMillis >= now }.forEach(alarmScheduler::cancel)
        val scheduled = desired.map { database.reminderDao().ensure(it) }
        database.reminderDao().deleteStaleFutureRecords(now, scheduled.map { it.id })
        scheduled.filter { it.triggerAtMillis > now }.forEach(alarmScheduler::schedule)
    }

    suspend fun deliverDue(now: Long = System.currentTimeMillis()) = mutex.withLock {
        val helper = NotificationHelper(alarmScheduler.context)
        val settings = settingsRepository.settings.first()
        database.reminderDao().getDueRecords(now).forEach { record ->
            if (database.reminderDao().claim(record.id, now, now - CLAIM_LEASE_MILLIS) == 0) return@forEach
            val course = database.courseDao().getCourseById(record.courseId)
            if (course == null || !course.reminderEnabled) {
                database.reminderDao().markNotified(record.id)
                return@forEach
            }
            val endMillis = LocalDate.ofEpochDay(record.occurrenceDate).atTime(course.withConfiguredTimes(settings).endTime)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (now > endMillis) {
                database.reminderDao().markNotified(record.id)
                return@forEach
            }
            if (helper.notify(record.id, course)) {
                database.reminderDao().markNotified(record.id)
            } else {
                database.reminderDao().releaseClaim(record.id)
            }
        }
    }

    companion object {
        private const val DAY_MILLIS = 86_400_000L
        private const val CLAIM_LEASE_MILLIS = 300_000L
    }
}
