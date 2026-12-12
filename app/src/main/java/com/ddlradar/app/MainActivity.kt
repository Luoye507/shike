package com.ddlradar.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.ddlradar.app.service.SourceJumpRouter
import com.ddlradar.app.ui.navigation.DdlRadarApp
import com.ddlradar.app.ui.theme.DdlRadarTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class IncomingNavigationEvent(
    val openTaskId: Long? = null,
    val sharedText: String? = null,
    val sharedSubject: String? = null,
    val sharedImageUri: String? = null,
    val eventId: Long = System.nanoTime()
)

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_TASK_ID = "extra_open_task_id"
        const val EXTRA_JUMP_TASK_ID = "extra_jump_task_id"
    }

    private val incomingEvent = mutableStateOf<IncomingNavigationEvent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) parseIntent(intent)

        val container = (applicationContext as DdlRadarApplication).container

        setContent {
            DdlRadarTheme {
                DdlRadarApp(
                    container = container,
                    incomingEvent = incomingEvent.value,
                    onConsumeEvent = { incomingEvent.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseIntent(intent)
    }

    @Suppress("DEPRECATION")
    private fun parseIntent(intent: Intent?) {
        if (intent == null) return

        val jumpTaskId = intent.getLongExtra(EXTRA_JUMP_TASK_ID, -1L)
        if (jumpTaskId > 0L) {
            val container = (applicationContext as DdlRadarApplication).container
            container.notificationHelper.cancelTaskNotifications(jumpTaskId)
            lifecycleScope.launch(Dispatchers.IO) {
                val task = container.taskRepository.getTaskById(jumpTaskId) ?: return@launch
                val platform = task.platformId?.let { container.platformRepository.getById(it) }
                withContext(Dispatchers.Main) {
                    val result = SourceJumpRouter.jumpToTask(this@MainActivity, task, platform, showToast = true)
                    if (!result.success) {
                        incomingEvent.value = IncomingNavigationEvent(openTaskId = jumpTaskId)
                    }
                }
            }
            return
        }

        val taskId = intent.getLongExtra(EXTRA_OPEN_TASK_ID, -1L)
        if (taskId > 0L) {
            incomingEvent.value = IncomingNavigationEvent(openTaskId = taskId)
            return
        }

        if (intent.action == Intent.ACTION_SEND) {
            val mimeType = intent.type.orEmpty()
            if (mimeType == "text/plain") {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
                val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().trim()
                if (sharedText.isNotBlank() || sharedSubject.isNotBlank()) {
                    incomingEvent.value = IncomingNavigationEvent(
                        sharedText = sharedText,
                        sharedSubject = sharedSubject
                    )
                }
            } else if (mimeType.startsWith("image/")) {
                val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) {
                    incomingEvent.value = IncomingNavigationEvent(
                        sharedImageUri = uri.toString(),
                        sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim(),
                        sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                    )
                }
            }
        }
    }
}
