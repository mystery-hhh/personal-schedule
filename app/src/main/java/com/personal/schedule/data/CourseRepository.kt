package com.personal.schedule.data

import com.personal.schedule.data.db.dao.CourseDao
import com.personal.schedule.data.db.entity.Course
import kotlinx.coroutines.flow.Flow

class CourseRepository(private val dao: CourseDao) {
    fun observeAll(): Flow<List<Course>> = dao.observeAllCourses()
    fun observeDay(day: Int): Flow<List<Course>> = dao.observeCoursesByDay(day)
    fun observeWeekDay(week: Int, day: Int): Flow<List<Course>> = dao.observeCoursesForDay(week, day)
    fun search(keyword: String): Flow<List<Course>> = dao.searchCourses(keyword)
    suspend fun getAll(): List<Course> = dao.getAllCourses()
    suspend fun getManualSourceKeys(termId: String): List<String> = dao.getManualSourceKeys(termId)
    suspend fun getById(id: Long): Course? = dao.getCourseById(id)
    suspend fun save(course: Course) = dao.upsert(course)
    suspend fun delete(id: Long) = dao.deleteById(id)
    suspend fun replaceImported(termId: String, courses: List<Course>) = dao.replaceImportedCourses(termId, courses)
}
