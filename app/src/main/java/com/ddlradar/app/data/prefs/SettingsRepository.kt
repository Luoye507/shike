package com.ddlradar.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "ddl_radar_settings")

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
    val reminderSettings: ReminderSettings = ReminderSettings(),
    val updateConfig: UpdateConfig = UpdateConfig(),
    val chatWhitelistKeywords: String = DEFAULT_CHAT_WHITELIST,
    val hasCompletedNotificationGuide: Boolean = false,
    val tapCardDirectJump: Boolean = true,
    val dailyDigestEnabled: Boolean = true,
    val dailyDigestHour: Int = DEFAULT_DIGEST_HOUR
) {
    fun chatWhitelistList(): List<String> =
        sanitizeChatWhitelist(chatWhitelistKeywords)
            .split(',', '，', ';', '；', '\n', '、')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    companion object {
        const val DEFAULT_DIGEST_HOUR = 8
        const val DEFAULT_CHAT_WHITELIST = "课程,班群,作业,通知,教务,实验,小组,汇报,答辩,考试"

        private val MOJIBAKE_MARKERS = listOf(
            "璇剧▼",
            "鐝兢",
            "浣滀笟",
            "閫氱煡",
            "鏁欏姟",
            "瀹為獙",
            "灏忕粍",
            "姹囨姤",
            "绛旇京",
            "鑰冭瘯"
        )

        fun isMojibakeWhitelist(value: String): Boolean =
            value.contains('\uFFFD') || MOJIBAKE_MARKERS.any { value.contains(it) }

        fun sanitizeChatWhitelist(raw: String?): String = when {
            raw == null -> DEFAULT_CHAT_WHITELIST
            isMojibakeWhitelist(raw) -> DEFAULT_CHAT_WHITELIST
            else -> raw
        }
    }
}

class SettingsRepository(private val context: Context) {

    companion object {
        private val KEY_AI_PRESET = stringPreferencesKey("ai_preset_id")
        private val KEY_AI_BASE_URL = stringPreferencesKey("ai_base_url")
        private val KEY_AI_API_KEY_ENC = stringPreferencesKey("ai_api_key_enc")
        private val KEY_AI_MODEL = stringPreferencesKey("ai_model_name")
        private val KEY_AI_ROUTING_MODE = stringPreferencesKey("ai_routing_mode")
        private val KEY_AI_JSON_FORMAT = booleanPreferencesKey("ai_json_response_format")
        private val LEGACY_AI_KEYS = setOf(KEY_AI_PRESET, KEY_AI_BASE_URL, KEY_AI_API_KEY_ENC, KEY_AI_MODEL, KEY_AI_ROUTING_MODE, KEY_AI_JSON_FORMAT)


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
        private val KEY_DAILY_DIGEST_ENABLED = booleanPreferencesKey("daily_digest_enabled")
        private val KEY_DAILY_DIGEST_HOUR = intPreferencesKey("daily_digest_hour")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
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
            chatWhitelistKeywords = AppSettings.sanitizeChatWhitelist(prefs[KEY_CHAT_WHITELIST]),
            hasCompletedNotificationGuide = prefs[KEY_NOTIFICATION_GUIDE_DONE] ?: false,
            tapCardDirectJump = prefs[KEY_TAP_CARD_DIRECT_JUMP] ?: true,
            dailyDigestEnabled = prefs[KEY_DAILY_DIGEST_ENABLED] ?: true,
            dailyDigestHour = (prefs[KEY_DAILY_DIGEST_HOUR] ?: AppSettings.DEFAULT_DIGEST_HOUR).coerceIn(0, 23)
        )
    }

    suspend fun getSettingsSnapshot(): AppSettings = settingsFlow.first()

    suspend fun clearLegacyAiSettings() {
        context.settingsDataStore.edit { prefs -> LEGACY_AI_KEYS.forEach { prefs.remove(it) } }
        CryptoKeystore.clearLegacyKey()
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
            prefs[KEY_CHAT_WHITELIST] = AppSettings.sanitizeChatWhitelist(keywords).trim()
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

    suspend fun saveDailyDigest(enabled: Boolean, hour: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[KEY_DAILY_DIGEST_ENABLED] = enabled
            prefs[KEY_DAILY_DIGEST_HOUR] = hour.coerceIn(0, 23)
        }
    }
}
