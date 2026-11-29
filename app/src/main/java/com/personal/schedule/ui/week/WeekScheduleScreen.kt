package com.personal.schedule.ui.week

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.personal.schedule.ScheduleApplication
import com.personal.schedule.ui.navigation.Routes
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.domain.TermCalculator
import com.personal.schedule.ui.LoadingScreen
import com.personal.schedule.ui.MessageScreen
import com.personal.schedule.ui.navigation.LocalNavController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekScheduleScreen() {
    val context = LocalContext.current
    val application = context.applicationContext as ScheduleApplication
    val vm: WeekViewModel = viewModel(factory = viewModelFactory { initializer { WeekViewModel(application.container) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    Scaffold(topBar = {
        TopAppBar(title = { Text("第 ${state.week} 周") }, actions = {
            IconButton(onClick = { vm.selectedWeek.value = (state.week - 1).coerceAtLeast(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "上一周") }
            TextButton(onClick = { vm.selectedWeek.value = null }) { Text("本周") }
            IconButton(onClick = { vm.selectedWeek.value = (state.week + 1).coerceAtMost(state.settings.totalWeeks) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "下一周") }
        })
    }) { padding ->
        if (state.courses.isEmpty()) MessageScreen("本周没有课程", "可在设置中调整周次或导入课表")
        else Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            val maxSection = state.courses.maxOf { it.endSection }.coerceAtLeast(10)
            val dayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
            val gridWidth = 640.dp
            Row(Modifier.width(gridWidth).horizontalScroll(rememberScrollState()).background(MaterialTheme.colorScheme.surfaceVariant)) {
                Box(Modifier.width(44.dp).padding(6.dp)) { Text("节次", style = MaterialTheme.typography.labelSmall) }
                dayNames.forEachIndexed { index, name ->
                    val selected = index + 1 == state.today.dayOfWeek.value &&
                        state.week == TermCalculator.weekForDate(state.today, state.settings)
                    Text(
                        name,
                        modifier = Modifier.width(85.dp).padding(6.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            (1..maxSection).forEach { section ->
                val startingCourses = state.courses.filter { it.startSection == section }
                val rowSpan = startingCourses.maxOfOrNull { it.endSection - section + 1 } ?: 1
                Row(Modifier.width(gridWidth).height(72.dp * rowSpan)) {
                    Box(
                        Modifier.width(44.dp).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) { Text("$section", style = MaterialTheme.typography.labelSmall) }
                    (1..7).forEach { day ->
                        val course = startingCourses.firstOrNull { it.dayOfWeek == day }
                        Box(Modifier.width(85.dp).fillMaxHeight().padding(2.dp)) {
                            if (course != null) WeekCourseCell(course) { navController.navigate(Routes.detail(course.id)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekCourseCell(course: Course, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color(course.color), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick).padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(course.name, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 3)
        Text(course.location, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 2)
        Text("${course.startTime}-${course.endTime}", style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
    }
}
