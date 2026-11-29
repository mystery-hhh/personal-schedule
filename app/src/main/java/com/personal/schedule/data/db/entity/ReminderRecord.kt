package com.personal.schedule.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "reminder_records",
    indices = [Index(value = ["courseId", "occurrenceDate"], unique = true)],
)
data class ReminderRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val courseId: Long,
    val occurrenceDate: Long,
    val triggerAtMillis: Long,
    val notified: Boolean = false,
    val claimedAt: Long = 0,
)
