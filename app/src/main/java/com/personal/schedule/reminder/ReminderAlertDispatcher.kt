package com.personal.schedule.reminder

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import android.os.PowerManager
import com.personal.schedule.MainActivity
import com.personal.schedule.data.db.entity.Course
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicInteger

data class CourseReminderAlert(
    val recordId: Int,
    val courseId: Long,
    val courseName: String,
    val location: String,
    val teacher: String,
    val startTime: String,
    val endTime: String,
) {
    val displayLocation: String
        get() = location.ifBlank { "教室未设置" }

    val displayTeacher: String
        get() = teacher.ifBlank { "教师未设置" }

    val displayTimeRange: String
        get() = "$startTime - $endTime"

    companion object {
        fun from(recordId: Int, course: Course): CourseReminderAlert = CourseReminderAlert(
            recordId = recordId,
            courseId = course.id,
            courseName = course.name,
            location = course.location.trim(),
            teacher = course.teacher.trim(),
            startTime = course.startTime.toString(),
            endTime = course.endTime.toString(),
        )
    }
}

object ReminderAlertBus {
    private val _alerts = MutableStateFlow<List<CourseReminderAlert>>(emptyList())
    val alerts: StateFlow<List<CourseReminderAlert>> = _alerts.asStateFlow()

    fun enqueue(alert: CourseReminderAlert) {
        _alerts.update { current ->
            if (current.any { it.recordId == alert.recordId }) current else current + alert
        }
    }

    fun dismiss(recordId: Int) {
        _alerts.update { current -> current.filterNot { it.recordId == recordId } }
    }

    internal fun clear() {
        _alerts.value = emptyList()
    }
}

class AppForegroundTracker : Application.ActivityLifecycleCallbacks {
    private val resumedMainActivities = AtomicInteger(0)

    fun isAppInForeground(context: Context): Boolean {
        if (resumedMainActivities.get() <= 0) return false
        val powerManager = context.getSystemService(PowerManager::class.java)
        val keyguardManager = context.getSystemService(KeyguardManager::class.java)
        val isInteractive = powerManager?.isInteractive ?: true
        val isLocked = keyguardManager?.isKeyguardLocked ?: false
        return isInteractive && !isLocked
    }

    override fun onActivityResumed(activity: Activity) {
        if (activity is MainActivity) {
            resumedMainActivities.incrementAndGet()
        }
    }

    override fun onActivityPaused(activity: Activity) {
        if (activity is MainActivity) {
            resumedMainActivities.updateAndGet { (it - 1).coerceAtLeast(0) }
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

class ReminderAlertDispatcher(
    private val isAppInForeground: () -> Boolean,
    private val onForegroundAlert: (CourseReminderAlert) -> Unit,
    private val onBackgroundNotify: (CourseReminderAlert, Course) -> Boolean,
) : ReminderNotifier {
    override fun notify(recordId: Int, course: Course): Boolean {
        val alert = CourseReminderAlert.from(recordId, course)
        return if (isAppInForeground()) {
            onForegroundAlert(alert)
            true
        } else {
            onBackgroundNotify(alert, course)
        }
    }
}
