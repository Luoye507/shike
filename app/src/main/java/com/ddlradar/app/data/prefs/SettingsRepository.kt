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

enum class UpdateSourceMode(val label: String) {
    CUSTOM_JSON("自定义 JSON / 局域网"),
    GITHUB_RELEASE("GitHub Releases")
}

data class UpdateConfig(
    val sourceMode: UpdateSourceMode = UpdateSourceMode.GITHUB_RELEASE,
    val customManifestUrl: String = "",
    val githubRepo: String = DEFAULT_GITHUB_REPO,
    val githubMirrorPrefix: String = "",
    val autoCheckOnStart: Boolean = true,
    val ignoredVersionCode: Int = 0
) {
    val isConfigured: Boolean
        get() = when (sourceMode) {
            UpdateSourceMode.CUSTOM_JSON -> customManifestUrl.trim().isNotEmpty()
            UpdateSourceMode.GITHUB_RELEASE -> normalizeGithubRepo(githubRepo).isNotEmpty()
        }

    companion object {
        const val DEFAULT_GITHUB_REPO = "Luoye507/shike"

        fun normalizeGithubRepo(raw: String): String {
            val cleaned = raw.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .trim('/')
            val parts = cleaned.split('/').filter { it.isNotBlank() }
            return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else ""
        }
    }
}

data class AppSettings(
    val aiConfig: AiConfig = AiConfig(),
    val reminderSettings: ReminderSettings = ReminderSettings(),
    val updateConfig: UpdateConfig = UpdateConfig(),
    val chatWhitelistKeywords: String = "课程,班群,作业,通知,教务,实验,小组,汇报,答辩,考试",
    val hasCompletedNotificationGuide: Boolean = false,
    val tapCardDirectJump: Boolean = true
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

        private val KEY_UPDATE_SOURCE_MODE = stringPreferencesKey("update_source_mode")
        private val KEY_UPDATE_CUSTOM_URL = stringPreferencesKey("update_custom_manifest_url")
        private val KEY_UPDATE_GITHUB_REPO = stringPreferencesKey("update_github_repo")
        private val KEY_UPDATE_GITHUB_MIRROR = stringPreferencesKey("update_github_mirror_prefix")
        private val KEY_UPDATE_AUTO_CHECK = booleanPreferencesKey("update_auto_check_on_start")
        private val KEY_UPDATE_IGNORED_VERSION = intPreferencesKey("update_ignored_version_code")
        private val KEY_TAP_CARD_DIRECT_JUMP = booleanPreferencesKey("tap_card_direct_jump")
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

        val updateMode = prefs[KEY_UPDATE_SOURCE_MODE]?.let {
            runCatching { UpdateSourceMode.valueOf(it) }.getOrNull()
        } ?: UpdateSourceMode.GITHUB_RELEASE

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
            updateConfig = UpdateConfig(
                sourceMode = updateMode,
                customManifestUrl = prefs[KEY_UPDATE_CUSTOM_URL] ?: "",
                githubRepo = prefs[KEY_UPDATE_GITHUB_REPO] ?: UpdateConfig.DEFAULT_GITHUB_REPO,
                githubMirrorPrefix = prefs[KEY_UPDATE_GITHUB_MIRROR] ?: "",
                autoCheckOnStart = prefs[KEY_UPDATE_AUTO_CHECK] ?: true,
                ignoredVersionCode = prefs[KEY_UPDATE_IGNORED_VERSION] ?: 0
            ),
            chatWhitelistKeywords = prefs[KEY_CHAT_WHITELIST]
                ?: "课程,班群,作业,通知,教务,实验,小组,汇报,答辩,考试",
            hasCompletedNotificationGuide = prefs[KEY_NOTIFICATION_GUIDE_DONE] ?: false,
            tapCardDirectJump = prefs[KEY_TAP_CARD_DIRECT_JUMP] ?: true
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

    suspend fun saveUpdateConfig(config: UpdateConfig) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_UPDATE_SOURCE_MODE] = config.sourceMode.name
            prefs[KEY_UPDATE_CUSTOM_URL] = config.customManifestUrl.trim()
            prefs[KEY_UPDATE_GITHUB_REPO] = config.githubRepo.trim()
            prefs[KEY_UPDATE_GITHUB_MIRROR] = config.githubMirrorPrefix.trim()
            prefs[KEY_UPDATE_AUTO_CHECK] = config.autoCheckOnStart
            prefs[KEY_UPDATE_IGNORED_VERSION] = config.ignoredVersionCode
        }
    }

    suspend fun setIgnoredUpdateVersion(versionCode: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_UPDATE_IGNORED_VERSION] = versionCode
        }
    }

    suspend fun setTapCardDirectJump(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_TAP_CARD_DIRECT_JUMP] = enabled
        }
    }
}
