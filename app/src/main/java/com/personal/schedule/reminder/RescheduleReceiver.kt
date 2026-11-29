package com.personal.schedule.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.personal.schedule.ScheduleApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action !in setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
            )
        ) return
        ReminderWorkScheduler.enqueueReconcile(context)
        val pendingResult = goAsync()
        val app = context.applicationContext as ScheduleApplication
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.container.reminderScheduler.reconcile()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
