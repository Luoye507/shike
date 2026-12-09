<p align="center">
  <img src="docs/images/hero-banner.jpg" width="100%" alt="拾刻 Shike — 大学生全平台 DDL 聚合与防漏强提醒 Android 助手" />
</p>

<h1 align="center">拾刻 · Shike</h1>

<p align="center">
  <strong>拾起每个重要截止时刻</strong> — 纯本地离线优先、隐私零上传的大学生全平台 DDL 聚合与防漏强提醒 Android 助手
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
  <img src="https://img.shields.io/badge/Parsing-100%25%20Local%20Offline-059669?style=flat-square" alt="100% Local Offline Parsing" />
  <a href="https://github.com/Luoye507/shike/releases">
    <img src="https://img.shields.io/github/downloads/Luoye507/shike/total?label=Downloads&color=0EA5E9&style=flat-square" alt="Downloads" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-blue.svg?style=flat-square" alt="License: MIT" />
  </a>
</p>

<p align="center">
  <a href="https://github.com/Luoye507/shike/releases/latest"><strong>⬇️ 下载最新 APK</strong></a>
  &nbsp;·&nbsp;
  <a href="#v170-核心特性">✨ 核心特性</a>
  &nbsp;·&nbsp;
  <a href="#工作原理">🧭 工作原理</a>
  &nbsp;·&nbsp;
  <a href="#支持平台一览">🧩 支持平台</a>
  &nbsp;·&nbsp;
  <a href="#30-秒快速上手">🚀 快速上手</a>
  &nbsp;·&nbsp;
  <a href="#手机应用内在线更新">🔄 在线更新</a>
  &nbsp;·&nbsp;
  <a href="CHANGELOG.md">📜 更新日志</a>
</p>

---

## 为什么选择「拾刻」？

大学里的作业、实验、测验与通知分散在 **学习通、雨课堂、教务系统、微信/QQ 课程群、各类小程序** 中，常常划掉通知就忘，或临近截止才满手机翻找提交入口。**拾刻 v1.7.0** 坚持轻快、省电与隐私安全：**免联网、免 API Key，纯本地毫秒级识别**，并精准记录课程群名、每日定时推送 DDL 早报，打通「自动捕获 → 统一倒计时 → 每日早报 + 强提醒防漏 → 点击直达作业页」的完整闭环。

| 大学日常痛点 | 拾刻 v1.7.0 的解决方案 |
| --- | --- |
| **通知分散、群消息刷屏漏看** | 系统通知栏自动监听 14+ 高校平台，有界队列防积压、内容指纹防抖去重，杂乱通知一网打尽 |
| **担心隐私泄露 / 配置 API 繁琐** | **100% 纯本地离线规则引擎**，零联网、零 API Key，毫秒级解析中文相对时间与多条编号公告，通知内容绝不上传 |
| **记得有作业，但找不到入口或群聊** | 点击看板卡片、倒计时大卡或桌面小组件，**4 级智能路由**直达原通知页 / 作业链接 / 精准清洗后的课程群名搜索 / 网页作业页 |
| **静音错过或临交才慌忙赶工** | 多阶段弹性闹钟（兼容 Android 12+）+ 防叠音全屏强提醒 + 深浅色双尺寸桌面小组件 + 一键同步系统日历联动手环手表 |

---

## v1.7.0 核心特性

### 1. ⚡ 纯本地极速文本识别 & 精准课程群名清洗
- **毫秒级中文相对时间引擎（v1.7.0 增强）**：纯设备端精准解析 `今晚12点/明晚零点`、`明晚8点`、`3天内 / 一周内 / 2小时内 / 半小时内`、`本周五 / 下周三下午3点半 / 下周末 / 下个月5号`、`延期至` 等常见高校通知表达。
- **多条群公告批量拆解与体验示例**：面对老师一次发布多项作业的编号列表公告，本地规则自动拆成独立任务卡片，支持逐条编辑课程名、标题与截止时间，或单独移除不需要的条目后批量入库；本地识别页内置「单条作业 / 多条群公告 / 延期通知」一键示例。
- **课程群名精准清洗与白名单自愈**：内置 `ChatNameCleaner` 自动剥离微信/QQ/TIM/钉钉/企业微信/飞书通知中的 `[3条新消息]` 等未读角标与泛化标题，准确留存课程群名并支持详情编辑与备份恢复；课程群白名单支持中英文分隔符、一键恢复默认与异常编码自动自愈。
- **稳健的通知捕获管道**：有界队列避免高峰通知积压，SHA-256 内容指纹防抖过滤重复推送，噪声网关自动拦截验证码、红包与闲聊并留痕于「捕获收件箱」。

### 2. 👆 点击直达作业页面（4 级智能路由）
点击看板任务卡片、顶部品牌渐变总览卡或桌面 4×2 / 2×2 小组件，直接跳向对应作业入口（卡片左下角保留编辑图标随时进详情，设置页可自由开关此手势）；看板顶部另设独立分区式的 **「快捷直达作业页」** 横向平台入口条：

