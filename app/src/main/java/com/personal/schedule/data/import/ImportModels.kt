package com.personal.schedule.data.import

import kotlinx.serialization.Serializable

@Serializable
data class CapturedResponse(
    val url: String = "",
    val contentType: String = "",
    val status: Int = 0,
    val body: String = "",
    val sequence: Long = 0,
)

@Serializable
data class CaptureResult(
    val responses: List<CapturedResponse> = emptyList(),
    val html: String = "",
    val url: String = "",
)

@Serializable
data class ParsedCourse(
    val name: String,
    val teacher: String = "",
    val location: String = "",
    val dayOfWeek: Int,
    val startSection: Int,
    val endSection: Int,
    val weeks: List<Int>,
    val sourceKey: String,
)

data class ParseResult(
    val courses: List<ParsedCourse>,
    val warnings: List<String>,
    val complete: Boolean = true,
)
