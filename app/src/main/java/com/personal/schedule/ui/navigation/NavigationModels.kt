package com.personal.schedule.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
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

object Routes {
    const val TODAY = "today"
    const val WEEK = "week"
    const val SETTINGS = "settings"
    const val IMPORT = "import"
    const val DETAIL = "detail/{courseId}"
    const val COURSE_DEEP_LINK_PREFIX = "personal-schedule://course/"
    const val COURSE_DEEP_LINK_PATTERN = "${COURSE_DEEP_LINK_PREFIX}{courseId}"

    fun detail(id: Long) = "detail/$id"
    fun courseDeepLinkUri(id: Long) = "$COURSE_DEEP_LINK_PREFIX$id"
}

internal fun parseCourseDeepLinkId(uriString: String?): Long? {
    val raw = uriString?.trim() ?: return null
    if (!raw.startsWith(Routes.COURSE_DEEP_LINK_PREFIX)) return null
    val idSegment = raw.removePrefix(Routes.COURSE_DEEP_LINK_PREFIX).trimEnd('/')
    if (idSegment.contains('/') || idSegment.contains('?')) return null
    return idSegment.toLongOrNull()?.takeIf { it > 0L }
}

private data class BottomItem(val route: String, val label: String, val icon: ImageVector)

@Composable
fun ScheduleBottomBar() {
    val items = listOf(
        BottomItem(Routes.TODAY, "今日", Icons.Filled.Today),
        BottomItem(Routes.WEEK, "周视图", Icons.Filled.CalendarMonth),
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
