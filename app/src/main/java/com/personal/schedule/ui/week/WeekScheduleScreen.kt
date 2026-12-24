package com.personal.schedule.ui.week

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.personal.schedule.ScheduleApplication
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.domain.TermCalculator
import com.personal.schedule.ui.MessageScreen
import com.personal.schedule.ui.navigation.LocalNavController
import com.personal.schedule.ui.navigation.Routes

private const val SECTION_AXIS_WIDTH_DP = 42f
private const val MIN_DAY_COLUMN_WIDTH_DP = 76f
private const val SECTION_ROW_HEIGHT_DP = 64f
private const val HEADER_HEIGHT_DP = 36f
private const val MIN_VISIBLE_SECTIONS = 10

internal data class PlacedWeekCourse(
    val course: Course,
    val startSection: Int,
    val endSection: Int,
    val laneIndex: Int,
    val laneCount: Int,
)

internal fun computeDayColumnWidthDp(containerWidthDp: Float): Float {
    val availableForDays = (containerWidthDp - SECTION_AXIS_WIDTH_DP).coerceAtLeast(0f)
    return (availableForDays / 7f).coerceAtLeast(MIN_DAY_COLUMN_WIDTH_DP)
}

internal fun computeWeekMaxSection(courses: List<Course>, configuredMaxSection: Int): Int = maxOf(
    courses.maxOfOrNull { it.endSection.coerceAtLeast(it.startSection) } ?: 0,
    configuredMaxSection,
    MIN_VISIBLE_SECTIONS,
)

