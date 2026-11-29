package com.personal.schedule.data

import android.content.Context
import com.personal.schedule.data.db.AppDatabase
import com.personal.schedule.data.settings.SettingsRepository
import com.personal.schedule.reminder.AlarmScheduler
import com.personal.schedule.reminder.ReminderScheduler

class AppContainer(val context: Context) {
    val database = AppDatabase.getInstance(context)
    val settingsRepository = SettingsRepository(context)
    val courseRepository = CourseRepository(database.courseDao())
    val reminderScheduler = ReminderScheduler(database, settingsRepository, AlarmScheduler(context))

    fun refreshReminders() = com.personal.schedule.reminder.ReminderWorkScheduler.enqueueReconcile(context.applicationContext)
}
