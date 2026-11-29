package com.personal.schedule.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.personal.schedule.data.db.dao.CourseDao
import com.personal.schedule.data.db.dao.ReminderDao
import com.personal.schedule.data.db.entity.Course
import com.personal.schedule.data.db.entity.ReminderRecord

@Database(entities = [Course::class, ReminderRecord::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun courseDao(): CourseDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "schedule.db",
            ).build().also { instance = it }
        }
    }
}
