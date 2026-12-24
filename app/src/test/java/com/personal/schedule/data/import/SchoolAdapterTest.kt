package com.personal.schedule.data.import

import com.personal.schedule.ui.imports.CourseLink
import com.personal.schedule.ui.imports.decodeCourseLinks
import com.personal.schedule.ui.imports.isAllowedImportNavigation
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolAdapterTest {
    @Test
    fun `registry selects jsxsd adapter only for jsxsd portals`() {
        assertSame(QiangzhiJsxsdAdapter, SchoolAdapterRegistry.forUrl("http://jw.example.edu.cn/jsxsd/xskb/xskb_list.do"))
        assertSame(GenericSchoolScheduleAdapter, SchoolAdapterRegistry.forUrl("https://jwxt.other.edu.cn/login"))
    }

    @Test
    fun `adapters resolve entry urls appropriately`() {
        assertEquals(
            "http://jw.example.edu.cn:8080/jsxsd/",
            QiangzhiJsxsdAdapter.resolveEntryUrl("http://jw.example.edu.cn:8080/jsxsd/framework/xsMain.jsp"),
        )
        assertEquals(
            "https://jwxt.other.edu.cn/custom/login",
            GenericSchoolScheduleAdapter.resolveEntryUrl("  https://jwxt.other.edu.cn/custom/login  "),
        )
    }

    @Test
    fun `generic capture script omits school-specific encodeInp shim`() {
        assertNull(GenericSchoolScheduleAdapter.compatScript("jwxt.other.edu.cn"))
        val genericScript = ScheduleCaptureScript.buildScript("jwxt.other.edu.cn")
        assertFalse(genericScript.contains("encodeInp"))
        assertFalse(genericScript.contains("window.login"))

        val jsxsdScript = ScheduleCaptureScript.buildScript(
            "jw.example.edu.cn",
            QiangzhiJsxsdAdapter.compatScript("jw.example.edu.cn"),
        )
        assertTrue(jsxsdScript.contains("encodeInp"))
        assertTrue(jsxsdScript.contains("__personalScheduleCaptureInstalled"))
    }

    @Test
    fun `import navigation gate blocks unexpected cleartext hosts and downgrades`() {
        assertTrue(isAllowedImportNavigation("https", "sso.other.edu.cn", "https", "jw.example.edu.cn"))
        assertFalse(isAllowedImportNavigation("http", "jw.example.edu.cn", "https", "jw.example.edu.cn"))
        assertTrue(isAllowedImportNavigation("http", "jw.example.edu.cn", "http", "jw.example.edu.cn"))
        assertFalse(isAllowedImportNavigation("http", "evil.example.com", "http", "jw.example.edu.cn"))
        assertFalse(isAllowedImportNavigation("file", "", "http", "jw.example.edu.cn"))
        assertFalse(isAllowedImportNavigation("javascript", "", "https", "jw.example.edu.cn"))
    }

    @Test
    fun `decodeCourseLinks unwraps WebView double-encoded JSON string and ignores invalid inputs`() {
        val rawArray = """[{"text":"我的课表","href":"http://jw.example.edu.cn/jsxsd/xskb/xskb_list.do"},{"text":"空链接","href":""}]"""
        val webViewEncoded = Json.encodeToString(rawArray)

        assertEquals(
            listOf(CourseLink("我的课表", "http://jw.example.edu.cn/jsxsd/xskb/xskb_list.do")),
            decodeCourseLinks(webViewEncoded),
        )
        assertEquals(
            listOf(CourseLink("我的课表", "http://jw.example.edu.cn/jsxsd/xskb/xskb_list.do")),
            decodeCourseLinks(rawArray),
        )
        assertTrue(decodeCourseLinks("null").isEmpty())
        assertTrue(decodeCourseLinks(null).isEmpty())
        assertTrue(decodeCourseLinks("\"[]\"").isEmpty())
        assertTrue(decodeCourseLinks("\"not-json\"").isEmpty())
    }
}
