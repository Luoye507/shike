# 拾刻 Shike

轻量、离线优先的 Android 截止事项管理。快速记录作业与日程，粘贴通知内容识别日期，在一个清晰的列表里跟进并按时完成。

[下载最新版 APK](https://github.com/Luoye507/shike/releases/latest) · [更新日志](CHANGELOG.md) · [反馈问题](https://github.com/Luoye507/shike/issues)

## 功能

- 按截止时间查看和整理待办，轻点即可标记完成。
- 手动添加任务，或粘贴通知文本进行本地日期识别，保存前可编辑。
- 使用提醒与桌面小组件查看近期任务。
- 数据保存在设备本地，识别无需账号或 API 密钥。
- 在应用内检查更新，或从 GitHub Releases 下载 APK。

## 安装与使用

需要 Android 8.0（API 26）及以上。下载 [最新 Release](https://github.com/Luoye507/shike/releases/latest) 中的 APK 安装。首次使用时，可添加一条任务，或粘贴包含日期的课程通知并检查识别结果。启用通知捕获和提醒时，请按应用提示授予对应的 Android 权限。

## 更新说明

v1.8.0 更换了应用签名证书。Android 不允许签名不同的 APK 覆盖安装。如果你从 v1.7.0 升级，请先在应用设置中导出 JSON 备份，再卸载旧版并安装新版，之后导入备份。签名证书摘要见 Release 说明。

## 技术与开发

项目使用 Kotlin、Jetpack Compose Material 3、Room、DataStore 和 WorkManager。应用结构按数据、文本解析、通知服务、提醒、更新、界面和桌面组件分层。

```text
app/src/main/java/com/ddlradar/app/
├── data/       Room 数据库、仓库与偏好设置
├── parser/     本地文本与日期识别
├── service/    通知捕获、任务处理与系统集成
├── reminder/   提醒通知与每日摘要
├── update/     GitHub Release 应用更新
├── ui/         Compose 页面与表单状态
└── widget/     Jetpack Glance 桌面小组件
```

本地构建需要 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。

```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

推送到 `main` 会运行测试并构建 APK。发布版本使用 `v*` Git tag 触发 GitHub Actions Release 工作流。
## 贡献与反馈

欢迎通过 [Issues](https://github.com/Luoye507/shike/issues) 反馈 Bug、提出高校平台适配建议，或直接提交 Pull Request（提交前请阅读模板并附带测试验证结果）。如果「拾刻」帮你避开过哪怕一次 DDL 翻车，欢迎点一颗 ⭐ **Star** 支持！
