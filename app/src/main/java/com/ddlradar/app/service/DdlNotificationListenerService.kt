package com.ddlradar.app.service

import android.app.Notification
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.ddlradar.app.DdlRadarApplication
import com.ddlradar.app.data.db.RawNotificationLogEntity
import com.ddlradar.app.data.model.LogDecision
import com.ddlradar.app.data.model.PlatformType
import com.ddlradar.app.parser.ExtractionOutcome
import com.ddlradar.app.parser.HashingUtils
import com.ddlradar.app.parser.IncomingMessage
import com.ddlradar.app.parser.PlatformMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DdlNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val captureQueue = NotificationCaptureQueue()

    override fun onCreate() {
        super.onCreate()
        // One consumer and a bounded buffer, regardless of notification arrival rate.
        serviceScope.launch {
            captureQueue.consume { message ->
                try {
                    handleIncomingNotification(message)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    // Android service boundary: one failed database operation must not stop capture.
                    Log.e("DdlNotificationCapture", "Local notification capture failed", error)
                }
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        runCatching {
            activeNotifications?.forEach { sbn ->
                sbn.notification?.contentIntent?.let { pi ->
                    PendingIntentRegistry.register(sbn.key, pi)
                }
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == applicationContext.packageName) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val extracted = extractNotificationText(notification)
        if (extracted.content.isBlank() && extracted.title.isBlank()) return

        // Skip bare group summary notifications unless they hold unique messaging lines
        val isSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        if (isSummary && !extracted.hasMessagingLines) return

        val postedAt = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        val notificationKey = sbn.key
        notification.contentIntent?.let { PendingIntentRegistry.register(notificationKey, it) }

        captureQueue.offer(IncomingMessage(
            packageName = pkg,
            title = extracted.title,
            content = extracted.content,
            postedAtMillis = postedAt,
            notificationKey = notificationKey,
            extraDeepLink = extracted.deepLink
        ))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // Keep PendingIntent briefly in case user taps card right after swiping status bar,
        // SourceJumpRouter automatically falls back if PendingIntent has expired.
    }

    override fun onDestroy() {
        super.onDestroy()
        captureQueue.close()
        serviceScope.cancel()
    }

    private suspend fun handleIncomingNotification(incoming: IncomingMessage) {
        val packageName = incoming.packageName
        val title = incoming.title
        val content = incoming.content
        val postedAtMillis = incoming.postedAtMillis
        val notificationKey = incoming.notificationKey
        val app = applicationContext as? DdlRadarApplication ?: return
        val container = app.container
        val platforms = container.platformRepository.getAll()

        // Only process notifications from enabled Native Apps with listenNotifications = true
        val watchedApp = platforms.firstOrNull {
            it.type == PlatformType.NATIVE_APP &&
                it.isEnabled &&
                it.listenNotifications &&
                it.packageName.equals(packageName, ignoreCase = true)
        } ?: return

        val normalizedHash = HashingUtils.sha256("$packageName|${title.trim()}|${content.trim()}")
        if (container.taskRepository.isRecentRawDuplicate(normalizedHash)) {
            return
        }

        val settings = container.settingsRepository.getSettingsSnapshot()
        val message = incoming.copy(appLabel = watchedApp.name)

        val outcome = container.extractionPipeline.extract(
            message = message,
            platforms = platforms,
            settings = settings
        )

        when (outcome) {
            is ExtractionOutcome.Success -> {
                var firstTaskId: Long? = null
                var finalDecision = LogDecision.DUPLICATE
                var createdOrUpdatedCount = 0
                outcome.candidates.forEach { cand ->
                    val (taskId, decision) = container.taskRepository.upsertCapturedTask(
                        candidate = cand.task,
                        isExtensionUpdate = cand.isExtensionUpdate
                    )
                    if (firstTaskId == null) firstTaskId = taskId
                    if (decision == LogDecision.CREATED || decision == LogDecision.UPDATED) {
                        createdOrUpdatedCount++
                        finalDecision = decision
                        if (settings.reminderSettings.notifyOnAutoCapture && createdOrUpdatedCount <= 3) {
                            val saved = container.taskRepository.getTaskById(taskId)
                            if (saved != null) {
                                container.notificationHelper.showAutoCapturedNotification(saved, decision == LogDecision.UPDATED)
                            }
                        }
                    }
                }
                val note = if (outcome.candidates.size > 1) {
                    "批量提取 ${outcome.candidates.size} 条 DDL（入库/更新 $createdOrUpdatedCount 条）"
                } else {
                    outcome.candidate.summaryNote
                }
                container.taskRepository.insertRawLog(
                    RawNotificationLogEntity(
                        packageName = packageName,
                        appLabel = watchedApp.name,
                        title = title,
                        content = content,
                        postedAtMillis = postedAtMillis,
                        contentHash = normalizedHash,
                        decision = finalDecision,
                        rejectReason = note,
                        linkedTaskId = firstTaskId,
                        notificationKey = notificationKey
                    )
                )
            }

            is ExtractionOutcome.RejectedByNoise -> {
                container.taskRepository.insertRawLog(
                    RawNotificationLogEntity(
                        packageName = packageName,
                        appLabel = watchedApp.name,
                        title = title,
                        content = content,
                        postedAtMillis = postedAtMillis,
                        contentHash = normalizedHash,
                        decision = LogDecision.REJECTED_NOISE,
                        rejectReason = outcome.reason,
                        notificationKey = notificationKey
                    )
                )
            }

            is ExtractionOutcome.Failed -> {
                var linkedId: Long? = null
                outcome.fallbackCandidates.forEach { fallback ->
                    val (taskId, _) = container.taskRepository.upsertCapturedTask(
                        candidate = fallback.task,
                        isExtensionUpdate = fallback.isExtensionUpdate
                    )
                    if (linkedId == null) linkedId = taskId
                }
                container.taskRepository.insertRawLog(
                    RawNotificationLogEntity(
                        packageName = packageName,
                        appLabel = watchedApp.name,
                        title = title,
                        content = content,
                        postedAtMillis = postedAtMillis,
                        contentHash = normalizedHash,
                        decision = LogDecision.REJECTED_NOISE,
                        rejectReason = outcome.reason,
                        linkedTaskId = linkedId,
                        notificationKey = notificationKey
                    )
                )
            }
        }
    }

    private data class ExtractedText(
        val title: String,
        val content: String,
        val hasMessagingLines: Boolean,
        val deepLink: String = ""
    )

    @Suppress("DEPRECATION")
    private fun extractNotificationText(notification: Notification): ExtractedText {
        val extras = notification.extras ?: return ExtractedText("", "", false)
        val title = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: ""

        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()

        val messageLines = mutableListOf<String>()
        val parcelables = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
        } else {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
                ?.filterIsInstance<Bundle>()
                ?.toTypedArray()
        }
        parcelables?.takeLast(3)?.forEach { bundle ->
            val sender = bundle.getCharSequence("sender")?.toString().orEmpty()
            val msgText = bundle.getCharSequence("text")?.toString().orEmpty()
            if (msgText.isNotBlank()) {
                val line = if (sender.isNotBlank()) "$sender: $msgText" else msgText
                messageLines += line
            }
        }

        val primaryBody = when {
            messageLines.isNotEmpty() -> messageLines.joinToString("\n")
            bigText.length >= text.length && bigText.isNotBlank() -> bigText
            else -> text
        }

        val fullBody = listOf(primaryBody, subText)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !primaryBody.contains(it) }
            .let { extrasList ->
                if (extrasList.isEmpty()) primaryBody.trim()
                else "$primaryBody\n${extrasList.joinToString(" ")}"
            }

        val deepLink = extractDeepLinkFromBundle(extras, depth = 0)

        return ExtractedText(
            title = title.trim(),
            content = fullBody.trim(),
            hasMessagingLines = messageLines.isNotEmpty(),
            deepLink = deepLink
        )
    }

    @Suppress("DEPRECATION")
    private fun extractDeepLinkFromBundle(bundle: Bundle, depth: Int): String {
        if (depth > 2) return ""
        val keys = runCatching { bundle.keySet() }.getOrNull() ?: return ""
        for (key in keys) {
            val value = runCatching { bundle.get(key) }.getOrNull() ?: continue
            when (value) {
                is CharSequence -> {
                    val url = PlatformMatcher.extractFirstUrlOrScheme(value.toString())
                    if (url.isNotBlank()) return url
                }
                is Bundle -> {
                    val nested = extractDeepLinkFromBundle(value, depth + 1)
                    if (nested.isNotBlank()) return nested
                }
            }
        }
        return ""
    }
}

