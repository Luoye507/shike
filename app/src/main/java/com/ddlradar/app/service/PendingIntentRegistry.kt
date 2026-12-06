package com.ddlradar.app.service

import android.app.PendingIntent
import java.util.concurrent.ConcurrentHashMap

object PendingIntentRegistry {
    private const val MAX_ENTRIES = 200

    private data class Entry(
        val pendingIntent: PendingIntent,
        val recordedAt: Long = System.currentTimeMillis()
    )

    private val registry = ConcurrentHashMap<String, Entry>()

    fun register(key: String, pendingIntent: PendingIntent?) {
        if (key.isBlank() || pendingIntent == null) return
        if (registry.size >= MAX_ENTRIES) {
            pruneOldest()
        }
        registry[key] = Entry(pendingIntent)
    }

    fun get(key: String): PendingIntent? {
        if (key.isBlank()) return null
        return registry[key]?.pendingIntent
    }

    fun hasLiveIntent(key: String): Boolean = key.isNotBlank() && registry.containsKey(key)

    fun remove(key: String) {
        if (key.isNotBlank()) registry.remove(key)
    }

    private fun pruneOldest() {
        val oldestKeys = registry.entries
            .sortedBy { it.value.recordedAt }
            .take(MAX_ENTRIES / 4)
            .map { it.key }
        oldestKeys.forEach { registry.remove(it) }
    }
}
