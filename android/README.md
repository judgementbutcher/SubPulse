# SubPulse Android

原生低占用 Android 客户端，将在 **M3 阶段** 初始化完整 Gradle 工程。

## 规划技术栈

- **语言与 UI**：Kotlin + Jetpack Compose + Material 3
- **桌面小组件**：Jetpack Glance
- **离线存储**：Room（SQLite）
- **定时提醒与后台同步**：`AlarmManager`（精确闹钟 + `BOOT_COMPLETED` 恢复）+ `WorkManager`
- **隐私安全**：AndroidX Biometric（指纹/面容应用锁）+ EncryptedSharedPreferences / Keystore（Sync Token 安全存储）
- **网络层**：Ktor Client / OkHttp + Kotlinx Serialization
- **包名规划**：`dev.subpulse.app`（可在初始化 Gradle 时调整）

## 目标特性

1. **离线查看与离线记一笔**：本地 Room 持久化 + 精简增量同步队列
2. **桌面小组件**：近期续费倒计时 + 月/年支出统计（支持金额打码）
3. **防漏本地提醒**：多档梯度本地推送 + 通知栏「已续费 / 稍后提醒」动作 + 权限引导
4. **扫码配对**：扫描 Web 设置页二维码一键绑定自托管后端（CF Workers 或 Docker）
