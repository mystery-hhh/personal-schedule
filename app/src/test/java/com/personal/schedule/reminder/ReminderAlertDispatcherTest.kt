package com.personal.schedule.reminder

import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.settings.TermSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class ReminderAlertDispatcherTest {
    @After
    fun tearDown() {
        ReminderAlertBus.clear()
    }

    private fun sampleCourse(
        location: String = "教301",
        teacher: String = "张老师",
    ) = Course(
        id = 10L,
        name = "高等数学",
        teacher = teacher,
        location = location,
        dayOfWeek = 1,
        startSection = 1,
        endSection = 2,
        startTime = LocalTime.of(8, 0),
        endTime = LocalTime.of(9, 40),
        weeks = "1,2,3",
        color = 0,
    )

    @Test
    fun `alert model exposes all four required fields and friendly blank placeholders`() {
        val full = CourseReminderAlert.from(recordId = 1, course = sampleCourse())
        assertEquals("高等数学", full.courseName)
        assertEquals("教301", full.displayLocation)
        assertEquals("张老师", full.displayTeacher)
        assertEquals("08:00 - 09:40", full.displayTimeRange)

        val blank = CourseReminderAlert.from(recordId = 2, course = sampleCourse(location = "   ", teacher = ""))
        assertEquals("教室未设置", blank.displayLocation)
        assertEquals("教师未设置", blank.displayTeacher)
        assertEquals("08:00 - 09:40", blank.displayTimeRange)
    }

    @Test
    fun `default reminder lead time is 15 minutes`() {
        assertEquals(15, TermSettings().reminderMinutes)
    }

    @Test
    fun `alert bus deduplicates same recordId and dismisses in order`() {
        val first = CourseReminderAlert.from(1, sampleCourse())
        val second = CourseReminderAlert.from(2, sampleCourse(location = "B202"))

        ReminderAlertBus.enqueue(first)
        ReminderAlertBus.enqueue(first)
        ReminderAlertBus.enqueue(second)
        assertEquals(listOf(1, 2), ReminderAlertBus.alerts.value.map { it.recordId })

        ReminderAlertBus.dismiss(1)
        assertEquals(listOf(2), ReminderAlertBus.alerts.value.map { it.recordId })

        ReminderAlertBus.dismiss(2)
        assertTrue(ReminderAlertBus.alerts.value.isEmpty())
    }

    @Test
    fun `dispatcher shows in-app dialog when foreground and skips background notification`() {
        var backgroundCalls = 0
        val dispatcher = ReminderAlertDispatcher(
            isAppInForeground = { true },
            onForegroundAlert = ReminderAlertBus::enqueue,
            onBackgroundNotify = { _, _ ->
                backgroundCalls++
                true
            },
        )

        val delivered = dispatcher.notify(recordId = 7, course = sampleCourse())
        assertTrue(delivered)
        assertEquals(0, backgroundCalls)
        assertEquals(1, ReminderAlertBus.alerts.value.size)
        assertEquals("高等数学", ReminderAlertBus.alerts.value.single().courseName)
        assertEquals("08:00 - 09:40", ReminderAlertBus.alerts.value.single().displayTimeRange)
    }

    @Test
    fun `dispatcher routes to high-priority notification when background or locked and propagates failure`() {
        var notifiedAlert: CourseReminderAlert? = null
        var notifyResult = true
        val dispatcher = ReminderAlertDispatcher(
            isAppInForeground = { false },
            onForegroundAlert = ReminderAlertBus::enqueue,
            onBackgroundNotify = { alert, _ ->
                notifiedAlert = alert
                notifyResult
            },
        )

        assertTrue(dispatcher.notify(recordId = 8, course = sampleCourse()))
        assertTrue(ReminderAlertBus.alerts.value.isEmpty())
        assertEquals(8, notifiedAlert?.recordId)
        assertEquals("教301", notifiedAlert?.displayLocation)

        notifyResult = false
        assertFalse(dispatcher.notify(recordId = 9, course = sampleCourse()))
    }
}
