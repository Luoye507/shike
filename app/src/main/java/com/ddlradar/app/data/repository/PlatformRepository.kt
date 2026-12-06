package com.ddlradar.app.data.repository

import com.ddlradar.app.data.db.DefaultPlatformSeeder
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.db.PlatformDao
import kotlinx.coroutines.flow.Flow

class PlatformRepository(
    private val platformDao: PlatformDao
) {
    fun observeAll(): Flow<List<PlatformConfigEntity>> = platformDao.observeAll()

    fun observeEnabled(): Flow<List<PlatformConfigEntity>> = platformDao.observeEnabled()

    suspend fun ensureSeeded() {
        DefaultPlatformSeeder.ensureSeeded(platformDao)
    }

    suspend fun getAll(): List<PlatformConfigEntity> {
        ensureSeeded()
        return platformDao.getAll()
    }

    suspend fun getById(id: Long): PlatformConfigEntity? = platformDao.getById(id)

    suspend fun savePlatform(platform: PlatformConfigEntity): Long {
        return if (platform.id == 0L) {
            platformDao.insert(platform)
        } else {
            platformDao.update(platform)
            platform.id
        }
    }

    suspend fun setEnabled(platform: PlatformConfigEntity, enabled: Boolean) {
        platformDao.update(platform.copy(isEnabled = enabled))
    }

    suspend fun setListenNotifications(platform: PlatformConfigEntity, listen: Boolean) {
        platformDao.update(platform.copy(listenNotifications = listen))
    }

    suspend fun deleteCustomPlatform(platform: PlatformConfigEntity): Boolean {
        if (platform.isBuiltIn) return false
        platformDao.deleteById(platform.id)
        return true
    }
}
