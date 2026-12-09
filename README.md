# 拾刻 · Shike v1.5.0

拾刻是面向大学生的 Android 作业与截止日期提醒工具。它从系统通知中捕获作业信息，用纯本地规则识别文本，并将任务集中在一个轻量看板中。

[下载最新版本](https://github.com/Luoye507/shike/releases/latest) · [更新记录](CHANGELOG.md) · [问题反馈](https://github.com/Luoye507/shike/issues)

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white) ![Kotlin](https://img.shields.io/badge/Kotlin-Compose%20Material%203-7F52FF?style=flat-square&logo=kotlin&logoColor=white) [![Android CI](https://img.shields.io/github/actions/workflow/status/Luoye507/shike/android-release.yml?branch=main&label=Android%20CI&style=flat-square)](https://github.com/Luoye507/shike/actions/workflows/android-release.yml) [![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg?style=flat-square)](LICENSE)

## v1.5.0 亮点

- **纯本地极速文本识别**：中文时间规则与通知文本解析在设备上运行，无需联网或 API Key；隐私内容不会上传。
- **全平台通知自动捕获**：监听已授权应用通知，有界队列限制积压，内容指纹防止重复处理。
- **轻量 Material 3 界面**：首页局部刷新低功耗倒计时，任务卡片和倒计时支持点击直达作业页面。
- **可靠的数据迁移与提醒**：Room 事务化备份恢复并严格校验文件；Android 12 及以上精确闹钟权限不可用时自动选择可用提醒策略。
- **应用内 OTA 更新**：检查 GitHub Releases、校验 APK 完整性并引导系统安装。

## 隐私与权限

通知访问权限用于从你选择授权的应用捕获作业通知；通知识别、任务整理和备份恢复均在本机完成，不会上传通知或任务内容。`INTERNET` 权限仅用于检查 GitHub Releases 中的应用内更新并下载更新包。通知、精确闹钟、开机恢复和安装更新等系统权限会在相应功能使用时由 Android 授权或确认。

## 构建

需要 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。Windows PowerShell：

```powershell
$env:ANDROID_HOME = 'C:\Users\ZHN\AppData\Local\Android\Sdk'
.\gradlew.bat testDebugUnitTest --rerun-tasks --no-daemon --offline
.\gradlew.bat assembleDebug --no-daemon --offline
```

Linux/macOS 可执行 `./gradlew testDebugUnitTest` 和 `./gradlew assembleDebug`。Debug APK 输出到 `app/build/outputs/apk/debug/`，版本化文件名为 `Shike-v1.5.0-c8-debug.apk`。

## 项目结构

```text
app/src/main/java/com/ddlradar/app/
├── data/       Room 数据库、仓库、偏好与备份恢复
├── parser/     本地文本解析、日期识别、平台匹配
├── service/    通知捕获、去重与作业页面路由
├── reminder/   精确闹钟和提醒
├── update/     GitHub Releases 应用内更新
├── ui/         Compose Material 3 界面
└── widget/     Glance 桌面小组件
.github/        GitHub Actions、Issue 与 PR 模板
```

## 贡献

提交缺陷或功能建议前，请查看 [现有 Issues](https://github.com/Luoye507/shike/issues)。Pull Request 应说明用户可观察到的变化及验证方式。自动化工作流会运行 Android 单元测试并构建 APK；推送 `v*` 标签时会校验并发布 Release。
