package com.personal.schedule.data.import

import com.personal.schedule.data.CourseRepository
import com.personal.schedule.data.db.dao.CourseDao
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.settings.TermSettings
import com.personal.schedule.data.settings.belongsToTerm
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class ScheduleImportRepositoryTest {
    private val settings = TermSettings(termId = "2026-spring")

    private fun parsed(name: String, day: Int = 1, start: Int = 1, end: Int = 2, location: String = "A101") =
        ParsedCourse(
            name = name,
            teacher = "张老师",
            location = location,
            dayOfWeek = day,
            startSection = start,
            endSection = end,
            weeks = listOf(1, 2, 3),
            sourceKey = "$name|张老师|$location|$day|$start|$end|1,2,3",
        )

    @Test
    fun `re-import updates existing imported rows in place, removes dropped rows, and preserves manual edits`() = runTest {
        val dao = FakeImportCourseDao()
        val courseRepository = CourseRepository(dao)
        val importRepository = ScheduleImportRepository(courseRepository)

        // Standalone manual course created by user.
        courseRepository.save(
            Course(
                name = "自习打卡",
                teacher = "",
                location = "图书馆",
                dayOfWeek = 6,
                startSection = 3,
                endSection = 4,
                startTime = LocalTime.of(10, 0),
                endTime = LocalTime.of(11, 40),
                weeks = "1,2,3",
                color = 0,
                termId = settings.termId,
                sourceKey = null,
                isManual = true,
            ),
        )

        // First import: Math + English.
        val math = parsed("高等数学", day = 1, start = 1, end = 2)
        val english = parsed("大学英语", day = 2, start = 11, end = 12)
        assertEquals(2, importRepository.commit(listOf(math, english), settings))

        val initialAll = dao.getCoursesByTerm(settings.termId)
        val importedMath = initialAll.single { it.name == "高等数学" }
        val importedEnglish = initialAll.single { it.name == "大学英语" }
        assertFalse(importedMath.isManual)
        assertEquals(LocalTime.of(19, 0), importedEnglish.startTime)
        assertEquals(LocalTime.of(20, 40), importedEnglish.endTime)

        // User manually edits imported Math (same sourceKey, isManual becomes true).
        courseRepository.save(importedMath.copy(location = "新教室B202", isManual = true))

        // Second import: Math (unchanged on school site) + Physics (new), English dropped on school site.
        val physics = parsed("大学物理", day = 3, start = 3, end = 4)
        val committedCount = importRepository.commit(listOf(math, physics), settings)
        assertEquals(1, committedCount)

        val finalAll = dao.getCoursesByTerm(settings.termId)
        assertEquals(3, finalAll.size)

        // Standalone manual course is intact.
        assertTrue(finalAll.any { it.name == "自习打卡" && it.isManual })
        // User-edited imported Math kept its manual override and ID.
        val finalMath = finalAll.single { it.name == "高等数学" }
        assertEquals(importedMath.id, finalMath.id)
        assertEquals("新教室B202", finalMath.location)
        assertTrue(finalMath.isManual)
        // Dropped English was deleted.
        assertTrue(finalAll.none { it.name == "大学英语" })
        // New Physics was inserted.
        val finalPhysics = finalAll.single { it.name == "大学物理" }
        assertFalse(finalPhysics.isManual)
        assertEquals(LocalTime.of(10, 0), finalPhysics.startTime)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `commit rejects empty parsed course list`() = runTest {
        val importRepository = ScheduleImportRepository(CourseRepository(FakeImportCourseDao()))
        importRepository.commit(emptyList(), settings)
    }

    @Test
    fun `preview routes to adapter matched by settings url or redirected capture url`() {
        val customCourse = parsed("定制教务课程", day = 4, start = 5, end = 6)
        val customAdapter = object : SchoolScheduleAdapter {
            override fun parse(capture: CaptureResult, settings: TermSettings): ParseResult =
                ParseResult(courses = listOf(customCourse), warnings = listOf("custom-adapter"))
        }
        val repository = ScheduleImportRepository(
            courseRepository = CourseRepository(FakeImportCourseDao()),
            adapterForUrl = { url ->
                if (url.contains("custom-portal.edu.cn")) customAdapter else GenericSchoolScheduleAdapter
            },
        )

        val bySettings = repository.preview(
            capture = CaptureResult(html = "<table></table>"),
            settings = settings.copy(schoolUrl = "https://custom-portal.edu.cn/login"),
        )
        assertEquals(listOf("custom-adapter"), bySettings.warnings)
        assertEquals("定制教务课程", bySettings.courses.single().name)

        // Simulates SSO login starting at generic URL and redirecting to custom portal URL.
        val byRedirectedCapture = repository.preview(
            capture = CaptureResult(html = "<table></table>", url = "https://custom-portal.edu.cn/kb"),
            settings = settings.copy(schoolUrl = "https://sso.example.edu.cn/login"),
            adapter = GenericSchoolScheduleAdapter,
        )
        assertEquals(listOf("custom-adapter"), byRedirectedCapture.warnings)
        assertEquals("定制教务课程", byRedirectedCapture.courses.single().name)
    }

    @Test
    fun `importing into a second term keeps courses in first term isolated and intact`() = runTest {
        val dao = FakeImportCourseDao()
        val importRepository = ScheduleImportRepository(CourseRepository(dao))
        val springSettings = TermSettings(termId = "2026-spring")
        val fallSettings = TermSettings(termId = "2026-fall")

        importRepository.commit(listOf(parsed("春季高数")), springSettings)
        importRepository.commit(listOf(parsed("秋季离散数学")), fallSettings)

        assertEquals(listOf("春季高数"), dao.getCoursesByTerm("2026-spring").map { it.name })
        assertEquals(listOf("秋季离散数学"), dao.getCoursesByTerm("2026-fall").map { it.name })
    }
}

private class FakeImportCourseDao : CourseDao {
    private val items = mutableMapOf<Long, Course>()
    private var nextId = 1L

    override fun observeCoursesByTerm(termId: String): Flow<List<Course>> =
        flowOf(items.values.filter { belongsToTerm(it.termId, termId) })

    override suspend fun getCoursesByTerm(termId: String): List<Course> =
        items.values.filter { belongsToTerm(it.termId, termId) }.sortedBy { it.id }

    override suspend fun getCourseById(id: Long): Course? = items[id]

    override suspend fun getImportedBySourceKeys(termId: String, sourceKeys: List<String>): List<Course> =
        items.values.filter { belongsToTerm(it.termId, termId) && it.sourceKey in sourceKeys }

    override suspend fun upsert(course: Course) {
        val assigned = if (course.id == 0L) course.copy(id = nextId++) else course
        items[assigned.id] = assigned
    }

    override suspend fun upsertAll(courses: List<Course>) {
        courses.forEach { upsert(it) }
    }

    override suspend fun deleteById(id: Long) {
        items.remove(id)
    }

    override suspend fun getManualSourceKeys(termId: String): List<String> =
        items.values.filter { belongsToTerm(it.termId, termId) && it.isManual && it.sourceKey != null }.mapNotNull { it.sourceKey }

    override suspend fun deleteMissingImportedCourses(termId: String, sourceKeys: List<String>) {
        val toRemove = items.values.filter { belongsToTerm(it.termId, termId) && !it.isManual && it.sourceKey !in sourceKeys }.map { it.id }
        toRemove.forEach { items.remove(it) }
    }
}
