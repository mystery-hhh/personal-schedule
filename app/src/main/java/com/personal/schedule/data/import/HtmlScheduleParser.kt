package com.personal.schedule.data.import

import com.personal.schedule.data.settings.TermSettings
import org.jsoup.Jsoup

object HtmlScheduleParser {
    fun parse(html: String, settings: TermSettings): ParseResult {
        val courses = mutableListOf<ParsedCourse>()
        val warnings = mutableListOf<String>()
        val document = Jsoup.parse(html)
        document.select("script,style,noscript").remove()
        document.select("table").forEach tableLoop@{ table ->
            val rows = table.select("tr")
            if (rows.size < 2) return@tableLoop
            var currentDay = 0
            var currentSection = 0
            rows.forEachIndexed { index, row ->
                val cells = row.select("th,td").map { it.text().trim() }
                if (cells.isEmpty()) return@forEachIndexed
                cells.forEachIndexed { column, cell ->
                    ScheduleParser.chineseDayPublic(cell)?.let { currentDay = it }
                    val sections = Regex("\\d+(?:[-~至]\\d+)?").findAll(cell).map { it.value }.toList()
                    if (column == 0 && sections.isNotEmpty()) {
                        currentSection = sections.first().toInt()
                    }
                }
                if (currentDay == 0 || currentSection == 0 || index == 0) return@forEachIndexed
                val content = cells.drop(1).joinToString(" ").trim()
                if (content.isBlank() || content.contains("课程名称") || content.contains("星期")) return@forEachIndexed
                val lines = content.split(Regex("\\s{2,}|;；|\\n")).map(String::trim).filter(String::isNotEmpty)
                lines.forEach { line ->
                    val parts = line.split(Regex("\\s+")).filter(String::isNotEmpty)
                    val name = parts.firstOrNull() ?: return@forEach
                    if (name.length < 2) return@forEach
                    val weeks = ScheduleParser.parseWeeks(line) ?: return@forEach
                    val teacher = parts.firstOrNull { it.contains("老师") || it.contains("教师") }.orEmpty()
                    val location = parts.firstOrNull { Regex("[A-Za-z]?\\d{3,}|楼|教室").containsMatchIn(it) }.orEmpty()
                    val sectionMatch = Regex("\\d+[-~至]\\d+").find(line)?.value
                    val start = sectionMatch?.substringBefore('-')?.substringBefore('~')?.substringBefore('至')?.toIntOrNull() ?: currentSection
                    val end = sectionMatch?.let { Regex("\\d+$").find(it)?.value?.toIntOrNull() } ?: start
                    if (start !in 1..20 || end !in start..20) return@forEach
                    courses += ParsedCourse(
                        name = name,
                        teacher = teacher,
                        location = location,
                        dayOfWeek = currentDay,
                        startSection = start,
                        endSection = end,
                        weeks = weeks,
                        sourceKey = "$name|$teacher|$location|$currentDay|$start|$end|${weeks.joinToString(",")}",
                    )
                }
                currentSection += 1
            }
        }
        if (courses.isEmpty()) warnings += "未识别 HTML 课表，请提供脱敏页面样本以增加学校适配规则"
        return ParseResult(courses.distinctBy { it.sourceKey }, warnings)
    }
}