/** Framework-free bounded admission and debounce. Full queues drop new arrivals without reserving a fingerprint. */
internal class NotificationCaptureQueue(
    capacity: Int = 64,
    private val maxFingerprints: Int = 512,
    private val debounceMillis: Long = 30_000L,
    private val nowMillis: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    init {
        require(capacity > 0)
        require(maxFingerprints > 0)
        require(debounceMillis > 0)
    }

    private val channel = Channel<IncomingMessage>(capacity)
    private val fingerprints = LinkedHashMap<String, Long>(16, 0.75f, true)

    @Synchronized
    fun offer(message: IncomingMessage): Boolean {
        val now = nowMillis()
        fingerprints.entries.removeAll { now - it.value >= debounceMillis }
        val fingerprint = HashingUtils.sha256(
            "${message.packageName.length}:${message.packageName}" +
                "${message.title.trim().length}:${message.title.trim()}${message.content.trim()}"
        )
        if (fingerprints.containsKey(fingerprint)) {
            // Sliding debounce: repeated refreshes remain suppressed until a quiet window.
            fingerprints[fingerprint] = now
            return false
        }
        if (!channel.trySend(message).isSuccess) return false
        fingerprints[fingerprint] = now
        if (fingerprints.size > maxFingerprints) {
            fingerprints.remove(fingerprints.keys.first())
        }
        return true
    }

    @Synchronized
    internal fun cachedFingerprintCount(): Int = fingerprints.size

    suspend fun consume(process: suspend (IncomingMessage) -> Unit) {
        for (message in channel) process(message)
    }

    fun close() = channel.close()
}
