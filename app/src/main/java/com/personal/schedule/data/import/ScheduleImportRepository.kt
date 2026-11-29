package com.personal.schedule.data.import

import com.personal.schedule.data.CourseRepository
import com.personal.schedule.data.settings.TermSettings

class ScheduleImportRepository(
    private val courseRepository: CourseRepository,
    private val adapter: SchoolScheduleAdapter = GenericSchoolScheduleAdapter,
) {
    fun preview(capture: CaptureResult, settings: TermSettings): ParseResult = adapter.parse(capture, settings)

    suspend fun commit(courses: List<ParsedCourse>, settings: TermSettings): Int {
        require(courses.isNotEmpty()) { "没有可导入的课程" }
        val manualKeys = courseRepository.getManualSourceKeys(settings.termId).toSet()
        val entities = courses.filterNot { it.sourceKey in manualKeys }.map { ScheduleParser.toCourse(it, settings) }
        courseRepository.replaceImported(settings.termId, entities)
        return entities.size
    }
}
