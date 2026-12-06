package com.ddlradar.app.parser

import com.ddlradar.app.data.db.DdlTaskEntity
import com.ddlradar.app.data.db.PlatformConfigEntity
import com.ddlradar.app.data.model.TaskType
import java.security.MessageDigest

data class IncomingMessage(
    val packageName: String = "",
    val appLabel: String = "",
    val title: String = "",
    val content: String,
    val postedAtMillis: Long = System.currentTimeMillis(),
    val notificationKey: String = "",
    val forcedPlatformId: Long? = null,
    val isManualInput: Boolean = false,
    val imageBase64DataUrl: String? = null,
    val extraDeepLink: String = ""
) {
    fun combinedText(): String = listOf(title.trim(), content.trim())
        .filter { it.isNotEmpty() }
        .joinToString("\n")
}

enum class ParseConfidence(val score: Float) {
    HIGH(0.92f),
    MEDIUM(0.65f),
    LOW(0.30f)
}

data class MatchedPlatform(
    val platform: PlatformConfigEntity?,
    val matchedVia: String,
    val extractedUrl: String = "",
    val effectiveUrl: String = ""
)

data class NoiseFilterResult(
    val passed: Boolean,
    val score: Int,
    val reason: String,
    val matchedTaskKeywords: List<String> = emptyList(),
    val matchedTimeKeywords: List<String> = emptyList()
)

data class ParsedDateTime(
    val epochMillis: Long,
    val matchedText: String,
    val isExactTime: Boolean,
    val confidence: Float
)

data class LocalParseResult(
    val courseName: String,
    val title: String,
    val taskType: TaskType,
    val parsedDateTime: ParsedDateTime?,
    val locationOrPlatform: String,
    val submissionRequirement: String,
    val extractedUrl: String,
    val isExtensionUpdate: Boolean,
    val confidence: ParseConfidence,
    val matchedPlatformOverride: MatchedPlatform? = null
)

data class AiParseResult(
    val isDdl: Boolean,
    val courseName: String = "",
    val title: String = "",
    val taskType: TaskType = TaskType.OTHER,
    val deadlineIso: String? = null,
    val locationOrPlatform: String = "",
    val submissionRequirement: String = "",
    val extractedUrl: String = "",
    val confidence: Float = 0.85f,
    val needsReview: Boolean = false,
    val reasoning: String = ""
)

data class AiBatchParseResult(
    val isDdl: Boolean,
    val tasks: List<AiParseResult> = emptyList(),
    val reasoning: String = ""
)

data class ParsedTaskCandidate(
    val task: DdlTaskEntity,
    val isExtensionUpdate: Boolean,
    val summaryNote: String
)

sealed interface ExtractionOutcome {
    data class Success(val candidates: List<ParsedTaskCandidate>) : ExtractionOutcome {
        constructor(candidate: ParsedTaskCandidate) : this(listOf(candidate))
        val candidate: ParsedTaskCandidate get() = candidates.first()
    }

    data class RejectedByNoise(val reason: String) : ExtractionOutcome
    data class RejectedByAi(val reason: String) : ExtractionOutcome
    data class Failed(
        val reason: String,
        val fallbackCandidates: List<ParsedTaskCandidate> = emptyList()
    ) : ExtractionOutcome {
        constructor(reason: String, fallbackCandidate: ParsedTaskCandidate?) : this(
            reason = reason,
            fallbackCandidates = listOfNotNull(fallbackCandidate)
        )
        val fallbackCandidate: ParsedTaskCandidate? get() = fallbackCandidates.firstOrNull()
    }
}

object HashingUtils {
    fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun normalizeForFingerprint(text: String): String =
        text.lowercase()
            .replace(Regex("[\\s\\p{Punct}，。！？、；：【】《》（）“”‘’]+"), "")
            .take(64)
}
