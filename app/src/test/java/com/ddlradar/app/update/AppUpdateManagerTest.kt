package com.ddlradar.app.update

import com.ddlradar.app.data.prefs.UpdateConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    private val manager = AppUpdateManager()

    @Test
    fun parseCustomManifestResolvesRelativeChineseApkUrlAndSha256() {
        val raw = """
            {
              "versionCode": 6,
              "versionName": "v1.4.0",
              "apkUrl": "拾刻-v1.4.0.apk",
              "fileSizeBytes": 21391683,
              "sha256": "a1b2c3d4e5f60718293a4b5c6d7e8f901234567890abcdef1234567890abcdef",
              "forceUpdate": false,
              "changelog": "新增局域网在线更新"
            }
        """.trimIndent()

        val release = manager.parseCustomManifestJson(raw, "http://192.168.1.8:8765/update.json")
        assertEquals(6, release.versionCode)
        assertEquals("1.4.0", release.versionName)
        assertEquals(
            "http://192.168.1.8:8765/%E6%8B%BE%E5%88%BB-v1.4.0.apk",
            release.downloadUrl
        )
        assertEquals(21391683L, release.fileSizeBytes)
        assertEquals("a1b2c3d4e5f60718293a4b5c6d7e8f901234567890abcdef1234567890abcdef", release.sha256)
    }

    @Test
    fun parseGithubReleaseExtractsApkMirrorAndChecksumFromNotes() {
        val sha = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val raw = """
            {
              "tag_name": "v1.4.0",
              "name": "拾刻 v1.4.0",
              "body": "优化多任务解析\nversionCode: 6\nSHA-256: $sha",
              "published_at": "2026-12-07T08:00:00Z",
              "assets": [
                {
                  "name": "changelog.txt",
                  "size": 100,
                  "browser_download_url": "https://github.com/demo/shike/releases/download/v1.4.0/changelog.txt"
                },
                {
                  "name": "shike-v1.4.0.apk",
                  "size": 21500000,
                  "browser_download_url": "https://github.com/demo/shike/releases/download/v1.4.0/shike-v1.4.0.apk"
                }
              ]
            }
        """.trimIndent()

        val release = manager.parseGithubReleaseJson(raw, "https://gh-proxy.com")
        assertEquals(6, release.versionCode)
        assertEquals("1.4.0", release.versionName)
        assertEquals(sha, release.sha256)
        assertEquals(
            "https://gh-proxy.com/https://github.com/demo/shike/releases/download/v1.4.0/shike-v1.4.0.apk",
            release.downloadUrl
        )
    }

    @Test
    fun versionComparisonAndGithubRepoNormalizationWorkAccurately() {
        assertTrue(AppUpdateManager.isNewerVersion(6, "1.3.0", 5, "1.3.0"))
        assertFalse(AppUpdateManager.isNewerVersion(5, "1.4.0", 5, "1.3.0"))
        assertTrue(AppUpdateManager.isNewerVersion(0, "v1.4.0", 5, "1.3.0"))
        assertFalse(AppUpdateManager.isNewerVersion(0, "1.3.0", 5, "1.3.0"))
        assertFalse(AppUpdateManager.isNewerVersion(0, "1.2.9", 5, "1.3.0"))

        assertEquals("alice/shike", UpdateConfig.normalizeGithubRepo("https://github.com/alice/shike/releases"))
        assertEquals("alice/shike", UpdateConfig.normalizeGithubRepo("alice/shike"))
        assertEquals("Luoye507/shike", UpdateConfig().githubRepo)
    }

    @Test
    fun mirrorPrefixIsIdempotentAndGithubRedirectManifestResolvesApkUrl() {
        val base = "https://github.com/Luoye507/shike/releases/download/v1.3.1/shike-v1.3.1.apk"
        val once = AppUpdateManager.applyMirrorPrefix(base, "https://ghfast.top/")
        val twice = AppUpdateManager.applyMirrorPrefix(once, "https://ghfast.top")
        assertEquals("https://ghfast.top/$base", once)
        assertEquals(once, twice)

        val manifest = """
            {"versionCode": 6, "versionName": "1.3.1", "apkUrl": "shike-v1.3.1.apk"}
        """.trimIndent()
        val parsed = manager.parseCustomManifestJson(
            manifest,
            "https://github.com/Luoye507/shike/releases/download/v1.3.1/update.json"
        )
        assertEquals(base, parsed.downloadUrl)
    }
}
