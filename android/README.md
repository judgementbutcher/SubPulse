# SubPulse Android (`dev.subpulse.app`)

原生低占用 Android 客户端，已按 **M3 路线图** 初始化完整 Gradle（Kotlin DSL）+ Jetpack Compose + Material 3 + Room + Jetpack Glance 工程。

## 技术栈

- **语言与 UI**：Kotlin 2.0.21 + Jetpack Compose (Material 3) + Dynamic Color
- **桌面小组件**：Jetpack Glance 1.1.1（近期续费倒计时 + 月/年支出概览，右上角一键打码）
- **离线存储**：Room 2.6.1（SQLite）+ `sync_outbox` 单调递增离线写队列
- **本地提醒**：`AlarmManager`（多节点分级提醒 + 开机/换时区自动恢复 + 通知栏「已续费 / 明天再提醒 / 去管理」快捷操作）
- **后台同步**：WorkManager 周期同步 + 扫码配对（CameraX + ZXing Core，无 Play Services 依赖）+ `subpulse://connect?...` Deep Link
- **隐私安全**：AndroidX Biometric（指纹/面容/设备锁）+ 切后台自动锁定 + `EncryptedSharedPreferences` 安全存储 Sync Token
- **网络与序列化**：OkHttp 4.12 + Kotlinx Serialization 1.7.3
- **体积优化**：Release 默认启用 R8 混淆与资源压缩（`isMinifyEnabled = true`、`isShrinkResources = true`）

## 目录结构

```
android/
├── app/src/main/java/dev/subpulse/app/
│   ├── SubPulseApp.kt                   # Application 容器与周期同步初始化
│   ├── MainActivity.kt                  # 底部 5 Tab 导航、Deep Link 与生物识别锁
│   ├── data/
│   │   ├── model/Models.kt              # 与 Web/Worker 完全对齐的 DTO（含 M2 字段）
│   │   ├── local/                       # Room Entity/DAO/DB & EncryptedSharedPreferences
│   │   └── sync/                        # App Sync API v1 双向引擎、QR 解析、WorkManager
│   ├── domain/BillingEngine.kt          # 离线周期、保活/多年付、两段价、多节点提醒与汇率计算
│   ├── reminder/                        # AlarmManager 调度与通知栏快捷动作 Receiver
│   ├── security/BiometricGuard.kt       # BiometricPrompt 生物识别封装
│   ├── widget/GlanceWidgets.kt          # 两个 Jetpack Glance 桌面小组件
│   └── ui/                              # Compose 主题、扫码弹窗与核心页面
└── app/src/test/java/dev/subpulse/app/  # JUnit 单元测试
```

## 构建与测试

> 要求：JDK 17 + Android SDK（API 35）+ Gradle 8.11+。  
> 仓库已配置 [`.github/workflows/android.yml`](../.github/workflows/android.yml)，推送 `android/` 变更时自动在 GitHub Actions 上执行单元测试并构建 Release APK。

本地构建：

```bash
cd android
gradle testDebugUnitTest assembleRelease
```

生成的 APK 位于：
- `android/app/build/outputs/apk/release/app-release-unsigned.apk`
