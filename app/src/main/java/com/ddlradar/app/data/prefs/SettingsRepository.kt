package com.ddlradar.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ddlradar.app.data.model.ParseRoutingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "ddl_radar_settings")

data class AiProviderPreset(
    val id: String,
    val displayName: String,
    val baseUrl: String,
    val defaultModel: String,
    val supportsJsonFormat: Boolean = true
)

data class AiConfig(
    val presetId: String = "deepseek",
    val baseUrl: String = "https://api.deepseek.com/v1",
    val apiKey: String = "",
    val modelName: String = "deepseek-chat",
    val routingMode: ParseRoutingMode = ParseRoutingMode.SMART_ECO,
    val useJsonResponseFormat: Boolean = true
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && modelName.isNotBlank()
}

data class ReminderSettings(
    val defaultOffsetsMinutes: List<Int> = listOf(1440, 360, 120, 30),
    val strongReminderThresholdMinutes: Int = 120,
    val globalStrongReminderEnabled: Boolean = true,
    val notifyOnAutoCapture: Boolean = true
)

data class AppSettings(
    val aiConfig: AiConfig = AiConfig(),
    val reminderSettings: ReminderSettings = ReminderSettings(),
    val chatWhitelistKeywords: String = "课程,班群,作业,通知,教务,实验,小组,汇报,答辩,考试",
    val hasCompletedNotificationGuide: Boolean = false
) {
    fun chatWhitelistList(): List<String> =
        chatWhitelistKeywords
            .split(',', '，', ';', '；', '\n', '、')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}

class SettingsRepository(private val context: Context) {

    companion object {
        val AI_PRESETS = listOf(
            AiProviderPreset(
                id = "deepseek",
                displayName = "DeepSeek",
                baseUrl = "https://api.deepseek.com/v1",
                defaultModel = "deepseek-chat"
            ),
            AiProviderPreset(
                id = "qwen",
                displayName = "通义千问 (DashScope)",
                baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
                defaultModel = "qwen-plus"
            ),
            AiProviderPreset(
                id = "glm",
                displayName = "智谱 GLM",
                baseUrl = "https://open.bigmodel.cn/api/paas/v4",
                defaultModel = "glm-4-flash"
            ),
            AiProviderPreset(
                id = "openai",
                displayName = "OpenAI",
                baseUrl = "https://api.openai.com/v1",
                defaultModel = "gpt-4o-mini"
            ),
            AiProviderPreset(
                id = "gemini",
                displayName = "Google Gemini (OpenAI 兼容)",
                baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
                defaultModel = "gemini-2.5-flash"
            ),
            AiProviderPreset(
                id = "custom",
                displayName = "自定义 OpenAI 兼容端点",
                baseUrl = "",
                defaultModel = ""
            )
        )

        private val KEY_AI_PRESET = stringPreferencesKey("ai_preset_id")
        private val KEY_AI_BASE_URL = stringPreferencesKey("ai_base_url")
        private val KEY_AI_API_KEY_ENC = stringPreferencesKey("ai_api_key_enc")
        private val KEY_AI_MODEL = stringPreferencesKey("ai_model_name")
        private val KEY_AI_ROUTING_MODE = stringPreferencesKey("ai_routing_mode")
        private val KEY_AI_JSON_FORMAT = booleanPreferencesKey("ai_json_response_format")

        private val KEY_REMINDER_OFFSETS = stringPreferencesKey("reminder_offsets_minutes")
        private val KEY_STRONG_THRESHOLD = intPreferencesKey("strong_threshold_minutes")
        private val KEY_STRONG_ENABLED = booleanPreferencesKey("global_strong_reminder_enabled")
        private val KEY_NOTIFY_AUTO_CAPTURE = booleanPreferencesKey("notify_on_auto_capture")
        private val KEY_CHAT_WHITELIST = stringPreferencesKey("chat_whitelist_keywords")
        private val KEY_NOTIFICATION_GUIDE_DONE = booleanPreferencesKey("notification_guide_done")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val mode = prefs[KEY_AI_ROUTING_MODE]?.let {
            runCatching { ParseRoutingMode.valueOf(it) }.getOrNull()
        } ?: ParseRoutingMode.SMART_ECO

        val offsets = prefs[KEY_REMINDER_OFFSETS]
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.filter { it > 0 }
            ?.distinct()
            ?.sortedDescending()
            ?.ifEmpty { null }
            ?: listOf(1440, 360, 120, 30)

        AppSettings(
            aiConfig = AiConfig(
                presetId = prefs[KEY_AI_PRESET] ?: "deepseek",
                baseUrl = prefs[KEY_AI_BASE_URL] ?: "https://api.deepseek.com/v1",
                apiKey = CryptoKeystore.decrypt(prefs[KEY_AI_API_KEY_ENC] ?: ""),
                modelName = prefs[KEY_AI_MODEL] ?: "deepseek-chat",
                routingMode = mode,
                useJsonResponseFormat = prefs[KEY_AI_JSON_FORMAT] ?: true
            ),
            reminderSettings = ReminderSettings(
                defaultOffsetsMinutes = offsets,
                strongReminderThresholdMinutes = prefs[KEY_STRONG_THRESHOLD] ?: 120,
                globalStrongReminderEnabled = prefs[KEY_STRONG_ENABLED] ?: true,
                notifyOnAutoCapture = prefs[KEY_NOTIFY_AUTO_CAPTURE] ?: true
            ),
            chatWhitelistKeywords = prefs[KEY_CHAT_WHITELIST]
                ?: "课程,班群,作业,通知,教务,实验,小组,汇报,答辩,考试",
            hasCompletedNotificationGuide = prefs[KEY_NOTIFICATION_GUIDE_DONE] ?: false
        )
    }

    suspend fun getSettingsSnapshot(): AppSettings = settingsFlow.first()

    suspend fun saveAiConfig(config: AiConfig) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_AI_PRESET] = config.presetId
            prefs[KEY_AI_BASE_URL] = config.baseUrl.trim()
            prefs[KEY_AI_API_KEY_ENC] = CryptoKeystore.encrypt(config.apiKey.trim())
            prefs[KEY_AI_MODEL] = config.modelName.trim()
            prefs[KEY_AI_ROUTING_MODE] = config.routingMode.name
            prefs[KEY_AI_JSON_FORMAT] = config.useJsonResponseFormat
        }
    }

    suspend fun saveReminderSettings(settings: ReminderSettings) {
        context.settingsDataStore.edit { prefs ->
            val cleaned = settings.defaultOffsetsMinutes
                .filter { it > 0 }
                .distinct()
                .sortedDescending()
                .ifEmpty { listOf(1440, 360, 120, 30) }
            prefs[KEY_REMINDER_OFFSETS] = cleaned.joinToString(",")
            prefs[KEY_STRONG_THRESHOLD] = settings.strongReminderThresholdMinutes.coerceIn(15, 720)
            prefs[KEY_STRONG_ENABLED] = settings.globalStrongReminderEnabled
            prefs[KEY_NOTIFY_AUTO_CAPTURE] = settings.notifyOnAutoCapture
        }
    }

    suspend fun saveChatWhitelistKeywords(keywords: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_CHAT_WHITELIST] = keywords.trim()
        }
    }

    suspend fun setNotificationGuideCompleted(completed: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_NOTIFICATION_GUIDE_DONE] = completed
        }
    }
}
