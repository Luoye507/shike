# 拾刻 Shike

拾刻是一款面向大学生的原生 Android 作业截止时间看板与防漏提醒助手。它从课程平台和课程群的通知、分享文字与截图中自动提取作业与截止时间，并支持从看板、倒计时卡片和桌面小组件直接打开对应作业页面。

当前版本为 **v1.4.0**（`versionCode = 7`），支持 Android 8.0 及以上版本。

[下载最新 APK](https://github.com/Luoye507/shike/releases/latest)

## v1.4.0 点击直达作业页

在看板点击任务卡片、顶部倒计时卡片，或在桌面点击 4×2、2×2 小组件里的任务，即可直接尝试打开对应作业页面。使用卡片上的编辑图标可随时进入详情页修改任务；也可在设置中关闭「点击卡片直达」，或从看板顶部的快捷直达栏一键打开常用平台。

拾刻按以下顺序尝试跳转，前一步不可用时自动降级到下一步：

1. 调用仍然可用的原通知实时句柄（`PendingIntent`）直达原作业/群聊页面。
2. 打开从通知 `extras` 挖掘或任务/平台配置的作业网页地址、小程序短链或应用 Scheme。
3. 打开配置的原生应用；对于小程序和微信/QQ/钉钉/企业微信课程群，自动复制小程序名或课程名并打开宿主应用，粘贴搜索即可直达。
4. 原生应用未安装时，自动打开学习通、雨课堂、荷塘/长江雨课堂、中国大学 MOOC、智慧树或 U校园的预设网页作业入口。

## 开始使用

### 接收课程通知

1. 安装拾刻，首次打开应用按引导开启 Android 系统「通知使用权」，允许拾刻读取通知。
2. 确认学习通、雨课堂、微信/QQ 等来源应用已开启系统通知与消息详情显示。
3. 微信、QQ 课程群可在设置页自定义白名单关键词，避免误抓私聊闲聊。
4. 使用设置页的「防漏测试台」模拟通知入库并测试全屏强提醒，再用真实课程通知确认链路畅通。

内置来源覆盖学习通、雨课堂、荷塘雨课堂、长江雨课堂、微信、QQ、TIM、钉钉、企业微信、中国大学 MOOC、智慧树/知到、U校园、教务系统与班级小管家。

### 从其他应用分享导入（文本与截图）

在微信、QQ、浏览器或相册中，选中文字或作业截图，打开系统分享面板并选择 **拾刻**（支持 `text/plain` 与 `image/*`），即可直接送入解析台批量提取。

### 添加自定义平台

在 **设置 → 自定义平台管理**（或看板右上角）自由新增：

- **原生 App**：一键选取本机已安装应用或填写包名，自由启停通知监听并可选配作业直达链接/Scheme。
- **高校网页**：添加本校教务系统、PTA、Canvas、Moodle、洛谷等入口 URL 与匹配关键词/域名。
- **小程序**：选择微信、支付宝或 QQ 宿主并填写小程序名（有直达短链/Scheme 直接唤起，未填自动复制名称拉起宿主）。

### 用 AI 批量拆解公告与识别截图

拾刻内置离线规则引擎（支持单条与编号列表多条拆解及中文相对时间解析），同时支持配置任意 OpenAI 兼容接口（内置 DeepSeek、通义千问 DashScope、智谱 GLM、OpenAI、Google Gemini 预设及自定义端点）：

1. 在 AI 设置填入 Base URL、API Key 与模型名称（API Key 经 Android Keystore AES-256-GCM 硬件加密存储，本地 JSON 备份不会导出 API Key）。
2. 粘贴或分享长群公告时，AI 自动将多项作业/实验/测验拆成多条独立任务，支持勾选批量入库。
3. 分享或相册选取群聊截图、作业清单表时，配置支持视觉的模型（如 `gemini-2.5-flash`、`qwen-vl-plus`、`gpt-4o-mini`）即可直接识图提取结构化 DDL。

### 看板整理、强提醒、系统日历与桌面小组件

- **看板管理**：支持关键词搜索、按课程分组、一键归档已过期、一键清空已完成，以及免权限一键同步手机系统日历（联动手环/手表）。
- **防漏强提醒**：多阶段精准闹钟与锁屏全屏强提醒，防止通知与弹窗叠音，兼容 Android 14/15 通知栏跳转；修改提醒策略后即时重排全部待办闹钟。
- **双尺寸桌面小组件**：4×2 看板与 2×2 聚焦小组件自适应系统深浅色，支持点击直达作业页或桌面直接 `✓` 标记完成。
- **本地 JSON 备份与恢复**：设置页基于系统文件选择器一键导出/导入自定义平台、任务与提醒偏好，换机无忧。

## 手机应用内在线更新（OTA）

拾刻支持启动自动静默检查更新，也支持在 **设置 → 应用在线更新** 手动检查、查看实时下载进度条、自动校验 APK 魔数与 SHA-256，并在授权「允许安装未知应用」后自动调起系统安装器。

### GitHub Releases（默认开箱即用）

默认更新源已绑定公开仓库 `Luoye507/shike` 的 GitHub Releases：

- 优先请求 GitHub Releases API，若校园网共享 IP 触发限流或网络异常，自动回退直连最新 Release 的 `update.json`。
- 国内网络下载慢时，可在设置页一键切换 `直连 GitHub` / `ghfast.top` / `gh-proxy.com` 加速镜像。
- 查看所有历史版本：[GitHub Releases](https://github.com/Luoye507/shike/releases)

### 电脑局域网免数据线推送

1. 在电脑仓库根目录运行 `.\gradlew.bat assembleDebug --no-daemon`，构建产物目录 `app/build/outputs/apk/debug/` 会自动生成同次构建的 `shike-vX.Y.Z.apk`、`拾刻-vX.Y.Z.apk` 与 `update.json`。
2. 运行免管理员权限的局域网脚本 `.\scripts\serve-ota.ps1`。
3. 手机与电脑连入同一 Wi-Fi，在拾刻 **设置 → 应用在线更新 → 自定义 JSON / 局域网** 填入终端输出的 `http://电脑IP:8765/update.json` 即可直接拉取更新。

## 本地开发

技术栈：Kotlin 2.0.21、Jetpack Compose Material 3、Jetpack Glance 1.1.1、Room 2.6.1 (KSP)、DataStore、WorkManager、OkHttp、Kotlinx Serialization；构建环境要求 JDK 17、Gradle 8.9、Android SDK Platform 35 与 Build Tools 35.0.0（`minSdk = 26`，`targetSdk = 35`）。

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

## GitHub Actions 自动编译与发版

工作流定义位于 [.github/workflows/android-release.yml](.github/workflows/android-release.yml)：

| 触发方式 | 行为 |
| --- | --- |
| 推送 `main` | 自动运行 `testDebugUnitTest` 与 `assembleDebug` 验证编译和测试 |
| 推送 `v*` tag（如 `v1.5.0`） | 校验 tag 与 APK 版本号一致后，自动构建、校验 SHA-256 与签名并发布 GitHub Release |
| 手动触发 `workflow_dispatch` | 可勾选 `publish` 发布 Release，并可填写 `source_tag` 或自定义 `changelog` |

发版步骤：在 `app/build.gradle.kts` 中更新 `versionName` 与递增 `versionCode`，提交并推送对应 tag（例如 `v1.5.0`）即可自动完成编译与发布；手机端即可直接检测到新版本。

### 配置一致的 APK 签名（强烈推荐，保证无缝覆盖安装）

Android 覆盖安装要求新旧 APK 使用相同签名证书。为使 GitHub Actions 编译的 APK 能直接覆盖安装本地电脑编译的版本：

1. 将本地签发 APK 所用的 `debug.keystore`（Windows 默认路径 `%USERPROFILE%\.android\debug.keystore`）编码为单行 Base64：

   ```powershell
   $keystore = Join-Path $env:USERPROFILE '.android\debug.keystore'
   [Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore)) | Set-Clipboard
   ```

2. 打开 GitHub 仓库 **Settings → Secrets and variables → Actions**，新建 Repository Secret：`ANDROID_DEBUG_KEYSTORE_BASE64`，粘贴上述 Base64 字符串。
3. 工作流会自动还原 `~/.android/debug.keystore` 并用 `apksigner` 校验最终 APK 证书指纹；未配置该 Secret 时，工作流仍会正常构建并在 Release 正文顶部标注签名提示。
