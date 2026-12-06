# 拾刻（Shike）

面向大学生的原生 Android **「全平台 DDL 聚合与防漏提醒」** 助手（Kotlin + Jetpack Compose + Jetpack Glance + Room）。

## 核心特性

1. **多源通知自动监听（`NotificationListenerService`）**
   - 预设覆盖学习通、雨课堂（含荷塘/长江）、微信、QQ/TIM、钉钉、企业微信、中国大学 MOOC、智慧树/知到、U校园。
   - 完整提取通知标题、大段文本与微信/QQ `MessagingStyle` 多条聊天正文；微信/QQ 启用白名单关键词过滤，避免误抓私聊。
   - 支持 Android 系统 **「分享 → DDL 雷达」**（`ACTION_SEND`），浏览器网页公告与聊天文本可一键送入解析台。

2. **自定义添加平台（原生 App / 网页 / 小程序）**
   - **原生 App**：支持从本机已安装应用一键选取或手填包名，自由启停通知监听与自定义 Deep Link。
   - **网页平台**：支持添加本校教务系统、PTA、Canvas、Moodle、洛谷等网址与匹配关键词/域名，命中后自动归类并支持一键浏览器直达。
   - **小程序**：支持添加微信 / 支付宝 / QQ 小程序（如班级小管家、校园微服务、问卷星），填有短链/Scheme 直接唤起，未填时自动复制小程序名称并拉起宿主 App，且可从微信/QQ 通知自动归类到对应小程序平台。

3. **规则引擎预筛 + 用户自定义 AI 兜底**
   - Stage 0：本地噪声网关过滤验证码、红包、媒体占位与纯闲聊，拦截记录保留在「捕获收件箱」支持一键补调 AI。
   - Stage 1：本地规则引擎 + 中文相对时间解析器（精准解析 `今晚`、`明晚8点`、`本周五`、`下周三下午3点半`、`延期至` 等）。
   - Stage 2：兼容任意 OpenAI 格式接口（内置 DeepSeek、通义千问 DashScope、智谱 GLM、OpenAI、Google Gemini 模板及自定义端点），API Key 通过 Android Keystore AES-256-GCM 硬件级加密存储。

4. **全平台一键跳转（`SourceJumpRouter`）**
   - 优先级 1：复用通知栏实时 `PendingIntent` 句柄直达原页面/群聊；
   - 优先级 2：打开任务或平台绑定的网页 URL / 小程序短链与协议（`https://`、`weixin://`、`alipays://`、`mqqapi://`）；
   - 优先级 3：原生 App 包名启动兜底，小程序自动复制名称并拉起微信/支付宝/QQ。

5. **临期强提醒与双尺寸桌面小组件**
   - 多阶段精准闹钟（`AlarmManager.setAlarmClock` + 开机/时区变更自动重排）+ 锁屏亮屏全屏强提醒页（`UrgentReminderActivity`）。
   - 双尺寸 Jetpack Glance 桌面小组件：**DDL 倒计时看板（4×2）** 与 **最急 DDL 聚焦（2×2）**。

## 构建与测试

```bash
# 运行核心解析引擎与平台匹配单元测试
./gradlew testDebugUnitTest

# 编译 Debug APK
./gradlew assembleDebug
```

> 要求：JDK 17、Android SDK Platform 35（Android 15）。首次使用 Gradle Wrapper 同步依赖时需联网下载 Gradle 8.9 与 Maven 依赖。
