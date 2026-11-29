package com.personal.schedule.reminder

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration

object ReminderWorkScheduler {
    private const val DAILY_WORK = "daily_schedule_reconcile"
    private const val FALLBACK_WORK = "reminder_fallback"
    private const val RECONCILE_WORK = "schedule_reconcile_now"

    fun enqueueReconcile(context: Context) {
        val request = OneTimeWorkRequestBuilder<ScheduleReconcileWorker>()
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, Duration.ofMinutes(1))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(RECONCILE_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    fun ensurePeriodicWork(context: Context) {
        val manager = WorkManager.getInstance(context)
        val daily = PeriodicWorkRequestBuilder<ScheduleReconcileWorker>(Duration.ofDays(1))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, Duration.ofMinutes(5)).build()
        manager.enqueueUniquePeriodicWork(DAILY_WORK, ExistingPeriodicWorkPolicy.KEEP, daily)
        val fallback = PeriodicWorkRequestBuilder<ReminderFallbackWorker>(Duration.ofMinutes(15))
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, Duration.ofMinutes(1)).build()
        manager.enqueueUniquePeriodicWork(FALLBACK_WORK, ExistingPeriodicWorkPolicy.KEEP, fallback)
    }
}
