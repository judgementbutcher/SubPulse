# SubPulse Android (`dev.subpulse.app`)

原生、低占用的 SubPulse Android 客户端（最低支持 Android 8.0 / API 26，目标 API 35），基于 Kotlin + Jetpack Compose + Material 3 + Room + Jetpack Glance 构建，与 Web 共用 Sync API v1。

## 核心能力与技术栈

- **语言与界面**：Kotlin 2.0.21 + Jetpack Compose (Material 3) + 侧边抽屉导航（概览 / 订阅 / 日历 / 报告 / 助手 / 钱包 / 合租 / 设置，支持模块显隐与排序）
- **数据口径对齐**：通过 Kotlin 独立实现离线计费（按天保号与多年付、两段优惠价与多阶段 `phases[]`、手动/自动续费、先/后付费、主子套餐关联、合租占比、按扣款日历史汇率折算与时区计算）
- **内置 AI 助手**：通过服务端 `/api/sync/v1/assistant/*` 流式对话（SSE），支持多会话切换、账单截图附件识别与交互式草稿确认/批量入账
- **图标解析引擎**：服务端鉴权图标代理（`/api/sync/v1/favicon`、`/api/sync/v1/img`）→ 站点 HTML/manifest 发现 → 公共兜底；支持 AndroidSVG 栅格化、纯 Kotlin `.ico` 解码与本地磁盘缓存
- **桌面小组件**：Jetpack Glance 1.1.1（近期续费倒计时、月/年支出概览与订阅看板，统一暗黑曜石风格，打码设置与应用共享；订阅看板各实例独立记住周期，点击指标卡片进入概览明细）
- **概览看板**：概览页默认保持月度订阅支出与星图卡片，顶部支持一键切换至「订阅看板」，按订阅全额展示今日/本周/本月支出、笔数、已扣款与待扣款；点开卡片可查看累计曲线，打码后图表只显示笔数
- **报告 → 账单**：沿用应用主题的中性热敏纸样式，按日、月、年或全部历史展示个人净支出（含合租分摊、退款、转让和转售）；支持顶栏与点击总额快捷打码、按月快捷下拉切换及点击明细查看订阅
- **离线存储与同步**：Room 2.6.1（SQLite）+ `sync_outbox` 单调递增离线写队列 + WorkManager 周期同步 + 扫码配对（Camera2 + ZXing Core，无 Play Services 依赖）+ `subpulse://connect?...` Deep Link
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
│   ├── widget/                          # 三个 Jetpack Glance 桌面小组件
│   └── ui/
│       ├── components/                  # 侧边栏、全局搜索、扫码框、图标加载器、更新弹窗与通用组件
│       ├── screens/                     # 概览、订阅、日历、报告、AI 助手、钱包/合租、设置、新建/详情抽屉
│       └── theme/                       # Material 3 浅/深色主题
└── app/src/test/java/dev/subpulse/app/  # JUnit 单元测试（BillingEngineTest 等）
```

## 构建与测试

> 要求：JDK 17 + Android SDK（API 35）+ Gradle 8.11.1（CI 版本，无完整 Wrapper）。
> 仓库已配置 [`.github/workflows/android.yml`](../.github/workflows/android.yml)，合并到 main 或提交涉及 `android/` 的 PR 时执行单元测试、R8 Release APK 构建及 API 29 / API 35 模拟器交互测试。

本地构建：

```bash
cd android
gradle testDebugUnitTest assembleDebugAndroidTest assembleRelease
```

生成的未签名 Release APK 位于：

- `android/app/build/outputs/apk/release/app-release-unsigned.apk`

正式签名版 APK 由 [`.github/workflows/release.yml`](../.github/workflows/release.yml) 在发版时自动构建并发布至 [GitHub Releases](https://github.com/judgementbutcher/SubPulse/releases)。

## 数据一致性与升级

- 订阅编辑、状态切换、续费、删除和关联的队列操作由 Room 在同一事务写入。编辑期间订阅已变化时，请重新打开核对。通知快捷续费按账本时区确定日期。
- 服务端回包通过检查后，Room 一起保存该页对象、拒绝记录和确认进度。加密偏好在事务成功后记录同步游标。未完成的多页同步需要继续联网，看到部分记录时请先等待同步结束。
- 断开连接不会删除本地账本和队列。已记录原账本标识时，切换账本会暂停旧队列上传。换机、迁移或清除应用数据前，在原服务器核对同步结果。首次配对前的离线数据没有原账本标识，请仔细核对目标。
- 正式版更新只接受项目 Releases 中匹配版本标签的 APK。调试版使用独立应用 ID 和签名，不能通过正式版 APK 原地更新。安装器仍会执行系统校验。
- 设备测试需要专用模拟器。构建测试包不等于执行测试，完整流程见 [Android CI](../.github/workflows/android.yml)。

## 核对离线修改与提醒

「设置 → 设备同步」显示待同步数量、拒绝编号与说明。有记录时可导出 JSON，解绑后仍可用。取消、写入失败或导出成功都不会确认或重放操作。文件含原始操作，请保存在可信位置。旧设备的归档拒绝记录可能使用负编号。

「设置 → 提醒与通知」显示应用通知、续费渠道与精确闹钟状态。点击「发送测试提醒」后检查通知栏，连续测试会更新同一条通知。若通知被关闭，按系统提示打开权限及续费渠道。测试无法验证将来的定时触发或服务端推送。
