package com.personal.schedule.data.import

interface SchoolScheduleAdapter {
    fun parse(capture: CaptureResult, settings: com.personal.schedule.data.settings.TermSettings): ParseResult
}

object GenericSchoolScheduleAdapter : SchoolScheduleAdapter {
    override fun parse(
        capture: CaptureResult,
        settings: com.personal.schedule.data.settings.TermSettings,
    ): ParseResult = ScheduleParser.parse(capture, settings)
}
