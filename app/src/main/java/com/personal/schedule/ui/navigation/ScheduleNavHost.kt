package com.personal.schedule.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.personal.schedule.ui.course.CourseDetailScreen
import com.personal.schedule.ui.imports.ImportScreen
import com.personal.schedule.ui.search.SearchScreen
import com.personal.schedule.ui.settings.SettingsScreen
import com.personal.schedule.ui.today.TodayScreen
import com.personal.schedule.ui.week.WeekScheduleScreen

val LocalNavController = androidx.compose.runtime.staticCompositionLocalOf<NavHostController> {
    error("NavController is not provided")
}

@Composable
fun ScheduleNavHost() {
    val navController = rememberNavController()
    val bottomRoutes = remember { setOf(Routes.TODAY, Routes.WEEK, Routes.SEARCH, Routes.SETTINGS) }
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
                composable(Routes.SEARCH) { SearchScreen() }
                composable(Routes.SETTINGS) { SettingsScreen() }
                composable(Routes.IMPORT) { ImportScreen() }
                composable(
                    Routes.DETAIL,
                    deepLinks = listOf(androidx.navigation.navDeepLink { uriPattern = "personal-schedule://course/{courseId}" }),
                    arguments = listOf(androidx.navigation.navArgument("courseId") { type = androidx.navigation.NavType.LongType }),
                ) { CourseDetailScreen() }
            }
        }
    }
}
