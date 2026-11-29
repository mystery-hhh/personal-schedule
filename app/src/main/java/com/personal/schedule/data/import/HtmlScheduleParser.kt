package com.personal.schedule.data.import

import com.personal.schedule.data.settings.TermSettings
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

object HtmlScheduleParser {
    private val dayHeaderPattern = Regex("(?:星期|周)([一二三四五六日天])")
    private val rowSectionPattern = Regex("第?\\s*(\\d{1,2})(?:\\s*[-~至到]\\s*(\\d{1,2}))?\\s*节")
    private val weekSectionPattern = Regex(
        "((?:\\d{1,2}(?:\\s*[-~至]\\s*\\d{1,2})?\\s*[,，]?\\s*)+)(?:(?:\\(\\s*([单双]?)\\s*周\\s*\\)|周)(?:\\[\\s*(\\d{1,2})(?:\\s*[-~至]\\s*(\\d{1,2}))?\\s*节?\\s*\\])?|\\[\\s*(\\d{1,2})(?:\\s*[-~至]\\s*(\\d{1,2}))?\\s*节?\\s*\\])",
    )
    private val plainWeekPattern = Regex(
        "^\\s*(\\d{1,2}(?:\\s*[-~至]\\s*\\d{1,2})?(?:\\s*[,，]\\s*\\d{1,2}(?:\\s*[-~至]\\s*\\d{1,2})?)*)\\s*(?:\\(\\s*([单双]?)\\s*周\\s*\\)|周)?\\s*$",
    )
    private val separatorPattern = Regex("^[-—–=_*·\\s]+$")
    private val roomPattern = Regex(
        "^(?:[A-Za-z]-?\\d{2,4}|\\d{1,3}(?:-\\d{1,3}){1,2}(?:机房|楼|教室)?|[^\\s]{0,20}(?:楼|机房|教室|实验室))$",
    )

    fun parse(html: String, settings: TermSettings): ParseResult {
        val courses = mutableListOf<ParsedCourse>()
        val warnings = mutableListOf<String>()
        val document = Jsoup.parse(html)
        document.select("script,style,noscript").remove()
        document.select("table").forEach tableLoop@{ table ->
            val rows = table.select("tr")
            val headerIndex = rows.indexOfFirst { row ->
                row.select("th,td").count { dayFromHeader(it.text()) != null } >= 3
            }
            if (headerIndex < 0) return@tableLoop
            val dayColumns = buildDayColumns(rows[headerIndex])
            if (dayColumns.size < 3) return@tableLoop
            rows.drop(headerIndex + 1).forEach { row ->
                val cells = row.select("th,td")
                if (cells.isEmpty()) return@forEach
                val sectionMatch = rowSectionPattern.find(cells.first().text())
                val explicitRanges = cells.drop(1).flatMap { cell ->
                    weekSectionPattern.findAll(cell.text()).mapNotNull { match ->
                        val start = match.groupValues[3].toIntOrNull() ?: match.groupValues[5].toIntOrNull()
                        val end = match.groupValues[4].toIntOrNull() ?: match.groupValues[6].toIntOrNull()
                        if (start != null && end != null) start..end else null
                    }
                }
                val defaultRange = explicitRanges.minByOrNull { it.first }
                val rowStart = defaultRange?.first ?: sectionMatch?.groupValues?.get(1)?.toIntOrNull()
                val rowEnd = defaultRange?.last ?: sectionMatch?.groupValues?.get(2)?.toIntOrNull() ?: rowStart
                var column = 0
                cells.forEach { cell ->
                    val colspan = cell.attr("colspan").toIntOrNull()?.coerceIn(1, 7) ?: 1
                    val day = dayColumns[column]
                    if (day != null && colspan == 1) parseCourseCell(cell, day, rowStart, rowEnd, courses)
                    column += colspan
                }
            }
        }
        if (courses.isEmpty()) warnings += "未识别 HTML 课表，请提供脱敏页面样本以增加学校适配规则"
        return ParseResult(courses.distinctBy { it.sourceKey }, warnings)
    }

    private fun buildDayColumns(header: Element): Map<Int, Int> {
        val result = mutableMapOf<Int, Int>()
        var column = 0
        header.select("th,td").forEach { cell ->
            val colspan = cell.attr("colspan").toIntOrNull()?.coerceIn(1, 7) ?: 1
            dayFromHeader(cell.text())?.let { day ->
                repeat(colspan) { offset -> result[column + offset] = day }
            }
            column += colspan
        }
        return result
    }

    private fun dayFromHeader(value: String): Int? = when (dayHeaderPattern.find(value)?.groupValues?.get(1)) {
        "一" -> 1
        "二" -> 2
        "三" -> 3
        "四" -> 4
        "五" -> 5
        "六" -> 6
        "日", "天" -> 7
        else -> null
    }

