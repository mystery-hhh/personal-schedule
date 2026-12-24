package com.personal.schedule.reminder

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.personal.schedule.MainActivity
import com.personal.schedule.R
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.ui.navigation.Routes

class NotificationHelper(private val context: Context) {
    init {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_description)
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun notify(recordId: Int, course: Course): Boolean {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        val importance = context.getSystemService(NotificationManager::class.java)
            .getNotificationChannel(CHANNEL_ID)?.importance
        if (importance == NotificationManager.IMPORTANCE_NONE) return false
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false

        val alert = CourseReminderAlert.from(recordId, course)
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            data = Uri.parse(Routes.courseDeepLinkUri(course.id))
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            recordId,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val fullScreenIntent = ReminderAlertActivity.createIntent(context, alert)
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            recordId + FULL_SCREEN_REQUEST_OFFSET,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("课前提醒：${alert.courseName}")
            .setContentText("${alert.displayTimeRange} · ${alert.displayLocation} · ${alert.displayTeacher}")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "课程：${alert.courseName}\n时间：${alert.displayTimeRange}\n教室：${alert.displayLocation}\n教师：${alert.displayTeacher}",
                ),
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()
        val posted = runCatching { manager.notify(recordId, notification) }.isSuccess
        return posted && manager.areNotificationsEnabled()
    }

    companion object {
        const val CHANNEL_ID = "course_reminders"
        private const val FULL_SCREEN_REQUEST_OFFSET = 100_000
    }
}
