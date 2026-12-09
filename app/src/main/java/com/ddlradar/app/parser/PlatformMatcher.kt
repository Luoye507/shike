package com.ddlradar.app.parser

import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.PlatformType
import java.net.URI

object PlatformMatcher {

    private val URL_OR_SCHEME_REGEX = Regex(
        """((?:https?://|weixin://|alipays://|mqqapi://|anso://|chaoxing://|fystart://|dingtalk://)[^\s\u4e00-\u9fa5，。；！？、）】》"'<>]+)""",
        RegexOption.IGNORE_CASE
    )

    fun extractFirstUrlOrScheme(text: String): String {
        val raw = URL_OR_SCHEME_REGEX.find(text)?.groupValues?.getOrNull(1).orEmpty()
        return raw.trimEnd('.', ',', ';', ')', ']', '}')
    }

    fun match(
        message: IncomingMessage,
        platforms: List<PlatformConfigEntity>
    ): MatchedPlatform {
        val combined = message.combinedText()
        val combinedLower = combined.lowercase()
        val extractedUrl = extractFirstUrlOrScheme(combined).ifBlank {
            extractFirstUrlOrScheme(message.extraDeepLink)
        }
        val enabledPlatforms = platforms.filter { it.isEnabled }

        // 0. Explicitly selected platform (manual parse or edit)
        if (message.forcedPlatformId != null) {
            val forced = platforms.firstOrNull { it.id == message.forcedPlatformId }
            if (forced != null) {
                return MatchedPlatform(
                    platform = forced,
                    matchedVia = "manual_selected",
                    extractedUrl = extractedUrl,
                    effectiveUrl = extractedUrl.ifBlank { forced.targetUrlOrScheme }
                )
            }
        }

        // 1. Check Mini-Program platforms first so WeChat/QQ mini-program notices elevate accurately
        val miniMatch = enabledPlatforms
            .filter { it.type == PlatformType.MINI_PROGRAM }
            .firstOrNull { p -> matchesNameKeywordOrUrl(p, combinedLower, extractedUrl) }
        if (miniMatch != null) {
            return MatchedPlatform(
                platform = miniMatch,
                matchedVia = "mini_program_keyword",
                extractedUrl = extractedUrl,
                effectiveUrl = extractedUrl.ifBlank { miniMatch.targetUrlOrScheme }
            )
        }

        // 2. Check Website platforms by URL host or keywords (e.g. 教务系统, PTA, Canvas, Moodle)
        val webMatch = enabledPlatforms
            .filter { it.type == PlatformType.WEBSITE }
            .firstOrNull { p -> matchesWebsite(p, combinedLower, extractedUrl) }
        if (webMatch != null) {
            return MatchedPlatform(
                platform = webMatch,
                matchedVia = "website_keyword_or_domain",
                extractedUrl = extractedUrl,
                effectiveUrl = extractedUrl.ifBlank { webMatch.targetUrlOrScheme }
            )
        }

        // 3. Check Native App by exact packageName
        if (message.packageName.isNotBlank()) {
            val pkgMatch = enabledPlatforms.firstOrNull {
                it.type == PlatformType.NATIVE_APP &&
                    it.packageName.equals(message.packageName, ignoreCase = true)
            }
            if (pkgMatch != null) {
                return MatchedPlatform(
                    platform = pkgMatch,
                    matchedVia = "package_name",
                    extractedUrl = extractedUrl,
                    effectiveUrl = extractedUrl.ifBlank { pkgMatch.targetUrlOrScheme }
                )
            }
        }

        // 4. For manual pasted text (no packageName), match Native App by name/keywords
        val appKeywordMatch = enabledPlatforms
            .filter { it.type == PlatformType.NATIVE_APP && !it.isChatApp }
            .firstOrNull { p -> matchesNameKeywordOrUrl(p, combinedLower, extractedUrl) }
            ?: enabledPlatforms
                .filter { it.type == PlatformType.NATIVE_APP }
                .firstOrNull { p -> matchesNameKeywordOrUrl(p, combinedLower, extractedUrl) }

        if (appKeywordMatch != null) {
            return MatchedPlatform(
                platform = appKeywordMatch,
                matchedVia = "native_app_keyword",
                extractedUrl = extractedUrl,
                effectiveUrl = extractedUrl.ifBlank { appKeywordMatch.targetUrlOrScheme }
            )
        }

        return MatchedPlatform(
            platform = null,
            matchedVia = "unmatched",
            extractedUrl = extractedUrl,
            effectiveUrl = extractedUrl
        )
    }

    private fun matchesWebsite(
        platform: PlatformConfigEntity,
        textLower: String,
        extractedUrl: String
    ): Boolean {
        if (extractedUrl.isNotBlank() && platform.targetUrlOrScheme.isNotBlank()) {
            val extractedHost = extractHost(extractedUrl)
            val platformHost = extractHost(platform.targetUrlOrScheme)
            if (extractedHost.isNotBlank() && platformHost.isNotBlank() &&
                (extractedHost.equals(platformHost, ignoreCase = true) ||
                    extractedHost.endsWith(".$platformHost", ignoreCase = true))
            ) {
                return true
            }
        }
        return matchesNameKeywordOrUrl(platform, textLower, extractedUrl)
    }

    private fun matchesNameKeywordOrUrl(
        platform: PlatformConfigEntity,
        textLower: String,
        extractedUrl: String
    ): Boolean {
        val nameLower = platform.name.trim().lowercase()
        if (nameLower.length >= 2 && containsKeyword(textLower, nameLower)) {
            return true
        }
        if (extractedUrl.isNotBlank() && platform.targetUrlOrScheme.isNotBlank()) {
            val extractedHost = extractHost(extractedUrl)
            val targetHost = extractHost(platform.targetUrlOrScheme)
            if (targetHost.isNotBlank() && (extractedHost.equals(targetHost, ignoreCase = true) ||
                    extractedHost.endsWith(".$targetHost", ignoreCase = true))) return true
            if (extractedUrl.equals(platform.targetUrlOrScheme.trim(), ignoreCase = true)) return true
        }
        return platform.keywordList().any { kw ->
            kw.length >= 2 && containsKeyword(textLower, kw.lowercase())
        }
    }

    private fun containsKeyword(text: String, keyword: String): Boolean =
        if (keyword.all { it.code < 128 }) {
            Regex("(?<![a-z0-9_])${Regex.escape(keyword)}(?![a-z0-9_])", RegexOption.IGNORE_CASE)
                .containsMatchIn(text)
        } else text.contains(keyword, ignoreCase = true)

    private fun extractHost(url: String): String =
        runCatching { URI(url).host.orEmpty() }.getOrDefault("")
}