1. **原通知实时直达**：优先复用通知栏 `PendingIntent` 精确跳回该条作业详情或具体课程群。
2. **隐藏深链与直达网址**：自动挖掘通知 `extras` 隐藏的作业 URL / Scheme，或直开任务/平台绑定的作业网页与小程序短链。
3. **原生 App & 精准课程群直达**：拉起目标原生 App；小程序自动复制名称并打开微信/支付宝/QQ；**微信/QQ/TIM/钉钉/企业微信/飞书优先复制精准清洗后的课程群名**，粘贴搜索一秒进群交作业。
4. **未装 App 自动网页兜底**：若手机未安装独立 App（如仅用网页/微信版雨课堂），自动打开学习通、雨课堂、荷塘/长江雨课堂、中国大学 MOOC、智慧树、U校园对应的网页作业页。

### 3. 🎨 轻量 Material 3 界面、强提醒与桌面小组件
- **协调统一的 Material 3 全应用界面（v1.7.0 升级）**：看板顶部采用品牌蓝渐变总览卡（待办 / 24h 紧急 / 已完成统计 + 最近截止局部刷新低功耗倒计时 + 一键直达）、分区式快捷直达条、单行整合筛选栏（状态 + 平台下拉筛选 + 按课程分组）及已逾期一键归档 / 清空已完成；详情页支持群名编辑、快捷截止时间、深色高对比度适配与删除/未保存防误退拦截；收件箱支持批量确认与日志分类筛选。
- **每日 DDL 早报 & 弹性强提醒闹钟（v1.7.0 新增）**：新增每日定时汇总今天 / 明天截止与近期逾期任务的「拾刻早报」（支持 7:00 / 8:00 / 9:00 / 12:00 / 20:00 推送与一键预览，无任务时静默不打扰）；多阶段闹钟适配 Android 12+ 精确闹钟权限变化，防叠音全屏强提醒，修改策略即时重排。
- **双尺寸深浅色小组件**：**4×2 倒计时看板** 与 **2×2 最急聚焦** Jetpack Glance 小组件自适应系统深浅色，支持桌面点击直达或直接点 `✓` 标记完成。
- **系统日历联动 & 无损数据迁移**：免权限一键写入手机系统日历（自动提前 30 分钟提醒，联动手环/手表）；Room 数据库支持 `v1→v2` 无损迁移与事务化本地 JSON 备份恢复（含完整群名字段），换机与覆盖升级零丢失。

---

## 工作原理

```mermaid
flowchart LR
    A["系统通知监听<br/>学习通 / 雨课堂 / 微信QQ 等"] --> B["有界队列 + 内容指纹防抖<br/>& 隐藏深链 extras 挖掘"]
    A2["系统分享 / 粘贴文本<br/>& 手动录入"] --> C["纯本地中文时间与规则引擎<br/>(零联网 · 支持多条批量拆解)"]
    B --> C
    C --> D["Room 本地数据库<br/>(去重 · 延期合并 · 事务化备份)"]
    D --> E["弹性多阶段闹钟<br/>& 全屏强提醒"]
    D --> F["轻量 M3 看板 + 4×2 / 2×2<br/>深浅色桌面小组件"]
    D --> G["一键同步系统日历<br/>(联动手环 / 手表)"]
    F --> H["点击卡片 / 小组件<br/>4 级路由直达作业页"]
```

---

## 支持平台一览

| 平台类别 | 内置预置支持 | 自定义扩展能力 |
| --- | --- | --- |
| **高校学习 App** | 学习通、雨课堂、荷塘雨课堂、长江雨课堂、中国大学 MOOC、智慧树/知到、U校园 | 一键选取本机任意已安装 App 或手填包名，自由启停监听与配置直达 Scheme |
| **课程群聊天 App** | 微信、QQ、TIM、钉钉、企业微信（兼容飞书） | 课程群关键词白名单防误报（支持中英文分隔符与一键恢复默认），自动清洗未读角标留存精准群名，点击直达复制群名搜索进群 |
| **高校网页平台** | 教务系统（可填本校网址） | 自由添加 PTA、Canvas、Moodle、洛谷、本校教务/选课网页与域名关键词 |
| **小程序** | 班级小管家 | 自由添加微信 / 支付宝 / QQ 小程序，支持短链直达或自动复制名称拉起宿主 |

---

## 30 秒快速上手

