package com.personal.schedule.data.import

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.serialization.json.Json

class ScheduleParserTest {
    @Test
    fun `parses common Chinese JSON course fields`() {
        val body = """{"rows":[{"kcmc":"高等数学","xm":"张老师","cdmc":"A101","xq":1,"djjc":"1-2","zcd":"1,2,3,5,6"}]}"""
        val capture = CaptureResult(responses = listOf(CapturedResponse(contentType = "application/json", body = body)))
        val result = ScheduleParser.parse(capture, com.personal.schedule.data.settings.TermSettings())
        assertEquals(1, result.courses.size)
        val course = result.courses.single()
        assertEquals("高等数学", course.name)
        assertEquals(1, course.dayOfWeek)
        assertEquals(2, course.endSection)
        assertEquals(listOf(1, 2, 3, 5, 6), course.weeks)
    }

    @Test
    fun `expands odd and even week ranges`() {
        assertEquals(listOf(1, 3, 5), ScheduleParser.parseWeeks("1-5(单)"))
        assertEquals(listOf(2, 4, 6), ScheduleParser.parseWeeks("2-6双周"))
    }

    @Test
    fun `empty capture reports useful warning`() {
        val result = ScheduleParser.parse(CaptureResult(), com.personal.schedule.data.settings.TermSettings())
        assertTrue(result.courses.isEmpty())
        assertTrue(result.warnings.isNotEmpty())
    }

    @Test
    fun `parses strong school weekly table with week and section ranges`() {
        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th><th>星期四</th><th>星期五</th><th>星期六</th><th>星期日</th></tr>
              <tr>
                <td>第一节<br>08:30-10:05</td>
                <td><div>大学英语A<br>刘芳<br>1-4,6,12(周)[01-02节]<br>T-302</div></td>
                <td></td>
                <td><div>大学物理B<br>李卫艳<br>1-3<br>T-304</div></td>
                <td></td><td></td><td></td><td></td>
              </tr>
              <tr>
                <td>第三节<br>14:30-16:05</td>
                <td></td>
                <td><span>WEB前端技术</span><span>李晓琳</span><span>1-3,5-9,13(周)[03-04节]</span><span>321-322机房</span></td>
                <td><span>线性代数A</span><span>郭梦瑶</span><span>1-4,6,12,14(周)[03-04节]</span><span>T-402</span></td>
                <td></td><td></td><td></td><td></td>
              </tr>
            </table>
        """.trimIndent()
        val result = ScheduleParser.parse(CaptureResult(html = html), com.personal.schedule.data.settings.TermSettings())
        assertEquals(4, result.courses.size)
        val english = result.courses.single { it.name == "大学英语A" }
        assertEquals(1, english.dayOfWeek)
        assertEquals(1, english.startSection)
        assertEquals(2, english.endSection)
        assertEquals("刘芳", english.teacher)
        assertEquals("T-302", english.location)
        assertEquals(listOf(1, 2, 3, 4, 6, 12), english.weeks)
        val web = result.courses.single { it.name == "WEB前端技术" }
        assertEquals(2, web.dayOfWeek)
        assertEquals("321-322机房", web.location)
    }
}
