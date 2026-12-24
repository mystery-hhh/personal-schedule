package com.personal.schedule.data

import android.content.Context
import com.personal.schedule.data.db.AppDatabase
import com.personal.schedule.data.settings.SettingsRepository
import com.personal.schedule.reminder.AlarmScheduler
import com.personal.schedule.reminder.AppForegroundTracker
import com.personal.schedule.reminder.ReminderScheduler
import com.personal.schedule.reminder.ReminderWorkScheduler

class AppContainer(
    val context: Context,
    val foregroundTracker: AppForegroundTracker = AppForegroundTracker(),
) {
    val database = AppDatabase.getInstance(context)
    val settingsRepository = SettingsRepository(context)
    val courseRepository = CourseRepository(database.courseDao())
    val reminderScheduler = ReminderScheduler(
        database = database,
        settingsRepository = settingsRepository,
        alarmScheduler = AlarmScheduler(context),
        foregroundTracker = foregroundTracker,
    )

    fun refreshReminders() = ReminderWorkScheduler.enqueueReconcile(context.applicationContext)
}
