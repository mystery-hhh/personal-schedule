package com.personal.schedule.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.db.entity.ReminderRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {
    @Query("SELECT * FROM courses WHERE dayOfWeek = :dayOfWeek ORDER BY startTime, startSection")
    fun observeCoursesByDay(dayOfWeek: Int): Flow<List<Course>>

    @Query("SELECT * FROM courses WHERE dayOfWeek = :dayOfWeek ORDER BY startTime, startSection")
    suspend fun getCoursesByDay(dayOfWeek: Int): List<Course>

    @Query("SELECT * FROM courses WHERE name LIKE '%' || :keyword || '%' OR teacher LIKE '%' || :keyword || '%' ORDER BY dayOfWeek, startTime")
    fun searchCourses(keyword: String): Flow<List<Course>>

    @Query("SELECT * FROM courses WHERE dayOfWeek = :dayOfWeek AND ',' || weeks || ',' LIKE '%,' || :week || ',%' ORDER BY startTime, startSection")
    fun observeCoursesForDay(week: Int, dayOfWeek: Int): Flow<List<Course>>

    @Query("SELECT * FROM courses WHERE dayOfWeek = :dayOfWeek AND ',' || weeks || ',' LIKE '%,' || :week || ',%' ORDER BY startTime, startSection")
    suspend fun getCoursesForDay(week: Int, dayOfWeek: Int): List<Course>

    @Query("SELECT * FROM courses ORDER BY dayOfWeek, startTime, startSection")
    fun observeAllCourses(): Flow<List<Course>>

    @Query("SELECT * FROM courses ORDER BY dayOfWeek, startTime, startSection")
    suspend fun getAllCourses(): List<Course>

    @Query("SELECT * FROM courses WHERE id = :id")
    suspend fun getCourseById(id: Long): Course?

    @Query("SELECT * FROM courses WHERE termId = :termId AND sourceKey IN (:sourceKeys)")
    suspend fun getImportedBySourceKeys(termId: String, sourceKeys: List<String>): List<Course>

    @Upsert
    suspend fun upsert(course: Course)

    @Upsert
    suspend fun upsertAll(courses: List<Course>)

    @Query("DELETE FROM courses WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT sourceKey FROM courses WHERE termId = :termId AND isManual = 1 AND sourceKey IS NOT NULL")
    suspend fun getManualSourceKeys(termId: String): List<String>

    @Query("DELETE FROM reminder_records WHERE courseId = :courseId")
    suspend fun deleteRemindersForCourse(courseId: Long)

    @Query("DELETE FROM courses WHERE termId = :termId AND isManual = 0 AND sourceKey NOT IN (:sourceKeys)")
    suspend fun deleteMissingImportedCourses(termId: String, sourceKeys: List<String>)

    @Transaction
    suspend fun replaceImportedCourses(termId: String, courses: List<Course>) {
        val keys = courses.mapNotNull { it.sourceKey }
        val existingIds = getImportedBySourceKeys(termId, keys).associate { it.sourceKey to it.id }
        upsertAll(courses.map { it.copy(id = existingIds[it.sourceKey] ?: 0) })
        deleteMissingImportedCourses(termId, keys)
    }
}

@Dao
interface ReminderDao {
    @Insert
    suspend fun insert(record: ReminderRecord): Long

    @Update
    suspend fun update(record: ReminderRecord)

    @Query("SELECT * FROM reminder_records WHERE courseId = :courseId AND occurrenceDate = :occurrenceDate")
    suspend fun find(courseId: Long, occurrenceDate: Long): ReminderRecord?

    @Transaction
    suspend fun ensure(record: ReminderRecord): ReminderRecord {
        val existing = find(record.courseId, record.occurrenceDate)
        if (existing != null) {
            val updated = record.copy(id = existing.id)
            update(updated)
            return updated
        }
        return record.copy(id = insert(record).toInt())
    }

    @Query("SELECT * FROM reminder_records WHERE triggerAtMillis <= :now AND notified = 0 ORDER BY triggerAtMillis")
    suspend fun getDueRecords(now: Long): List<ReminderRecord>

    @Query("SELECT * FROM reminder_records WHERE courseId = :courseId")
    suspend fun getRecordsForCourse(courseId: Long): List<ReminderRecord>

    @Query("SELECT * FROM reminder_records WHERE triggerAtMillis BETWEEN :from AND :to")
    suspend fun getRecordsBetween(from: Long, to: Long): List<ReminderRecord>

    @Query("UPDATE reminder_records SET claimedAt = :now WHERE id = :id AND notified = 0 AND (claimedAt = 0 OR claimedAt < :expiresAt)")
    suspend fun claim(id: Int, now: Long, expiresAt: Long): Int

    @Query("UPDATE reminder_records SET claimedAt = 0 WHERE id = :id")
    suspend fun releaseClaim(id: Int)

    @Query("DELETE FROM reminder_records WHERE triggerAtMillis < :cutoff")
    suspend fun deleteOldRecords(cutoff: Long)

    @Query("UPDATE reminder_records SET notified = 1 WHERE id = :id")
    suspend fun markNotified(id: Int)

    @Query("DELETE FROM reminder_records WHERE triggerAtMillis >= :now AND id NOT IN (:keepIds)")
    suspend fun deleteStaleFutureRecords(now: Long, keepIds: List<Int>)
}
