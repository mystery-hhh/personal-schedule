package com.personal.schedule

import android.app.Application
import com.personal.schedule.data.AppContainer
import com.personal.schedule.reminder.AppForegroundTracker
import com.personal.schedule.reminder.ReminderWorkScheduler

class ScheduleApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val foregroundTracker = AppForegroundTracker()
        registerActivityLifecycleCallbacks(foregroundTracker)
        container = AppContainer(this, foregroundTracker)
        ReminderWorkScheduler.ensurePeriodicWork(this)
        ReminderWorkScheduler.enqueueReconcile(this)
    }
}
