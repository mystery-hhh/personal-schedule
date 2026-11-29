package com.personal.schedule.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController

object Routes {
    const val TODAY = "today"
    const val WEEK = "week"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val IMPORT = "import"
    const val DETAIL = "detail/{courseId}"
    fun detail(id: Long) = "detail/$id"
}

private data class BottomItem(val route: String, val label: String, val icon: ImageVector)

@Composable
fun ScheduleBottomBar() {
    val items = listOf(
        BottomItem(Routes.TODAY, "今日", Icons.Filled.Today),
        BottomItem(Routes.WEEK, "周视图", Icons.Filled.CalendarMonth),
        BottomItem(Routes.SEARCH, "搜索", Icons.Filled.Search),
        BottomItem(Routes.SETTINGS, "设置", Icons.Filled.Settings),
    )
    val navController = LocalNavController.current
    val entry by navController.currentBackStackEntryAsState()
    NavigationBar {
        items.forEach { item ->
            val selected = entry?.destination?.hierarchy?.any { it.route == item.route } == true
            NavigationBarItem(
                selected = selected,
                onClick = {
                    navController.navigate(item.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(item.icon, contentDescription = item.label) },
                label = { Text(item.label) },
            )
        }
    }
}
