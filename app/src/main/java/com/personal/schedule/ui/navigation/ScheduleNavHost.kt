package com.personal.schedule.ui.navigation

import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.personal.schedule.reminder.CourseReminderInAppDialog
import com.personal.schedule.reminder.ReminderAlertBus
import com.personal.schedule.ui.course.CourseDetailScreen
import com.personal.schedule.ui.imports.ImportScreen
import com.personal.schedule.ui.settings.SettingsScreen
import com.personal.schedule.ui.today.TodayScreen
import com.personal.schedule.ui.week.WeekScheduleScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

val LocalNavController = staticCompositionLocalOf<NavHostController> {
    error("NavController is not provided")
}

@Composable
fun ScheduleNavHost(deepLinkIntents: Flow<Intent> = emptyFlow()) {
    val navController = rememberNavController()
    val bottomRoutes = remember { setOf(Routes.TODAY, Routes.WEEK, Routes.SETTINGS) }
    val pendingAlerts by ReminderAlertBus.alerts.collectAsStateWithLifecycle()

    LaunchedEffect(navController, deepLinkIntents) {
        deepLinkIntents.collect { intent ->
            val courseId = parseCourseDeepLinkId(intent.data?.toString())
            if (courseId != null) {
                navController.navigate(Routes.detail(courseId)) {
                    launchSingleTop = true
                }
            } else {
                navController.handleDeepLink(intent)
            }
        }
    }

    CompositionLocalProvider(LocalNavController provides navController) {
        val entry by navController.currentBackStackEntryAsState()
        Scaffold(
            bottomBar = { if (entry?.destination?.route in bottomRoutes) ScheduleBottomBar() },
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = Routes.TODAY,
                modifier = Modifier.padding(padding),
            ) {
                composable(Routes.TODAY) { TodayScreen() }
                composable(Routes.WEEK) { WeekScheduleScreen() }
                composable(Routes.SETTINGS) { SettingsScreen() }
                composable(Routes.IMPORT) { ImportScreen() }
                composable(
                    Routes.DETAIL,
                    deepLinks = listOf(navDeepLink { uriPattern = Routes.COURSE_DEEP_LINK_PATTERN }),
                    arguments = listOf(navArgument("courseId") { type = NavType.LongType }),
                ) { CourseDetailScreen() }
            }
        }

        pendingAlerts.firstOrNull()?.let { alert ->
            CourseReminderInAppDialog(
                alert = alert,
                onDismiss = { ReminderAlertBus.dismiss(alert.recordId) },
                onOpenCourse = {
                    ReminderAlertBus.dismiss(alert.recordId)
                    navController.navigate(Routes.detail(alert.courseId)) {
                        launchSingleTop = true
                    }
                },
            )
        }
    }
}
