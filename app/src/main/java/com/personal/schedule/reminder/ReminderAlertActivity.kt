package com.personal.schedule.reminder

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.personal.schedule.MainActivity
import com.personal.schedule.ui.navigation.Routes
import com.personal.schedule.ui.theme.PersonalScheduleTheme

class ReminderAlertActivity : ComponentActivity() {
    private var currentAlert by mutableStateOf<CourseReminderAlert?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockScreenPresentation()
        enableEdgeToEdge()
        val parsed = parseAlert(intent)
        if (parsed == null) {
            finish()
            return
        }
        currentAlert = parsed
        setContent {
            PersonalScheduleTheme {
                val alert = currentAlert
                if (alert != null) {
                    ReminderFullScreenCard(
                        alert = alert,
                        onDismiss = { dismissAlert(alert) },
                        onOpenCourse = { openCourseDetail(alert) },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseAlert(intent)?.let { currentAlert = it }
    }

    private fun enableLockScreenPresentation() {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    private fun dismissAlert(alert: CourseReminderAlert) {
        NotificationManagerCompat.from(this).cancel(alert.recordId)
        ReminderAlertBus.dismiss(alert.recordId)
        finish()
    }

    private fun openCourseDetail(alert: CourseReminderAlert) {
        NotificationManagerCompat.from(this).cancel(alert.recordId)
        ReminderAlertBus.dismiss(alert.recordId)
        val keyguardManager = getSystemService(KeyguardManager::class.java)
        if (keyguardManager?.isKeyguardLocked == true) {
            keyguardManager.requestDismissKeyguard(this, null)
        }
        val detailIntent = Intent(this, MainActivity::class.java).apply {
            data = Uri.parse(Routes.courseDeepLinkUri(alert.courseId))
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(detailIntent)
        finish()
    }

    companion object {
        private const val EXTRA_RECORD_ID = "extra_record_id"
        private const val EXTRA_COURSE_ID = "extra_course_id"
        private const val EXTRA_COURSE_NAME = "extra_course_name"
        private const val EXTRA_LOCATION = "extra_location"
        private const val EXTRA_TEACHER = "extra_teacher"
        private const val EXTRA_START_TIME = "extra_start_time"
        private const val EXTRA_END_TIME = "extra_end_time"

        fun createIntent(context: Context, alert: CourseReminderAlert): Intent =
            Intent(context, ReminderAlertActivity::class.java).apply {
                data = Uri.parse("personal-schedule://reminder-alert/${alert.recordId}")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION
                putExtra(EXTRA_RECORD_ID, alert.recordId)
                putExtra(EXTRA_COURSE_ID, alert.courseId)
                putExtra(EXTRA_COURSE_NAME, alert.courseName)
                putExtra(EXTRA_LOCATION, alert.location)
                putExtra(EXTRA_TEACHER, alert.teacher)
                putExtra(EXTRA_START_TIME, alert.startTime)
                putExtra(EXTRA_END_TIME, alert.endTime)
            }

        internal fun parseAlert(intent: Intent?): CourseReminderAlert? {
            if (intent == null) return null
            val recordId = intent.getIntExtra(EXTRA_RECORD_ID, -1)
            val courseName = intent.getStringExtra(EXTRA_COURSE_NAME)?.takeIf { it.isNotBlank() } ?: return null
            if (recordId < 0) return null
            return CourseReminderAlert(
                recordId = recordId,
                courseId = intent.getLongExtra(EXTRA_COURSE_ID, 0L),
                courseName = courseName,
                location = intent.getStringExtra(EXTRA_LOCATION).orEmpty(),
                teacher = intent.getStringExtra(EXTRA_TEACHER).orEmpty(),
                startTime = intent.getStringExtra(EXTRA_START_TIME).orEmpty(),
                endTime = intent.getStringExtra(EXTRA_END_TIME).orEmpty(),
            )
        }
    }
}

@Composable
private fun ReminderFullScreenCard(
    alert: CourseReminderAlert,
    onDismiss: () -> Unit,
    onOpenCourse: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "课前提醒",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    CourseReminderAlertDetails(alert)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (alert.courseId > 0L) {
                            TextButton(onClick = onOpenCourse, modifier = Modifier.weight(1f)) {
                                Text("查看课程")
                            }
                        }
                        Button(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                            Text("知道了")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CourseReminderInAppDialog(
    alert: CourseReminderAlert,
    onDismiss: () -> Unit,
    onOpenCourse: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text("课前提醒") },
        text = { CourseReminderAlertDetails(alert) },
        confirmButton = {
            Button(onClick = onDismiss) { Text("知道了") }
        },
        dismissButton = if (alert.courseId > 0L) {
            { TextButton(onClick = onOpenCourse) { Text("查看课程") } }
        } else {
            null
        },
    )
}

@Composable
private fun CourseReminderAlertDetails(alert: CourseReminderAlert) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = alert.courseName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text("上课时间：${alert.displayTimeRange}", style = MaterialTheme.typography.bodyLarge)
        Text("教室：${alert.displayLocation}", style = MaterialTheme.typography.bodyMedium)
        Text("教师：${alert.displayTeacher}", style = MaterialTheme.typography.bodyMedium)
    }
}
