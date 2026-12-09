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
        versionCode = 10
        versionName = "1.5.2"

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
                  "changelog": "1. 修复设置页课程群白名单关键词及更新源标签乱码问题，并自动修复旧版本已保存的乱码白名单、新增一键恢复默认\n2. 重构看板顶部视觉布局：统一品牌渐变总览卡（待办/紧急/已完成统计 + 最近截止倒计时 + 一键直达）、分区式快捷直达收纳条与单行整合筛选栏\n3. 修复任务卡片标题缺失、截止时钟图标显示异常及卡片点击直达作业页开关未生效问题"
                }
            """.trimIndent()
            File(debugDir, "update.json").writeText(updateJson, Charsets.UTF_8)
        }
    }
}