internal fun layoutDayCourses(dayCourses: List<Course>): List<PlacedWeekCourse> {
    if (dayCourses.isEmpty()) return emptyList()
    data class IntervalCourse(val course: Course, val start: Int, val end: Int)

    val sorted = dayCourses
        .map { course ->
            val start = course.startSection.coerceAtLeast(1)
            val end = course.endSection.coerceAtLeast(start)
            IntervalCourse(course, start, end)
        }
        .sortedWith(compareBy<IntervalCourse>({ it.start }, { it.end }, { it.course.id }, { it.course.name }))

    val clusters = mutableListOf<MutableList<IntervalCourse>>()
    var currentCluster = mutableListOf<IntervalCourse>()
    var clusterMaxEnd = -1
    sorted.forEach { item ->
        if (currentCluster.isEmpty() || item.start <= clusterMaxEnd) {
            currentCluster.add(item)
            clusterMaxEnd = maxOf(clusterMaxEnd, item.end)
        } else {
            clusters.add(currentCluster)
            currentCluster = mutableListOf(item)
            clusterMaxEnd = item.end
        }
    }
    if (currentCluster.isNotEmpty()) clusters.add(currentCluster)

    val placed = mutableListOf<PlacedWeekCourse>()
    clusters.forEach { cluster ->
        val laneEnds = mutableListOf<Int>()
        val assignments = mutableListOf<Pair<IntervalCourse, Int>>()
        cluster.forEach { item ->
            val reusableLane = laneEnds.indexOfFirst { it < item.start }
            val lane = if (reusableLane >= 0) {
                laneEnds[reusableLane] = item.end
                reusableLane
            } else {
                laneEnds.add(item.end)
                laneEnds.lastIndex
            }
            assignments.add(item to lane)
        }
        val laneCount = laneEnds.size.coerceAtLeast(1)
        assignments.forEach { (item, lane) ->
            placed.add(
                PlacedWeekCourse(
                    course = item.course,
                    startSection = item.start,
                    endSection = item.end,
                    laneIndex = lane,
                    laneCount = laneCount,
                ),
            )
        }
    }
    return placed
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekScheduleScreen() {
    val context = LocalContext.current
    val application = context.applicationContext as ScheduleApplication
    val vm: WeekViewModel = viewModel(factory = viewModelFactory { initializer { WeekViewModel(application.container) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    Scaffold(topBar = {
        TopAppBar(
            title = {
                Text(state.termLabel?.let { "第 ${state.week} 周 · $it" } ?: "第 ${state.week} 周")
            },
            actions = {
            IconButton(onClick = { vm.selectedWeek.value = (state.week - 1).coerceAtLeast(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "上一周") }
            TextButton(onClick = { vm.selectedWeek.value = null }) { Text("本周") }
            IconButton(onClick = { vm.selectedWeek.value = (state.week + 1).coerceAtMost(state.settings.totalWeeks) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "下一周") }
        })
    }) { padding ->
        if (state.courses.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                MessageScreen("本周没有课程", "可在设置中调整周次或导入课表")
            }
        } else {
            val horizontalScroll = rememberScrollState()
            val verticalScroll = rememberScrollState()
            val dayNames = remember { listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日") }
            val configuredMaxSection = state.settings.sectionTimes.maxOfOrNull { it.section } ?: MIN_VISIBLE_SECTIONS
            val maxSection = remember(state.courses, configuredMaxSection) {
                computeWeekMaxSection(state.courses, configuredMaxSection)
            }
            val sectionStartTimes = remember(state.settings.sectionTimes) {
                state.settings.sectionTimes.associate { it.section to it.start.toString() }
            }
            val placedByDay = remember(state.courses) {
                (1..7).associateWith { day ->
                    layoutDayCourses(state.courses.filter { it.dayOfWeek == day })
                }
            }
            val isCurrentWeek = state.week == TermCalculator.weekForDate(state.today, state.settings)
            val todayDayOfWeek = state.today.dayOfWeek.value
            val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            val todayHighlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)

            BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                val sectionAxisWidth = SECTION_AXIS_WIDTH_DP.dp
                val dayColumnWidth = computeDayColumnWidthDp(maxWidth.value).dp
                val totalDaysWidth = dayColumnWidth * 7
                val rowHeight = SECTION_ROW_HEIGHT_DP.dp
                val totalGridHeight = rowHeight * maxSection

                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(HEADER_HEIGHT_DP.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Box(
                            Modifier.width(sectionAxisWidth).fillMaxHeight(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("节次", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .horizontalScroll(horizontalScroll),
                        ) {
                            dayNames.forEachIndexed { index, name ->
                                val selected = isCurrentWeek && index + 1 == todayDayOfWeek
                                Box(
                                    Modifier.width(dayColumnWidth).fillMaxHeight(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        name,
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(verticalScroll),
                    ) {
                        Box(
                            Modifier
                                .width(sectionAxisWidth)
                                .height(totalGridHeight)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            (1..maxSection).forEach { section ->
                                val y = rowHeight * (section - 1)
                                Column(
                                    Modifier
                                        .offset(y = y)
                                        .fillMaxWidth()
                                        .height(rowHeight),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text("$section", style = MaterialTheme.typography.labelSmall)
                                    sectionStartTimes[section]?.let { startText ->
                                        Text(
                                            startText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                if (section < maxSection) {
                                    Box(
                                        Modifier
                                            .offset(y = rowHeight * section)
                                            .fillMaxWidth()
                                            .height(0.5.dp)
                                            .background(gridLineColor),
                                    )
                                }
                            }
                        }

                        Box(
                            Modifier
                                .weight(1f)
                                .horizontalScroll(horizontalScroll),
                        ) {
                            Box(
                                Modifier
                                    .width(totalDaysWidth)
                                    .height(totalGridHeight),
                            ) {
                                if (isCurrentWeek && todayDayOfWeek in 1..7) {
                                    Box(
                                        Modifier
                                            .offset(x = dayColumnWidth * (todayDayOfWeek - 1))
                                            .width(dayColumnWidth)
                                            .height(totalGridHeight)
                                            .background(todayHighlightColor),
                                    )
                                }

                                (1 until maxSection).forEach { section ->
                                    Box(
                                        Modifier
                                            .offset(y = rowHeight * section)
                                            .width(totalDaysWidth)
                                            .height(0.5.dp)
                                            .background(gridLineColor),
                                    )
                                }
                                (1 until 7).forEach { day ->
                                    Box(
                                        Modifier
                                            .offset(x = dayColumnWidth * day)
                                            .width(0.5.dp)
                                            .height(totalGridHeight)
                                            .background(gridLineColor),
                                    )
                                }

                                (1..7).forEach { day ->
                                    val dayX = dayColumnWidth * (day - 1)
                                    placedByDay[day].orEmpty().forEach { placed ->
                                        val laneWidth = dayColumnWidth / placed.laneCount
                                        val blockX = dayX + laneWidth * placed.laneIndex
                                        val blockY = rowHeight * (placed.startSection - 1)
                                        val blockHeight = rowHeight * (placed.endSection - placed.startSection + 1)
                                        Box(
                                            Modifier
                                                .offset(x = blockX, y = blockY)
                                                .width(laneWidth)
                                                .height(blockHeight)
                                                .padding(2.dp),
                                        ) {
                                            WeekCourseCell(placed.course) {
                                                navController.navigate(Routes.detail(placed.course.id))
                                            }
                                        }
                                    }
                                }
                            }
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
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(6.dp))
            .background(Color(course.color))
            .clickable(onClick = onClick)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            course.name,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (course.location.isNotBlank()) {
            Text(
                course.location,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            "${course.startTime}-${course.endTime}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
