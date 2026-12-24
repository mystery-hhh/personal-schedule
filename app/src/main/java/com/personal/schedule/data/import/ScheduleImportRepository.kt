package com.personal.schedule.data.import

import com.personal.schedule.data.CourseRepository
import com.personal.schedule.data.settings.TermSettings

class ScheduleImportRepository(
    private val courseRepository: CourseRepository,
    private val adapterForUrl: (String) -> SchoolScheduleAdapter = SchoolAdapterRegistry::forUrl,
) {
    fun adapterFor(schoolUrl: String): SchoolScheduleAdapter = adapterForUrl(schoolUrl)

    fun preview(
        capture: CaptureResult,
        settings: TermSettings,
        adapter: SchoolScheduleAdapter? = null,
    ): ParseResult {
        val selected = resolveAdapter(capture, settings, adapter)
        return selected.parse(capture, settings)
    }

    private fun resolveAdapter(
        capture: CaptureResult,
        settings: TermSettings,
        explicitAdapter: SchoolScheduleAdapter?,
    ): SchoolScheduleAdapter {
        val captureUrl = capture.url.trim()
        if (captureUrl.isNotBlank()) {
            val fromCapture = adapterForUrl(captureUrl)
            if (fromCapture !== GenericSchoolScheduleAdapter) return fromCapture
        }
        return explicitAdapter ?: adapterForUrl(settings.schoolUrl)
    }

    suspend fun commit(courses: List<ParsedCourse>, settings: TermSettings): Int {
        require(courses.isNotEmpty()) { "没有可导入的课程" }
        val manualKeys = courseRepository.getManualSourceKeys(settings.termId).toSet()
        val entities = courses.filterNot { it.sourceKey in manualKeys }.map { ScheduleParser.toCourse(it, settings) }
        courseRepository.replaceImported(settings.termId, entities)
        return entities.size
    }
}
