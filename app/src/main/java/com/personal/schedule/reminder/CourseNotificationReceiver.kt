package com.personal.schedule.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.personal.schedule.ScheduleApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CourseNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmScheduler.ACTION_COURSE_REMINDER) return
        val recordId = intent.getIntExtra(AlarmScheduler.EXTRA_RECORD_ID, -1)
        if (recordId < 0) return
        val pendingResult = goAsync()
        val app = context.applicationContext as ScheduleApplication
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.container.reminderScheduler.deliverDue()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
