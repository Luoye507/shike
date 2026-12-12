<p align="center">
  <img src="docs/images/hero-banner.jpg" alt="拾刻 Shike — Android 截止事项管理" width="100%" />
</p>

<h1 align="center">拾刻 · Shike</h1>

<p align="center">
  <strong>把截止时间，变成清晰的下一步</strong><br />
  一个轻量、离线优先的 Android 任务管理应用
</p>

<p align="center">
  <a href="https://github.com/Luoye507/shike/releases/latest"><img src="https://img.shields.io/github/v/release/Luoye507/shike?display_name=tag&style=for-the-badge&color=2563EB" alt="最新版本" /></a>
  <a href="https://github.com/Luoye507/shike/releases/latest"><img src="https://img.shields.io/github/downloads/Luoye507/shike/total?style=for-the-badge&color=0EA5E9" alt="下载量" /></a>
  <a href="https://github.com/Luoye507/shike/actions/workflows/android-release.yml"><img src="https://img.shields.io/github/actions/workflow/status/Luoye507/shike/android-release.yml?branch=main&style=for-the-badge&label=build" alt="构建状态" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
</p>

<p align="center">
  <a href="https://github.com/Luoye507/shike/releases/latest"><strong>下载 Android APK</strong></a>
  &nbsp; · &nbsp;
  <a href="CHANGELOG.md">查看更新日志</a>
  &nbsp; · &nbsp;
  <a href="https://github.com/Luoye507/shike/issues">报告问题</a>
</p>

---

## 让任务管理简单一点

课程作业、日常安排和截止日期集中记录。需要时粘贴通知文本，检查识别结果后保存，让待办和提醒在一个地方持续可见。

| 记录 | 整理 | 提醒 |
| --- | --- | --- |
| 手动添加，或粘贴通知文本识别日期 | 按截止时间查看，随时修改和标记完成 | 设置任务提醒，用桌面小组件查看近期安排 |

### 为日常使用而设计

- **打开就能继续做事**：聚焦待办列表，快速添加、编辑或完成任务。
- **少一点重复输入**：在设备本地识别粘贴文本中的任务信息，保存前可自行检查。
- **截止时间更醒目**：按时间整理任务，通过提醒和桌面小组件掌握近期安排。
- **个人数据留在本机**：任务和文本识别均在设备上处理，不需要账号或 API 密钥。

## 安装

1. 下载 [最新版本 APK](https://github.com/Luoye507/shike/releases/latest)。
2. 在 Android 设备上安装并打开拾刻。
3. 添加任务，或粘贴包含截止时间的课程通知并确认识别结果。
4. 按需开启提醒，并根据 Android 系统提示授予权限。

支持 Android 8.0（API 26）及以上版本。应用内可检查更新，也可随时从 GitHub Releases 获取安装包。

<details>
<summary>从 v1.7.0 升级的重要说明</summary>

v1.8.0 使用了新的签名证书，无法直接覆盖安装在 v1.7.0 之上。升级前请先在旧版设置中导出 JSON 备份，卸载旧版后安装 v1.8.0，再导入备份。当前 GitHub Actions 使用临时调试证书签署发布包，后续版本的签名也可能变化。若版本签名不同，Android 会要求先备份并卸载旧版。

</details>

## 项目结构

```text
app/src/main/java/com/ddlradar/app/
├── data/       本地数据库、数据仓库与偏好设置
├── parser/     离线文本和日期识别
├── service/    通知捕获与任务处理
├── reminder/   任务提醒与每日摘要
├── update/     应用内版本检查与更新
├── ui/         页面、导航和表单
└── widget/     Android 桌面小组件
```

技术栈包括 Kotlin、Jetpack Compose Material 3、Room、DataStore、WorkManager 和 Jetpack Glance。

<details>
<summary>开发与本地构建</summary>

需要 JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。

```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

推送到 `main` 会运行测试并构建 APK。推送 `v*` tag 会触发 GitHub Release 工作流。

</details>

---

欢迎通过 [Issues](https://github.com/Luoye507/shike/issues) 反馈问题和建议，也欢迎提交 Pull Request。
