package com.personal.schedule.ui.settings

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.personal.schedule.ScheduleApplication
import com.personal.schedule.data.settings.TermSettings
import com.personal.schedule.domain.TermCalculator
import com.personal.schedule.ui.navigation.LocalNavController
import com.personal.schedule.ui.navigation.Routes
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val application = context.applicationContext as ScheduleApplication
    val vm: SettingsViewModel = viewModel(factory = viewModelFactory { initializer { SettingsViewModel(application.container) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    var firstDate by remember(state) { mutableStateOf(state.firstWeekMonday.toString()) }
    var totalWeeks by remember(state) { mutableStateOf(state.totalWeeks.toString()) }
    var reminderMinutes by remember(state) { mutableStateOf(state.reminderMinutes.toString()) }
    var schoolUrl by remember(state) { mutableStateOf(state.schoolUrl) }
    var odd by remember(state) { mutableStateOf(state.firstWeekOdd) }
    var sectionTexts by remember(state) {
        mutableStateOf(state.sectionTimes.associate { it.section to (it.start.toString() to it.end.toString()) })
    }
    var message by remember { mutableStateOf("") }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> message = if (granted) "通知权限已开启" else "通知权限未开启，无法显示提醒" }
    LaunchedEffect(saved) { if (saved > 0) message = "设置已保存" }
    val currentWeek = TermCalculator.weekForDate(LocalDate.now(), state)

    Scaffold(topBar = { TopAppBar(title = { Text("设置") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                if (currentWeek in 1..state.totalWeeks) "今天：${LocalDate.now()} · 第 $currentWeek 周"
                else "今天：${LocalDate.now()} · 当前不在教学周内",
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            )
            SettingsField("第一周周一（yyyy-MM-dd）", firstDate) { firstDate = it }
            SettingsField("总周数", totalWeeks) { totalWeeks = it }
            SettingsField("提前提醒分钟数", reminderMinutes) { reminderMinutes = it }
            SettingsField("学校教务系统网址", schoolUrl) { schoolUrl = it }
            Row {
                Text("第一周为单周", modifier = Modifier.weight(1f))
                Switch(odd, onCheckedChange = { odd = it })
            }
            Text("节次时间", style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
            state.sectionTimes.forEach { section ->
                val texts = sectionTexts[section.section] ?: ("" to "")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${section.section}节", modifier = Modifier.width(42.dp))
                    OutlinedTextField(
                        value = texts.first,
                        onValueChange = { sectionTexts = sectionTexts + (section.section to (it to texts.second)) },
                        label = { Text("开始") }, singleLine = true, modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = texts.second,
                        onValueChange = { sectionTexts = sectionTexts + (section.section to (texts.first to it)) },
                        label = { Text("结束") }, singleLine = true, modifier = Modifier.weight(1f),
                    )
                }
            }
            Button(onClick = {
                val date = runCatching { LocalDate.parse(firstDate) }.getOrNull()
                val weeks = totalWeeks.toIntOrNull()
                val minutes = reminderMinutes.toIntOrNull()
                val sections = state.sectionTimes.map { section ->
                    val texts = sectionTexts[section.section] ?: ("" to "")
                    val start = runCatching { java.time.LocalTime.parse(texts.first) }.getOrNull()
                    val end = runCatching { java.time.LocalTime.parse(texts.second) }.getOrNull()
                    if (start == null || end == null || !end.isAfter(start)) null
                    else com.personal.schedule.data.settings.SectionTime(section.section, start, end)
                }
                if (date == null || date.dayOfWeek.value != 1) message = "开学日期必须是周一"
                else if (weeks == null || weeks !in 1..30) message = "总周数应为 1-30"
                else if (minutes == null || minutes !in 0..120) message = "提前时间应为 0-120 分钟"
                else if (sections.any { it == null }) message = "节次时间格式应为 HH:mm，且结束时间必须晚于开始时间"
                else if (schoolUrl.isNotBlank() && runCatching { Uri.parse(schoolUrl) }.getOrNull()?.let { it.scheme !in setOf("http", "https") || it.host.isNullOrBlank() } != false) message = "请输入完整的 http:// 或 https:// 官网地址"
                else vm.save(TermSettings(termId = state.termId, firstWeekMonday = date, totalWeeks = weeks, firstWeekOdd = odd, reminderMinutes = minutes, sectionTimes = sections.filterNotNull(), schoolUrl = schoolUrl))
            }, modifier = Modifier.fillMaxSize()) { Text("保存设置") }
            OutlinedButton(onClick = { navController.navigate(Routes.IMPORT) }, modifier = Modifier.fillMaxSize()) { Text("从官网导入课程") }
            if (Build.VERSION.SDK_INT >= 33) {
                val granted = ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
                Text("通知权限：${if (granted) "已开启" else "未开启"}")
                if (!granted) Button(onClick = { notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.fillMaxSize()) { Text("开启通知权限") }
            }
            if (Build.VERSION.SDK_INT >= 31) {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val allowed = alarmManager.canScheduleExactAlarms()
                Text("精确闹钟权限：${if (allowed) "已开启" else "未开启，提醒可能延迟"}")
                if (!allowed) Button(onClick = {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                }, modifier = Modifier.fillMaxSize()) { Text("开启精确闹钟权限") }
            }
            if (message.isNotBlank()) Text(message)
        }
    }
}

@Composable
private fun SettingsField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}
