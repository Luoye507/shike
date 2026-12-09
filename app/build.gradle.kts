import java.security.MessageDigest
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.ddlradar.app"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.ddlradar.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 9
        versionName = "1.5.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

// Guard against AGP incremental APK caching on Windows non-ASCII paths and emit versioned APK copy
tasks.matching { it.name == "packageDebug" }.configureEach {
    doFirst {
        val debugDir = layout.buildDirectory.dir("outputs/apk/debug").get().asFile
        val staleApk = File(debugDir, "app-debug.apk")
        if (staleApk.exists()) {
            staleApk.delete()
        }
    }
    doLast {
        val debugDir = layout.buildDirectory.dir("outputs/apk/debug").get().asFile
        val builtApk = File(debugDir, "app-debug.apk")
        val vCode = android.defaultConfig.versionCode ?: 1
        val vName = android.defaultConfig.versionName ?: "1.0.0"
        val versionCode = android.defaultConfig.versionCode ?: error("versionCode is required")
        val displayApkName = "Shike-v$vName-c$versionCode-debug.apk"
        val versionedApk = File(debugDir, displayApkName)
        if (builtApk.exists()) {
            builtApk.copyTo(versionedApk, overwrite = true)
            val digest = MessageDigest.getInstance("SHA-256")
            versionedApk.inputStream().use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) break
                    digest.update(buf, 0, read)
                }
            }
            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            val publishedAt = ZonedDateTime.now(ZoneId.of("Asia/Shanghai"))
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
            val updateJson = """
                {
                  "versionCode": $vCode,
                  "versionName": "$vName",
                  "apkUrl": "$displayApkName",
                  "fileSizeBytes": ${versionedApk.length()},
                  "sha256": "$sha256",
                  "forceUpdate": false,
                  "publishedAt": "$publishedAt",
                  "changelog": "1. 新增微信/QQ/钉钉/企微/飞书课程群名精准清洗与记录（自动去除未读条数角标）\n2. 点击课程群作业直达时优先复制精准群名辅助搜索，详情页与 JSON 备份恢复同步支持群名字段\n3. 新增 Room 数据库 v1→v2 无损迁移，老版本覆盖升级数据零丢失"
                }
            """.trimIndent()
            File(debugDir, "update.json").writeText(updateJson, Charsets.UTF_8)
        }
    }
}
