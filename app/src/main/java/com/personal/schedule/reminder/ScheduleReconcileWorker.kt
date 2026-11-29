package com.personal.schedule.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.personal.schedule.ScheduleApplication

class ScheduleReconcileWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as ScheduleApplication
        return runCatching {
            app.container.reminderScheduler.deliverDue()
            app.container.reminderScheduler.reconcile()
        }.fold(onSuccess = { Result.success() }, onFailure = { Result.retry() })
    }
}
