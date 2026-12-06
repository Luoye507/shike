<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="108" alt="拾刻 Shike 图标" />
</p>

<h1 align="center">拾刻 · Shike</h1>

<p align="center">
  <strong>拾起每个重要截止时刻</strong> — 面向大学生的全平台 DDL 聚合、AI 识图提取与防漏强提醒 Android 助手
</p>

<p align="center">
  <a href="https://github.com/Luoye507/shike/releases/latest">
    <img src="https://img.shields.io/github/v/release/Luoye507/shike?label=Release&color=2563EB&style=flat-square" alt="Latest Release" />
  </a>
  <a href="https://github.com/Luoye507/shike/actions/workflows/android-release.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/Luoye507/shike/android-release.yml?branch=main&label=Android%20CI&style=flat-square" alt="Android CI" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.0%20%7C%20Compose%20M3-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin & Compose" />
  <a href="https://github.com/Luoye507/shike/releases">
    <img src="https://img.shields.io/github/downloads/Luoye507/shike/total?label=Downloads&color=0EA5E9&style=flat-square" alt="Downloads" />
  </a>
</p>

<p align="center">
  <a href="https://github.com/Luoye507/shike/releases/latest"><strong>⬇️ 下载最新 APK</strong></a>
  &nbsp;·&nbsp;
  <a href="#核心特性">✨ 核心特性</a>
  &nbsp;·&nbsp;
  <a href="#工作原理">🧭 工作原理</a>
  &nbsp;·&nbsp;
  <a href="#30-秒快速上手">🚀 快速上手</a>
  &nbsp;·&nbsp;
  <a href="#手机应用内在线更新">🔄 在线更新</a>
  &nbsp;·&nbsp;
  <a href="#开发者与自动发版">🛠️ 开发与 CI</a>
</p>

---

## 为什么做「拾刻」？

大学里的作业、实验、测验与通知分散在 **学习通、雨课堂、教务系统、微信/QQ 课程群、各类小程序** 中，常常划掉通知就忘，或临近截止才满手机翻找提交入口。**拾刻** 把「自动捕获 → 精准提取 → 统一倒计时 → 防漏强提醒 → 点击直达作业页」打通成一条丝滑闭环：

| 大学常见痛点 | 拾刻的解决方案 |
| --- | --- |
| **通知分散在五六个平台** | 系统通知栏自动监听 14+ 内置平台，并支持自由添加本校 App、教务网页与微信/支付宝/QQ 小程序 |
| **长群公告杂乱 / 老师只发截图** | 本地中文相对时间规则 + 用户自定义多模态 AI，一条长公告批量拆多条 DDL，相册/分享截图直接识图入库 |
| **记得有作业，但找不到入口** | 点击看板卡片、倒计时卡或桌面小组件，通过 4 级智能路由直达原通知页 / 作业链接 / 课程群 / 网页作业页 |
| **静音漏看、临交才想起** | 多阶段精准闹钟 + 锁屏全屏强提醒（防叠音）+ 深浅色双尺寸桌面小组件 + 一键同步系统日历联动手表手环 |

---

## 核心特性

### 1. 👆 点击直达作业页面（4 级智能路由）
点击看板任意任务卡片、顶部最近倒计时大卡或桌面小组件，即刻尝试直达作业页（卡片右侧保留编辑图标随时修改详情，设置页可自由开关此手势）；看板顶部另设 **「快捷直达作业页」** 横向平台栏，常用平台一点直达：

1. **原通知实时直达**：优先复用通知栏 `PendingIntent` 精确跳回该条作业详情或具体群聊。
2. **深链与作业直链**：自动挖掘通知 `extras` 中隐藏的 URL / Scheme，或直开任务/平台绑定的作业网址与小程序短链。
3. **原生 App & 群聊辅助直达**：拉起目标 App；小程序自动复制名称并拉起微信/支付宝/QQ；**微信/QQ/钉钉/企业微信课程群自动复制课程名**，粘贴搜索即进群交作业。
4. **未装 App 网页作业兜底**：若手机未安装独立 App（如仅用网页/微信版雨课堂），自动打开学习通、雨课堂、荷塘/长江雨课堂、中国大学 MOOC、智慧树、U校园对应的网页作业页。

