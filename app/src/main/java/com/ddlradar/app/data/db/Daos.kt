package com.ddlradar.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.ddlradar.app.data.model.LogDecision
import com.ddlradar.app.data.model.TaskStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface PlatformDao {
    @Query("SELECT * FROM platform_configs ORDER BY isBuiltIn DESC, type ASC, id ASC")
    fun observeAll(): Flow<List<PlatformConfigEntity>>

    @Query("SELECT * FROM platform_configs WHERE isEnabled = 1 ORDER BY isBuiltIn DESC, type ASC, id ASC")
    fun observeEnabled(): Flow<List<PlatformConfigEntity>>

    @Query("SELECT * FROM platform_configs ORDER BY isBuiltIn DESC, type ASC, id ASC")
    suspend fun getAll(): List<PlatformConfigEntity>

    @Query("SELECT * FROM platform_configs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PlatformConfigEntity?

    @Query("SELECT * FROM platform_configs WHERE packageName = :packageName LIMIT 1")
    suspend fun getByPackageName(packageName: String): PlatformConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: PlatformConfigEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<PlatformConfigEntity>)

    @Update
    suspend fun update(entity: PlatformConfigEntity)

    @Query("DELETE FROM platform_configs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM platform_configs")
    suspend fun count(): Int
}

@Dao
interface DdlTaskDao {
    @Query("SELECT * FROM ddl_tasks ORDER BY deadlineEpochMillis ASC")
    fun observeAll(): Flow<List<DdlTaskEntity>>

    @Query(
        "SELECT * FROM ddl_tasks WHERE status IN ('PENDING', 'NEEDS_REVIEW') " +
            "ORDER BY deadlineEpochMillis ASC"
    )
    fun observeActive(): Flow<List<DdlTaskEntity>>

    @Query("SELECT * FROM ddl_tasks WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<DdlTaskEntity?>

    @Query("SELECT * FROM ddl_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DdlTaskEntity?

    @Query("SELECT * FROM ddl_tasks ORDER BY deadlineEpochMillis ASC")
    suspend fun getAllSync(): List<DdlTaskEntity>

    @Query(
        "SELECT * FROM ddl_tasks WHERE status IN ('PENDING', 'NEEDS_REVIEW') " +
            "ORDER BY deadlineEpochMillis ASC"
    )
    suspend fun getActiveSync(): List<DdlTaskEntity>

    @Query("SELECT id FROM ddl_tasks WHERE status IN ('PENDING', 'NEEDS_REVIEW') AND deadlineEpochMillis < :nowMillis")
    suspend fun getOverdueActiveIds(nowMillis: Long): List<Long>

    @Query("DELETE FROM ddl_tasks WHERE status = 'COMPLETED'")
    suspend fun deleteCompleted(): Int

    @Query("SELECT * FROM ddl_tasks WHERE dedupFingerprint = :fingerprint AND status != 'DISMISSED' LIMIT 1")
    suspend fun findByDedupFingerprint(fingerprint: String): DdlTaskEntity?

    @Query(
        "SELECT * FROM ddl_tasks WHERE status IN ('PENDING', 'NEEDS_REVIEW') " +
            "AND courseName = :courseName ORDER BY updatedAt DESC LIMIT 5"
    )
    suspend fun findActiveByCourse(courseName: String): List<DdlTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: DdlTaskEntity): Long

    @Update
    suspend fun update(task: DdlTaskEntity)

    @Query("UPDATE ddl_tasks SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: Long, status: TaskStatus, updatedAt: Long)

    @Query("DELETE FROM ddl_tasks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ReminderAlarmDao {
    @Query("SELECT * FROM reminder_alarms WHERE taskId = :taskId ORDER BY triggerAtMillis ASC")
    fun observeByTaskId(taskId: Long): Flow<List<ReminderAlarmEntity>>

    @Query("SELECT * FROM reminder_alarms WHERE taskId = :taskId ORDER BY triggerAtMillis ASC")
    suspend fun getByTaskId(taskId: Long): List<ReminderAlarmEntity>

    @Query("SELECT * FROM reminder_alarms WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ReminderAlarmEntity?

    @Query("SELECT * FROM reminder_alarms WHERE isFired = 0 AND triggerAtMillis > :nowMillis ORDER BY triggerAtMillis ASC")
    suspend fun getAllUnfiredAfter(nowMillis: Long): List<ReminderAlarmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(alarms: List<ReminderAlarmEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(alarm: ReminderAlarmEntity): Long

    @Query("UPDATE reminder_alarms SET isFired = 1 WHERE id = :id")
    suspend fun markFired(id: Long)

    @Query("DELETE FROM reminder_alarms WHERE taskId = :taskId")
    suspend fun deleteByTaskId(taskId: Long)
}

@Dao
interface RawNotificationLogDao {
    @Query("SELECT * FROM raw_notification_logs ORDER BY postedAtMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int = 120): Flow<List<RawNotificationLogEntity>>

    @Query("SELECT * FROM raw_notification_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RawNotificationLogEntity?

    @Query(
        "SELECT EXISTS(SELECT 1 FROM raw_notification_logs " +
            "WHERE contentHash = :contentHash AND postedAtMillis >= :sinceMillis)"
    )
    suspend fun existsRecentHash(contentHash: String, sinceMillis: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: RawNotificationLogEntity): Long

    @Query(
        "UPDATE raw_notification_logs " +
            "SET decision = :decision, rejectReason = :rejectReason, linkedTaskId = :linkedTaskId " +
            "WHERE id = :id"
    )
    suspend fun updateDecision(
        id: Long,
        decision: LogDecision,
        rejectReason: String,
        linkedTaskId: Long?
    )

    @Query(
        "DELETE FROM raw_notification_logs WHERE id NOT IN (" +
            "SELECT id FROM raw_notification_logs ORDER BY postedAtMillis DESC LIMIT :keepCount)"
    )
    suspend fun pruneOldLogs(keepCount: Int = 150)

    @Query("DELETE FROM raw_notification_logs")
    suspend fun clearAll()
}