1. **下载安装**：前往 [Releases 页面](https://github.com/Luoye507/shike/releases/latest) 下载最新的 APK 安装包。
2. **开启通知监听**：首次进入按引导开启拾刻的 **系统通知使用权**，并确认学习通、雨课堂、微信/QQ 自身通知已打开（微信/QQ 请勾选「通知显示消息详情」）。
3. **补充常用平台**：在 **设置 → 自定义平台管理** 填入本校教务系统网址，或添加你常用的学习网页、小程序和学校自研 App。
4. **立刻测试体验**：在设置页点击 **「模拟捕获通知」**，即刻验证「自动捕获 → 看板倒计时 → 点击直达作业页 → 临期强提醒」完整链路。

> [!NOTE]
> **隐私与权限说明**：所有通知识别、任务存储与备份恢复均 **100% 在你的手机本地完成**，不会向任何第三方服务器上传通知正文或日程数据。`INTERNET` 权限仅用于检查 GitHub Releases 中的应用内更新并下载更新包；通知、精确闹钟、开机恢复与安装未知应用等权限均由 Android 系统按需透明授权。

---

## 手机应用内在线更新

拾刻内置完整的应用内 OTA 更新（启动静默检查、设置页手动检查、流式进度条下载、ZIP 魔数与 SHA-256 完整性校验、自动调起系统安装）：

- **默认 GitHub Releases**：已绑定本公开仓库 `Luoye507/shike`；校园网共享 IP 触发 `api.github.com` 限流时自动回退直连最新 Release 的 `update.json`；下载慢时可在设置页一键切换 `ghfast.top` / `gh-proxy.com` 国内加速镜像。
- **电脑局域网免数据线推送**：支持通过仓库内免管理员脚本 `scripts/serve-ota.ps1` 在局域网 Wi-Fi 直接推送本地构建的新版本。

<details>
<summary>📦 展开查看电脑局域网 Wi-Fi 推送说明</summary>

1. 在电脑仓库根目录构建调试包：
   ```powershell
   .\gradlew.bat assembleDebug --no-daemon
   ```
   构建目录 `app/build/outputs/apk/debug/` 会自动生成同次构建的 `Shike-vX.Y.Z-cN-debug.apk` 与包含实时 `versionCode`、`sha256`、`fileSizeBytes` 的 `update.json`。
2. 在仓库根目录启动免管理员局域网服务：
   ```powershell
   .\scripts\serve-ota.ps1
   ```
3. 手机与电脑连入同一 Wi-Fi，在拾刻 **设置 → 应用在线更新 → 自定义 JSON / 局域网** 填入终端输出的 `http://电脑IP:8765/update.json` 即可秒下秒装。

</details>

---

## 开发者与自动发版

技术栈：**Kotlin 2.0.21** · **Jetpack Compose Material 3** · **Jetpack Glance 1.1.1** · **Room 2.6.1 (KSP)** · **DataStore** · **WorkManager** · **OkHttp** · **Kotlinx Serialization**。

<details>
<summary>🛠️ 展开查看项目结构、本地构建与 GitHub Actions 自动发版配置</summary>

### 项目结构
```text
app/src/main/java/com/ddlradar/app/
├── data/       Room 数据库、仓库、偏好与事务化 JSON 备份恢复
├── parser/     纯本地文本解析、中文相对时间识别、多条拆解与平台匹配
├── service/    有界通知捕获、指纹防抖去重、系统日历与 4 级作业路由
├── reminder/   Android 12+ 弹性精准闹钟与防叠音全屏强提醒
├── update/     GitHub Releases / 自定义 JSON 应用内 OTA 更新
├── ui/         轻量 Compose Material 3 看板、收件箱、本地识别与设置页
└── widget/     4×2 & 2×2 深浅色自适应 Jetpack Glance 桌面小组件
.github/        GitHub Actions CI/Release 工作流、Issue 与 PR 模板
scripts/        免管理员局域网 Wi-Fi OTA 推送脚本
```

### 本地构建与单元测试
构建环境要求 **JDK 17**、**Gradle 8.9**、**Android SDK Platform 35** 与 **Build Tools 35.0.0**（`minSdk = 26`，`targetSdk = 35`）：

```powershell
# Windows PowerShell（共 72 项单元测试，覆盖时间解析、每日早报、群名清洗、白名单自愈、数据库迁移、作业路由与 OTA）
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat testDebugUnitTest --no-daemon
.\gradlew.bat assembleDebug --no-daemon
```

Linux / macOS 可直接运行 `./gradlew testDebugUnitTest assembleDebug --no-daemon`。

### GitHub Actions 自动编译与发版
工作流位于 [.github/workflows/android-release.yml](.github/workflows/android-release.yml)：

| 触发方式 | 行为 |
| --- | --- |
| 推送 `main` | 自动运行全部单元测试并验证 APK 构建 |
| 推送 `v*` tag（如 `v1.7.0`） | 核对 tag 与 APK 版本号、校验 SHA-256 与签名，自动发布 GitHub Release |
| 手动 `workflow_dispatch` | 支持勾选 `publish` 发布 Release，并可填写 `source_tag` 或自定义 `changelog` |

> 若希望 GitHub Actions 构建的安装包与本地电脑构建包保持同一签名以支持无缝覆盖安装，请将本地 `%USERPROFILE%\.android\debug.keystore` 编码为单行 Base64 后配置到仓库 Secret `ANDROID_DEBUG_KEYSTORE_BASE64`。

</details>

---

## 贡献与反馈

欢迎通过 [Issues](https://github.com/Luoye507/shike/issues) 反馈 Bug、提出高校平台适配建议，或直接提交 Pull Request（提交前请阅读模板并附带测试验证结果）。如果「拾刻」帮你避开过哪怕一次 DDL 翻车，欢迎点一颗 ⭐ **Star** 支持！