### 2. 🔔 全平台通知监听 + 自由自定义平台
- **开箱覆盖 14 个高校高频来源**：学习通、雨课堂、荷塘雨课堂、长江雨课堂、微信、QQ、TIM、钉钉、企业微信、中国大学 MOOC、智慧树/知到、U校园、教务系统、班级小管家。
- **支持自定义扩展**：在「自定义平台管理」中可自由添加任意 **原生 App**（一键选取本机已安装应用）、**高校网页**（教务系统、PTA、Canvas、Moodle、洛谷等）与 **微信 / 支付宝 / QQ 小程序**。
- **隐私防误抓**：本地噪声预筛过滤验证码、红包与闲聊；微信/QQ 支持课程群关键词白名单，拦截日志留痕在「捕获收件箱」随时一键补调 AI。

### 3. ✨ 离线规则 + 多模态 AI（批量拆解 & 截图识图）
- **本地离线规则引擎**：无需联网即可解析中文相对时间（如 `今晚`、`明晚8点`、`本周五`、`下周三下午3点半`、`延期至`），并支持编号列表多任务拆解。
- **自定义 OpenAI 兼容 AI**：内置 **DeepSeek、通义千问 DashScope、智谱 GLM、OpenAI、Google Gemini** 预设及自定义端点。
- **一条公告拆多条 + 截图识图**：在微信/QQ/相册中「分享 → 拾刻」（支持 `text/plain` 与 `image/*`）或直接选图，一次拆出多条作业勾选批量入库；配置视觉模型（如 `gemini-2.5-flash`、`qwen-vl-plus`、`gpt-4o-mini`）可直接识别作业清单表与群聊截图。

### 4. ⏰ 看板整理、防漏强提醒、桌面小组件与换机备份
- **倒计时看板**：关键词搜索、按课程分组、24h 高危筛选、一键归档已过期、一键清空已完成。
- **临期强提醒**：多阶段精准闹钟（`AlarmManager.setAlarmClock`，改策略即时重排）+ 锁屏亮屏全屏强提醒（防叠音、兼容 Android 14/15）。
- **系统日历联动**：免权限一键写入手机系统日历（自动提前 30 分钟提醒），轻松联动小米手环、华为手表等穿戴设备。
- **深浅色桌面小组件**：提供 **4×2 倒计时看板** 与 **2×2 最急聚焦** 双尺寸 Glance 小组件，自动适配系统深浅色，支持桌面点击直达或直接点 `✓` 完成。
- **测试台与 JSON 备份**：设置页内置「防漏模拟测试台」免等待即刻自检全链路；支持基于系统文件选择器导出/恢复本地 JSON（自动排除加密 API Key，保护隐私）。

---

## 工作原理

```mermaid
flowchart LR
    A["通知监听 / 系统分享<br/>群公告文本 / 作业截图"] --> B["Stage 0 噪声预筛<br/>& 隐藏深链挖掘"]
    B --> C["Stage 1 本地中文时间规则<br/>(支持编号列表拆解)"]
    C -- "杂乱长文 / 截图 / 多任务" --> D["Stage 2 自定义多模态 AI<br/>(OpenAI 兼容接口)"]
    C -- "高置信度结构化通知" --> E["Room 本地数据库<br/>去重与延期合并"]
    D --> E
    E --> F["多阶段闹钟<br/>& 全屏强提醒"]
    E --> G["看板 + 4×2 / 2×2<br/>深浅色桌面小组件"]
    E --> H["一键同步系统日历<br/>(联动手环/手表)"]
    G --> I["点击卡片 / 小组件<br/>4 级智能路由直达作业页"]
```

---

## 30 秒快速上手

