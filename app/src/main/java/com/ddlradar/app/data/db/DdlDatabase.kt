package com.ddlradar.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        PlatformConfigEntity::class,
        DdlTaskEntity::class,
        ReminderAlarmEntity::class,
        RawNotificationLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class DdlDatabase : RoomDatabase() {
    abstract fun platformDao(): PlatformDao
    abstract fun ddlTaskDao(): DdlTaskDao
    abstract fun reminderAlarmDao(): ReminderAlarmDao
    abstract fun rawNotificationLogDao(): RawNotificationLogDao

    companion object {
        fun create(context: Context): DdlDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                DdlDatabase::class.java,
                "ddl_radar.db"
            ).fallbackToDestructiveMigration().build()
    }
}
