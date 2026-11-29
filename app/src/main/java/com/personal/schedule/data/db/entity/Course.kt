package com.personal.schedule.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalTime

@Entity(
    tableName = "courses",
    indices = [
        Index(value = ["dayOfWeek"]),
        Index(value = ["name"]),
        Index(value = ["teacher"]),
        Index(value = ["termId", "sourceKey"], unique = true),
    ],
)
data class Course(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(collate = ColumnInfo.NOCASE)
    val name: String,
    val teacher: String,
    val location: String,
    val dayOfWeek: Int,
    val startSection: Int,
    val endSection: Int,
    val startTime: LocalTime,
    val endTime: LocalTime,
    val weeks: String,
    val color: Int,
    val termId: String = "",
    val sourceKey: String? = null,
    val isManual: Boolean = true,
    val reminderEnabled: Boolean = true,
)
