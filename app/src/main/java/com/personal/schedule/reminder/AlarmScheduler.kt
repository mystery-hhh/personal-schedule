package com.personal.schedule.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.personal.schedule.MainActivity
import com.personal.schedule.data.db.entity.ReminderRecord

interface ReminderAlarmDriver {
    fun schedule(record: ReminderRecord)
    fun cancel(record: ReminderRecord)
}

class AlarmScheduler(val context: Context) : ReminderAlarmDriver {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    override fun schedule(record: ReminderRecord) {
        val intent = Intent(context, CourseNotificationReceiver::class.java).apply {
            action = ACTION_COURSE_REMINDER
            data = Uri.parse("personal-schedule://reminder/${record.id}")
            putExtra(EXTRA_RECORD_ID, record.id)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            record.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val canUseExact = Build.VERSION.SDK_INT < 31 || alarmManager.canScheduleExactAlarms()
        if (canUseExact) {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(record.triggerAtMillis, showIntent(context)),
                pendingIntent,
            )
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, record.triggerAtMillis, pendingIntent)
        }
    }

    override fun cancel(record: ReminderRecord) {
        val intent = Intent(context, CourseNotificationReceiver::class.java).apply {
            action = ACTION_COURSE_REMINDER
            data = Uri.parse("personal-schedule://reminder/${record.id}")
        }
        PendingIntent.getBroadcast(context, record.id, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    private fun showIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_COURSE_REMINDER = "com.personal.schedule.action.COURSE_REMINDER"
        const val EXTRA_RECORD_ID = "record_id"
    }
}
