import java.security.MessageDigest
import java.util.zip.ZipFile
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
        versionCode = 13
        versionName = "1.8.0"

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

// Keep AGP's previous APK intact for incremental packaging.
tasks.matching { it.name == "packageDebug" }.configureEach {
    doLast {
        val debugDir = layout.buildDirectory.dir("outputs/apk/debug").get().asFile
        val builtApk = File(debugDir, "app-debug.apk")
        val vName = requireNotNull(android.defaultConfig.versionName)
        val versionCode = android.defaultConfig.versionCode ?: error("versionCode is required")
        val displayApkName = "Shike-v$vName-c$versionCode-debug.apk"
        val versionedApk = File(debugDir, displayApkName)
        ZipFile(builtApk).use { apk ->
            for (entry in listOf("AndroidManifest.xml", "classes.dex", "resources.arsc")) {
                checkNotNull(apk.getEntry(entry)) { "Incomplete debug APK: missing $entry" }
            }
        }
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
              "versionCode": $versionCode,
              "versionName": "$vName",
              "apkUrl": "$displayApkName",
              "fileSizeBytes": ${versionedApk.length()},
              "sha256": "$sha256",
              "forceUpdate": false,
              "publishedAt": "$publishedAt",
              "changelog": "1. 重写任务首页与导航，简化待办查看、新增、编辑和完成流程。\n2. 调整本地通知捕获和粘贴识别，保存前可检查并修改任务。\n3. 整理提醒和应用内更新入口，保持离线识别与本地数据存储。\n4. 更新应用图标与项目首页。"
            }
        """.trimIndent()
        File(debugDir, "update.json").writeText(updateJson, Charsets.UTF_8)
    }
}
