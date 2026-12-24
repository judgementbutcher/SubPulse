# SubPulse Android (`dev.subpulse.app`)

原生、低占用的 SubPulse Android 客户端（最低支持 Android 8.0 / API 26，目标 API 35），基于 Kotlin + Jetpack Compose + Material 3 + Room + Jetpack Glance 构建，功能与数据口径全面对齐 Web 端。

## 核心能力与技术栈

- **语言与界面**：Kotlin 2.0.21 + Jetpack Compose (Material 3) + 侧边抽屉导航（概览 / 订阅 / 日历 / 报告 / 助手 / 钱包 / 合租 / 设置，支持模块显隐与排序）
- **数据口径对齐**：离线完整复刻 Web 计费引擎（按天保号与多年付、两段优惠价与多阶段 `phases[]`、手动/自动续费、先/后付费、主子套餐关联、合租占比、按扣款日历史汇率折算与时区计算）
- **内置 AI 助手**：通过服务端 `/api/sync/v1/assistant/*` 流式对话（SSE），支持多会话切换、账单截图附件识别与交互式草稿确认/批量入账
- **图标解析引擎**：服务端鉴权图标代理（`/api/sync/v1/favicon`、`/api/sync/v1/img`）→ 站点 HTML/manifest 发现 → 公共兜底；支持 AndroidSVG 栅格化、纯 Kotlin `.ico` 解码与本地磁盘缓存
- **桌面小组件**：Jetpack Glance 1.1.1（近期续费倒计时 + 月/年支出概览，右上角一键金额打码）
- **离线存储与同步**：Room 2.6.1（SQLite）+ `sync_outbox` 单调递增离线写队列 + WorkManager 周期同步 + 扫码配对（CameraX + ZXing Core，无 Play Services 依赖）+ `subpulse://connect?...` Deep Link
- **本地精确提醒**：`AlarmManager` 多节点梯度提醒 + 开机/换时区自动恢复 + 通知栏「已续费 / 稍后提醒 / 去管理」快捷动作
- **隐私与应用更新**：AndroidX Biometric（指纹/面容/设备锁）+ 切后台自动锁定 + `EncryptedSharedPreferences` 安全存储 Sync Token + GitHub Releases 应用内版本检查
- **体积优化**：Release 默认启用 R8 混淆与资源压缩（`isMinifyEnabled = true`、`isShrinkResources = true`）

## 目录结构

```text
android/
├── app/src/main/java/dev/subpulse/app/
│   ├── SubPulseApp.kt                   # Application 容器与周期同步初始化
│   ├── MainActivity.kt                  # 抽屉路由导航、Deep Link、应用锁与更新检查
│   ├── data/
│   │   ├── model/Models.kt              # 与 Web/Worker 对齐的完整 DTO（含 phases/fxHistory/settings）
│   │   ├── local/                       # Room Entity/DAO/DB & EncryptedSharedPreferences
│   │   └── sync/                        # App Sync API v1 双向引擎、AssistantClient (SSE)、扫码解析、WorkManager
│   ├── domain/
│   │   ├── BillingEngine.kt             # 与 Web 对齐的离线周期、多阶段、历史汇率、洞察与提醒计算
│   │   └── LayoutEngines.kt             # 气泡星图与 Treemap 布局算法
│   ├── reminder/                        # AlarmManager 调度与通知栏快捷动作 Receiver
│   ├── security/                        # BiometricPrompt 生物识别与应用锁状态管理
│   ├── update/AppUpdater.kt             # GitHub Releases 版本检测与 APK 下载安装
│   ├── widget/GlanceWidgets.kt          # 两个 Jetpack Glance 桌面小组件
│   └── ui/
│       ├── components/                  # 侧边栏、全局搜索、扫码框、图标加载器、更新弹窗与通用组件
│       ├── screens/                     # 概览、订阅、日历、报告、AI 助手、钱包/合租、设置、新建/详情抽屉
│       └── theme/                       # Material 3 浅/深色主题
└── app/src/test/java/dev/subpulse/app/  # JUnit 单元测试（BillingEngineTest 等）
```

## 构建与测试

> 要求：JDK 17 + Android SDK（API 35）+ Gradle 8.11+。  
> 仓库已配置 [`.github/workflows/android.yml`](../.github/workflows/android.yml)，推送 `android/` 变更时自动执行单元测试、R8 Release APK 构建及 API 29 / API 35 模拟器交互测试。

本地构建：

```bash
cd android
gradle testDebugUnitTest assembleRelease
```

生成的未签名 Release APK 位于：

- `android/app/build/outputs/apk/release/app-release-unsigned.apk`

正式签名版 APK 由 [`.github/workflows/release.yml`](../.github/workflows/release.yml) 在发版时自动构建并发布至 [GitHub Releases](https://github.com/judgementbutcher/SubPulse/releases)。
