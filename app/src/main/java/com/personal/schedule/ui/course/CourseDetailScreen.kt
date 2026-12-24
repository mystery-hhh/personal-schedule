package com.personal.schedule.ui.course

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.currentBackStackEntryAsState
import com.personal.schedule.ScheduleApplication
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.import.ScheduleParser
import com.personal.schedule.ui.LoadingScreen
import com.personal.schedule.ui.MessageScreen
import com.personal.schedule.ui.navigation.LocalNavController
import kotlinx.coroutines.launch
import java.time.LocalTime

private data class CourseForm(
    val name: String,
    val teacher: String,
    val location: String,
    val day: String,
    val startSection: String,
    val endSection: String,
    val startTime: String,
    val endTime: String,
    val weeks: String,
    val color: Int,
    val reminderEnabled: Boolean,
) {
    companion object {
        fun from(course: Course) = CourseForm(
            name = course.name,
            teacher = course.teacher,
            location = course.location,
            day = course.dayOfWeek.toString(),
            startSection = course.startSection.toString(),
            endSection = course.endSection.toString(),
            startTime = course.startTime.toString(),
            endTime = course.endTime.toString(),
            weeks = course.weeks,
            color = course.color,
            reminderEnabled = course.reminderEnabled,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailScreen() {
    val context = LocalContext.current
    val application = context.applicationContext as ScheduleApplication
    val navController = LocalNavController.current
    val entry by navController.currentBackStackEntryAsState()
    val id = entry?.arguments?.getLong("courseId") ?: 0L
    val vm: CourseDetailViewModel = viewModel(key = "course-$id", factory = viewModelFactory { initializer { CourseDetailViewModel(application.container, id) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var form by remember(id) { mutableStateOf<CourseForm?>(null) }

    LaunchedEffect(state.course) {
        if (form == null) state.course?.let { form = CourseForm.from(it) }
    }
    LaunchedEffect(state.saved) { if (state.saved) navController.popBackStack() }
    LaunchedEffect(state.error) { state.error?.let { snackbar.showSnackbar(it) } }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.save()
        if (!granted) scope.launch { snackbar.showSnackbar("课程已保存，但未开启通知权限，不会显示课前提醒") }
    }

    fun applyForm(): Boolean {
        val value = form ?: return false
        val day = value.day.toIntOrNull()
        val startSection = value.startSection.toIntOrNull()
        val endSection = value.endSection.toIntOrNull()
        val start = runCatching { LocalTime.parse(value.startTime) }.getOrNull()
        val end = runCatching { LocalTime.parse(value.endTime) }.getOrNull()
        val weeks = ScheduleParser.parseWeeks(value.weeks)
        val error = when {
            value.name.isBlank() -> "请输入课程名"
            day == null || day !in 1..7 -> "星期应为 1-7"
            startSection == null || endSection == null || startSection !in 1..20 || endSection !in startSection..20 -> "请检查节次范围"
            start == null || end == null -> "时间格式应为 HH:mm"
            !end.isAfter(start) -> "结束时间必须晚于开始时间"
            weeks == null -> "周次格式应为 1,2,3 或 1-20"
            else -> null
        }
        if (error != null) {
            scope.launch { snackbar.showSnackbar(error) }
            return false
        }
        vm.update { course ->
            course.copy(
                name = value.name.trim(),
                teacher = value.teacher.trim(),
                location = value.location.trim(),
                dayOfWeek = day!!,
                startSection = startSection!!,
                endSection = endSection!!,
                startTime = start!!,
                endTime = end!!,
                weeks = weeks!!.joinToString(","),
                color = value.color,
                reminderEnabled = value.reminderEnabled,
            )
        }
        return true
    }

    fun requestSave() {
        if (!applyForm()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.save()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (id == 0L) "添加课程" else "课程详情") },
                navigationIcon = { IconButton(onClick = navController::popBackStack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") } },
                actions = { if (id != 0L) IconButton(onClick = vm::delete) { Icon(Icons.Filled.Delete, "删除") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val course = state.course
        val value = form
        when {
            state.loading -> LoadingScreen()
            course == null -> MessageScreen(state.error ?: "课程不存在")
            value == null -> LoadingScreen()
            else -> Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Field("课程名", value.name) { form = value.copy(name = it) }
                Field("教师", value.teacher) { form = value.copy(teacher = it) }
                Field("教室", value.location) { form = value.copy(location = it) }
                Field("星期（1-7）", value.day) { form = value.copy(day = it) }
                Field("开始节次", value.startSection) { form = value.copy(startSection = it) }
                Field("结束节次", value.endSection) { form = value.copy(endSection = it) }
                Field("开始时间（HH:mm）", value.startTime) { form = value.copy(startTime = it) }
                Field("结束时间（HH:mm）", value.endTime) { form = value.copy(endTime = it) }
                Field("周次（如 1,2,3 或 1-20）", value.weeks) { form = value.copy(weeks = it) }
                CourseColorPicker(
                    selectedColor = value.color,
                    onSelect = { form = value.copy(color = it) },
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("课前提醒", modifier = Modifier.weight(1f))
                    Switch(value.reminderEnabled, onCheckedChange = { form = value.copy(reminderEnabled = it) })
                }
                Button(onClick = ::requestSave, modifier = Modifier.fillMaxWidth()) { Text("保存") }
                if (id != 0L) OutlinedButton(onClick = vm::delete, modifier = Modifier.fillMaxWidth()) { Text("删除课程") }
            }
        }
    }
}

@Composable
private fun CourseColorPicker(selectedColor: Int, onSelect: (Int) -> Unit) {
    val options = remember(selectedColor) {
        if (selectedColor in ScheduleParser.courseColorPalette) {
            ScheduleParser.courseColorPalette
        } else {
            listOf(selectedColor) + ScheduleParser.courseColorPalette
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("课程颜色", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            options.forEach { colorInt ->
                val selected = colorInt == selectedColor
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(colorInt))
                        .then(
                            if (selected) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelect(colorInt) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "已选颜色",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}
