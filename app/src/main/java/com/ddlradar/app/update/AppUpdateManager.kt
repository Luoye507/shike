package com.ddlradar.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.ddlradar.app.BuildConfig
import com.ddlradar.app.data.prefs.UpdateConfig
import com.ddlradar.app.data.prefs.UpdateSourceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class UpdateReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    val changelog: String,
    val sha256: String = "",
    val fileSizeBytes: Long = 0L,
    val forceUpdate: Boolean = false,
    val publishedAt: String = "",
    val sourceLabel: String = ""
)

sealed interface UpdateCheckResult {
    data class Available(val release: UpdateReleaseInfo) : UpdateCheckResult
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int,
        val remoteVersionName: String? = null
    ) : UpdateCheckResult
    data object NotConfigured : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

data class DownloadProgress(
    val bytesRead: Long,
    val totalBytes: Long
) {
    val fraction: Float?
        get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
}

class AppUpdateManager(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun checkForUpdate(
        config: UpdateConfig,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (!config.isConfigured) {
            return@withContext UpdateCheckResult.NotConfigured
        }

        runCatching {
            val release = when (config.sourceMode) {
                UpdateSourceMode.CUSTOM_JSON -> fetchFromCustomManifest(config.customManifestUrl.trim())
                UpdateSourceMode.GITHUB_RELEASE -> fetchFromGithubRelease(
                    repoRaw = config.githubRepo,
                    mirrorPrefix = config.githubMirrorPrefix.trim()
                )
            }

            if (isNewerVersion(release.versionCode, release.versionName, currentVersionCode, currentVersionName)) {
                UpdateCheckResult.Available(release)
            } else {
                UpdateCheckResult.UpToDate(
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode,
                    remoteVersionName = release.versionName
                )
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.message ?: "检查更新失败，请检查网络连接或更新源地址")
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: UpdateReleaseInfo,
        onProgress: (DownloadProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeVer = release.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val finalFile = File(updatesDir, "shike-v$safeVer.apk")
        val partFile = File(updatesDir, "shike-v$safeVer.apk.part")

        runCatching {
            // Reuse already-downloaded APK if valid and matching SHA-256
            if (finalFile.exists() && isValidApkArchive(finalFile)) {
                val expectedHash = release.sha256.trim()
                if (expectedHash.isBlank() || computeFileSha256(finalFile).equals(expectedHash, ignoreCase = true)) {
                    val size = finalFile.length()
                    onProgress(DownloadProgress(size, size))
                    return@runCatching finalFile
                } else {
                    finalFile.delete()
                }
            }

            if (partFile.exists()) partFile.delete()

            val request = Request.Builder()
                .url(release.downloadUrl)
                .header("User-Agent", "Shike-Android-Updater/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("下载失败（HTTP ${response.code}）")
                }
                val body = response.body ?: throw IllegalStateException("服务器返回空安装包内容")
                val headerLen = body.contentLength()
                val totalBytes = if (headerLen > 0L) headerLen else release.fileSizeBytes
                var lastReportTime = 0L

                onProgress(DownloadProgress(0L, totalBytes))

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            if (now - lastReportTime >= 100L) {
                                lastReportTime = now
                                onProgress(DownloadProgress(downloaded, totalBytes))
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(DownloadProgress(downloaded, if (totalBytes > 0L) totalBytes else downloaded))
            }

            if (downloaded <= 0L || !isValidApkArchive(partFile)) {
                partFile.delete()
                throw IllegalStateException("下载的文件不是有效的 Android APK 安装包，请检查下载链接")
            }

            val expectedHash = release.sha256.trim()
            if (expectedHash.isNotBlank()) {
                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                    partFile.delete()
                    throw IllegalStateException("安装包 SHA-256 完整性校验失败，文件可能已损坏，请重新下载")
                }
            }

            // Clean up older cached APKs before placing the fresh one
            updatesDir.listFiles()?.forEach { f ->
                if (f != partFile && f.name.endsWith(".apk")) {
                    f.delete()
                }
            }
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            finalFile
        }.onFailure {
            if (partFile.exists()) partFile.delete()
        }
    }

    private fun fetchFromCustomManifest(rawUrl: String): UpdateReleaseInfo {
        val url = normalizeHttpUrl(rawUrl)
        val request = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-cache")
            .header("User-Agent", "Shike-Android-Updater/${BuildConfig.VERSION_NAME}")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("获取更新清单失败（HTTP ${response.code}）")
            }
            val finalUrl = response.request.url.toString()
            return parseCustomManifestJson(body, finalUrl)
        }
    }

    private fun fetchFromGithubRelease(repoRaw: String, mirrorPrefix: String): UpdateReleaseInfo {
        val normalizedRepo = UpdateConfig.normalizeGithubRepo(repoRaw)
        require(normalizedRepo.isNotBlank()) { "请填写正确的 GitHub 仓库格式，如：用户名/仓库名" }

        val apiUrl = "https://api.github.com/repos/$normalizedRepo/releases/latest"
        val apiAttempt = runCatching {
            val request = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Shike-Android-Updater/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    if (response.code == 404) {
                        throw IllegalStateException("未找到公开的 GitHub Release（HTTP 404）")
                    }
                    throw IllegalStateException("请求 GitHub Releases 失败（HTTP ${response.code}）")
                }
                parseGithubReleaseJson(body, mirrorPrefix)
            }
        }
        if (apiAttempt.isSuccess) return apiAttempt.getOrThrow()

        // Fallback: fetch update.json directly from GitHub latest release download (no API rate limit; supports mirror)
        val rawManifestUrl = "https://github.com/$normalizedRepo/releases/latest/download/update.json"
        val manifestCandidates = buildList {
            if (mirrorPrefix.isNotBlank()) add(applyMirrorPrefix(rawManifestUrl, mirrorPrefix))
            add(rawManifestUrl)
        }.distinct()

        for (candidateUrl in manifestCandidates) {
            val fallback = runCatching {
                val parsed = fetchFromCustomManifest(candidateUrl)
                val resolvedApkUrl = if (
                    parsed.downloadUrl.contains("githubusercontent.com", ignoreCase = true) &&
                    parsed.versionName.isNotBlank()
                ) {
                    val fileName = parsed.downloadUrl.substringAfterLast('/').substringBefore('?')
                    "https://github.com/$normalizedRepo/releases/download/v${parsed.versionName}/$fileName"
                } else {
                    parsed.downloadUrl
                }
                val finalApkUrl = if (mirrorPrefix.isNotBlank()) {
                    applyMirrorPrefix(resolvedApkUrl, mirrorPrefix)
                } else {
                    resolvedApkUrl
                }
                parsed.copy(
                    downloadUrl = finalApkUrl,
                    sourceLabel = "GitHub Releases"
                )
            }
            if (fallback.isSuccess) return fallback.getOrThrow()
        }

        throw apiAttempt.exceptionOrNull()
            ?: IllegalStateException("请求 GitHub Releases 失败，请检查网络或配置下载加速镜像")
    }

    internal fun parseCustomManifestJson(rawJson: String, manifestUrl: String): UpdateReleaseInfo {
        val dto = json.decodeFromString(CustomManifestDto.serializer(), rawJson.trim())
        val rawApkUrl = dto.apkUrl.ifBlank { dto.apkUrlSnake }
            .ifBlank { dto.downloadUrl }
            .ifBlank { dto.downloadUrlSnake }
            .trim()
        require(rawApkUrl.isNotBlank()) { "更新清单缺少 apkUrl / downloadUrl 字段" }

        val resolvedUrl = resolveDownloadUrl(manifestUrl, rawApkUrl)
        val versionCode = if (dto.versionCode > 0) dto.versionCode else dto.versionCodeSnake
        val versionName = dto.versionName.ifBlank { dto.versionNameSnake }.ifBlank { "v$versionCode" }
        val changelog = dto.changelog.ifBlank { dto.releaseNotes }.ifBlank { dto.releaseNotesSnake }
            .ifBlank { "优化体验与问题修复" }
        val sha256 = dto.sha256.ifBlank { dto.apkSha256 }.trim()
        val fileSize = if (dto.fileSizeBytes > 0L) dto.fileSizeBytes else dto.fileSizeBytesSnake
        val force = dto.forceUpdate || dto.forceUpdateSnake
        val published = dto.publishedAt.ifBlank { dto.publishedAtSnake }

        return UpdateReleaseInfo(
            versionCode = versionCode,
            versionName = versionName.removePrefix("v").removePrefix("V"),
            downloadUrl = resolvedUrl,
            changelog = changelog,
            sha256 = sha256,
            fileSizeBytes = fileSize,
            forceUpdate = force,
            publishedAt = published,
            sourceLabel = "自定义更新源"
        )
    }

    internal fun parseGithubReleaseJson(rawJson: String, mirrorPrefix: String = ""): UpdateReleaseInfo {
        val dto = json.decodeFromString(GithubReleaseDto.serializer(), rawJson.trim())
        val apkAsset = dto.assets.firstOrNull { asset ->
            asset.name.endsWith(".apk", ignoreCase = true)
        } ?: throw IllegalStateException("该 GitHub Release 未附带 .apk 安装包资源")

        val rawUrl = apkAsset.browserDownloadUrl.trim()
        require(rawUrl.isNotBlank()) { "Release 中的 APK 下载链接为空" }

        val finalUrl = applyMirrorPrefix(rawUrl, mirrorPrefix)
        val body = dto.body.orEmpty().trim()
        val parsedCode = extractVersionCodeFromNotes(body)
        val parsedSha256 = extractSha256FromNotes(body)
        val cleanVer = dto.tagName.trim().removePrefix("v").removePrefix("V")
            .ifBlank { dto.name.trim().removePrefix("v").removePrefix("V") }

        return UpdateReleaseInfo(
            versionCode = parsedCode,
            versionName = cleanVer.ifBlank { "latest" },
            downloadUrl = finalUrl,
            changelog = body.ifBlank { "新版本已发布，推荐升级体验。" },
            sha256 = parsedSha256,
            fileSizeBytes = apkAsset.size,
            forceUpdate = false,
            publishedAt = dto.publishedAt.orEmpty(),
            sourceLabel = "GitHub Releases"
        )
    }

    companion object {
        private val SHA256_REGEX = Regex("""(?i)(?:sha[-_]?256)\s*[:：=]\s*([0-9a-f]{64})""")
        private val VERSION_CODE_REGEX = Regex("""(?i)(?:versionCode|version_code|build)\s*[:：=]\s*(\d+)""")

        fun normalizeHttpUrl(raw: String): String {
            val trimmed = raw.trim()
            return if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }

        fun resolveDownloadUrl(manifestUrl: String, apkUrl: String): String {
            if (apkUrl.startsWith("http://", ignoreCase = true) ||
                apkUrl.startsWith("https://", ignoreCase = true)
            ) {
                return apkUrl
            }
            val encodedRelative = apkUrl.split('/').joinToString("/") { segment ->
                if (segment.isEmpty() || segment == "." || segment == ".." || segment.all { it.code < 128 && it != ' ' }) {
                    segment
                } else {
                    URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
                }
            }
            return runCatching {
                URI(manifestUrl).resolve(encodedRelative).toString()
            }.getOrElse { apkUrl }
        }

        fun applyMirrorPrefix(url: String, mirrorPrefix: String): String {
            val prefix = mirrorPrefix.trim()
            if (prefix.isEmpty()) return url
            val normalizedPrefix = if (prefix.endsWith("/")) prefix else "$prefix/"
            if (url.startsWith(normalizedPrefix, ignoreCase = true)) return url
            return "$normalizedPrefix$url"
        }

        fun extractSha256FromNotes(notes: String): String =
            SHA256_REGEX.find(notes)?.groupValues?.getOrNull(1).orEmpty()

        fun extractVersionCodeFromNotes(notes: String): Int =
            VERSION_CODE_REGEX.find(notes)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        fun isNewerVersion(
            remoteVersionCode: Int,
            remoteVersionName: String,
            currentVersionCode: Int,
            currentVersionName: String
        ): Boolean {
            if (remoteVersionCode > 0) {
                return remoteVersionCode > currentVersionCode
            }
            return compareSemVer(remoteVersionName, currentVersionName) > 0
        }

        fun compareSemVer(a: String, b: String): Int {
            val partsA = parseSemVerParts(a)
            val partsB = parseSemVerParts(b)
            val len = maxOf(partsA.size, partsB.size)
            for (i in 0 until len) {
                val va = partsA.getOrElse(i) { 0 }
                val vb = partsB.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }

        private fun parseSemVerParts(ver: String): List<Int> {
            val clean = ver.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            return clean.split('.')
                .map { seg -> seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        }

        private fun isValidApkArchive(file: File): Boolean {
            if (!file.exists() || file.length() < 1024L) return false
            return runCatching {
                file.inputStream().use { s ->
                    val b0 = s.read()
                    val b1 = s.read()
                    b0 == 0x50 && b1 == 0x4B // 'P', 'K' ZIP header
                }
            }.getOrDefault(false)
        }

        private fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "未知大小"
            val mb = bytes / (1024.0 * 1024.0)
            return if (mb >= 1.0) String.format("%.1f MB", mb)
            else String.format("%.0f KB", bytes / 1024.0)
        }
    }

    @Serializable
    private data class CustomManifestDto(
        val versionCode: Int = 0,
        @SerialName("version_code") val versionCodeSnake: Int = 0,
        val versionName: String = "",
        @SerialName("version_name") val versionNameSnake: String = "",
        val apkUrl: String = "",
        @SerialName("apk_url") val apkUrlSnake: String = "",
        val downloadUrl: String = "",
        @SerialName("download_url") val downloadUrlSnake: String = "",
        val changelog: String = "",
        val releaseNotes: String = "",
        @SerialName("release_notes") val releaseNotesSnake: String = "",
        val sha256: String = "",
        @SerialName("apk_sha256") val apkSha256: String = "",
        val fileSizeBytes: Long = 0L,
        @SerialName("file_size_bytes") val fileSizeBytesSnake: Long = 0L,
        val forceUpdate: Boolean = false,
        @SerialName("force_update") val forceUpdateSnake: Boolean = false,
        val publishedAt: String = "",
        @SerialName("published_at") val publishedAtSnake: String = ""
    )

    @Serializable
    private data class GithubReleaseDto(
        @SerialName("tag_name") val tagName: String = "",
        val name: String = "",
        val body: String? = null,
        @SerialName("published_at") val publishedAt: String? = null,
        val assets: List<GithubAssetDto> = emptyList()
    )

    @Serializable
    private data class GithubAssetDto(
        val name: String = "",
        val size: Long = 0L,
        @SerialName("browser_download_url") val browserDownloadUrl: String = ""
    )
}

object ApkInstaller {

    fun canRequestPackageInstalls(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun openUnknownSourcesSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun installApk(context: Context, apkFile: File): Result<Unit> = runCatching {
        require(apkFile.exists()) { "安装包文件不存在，请重新下载" }
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    fun openInBrowser(context: Context, url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}
