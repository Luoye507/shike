package com.ddlradar.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlatformConfigEntity::class,
        DdlTaskEntity::class,
        ReminderAlarmEntity::class,
        RawNotificationLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class DdlDatabase : RoomDatabase() {
    abstract fun platformDao(): PlatformDao
    abstract fun ddlTaskDao(): DdlTaskDao
    abstract fun reminderAlarmDao(): ReminderAlarmDao
    abstract fun rawNotificationLogDao(): RawNotificationLogDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ddl_tasks ADD COLUMN sourceChatName TEXT NOT NULL DEFAULT ''")
            }
        }

        fun create(context: Context): DdlDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                DdlDatabase::class.java,
                "ddl_radar.db"
            ).addMigrations(MIGRATION_1_2).build()
    }
}
