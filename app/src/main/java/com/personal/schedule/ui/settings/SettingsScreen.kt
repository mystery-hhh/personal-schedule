package com.personal.schedule.ui.settings

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.personal.schedule.ScheduleApplication
import com.personal.schedule.data.settings.SectionTime
import com.personal.schedule.data.settings.TermSettings
import com.personal.schedule.data.settings.suggestNextSectionTime
import com.personal.schedule.domain.TermCalculator
import com.personal.schedule.ui.navigation.LocalNavController
import com.personal.schedule.ui.navigation.Routes
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

private data class SectionTimeInput(
    val section: Int,
    val start: String,
    val end: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val application = context.applicationContext as ScheduleApplication
    val vm: SettingsViewModel = viewModel(factory = viewModelFactory { initializer { SettingsViewModel(application.container) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    var termName by remember(state) { mutableStateOf(state.termName) }
    var firstDate by remember(state) { mutableStateOf(state.firstWeekMonday.toString()) }
    var totalWeeks by remember(state) { mutableStateOf(state.totalWeeks.toString()) }
    var reminderMinutes by remember(state) { mutableStateOf(state.reminderMinutes.toString()) }
    var schoolUrl by remember(state) { mutableStateOf(state.schoolUrl) }
    var showNewTermDialog by remember { mutableStateOf(false) }
    var sectionInputs by remember(state) {
        mutableStateOf(
            state.sectionTimes.sortedBy { it.section }.map {
                SectionTimeInput(it.section, it.start.toString(), it.end.toString())
            },
        )
    }
    var message by remember { mutableStateOf("") }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> message = if (granted) "通知权限已开启" else "通知权限未开启，无法显示提醒" }
    LaunchedEffect(saved) { if (saved > 0) message = "设置已保存" }
    val currentWeek = TermCalculator.weekForDate(LocalDate.now(), state)

    Scaffold(topBar = { TopAppBar(title = { Text("设置") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("当前学期", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                state.terms.forEach { profile ->
                    FilterChip(
                        selected = profile.id == state.termId,
                        onClick = {
                            if (profile.id != state.termId) {
                                vm.switchTerm(profile.id)
                                message = "已切换到「${profile.name}」"
                            }
                        },
                        label = { Text(profile.name) },
                    )
                }
                AssistChip(
                    onClick = { showNewTermDialog = true },
                    label = { Text("+ 新建学期") },
                )
            }
            Text(
                if (currentWeek in 1..state.totalWeeks) "今天：${LocalDate.now()} · 第 $currentWeek 周"
                else "今天：${LocalDate.now()} · 当前不在教学周内",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!state.termConfigured) {
                Text(
                    "尚未保存开学日期，请核对下方「第一周周一」并点击保存设置",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            SettingsField("当前学期名称", termName) { termName = it }
            SettingsField("第一周周一（yyyy-MM-dd）", firstDate) { firstDate = it }
            SettingsField("总周数", totalWeeks) { totalWeeks = it }
            SettingsField("提前提醒分钟数", reminderMinutes) { reminderMinutes = it }
            SettingsField("学校教务系统网址", schoolUrl) { schoolUrl = it }
            Text("节次时间（共 ${sectionInputs.size} 节）", style = MaterialTheme.typography.titleSmall)
            sectionInputs.forEachIndexed { index, item ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${item.section}节", modifier = Modifier.width(42.dp))
                    OutlinedTextField(
                        value = item.start,
                        onValueChange = { updated ->
                            sectionInputs = sectionInputs.toMutableList().also {
                                it[index] = item.copy(start = updated)
                            }
                        },
                        label = { Text("开始") }, singleLine = true, modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = item.end,
                        onValueChange = { updated ->
                            sectionInputs = sectionInputs.toMutableList().also {
                                it[index] = item.copy(end = updated)
                            }
                        },
                        label = { Text("结束") }, singleLine = true, modifier = Modifier.weight(1f),
                    )
                }
            }
            val nextSectionNumber = (sectionInputs.maxOfOrNull { it.section } ?: 0) + 1
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val validExisting = sectionInputs.mapNotNull { input ->
                            val start = runCatching { LocalTime.parse(input.start.trim()) }.getOrNull()
                            val end = runCatching { LocalTime.parse(input.end.trim()) }.getOrNull()
                            if (start != null && end != null && end.isAfter(start)) {
                                SectionTime(input.section, start, end)
                            } else {
                                null
                            }
                        }
                        val suggestion = suggestNextSectionTime(validExisting, nextSectionNumber)
                        if (suggestion != null) {
                            sectionInputs = sectionInputs + SectionTimeInput(
                                section = suggestion.section,
                                start = suggestion.start.toString(),
                                end = suggestion.end.toString(),
                            )
                        }
                    },
                    enabled = nextSectionNumber <= TermSettings.MAX_SECTIONS,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (nextSectionNumber <= TermSettings.MAX_SECTIONS) "添加第 $nextSectionNumber 节" else "已达节次上限")
                }
                OutlinedButton(
                    onClick = {
                        if (sectionInputs.size > 1) {
                            sectionInputs = sectionInputs.dropLast(1)
                        }
                    },
                    enabled = sectionInputs.size > 1,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("删除第 ${sectionInputs.lastOrNull()?.section ?: 1} 节")
                }
            }
            Button(
                onClick = {
                    val date = runCatching { LocalDate.parse(firstDate) }.getOrNull()
                    val weeks = totalWeeks.toIntOrNull()
                    val minutes = reminderMinutes.toIntOrNull()
                    val sections = sectionInputs.map { item ->
                        val start = runCatching { LocalTime.parse(item.start.trim()) }.getOrNull()
                        val end = runCatching { LocalTime.parse(item.end.trim()) }.getOrNull()
                        if (start == null || end == null || !end.isAfter(start)) null
                        else SectionTime(item.section, start, end)
                    }
                    val validationError = when {
                        termName.isBlank() -> "请输入学期名称"
                        date == null || date.dayOfWeek.value != 1 -> "开学日期必须是周一"
                        weeks == null || weeks !in 1..30 -> "总周数应为 1-30"
                        minutes == null || minutes !in 0..120 -> "提前时间应为 0-120 分钟"
                        sections.isEmpty() || sections.any { it == null } -> "节次时间格式应为 HH:mm，且结束时间必须晚于开始时间"
                        !isValidSchoolUrl(schoolUrl) -> "请输入完整的 http:// 或 https:// 官网地址"
                        else -> null
                    }
                    if (validationError != null) {
                        message = validationError
                    } else {
                        vm.save(
                            TermSettings(
                                termId = state.termId,
                                termName = termName.trim(),
                                firstWeekMonday = date!!,
                                totalWeeks = weeks!!,
                                reminderMinutes = minutes!!,
                                sectionTimes = sections.filterNotNull(),
                                schoolUrl = schoolUrl,
                                terms = state.terms,
                            ),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("保存设置") }
            OutlinedButton(onClick = { navController.navigate(Routes.IMPORT) }, modifier = Modifier.fillMaxWidth()) { Text("从官网导入课程") }
            if (Build.VERSION.SDK_INT >= 33) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                Text("通知权限：${if (granted) "已开启" else "未开启"}")
                if (!granted) {
                    Button(
                        onClick = { notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("开启通知权限") }
                }
            }
            if (Build.VERSION.SDK_INT >= 31) {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val allowed = alarmManager.canScheduleExactAlarms()
                Text("精确闹钟权限：${if (allowed) "已开启" else "未开启，提醒可能延迟"}")
                if (!allowed) {
                    Button(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("开启精确闹钟权限") }
                }
            }
            if (Build.VERSION.SDK_INT >= 34) {
                val notificationManager = context.getSystemService(NotificationManager::class.java)
                val allowed = notificationManager?.canUseFullScreenIntent() == true
                Text("锁屏弹窗权限：${if (allowed) "已开启" else "未开启，锁屏时仅显示横幅通知"}")
                if (!allowed) {
                    Button(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("开启锁屏弹窗权限") }
                }
            }
            if (message.isNotBlank()) Text(message)
        }
    }

    if (showNewTermDialog) {
        NewTermDialog(
            onDismiss = { showNewTermDialog = false },
            onCreate = { name, firstMonday, weeks ->
                vm.createTerm(name, firstMonday, weeks)
                showNewTermDialog = false
                message = "已创建并切换到「$name」"
            },
        )
    }
}

@Composable
private fun NewTermDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, firstWeekMonday: LocalDate, totalWeeks: Int) -> Unit,
) {
    val defaultMonday = remember {
        LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
    }
    var name by remember { mutableStateOf("") }
    var firstDate by remember { mutableStateOf(defaultMonday) }
    var totalWeeks by remember { mutableStateOf("20") }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建学期") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsField("学期名称（如 2026 秋季）", name) { name = it }
                SettingsField("第一周周一（yyyy-MM-dd）", firstDate) { firstDate = it }
                SettingsField("总周数（1-30）", totalWeeks) { totalWeeks = it }
                if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmedName = name.trim()
                    val date = runCatching { LocalDate.parse(firstDate.trim()) }.getOrNull()
                    val weeks = totalWeeks.toIntOrNull()
                    error = when {
                        trimmedName.isEmpty() -> "请输入学期名称"
                        date == null || date.dayOfWeek.value != 1 -> "开学日期必须是周一"
                        weeks == null || weeks !in 1..30 -> "总周数应为 1-30"
                        else -> ""
                    }
                    if (error.isEmpty()) {
                        onCreate(trimmedName, date!!, weeks!!)
                    }
                },
            ) { Text("创建并切换") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun isValidSchoolUrl(url: String): Boolean {
    if (url.isBlank()) return true
    val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return false
    return parsed.scheme in setOf("http", "https") && !parsed.host.isNullOrBlank()
}

@Composable
private fun SettingsField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}