1. **下载安装**：前往 [Releases 页面](https://github.com/Luoye507/shike/releases/latest) 下载最新的 `拾刻-vX.Y.Z.apk` 并安装。
2. **开启通知权限**：首次打开按引导开启拾刻的 **系统通知使用权**，并确认学习通、雨课堂、微信/QQ 自身通知已打开（微信/QQ 需勾选「通知显示消息详情」）。
3. **可选配置 AI Key**：前往 **设置 → 自定义 AI 解析引擎** 填入 DeepSeek / 通义千问 / Gemini / OpenAI 等 API Key，解锁长群公告多条拆解与截图识图。
4. **立刻自检体验**：在设置页点击 **「模拟捕获通知」**，即可验证「自动捕获 → 看板倒计时 → 点击直达作业页 → 全屏强提醒」全流程。

> [!TIP]
> **隐私与本地优先**：拾刻不含任何云端追踪后台，所有通知日志、作业任务与自定义平台仅保存在你的手机本地数据库中；AI API Key 通过 Android Keystore 硬件级 AES-256-GCM 加密存储，仅在你启用 AI 解析时将对应消息/截图直连发送给你自己配置的模型接口。

---

## 手机应用内在线更新

拾刻内置完整的 **应用内 OTA 更新** 能力（启动静默检查、设置页手动检查、实时进度条下载、APK 魔数与 SHA-256 完整性校验、自动调起系统安装）：

- **默认 GitHub Releases**：已预置公开仓库 `Luoye507/shike`；当校园网共享 IP 触发 `api.github.com` 限流时，自动回退直连最新 Release 的 `update.json`；下载较慢时可在设置页一键切换 `ghfast.top` / `gh-proxy.com` 加速镜像。
- **电脑局域网免数据线更新**：支持在电脑直接启动免管理员局域网脚本 `.\scripts\serve-ota.ps1`，手机填入局域网 `update.json` 地址即可 Wi-Fi 秒更新。

<details>
<summary>📦 展开查看电脑局域网 Wi-Fi 推送与自定义更新源说明</summary>

1. 在电脑仓库根目录构建调试包：
   ```powershell
   .\gradlew.bat assembleDebug --no-daemon
   ```
   构建完成后，`app/build/outputs/apk/debug/` 会自动生成同次构建的 `shike-vX.Y.Z.apk`、`拾刻-vX.Y.Z.apk` 与包含实时 `versionCode`、`sha256`、`fileSizeBytes` 的 `update.json`。
2. 在仓库根目录运行免管理员权限的局域网推送脚本：
   ```powershell
   .\scripts\serve-ota.ps1
   ```
3. 手机与电脑连入同一 Wi-Fi，在拾刻 **设置 → 应用在线更新 → 自定义 JSON / 局域网** 填入终端输出的 `http://电脑IP:8765/update.json`，点击 **「立即检查更新」** 即可下载并覆盖安装。

</details>

---

## 开发者与自动发版

技术栈：**Kotlin 2.0.21** · **Jetpack Compose Material 3** · **Jetpack Glance 1.1.1** · **Room 2.6.1 (KSP)** · **DataStore** · **WorkManager** · **OkHttp** · **Kotlinx Serialization**。

<details>
<summary>🛠️ 展开查看本地构建命令与 GitHub Actions 自动发版配置</summary>

### 本地构建与单元测试
构建环境要求 **JDK 17**、**Gradle 8.9**、**Android SDK Platform 35** 与 **Build Tools 35.0.0**（`minSdk = 26`，`targetSdk = 35`）：

```powershell
# 运行全部单元测试（27 项覆盖时间解析、批量拆解、平台匹配、作业跳转与 OTA 清单）
.\gradlew.bat testDebugUnitTest --no-daemon

# 编译 Debug APK 并自动生成同版本 update.json
.\gradlew.bat assembleDebug --no-daemon
```

### GitHub Actions 自动编译与发版
工作流位于 [.github/workflows/android-release.yml](.github/workflows/android-release.yml)：

| 触发方式 | 执行行为 |
| --- | --- |
| 推送 `main` 分支 | 自动在 Ubuntu Runner（官方 Google/MavenCentral 源）运行单元测试与 APK 编译检验 |
| 推送 `v*` tag（如 `v1.5.0`） | 核对 tag 与 APK 版本一致、校验 SHA-256 与签名，自动发布 GitHub Release 并附带 `shike-vX.Y.Z.apk` 与绑定绝对链接的 `update.json` |
| 手动 `workflow_dispatch` | 支持勾选 `publish` 发布 Release，并可填写 `source_tag` 或覆盖 `changelog` |

#### 配置一致的 APK 签名（保证无缝 OTA 覆盖安装）
Android 覆盖安装要求新旧 APK 签名证书一致。若希望 GitHub Actions 打出的包直接覆盖本机电脑编译的安装包：

1. 将本地签发 APK 所用的 `debug.keystore` 转为单行 Base64：
   ```powershell
   $keystore = Join-Path $env:USERPROFILE '.android\debug.keystore'
   [Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore)) | Set-Clipboard
   ```
2. 在 GitHub 仓库 **Settings → Secrets and variables → Actions** 新增 Secret：`ANDROID_DEBUG_KEYSTORE_BASE64`。
3. 工作流会自动还原签名并用 `apksigner` 校验最终证书指纹；未配置时仍可正常构建并在 Release 正文顶部显示签名提示。

</details>