    private fun parseCourseCell(
        cell: Element,
        day: Int,
        rowStart: Int?,
        rowEnd: Int?,
        courses: MutableList<ParsedCourse>,
    ) {
        val lines = extractLines(cell).toMutableList()
        var cursor = 0
        while (cursor < lines.size) {
            val weekIndex = (cursor until lines.size).firstOrNull { hasWeekSection(lines[it]) } ?: break
            val line = lines[weekIndex]
            val fullMatch = findWeekSection(line)
            val match = fullMatch ?: plainWeekPattern.matchEntire(line.trim())
            if (match == null) {
                cursor = weekIndex + 1
                continue
            }
            val prefix = fullMatch?.let { line.substring(0, it.range.first).trim() }.orEmpty()
            val suffix = fullMatch?.let { line.substring(it.range.last + 1).trim() }.orEmpty()
            val before = (lines.subList(cursor, weekIndex) + prefix).filter(::isMeaningful)
            if (before.isEmpty()) {
                cursor = weekIndex + 1
                continue
            }
            val (name, teacher) = extractNameAndTeacher(before)
            if (name.length < 2 || name.contains("星期") || name.contains("课程名称")) {
                cursor = weekIndex + 1
                continue
            }
            val weeksText = buildString {
                append(match.groupValues[1])
                if (match.groupValues[2].isNotBlank()) append(match.groupValues[2]).append("周")
            }
            val weeks = ScheduleParser.parseWeeks(weeksText)
            if (weeks.isNullOrEmpty()) {
                cursor = weekIndex + 1
                continue
            }
            val start = fullMatch?.groupValues?.get(3)?.toIntOrNull()
                ?: fullMatch?.groupValues?.get(5)?.toIntOrNull()
                ?: rowStart
            val end = fullMatch?.groupValues?.get(4)?.toIntOrNull()
                ?: fullMatch?.groupValues?.get(6)?.toIntOrNull()
                ?: rowEnd
                ?: start
            if (start == null || end == null || start !in 1..20 || end !in start..20) {
                cursor = weekIndex + 1
                continue
            }
            val suffixRoom = suffix.split(Regex("\\s+")).firstOrNull()?.takeIf(::looksLikeRoom)
            val nextParts = lines.getOrNull(weekIndex + 1)?.split(Regex("\\s+"))?.filter(String::isNotEmpty).orEmpty()
            val nextRoom = nextParts.firstOrNull()?.takeIf(::looksLikeRoom)
            val remainder = nextParts.drop(1).joinToString(" ").trim()
            val location = suffixRoom ?: nextRoom.orEmpty()
            courses += ParsedCourse(
                name = name,
                teacher = teacher,
                location = location,
                dayOfWeek = day,
                startSection = start,
                endSection = end,
                weeks = weeks,
                sourceKey = "$name|$teacher|$location|$day|$start|$end|${weeks.joinToString(",")}",
            )
            cursor = when {
                suffixRoom != null -> weekIndex + 1
                nextRoom != null && remainder.isNotBlank() -> {
                    lines[weekIndex + 1] = remainder
                    weekIndex + 1
                }
                nextRoom != null -> weekIndex + 2
                else -> weekIndex + 1
            }
        }
    }

    private fun extractNameAndTeacher(lines: List<String>): Pair<String, String> {
        val firstParts = lines.first().split(Regex("\\s+")).filter(String::isNotEmpty)
        val name = firstParts.firstOrNull().orEmpty()
        val teacher = lines.drop(1).firstOrNull { !looksLikeRoom(it) && !hasWeekSection(it) }?.trim()
            ?: firstParts.drop(1).firstOrNull().orEmpty()
        return name to teacher
    }

    private fun extractLines(cell: Element): List<String> {
        val html = cell.html()
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</(?:div|p|tr|li|span|td|th|h[1-6])>", RegexOption.IGNORE_CASE), "\n")
        val parsed = Jsoup.parse(html)
        parsed.select("script,style,noscript").remove()
        val text = parsed.body().wholeText().replace('\u00A0', ' ')
        return isolateWeekExpressions(text)
            .split(Regex("[\\r\\n|]+|-{4,}|—{4,}|_{4,}"))
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter(::isMeaningful)
    }

    private fun isolateWeekExpressions(text: String): String {
        val result = StringBuilder()
        var lastIndex = 0
        weekSectionPattern.findAll(text).forEach { match ->
            result.append(text, lastIndex, match.range.first)
            result.append('\n').append(match.value).append('\n')
            lastIndex = match.range.last + 1
        }
        result.append(text.substring(lastIndex))
        return result.toString()
    }

    private fun findWeekSection(line: String): MatchResult? = weekSectionPattern.find(line)

    private fun hasWeekSection(line: String): Boolean = findWeekSection(line) != null || plainWeekPattern.matches(line)

    private fun looksLikeRoom(value: String): Boolean {
        val text = value.trim()
        return text.length in 2..40 && !text.contains('周') && roomPattern.matches(text)
    }

    private fun isMeaningful(value: String): Boolean = value.isNotBlank() && !separatorPattern.matches(value)
}
