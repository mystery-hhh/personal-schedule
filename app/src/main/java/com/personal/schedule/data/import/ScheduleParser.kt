package com.personal.schedule.data.import

import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.settings.TermSettings
import com.personal.schedule.data.settings.sectionTimesFor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object ScheduleParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val nameKeys = listOf("kcmc", "courseName", "course_name", "name", "kcm")
    private val teacherKeys = listOf("xm", "teacher", "teacherName", "teacher_name", "jsxm", "skjs")
    private val locationKeys = listOf("cdmc", "classroom", "classRoom", "location", "jsmc", "skcd")
    private val dayKeys = listOf("xq", "xqj", "dayOfWeek", "day_of_week", "weekDay", "weekday")
    private val startSectionKeys = listOf("djjc", "startSection", "start_section", "ksjc", "jc")
    private val endSectionKeys = listOf("djjc", "endSection", "end_section", "jsjc")
    private val weekKeys = listOf("zcd", "weeks", "week", "weekNumbers", "week_numbers", "zc")

    fun parse(result: CaptureResult, settings: TermSettings): ParseResult {
        val warnings = mutableListOf<String>()
        val objects = result.responses.flatMap { response ->
            runCatching { json.parseToJsonElement(response.body) }.getOrNull()?.let { findCourseObjects(it) }.orEmpty()
        }
        val parsed = objects.mapNotNull(::parseObject)
        val unique = parsed.distinctBy { it.sourceKey }
        if (unique.isNotEmpty()) {
            if (parsed.size > unique.size) warnings += "已合并 ${parsed.size - unique.size} 条重复课程"
            if (parsed.size < objects.size) warnings += "有 ${objects.size - parsed.size} 条 JSON 记录无法识别，已禁止覆盖导入"
            missingSectionWarning(unique, settings)?.let { warnings += it }
            return ParseResult(unique, warnings, complete = parsed.size == objects.size)
        }
        if (result.html.isNotBlank()) {
            val html = HtmlScheduleParser.parse(result.html)
            if (html.courses.isNotEmpty()) {
                val htmlWarnings = html.warnings + listOfNotNull(missingSectionWarning(html.courses, settings))
                return html.copy(warnings = htmlWarnings)
            }
            warnings += "JSON 中未识别课程，HTML 也未找到可确认的课程行"
        } else {
            warnings += "没有捕获到 JSON 响应，且页面 HTML 为空"
        }
        return ParseResult(emptyList(), warnings)
    }

    private fun findCourseObjects(element: kotlinx.serialization.json.JsonElement): List<JsonObject> {
        if (element is JsonObject) {
            val direct = if (containsAny(element, nameKeys) && containsAny(element, dayKeys)) listOf(element) else emptyList()
            val nested = element.values.flatMap { findCourseObjects(it) }
            return direct + nested
        }
        if (element is JsonArray) return element.flatMap { findCourseObjects(it) }
        return emptyList()
    }

    private fun parseObject(obj: JsonObject): ParsedCourse? {
        val name = text(obj, nameKeys) ?: return null
        val day = number(obj, dayKeys)?.toInt() ?: chineseDay(text(obj, dayKeys)) ?: return null
        if (day !in 1..7) return null
        val sectionText = text(obj, startSectionKeys)
        val start = number(obj, startSectionKeys)?.toInt() ?: sectionText?.let(::firstInt)
        val end = number(obj, endSectionKeys)?.toInt() ?: sectionText?.let(::lastInt) ?: start
        if (start == null || start !in 1..20 || end == null || end !in start..20) return null
        val weeks = parseWeeks(text(obj, weekKeys)) ?: return null
        val teacher = text(obj, teacherKeys).orEmpty()
        val location = text(obj, locationKeys).orEmpty()
        return ParsedCourse(
            name = name,
            teacher = teacher,
            location = location,
            dayOfWeek = day,
            startSection = start,
            endSection = end,
            weeks = weeks,
            sourceKey = listOf(name, teacher, location, day, start, end, weeks.joinToString(",")).joinToString("|"),
        )
    }

    fun toCourse(parsed: ParsedCourse, settings: TermSettings): Course {
        val (startTime, endTime) = sectionTimesFor(parsed.startSection, parsed.endSection, settings)
        return Course(
            name = parsed.name,
            teacher = parsed.teacher,
            location = parsed.location,
            dayOfWeek = parsed.dayOfWeek,
            startSection = parsed.startSection,
            endSection = parsed.endSection,
            startTime = startTime,
            endTime = endTime,
            weeks = parsed.weeks.joinToString(","),
            color = colorFor(parsed.name),
            termId = settings.termId,
            sourceKey = parsed.sourceKey,
            isManual = false,
        )
    }

    private fun missingSectionWarning(courses: List<ParsedCourse>, settings: TermSettings): String? {
        val configured = settings.sectionTimes.map { it.section }.toSet()
        val missing = courses
            .flatMap { listOf(it.startSection, it.endSection) }
            .filter { it !in configured }
            .distinct()
            .sorted()
        if (missing.isEmpty()) return null
        return "第 ${missing.joinToString("、")} 节尚未配置上课时间，已按默认时间推算，请前往「设置」补充节次时间"
    }

    fun parseWeeks(value: String?): List<Int>? {
        if (value.isNullOrBlank()) return null
        val normalized = value
            .replace("－", "-")
            .replace("—", "-")
            .replace("～", "-")
            .replace("~", "-")
            .replace("至", "-")
            .replace("周", "")
            .replace("第", "")
            .replace("，", ",")
            .replace("、", ",")
            .replace("；", ",")
            .replace(";", ",")
            .replace(" ", "")
        val weeks = mutableSetOf<Int>()
        val rangePattern = Regex("(\\d+(?:-\\d+)?)")
        val taggedRangePattern = Regex("(\\d+(?:-\\d+)?)([^\\d]*)")
        normalized.split(',').filter(String::isNotEmpty).forEach { segment ->
            val ranges = rangePattern.findAll(segment).toList()
            if (ranges.size <= 1) {
                val rangeText = ranges.firstOrNull()?.value ?: return@forEach
                addWeekRange(weeks, rangeText, odd = segment.contains("单"), even = segment.contains("双"))
            } else {
                taggedRangePattern.findAll(segment).forEach { match ->
                    val rangeText = match.groupValues[1]
                    val suffix = match.groupValues[2]
                    addWeekRange(weeks, rangeText, odd = suffix.contains("单"), even = suffix.contains("双"))
                }
            }
        }
        return weeks.sorted().takeIf { it.isNotEmpty() }
    }

    private fun addWeekRange(target: MutableSet<Int>, rangeText: String, odd: Boolean, even: Boolean) {
        val parts = rangeText.split('-').mapNotNull(String::toIntOrNull)
        if (parts.isEmpty()) return
        val start = parts[0]
        val end = parts.getOrElse(1) { start }
        if (start in 1..30 && end in start..30) {
            (start..end)
                .filter { (!odd || it % 2 == 1) && (!even || it % 2 == 0) }
                .forEach(target::add)
        }
    }

    private fun firstInt(value: String) = Regex("\\d+").find(value)?.value?.toIntOrNull()
    private fun lastInt(value: String) = Regex("\\d+").findAll(value).lastOrNull()?.value?.toIntOrNull()

    private fun chineseDay(value: String?): Int? = when (value?.trim()) {
        "一", "周一", "星期一", "1" -> 1
        "二", "周二", "星期二", "2" -> 2
        "三", "周三", "星期三", "3" -> 3
        "四", "周四", "星期四", "4" -> 4
        "五", "周五", "星期五", "5" -> 5
        "六", "周六", "星期六", "6" -> 6
        "日", "天", "周日", "星期日", "7" -> 7
        else -> null
    }

    private fun containsAny(obj: JsonObject, keys: List<String>) = obj.keys.any { key -> keys.any { it.equals(key, true) } }
    private fun text(obj: JsonObject, keys: List<String>): String? {
        for (key in keys) {
            val entry = obj.entries.firstOrNull { it.key.equals(key, true) } ?: continue
            val primitive = entry.value as? JsonPrimitive ?: continue
            val value = primitive.content.trim()
            if (value.isNotEmpty() && value != "null") return value
        }
        return null
    }
    private fun number(obj: JsonObject, keys: List<String>): Int? = text(obj, keys)?.toIntOrNull()
    val courseColorPalette = listOf(
        0xFF5B6FA8.toInt(),
        0xFF8B5F8D.toInt(),
        0xFF3F7D73.toInt(),
        0xFFB06A4F.toInt(),
        0xFF6D7B46.toInt(),
        0xFF54758F.toInt(),
    )

    fun colorFor(value: String): Int =
        courseColorPalette[(value.hashCode() and Int.MAX_VALUE) % courseColorPalette.size]
}
