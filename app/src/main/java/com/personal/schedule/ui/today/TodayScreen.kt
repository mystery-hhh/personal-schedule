package com.personal.schedule.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.personal.schedule.ScheduleApplication
import com.personal.schedule.ui.navigation.Routes
import com.personal.schedule.ui.LoadingScreen
import com.personal.schedule.ui.MessageScreen
import com.personal.schedule.ui.course.CourseCard
import com.personal.schedule.ui.navigation.LocalNavController
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen() {
    val context = LocalContext.current
    val application = context.applicationContext as ScheduleApplication
    val vm: TodayViewModel = viewModel(factory = viewModelFactory { initializer { TodayViewModel(application.container) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    val now = LocalTime.now()
    val next = state.courses.firstOrNull { it.endTime >= now }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(state.termLabel?.let { "今日课程 · $it" } ?: "今日课程")
                },
            )
        },
        floatingActionButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ExtendedFloatingActionButton(onClick = { navController.navigate(Routes.detail(0L)) }, text = { Text("添加") }, icon = { Icon(Icons.Filled.Add, null) })
                ExtendedFloatingActionButton(onClick = { navController.navigate(Routes.IMPORT) }, text = { Text("官网导入") }, icon = { Icon(Icons.Filled.Download, null) })
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding)) { LoadingScreen() }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!state.termConfigured) {
                TermSetupBanner(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    onConfigure = { navController.navigate(Routes.SETTINGS) },
                )
            }
            when {
                state.week !in 1..state.totalWeeks -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    MessageScreen("当前不在教学周内", "请先在设置中检查开学日期")
                }
                state.courses.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    MessageScreen("今天没有课程", "第 ${state.week} 周 · ${state.date}")
                }
                else -> LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Column(Modifier.padding(vertical = 12.dp)) {
                            Text("${state.date.monthValue}月${state.date.dayOfMonth}日 · 第${state.week}周", style = MaterialTheme.typography.titleMedium)
                            next?.let {
                                Text("接下来：${it.course.name} · ${it.course.location.ifBlank { "教室待定" }}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    items(state.courses, key = { "${it.course.id}-${it.date}" }) { occurrence ->
                        CourseCard(course = occurrence.course, onClick = { navController.navigate(Routes.detail(occurrence.course.id)) })
                    }
                    item { Column(Modifier.padding(100.dp)) {} }
                }
            }
        }
    }
}

@Composable
private fun TermSetupBanner(modifier: Modifier = Modifier, onConfigure: () -> Unit) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("尚未设置本学期开学日期", style = MaterialTheme.typography.titleSmall)
            Text(
                "未保存开学日期时，每周都会默认按第 1 周计算。请设置第一周周一，确保周次与课前提醒准确。",
                style = MaterialTheme.typography.bodySmall,
            )
            Button(onClick = onConfigure) { Text("去设置开学日期") }
        }
    }
}
