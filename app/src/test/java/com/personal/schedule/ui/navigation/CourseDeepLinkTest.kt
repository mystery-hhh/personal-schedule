package com.personal.schedule.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CourseDeepLinkTest {
    @Test
    fun `parses valid course deep link uris and rejects invalid or non-positive ids`() {
        assertEquals(42L, parseCourseDeepLinkId(Routes.courseDeepLinkUri(42L)))
        assertEquals(7L, parseCourseDeepLinkId("personal-schedule://course/7/"))
        assertNull(parseCourseDeepLinkId("personal-schedule://course/0"))
        assertNull(parseCourseDeepLinkId("personal-schedule://course/-3"))
        assertNull(parseCourseDeepLinkId("personal-schedule://course/abc"))
        assertNull(parseCourseDeepLinkId("personal-schedule://course/12/extra"))
        assertNull(parseCourseDeepLinkId("https://example.com/course/12"))
        assertNull(parseCourseDeepLinkId(null))
    }
}
