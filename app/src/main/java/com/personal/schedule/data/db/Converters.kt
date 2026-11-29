package com.personal.schedule.data.db

import androidx.room.TypeConverter
import java.time.LocalTime

class Converters {
    @TypeConverter
    fun fromLocalTime(value: LocalTime): String = value.toString()

    @TypeConverter
    fun toLocalTime(value: String): LocalTime = LocalTime.parse(value)

    @TypeConverter
    fun fromWeekList(value: List<Int>?): String? = value?.joinToString(",")

    @TypeConverter
    fun toWeekList(value: String?): List<Int>? {
        if (value.isNullOrBlank()) return emptyList()
        return value.split(',').map(String::trim).filter(String::isNotEmpty)
            .map(String::toInt).distinct().sorted()
    }
}
