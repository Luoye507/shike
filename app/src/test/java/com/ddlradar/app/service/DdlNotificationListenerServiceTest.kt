package com.ddlradar.app.service

import com.ddlradar.app.parser.IncomingMessage
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DdlNotificationListenerServiceTest {

    @Test
    fun duplicateNotificationsAreDebouncedAndExpiredEntriesAreRemoved() {
        var now = 0L
        val queue = NotificationCaptureQueue(
            capacity = 2,
            maxFingerprints = 2,
            debounceMillis = 1_000,
            nowMillis = { now }
        )
        val first = message("今晚23:59提交报告")
        assertTrue(queue.offer(first))
        assertFalse(queue.offer(first.copy(postedAtMillis = 200)))
        assertEquals(1, queue.cachedFingerprintCount())

        now = 1_001
        assertTrue(queue.offer(first))
        assertEquals(1, queue.cachedFingerprintCount())
    }

    @Test
    fun queueIsBoundedAndCacheEvictsLeastRecentlyUsed() {
        val queue = NotificationCaptureQueue(capacity = 1, maxFingerprints = 1)
        assertTrue(queue.offer(message("今晚23:59交报告A")))
        assertFalse(queue.offer(message("今晚23:59交报告B")))
        assertEquals(1, queue.cachedFingerprintCount())
    }

    @Test
    fun consumerRunsAcceptedMessagesInOrder() = runTest {
        val queue = NotificationCaptureQueue(capacity = 2)
        val first = message("明晚8点交实验报告")
        val second = message("本周五前提交表单")
        assertTrue(queue.offer(first))
        assertTrue(queue.offer(second))

        val consumed = mutableListOf<String>()
        val worker = async { queue.consume { consumed += it.content } }
        // Channel delivery is scheduled in the test dispatcher before close completes collection.
        queue.close()
        worker.await()

        assertEquals(listOf(first.content, second.content), consumed)
    }

    private fun message(content: String) = IncomingMessage(
        packageName = "com.tencent.mm",
        title = "数据结构课程群",
        content = content
    )
}
