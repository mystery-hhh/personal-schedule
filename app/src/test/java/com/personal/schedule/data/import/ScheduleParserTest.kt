package com.personal.schedule.data.import

import com.personal.schedule.data.settings.TermSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class ScheduleParserTest {
    @Test
    fun `parses common Chinese JSON course fields`() {
        val body = """{"rows":[{"kcmc":"高等数学","xm":"张老师","cdmc":"A101","xq":1,"djjc":"1-2","zcd":"1,2,3,5,6"}]}"""
        val capture = CaptureResult(responses = listOf(CapturedResponse(contentType = "application/json", body = body)))
        val result = ScheduleParser.parse(capture, TermSettings())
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
        val result = ScheduleParser.parse(CaptureResult(), TermSettings())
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
        val result = ScheduleParser.parse(CaptureResult(html = html), TermSettings())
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

    @Test
    fun `evening 11-12 imported course uses evening times without warning under default settings`() {
        val body = """{"rows":[{"kcmc":"大学音乐鉴赏","xm":"周老师","cdmc":"报告厅","xq":4,"djjc":"11-12","zcd":"1-8"}]}"""
        val settings = TermSettings()
        val result = ScheduleParser.parse(
            CaptureResult(responses = listOf(CapturedResponse(contentType = "application/json", body = body))),
            settings,
        )
        assertEquals(1, result.courses.size)
        assertTrue(result.warnings.isEmpty())
        val entity = ScheduleParser.toCourse(result.courses.single(), settings)
        assertEquals(LocalTime.of(19, 0), entity.startTime)
        assertEquals(LocalTime.of(20, 40), entity.endTime)
    }

    @Test
    fun `unconfigured sections warn during JSON and HTML import without blocking import`() {
        val settings = TermSettings()
        val jsonBody = """{"rows":[{"kcmc":"深夜实验","xm":"陈老师","cdmc":"实验楼","xq":5,"djjc":"13-14","zcd":"1-4"}]}"""
        val jsonResult = ScheduleParser.parse(
            CaptureResult(responses = listOf(CapturedResponse(contentType = "application/json", body = jsonBody))),
            settings,
        )
        assertTrue(jsonResult.complete)
        assertTrue(jsonResult.warnings.any { it.contains("13、14") })
        val entity = ScheduleParser.toCourse(jsonResult.courses.single(), settings)
        assertEquals(LocalTime.of(20, 50), entity.startTime)
        assertEquals(LocalTime.of(22, 30), entity.endTime)

        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr>
                <td>第13-14节</td>
                <td><div>晚间选修<br>林老师<br>1-6(周)[13-14节]<br>T-105</div></td>
                <td></td><td></td>
              </tr>
            </table>
        """.trimIndent()
        val htmlResult = ScheduleParser.parse(CaptureResult(html = html), settings)
        assertEquals(1, htmlResult.courses.size)
        assertTrue(htmlResult.complete)
        assertTrue(htmlResult.warnings.any { it.contains("13、14") })
    }

    @Test
    fun `parseWeeks scopes odd and even modifiers per segment`() {
        assertEquals(
            listOf(1, 3, 5, 7, 9, 10, 11, 12, 13, 14, 15, 16),
            ScheduleParser.parseWeeks("1-8(单),9-16"),
        )
        assertEquals(
            listOf(1, 3, 5, 7, 10, 12, 14, 16),
            ScheduleParser.parseWeeks("1-8(单),10-16(双)"),
        )
        assertEquals(
            listOf(1, 2, 3, 4, 6, 8),
            ScheduleParser.parseWeeks("1~4,6~8(双周)"),
        )
        assertEquals(
            listOf(1, 3, 5),
            ScheduleParser.parseWeeks("单周1-5"),
        )
    }

    @Test
    fun `html parser preserves spaces in course names`() {
        val html = """
            <table>
              <tr><th>节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr>
                <td>第1-2节</td>
                <td><div>Python 程序设计<br>王老师<br>1-16(周)[01-02节]<br>A101</div></td>
                <td><div>大学英语 III<br>刘芳<br>1-12(周)[01-02节]<br>T-302</div></td>
                <td><div>C++ 面向对象 程序设计<br>1-8(周)[01-02节]<br>301机房</div></td>
              </tr>
            </table>
        """.trimIndent()
        val result = ScheduleParser.parse(
            CaptureResult(html = html),
            TermSettings(),
        )
        assertEquals(3, result.courses.size)
        val python = result.courses.single { it.dayOfWeek == 1 }
        assertEquals("Python 程序设计", python.name)
        assertEquals("王老师", python.teacher)
        val english = result.courses.single { it.dayOfWeek == 2 }
        assertEquals("大学英语 III", english.name)
        assertEquals("刘芳", english.teacher)
        val cpp = result.courses.single { it.dayOfWeek == 3 }
        assertEquals("C++ 面向对象 程序设计", cpp.name)
        assertEquals("", cpp.teacher)
    }

    @Test
    fun `html parser tracks rowspan for leading period labels and multi-row courses`() {
        val html = """
            <table>
              <tr><th colspan="2">节次</th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr>
                <td rowspan="2">上午</td>
                <td>第1节</td>
                <td rowspan="2"><div>高等数学<br>张老师<br>1-16周<br>A101</div></td>
                <td></td>
                <td></td>
              </tr>
              <tr>
                <td>第2节</td>
                <td><div>大学英语<br>刘芳<br>1-12周<br>T-302</div></td>
                <td><div>线性代数<br>郭老师<br>2-10(双周)<br>B201</div></td>
              </tr>
            </table>
        """.trimIndent()
        val result = ScheduleParser.parse(
            CaptureResult(html = html),
            TermSettings(),
        )
        assertEquals(3, result.courses.size)

        val math = result.courses.single { it.name == "高等数学" }
        assertEquals(1, math.dayOfWeek)
        assertEquals(1, math.startSection)
        assertEquals(2, math.endSection)

        val english = result.courses.single { it.name == "大学英语" }
        assertEquals(2, english.dayOfWeek)
        assertEquals(2, english.startSection)
        assertEquals(2, english.endSection)

        val algebra = result.courses.single { it.name == "线性代数" }
        assertEquals(3, algebra.dayOfWeek)
        assertEquals(listOf(2, 4, 6, 8, 10), algebra.weeks)
    }

    @Test
    fun `html parser tracks rowspan from multi-row table header`() {
        val html = """
            <table>
              <tr><th rowspan="2">节次</th><th colspan="3">课程表</th></tr>
              <tr><th>星期一</th><th>星期二</th><th>星期三</th></tr>
              <tr>
                <td>第3-4节</td>
                <td></td>
                <td><div>数据结构<br>赵老师<br>1-16周<br>C305</div></td>
                <td></td>
              </tr>
            </table>
        """.trimIndent()
        val result = ScheduleParser.parse(
            CaptureResult(html = html),
            TermSettings(),
        )
        assertEquals(1, result.courses.size)
        val ds = result.courses.single()
        assertEquals("数据结构", ds.name)
        assertEquals(2, ds.dayOfWeek)
        assertEquals(3, ds.startSection)
        assertEquals(4, ds.endSection)
    }

    @Test
    fun `colorFor always selects deterministically from courseColorPalette`() {
        val sampleNames = listOf("高等数学", "大学英语", "Python 程序设计", "线性代数", "体育", "数据结构")
        sampleNames.forEach { name ->
            val color = ScheduleParser.colorFor(name)
            assertTrue(color in ScheduleParser.courseColorPalette)
            assertEquals(color, ScheduleParser.colorFor(name))
        }
    }
}
