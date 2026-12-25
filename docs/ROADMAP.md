# SubPulse 开发路线图

## M0：Monorepo 基线初始化（已完成）

- [x] 创建 `SubPulse` 独立目录与全新 Git 仓库（`main` 分支）
- [x] 导入 `imetn/calends` `v1.104.0`（`20b3193`）干净基线代码，保留 MIT 版权归属
- [x] 修复 Windows 构建/Wrangler 封装脚本问题（`scripts/i18n.mjs`、`scripts/wrangler.mjs`）
- [x] 落盘需求规格书（`docs/REQUIREMENTS.md`）、路线图（`docs/ROADMAP.md`）与 `android/` 目录占位

## M1：瘦身裁剪与 SubPulse 品牌化（已完成）

- [x] 移除首版不需要的模块：文件中心（含 `pdfjs-dist`、`react-pdf`、`sql.js`、R2）、公开分享页与画布编辑器、插件系统与 `packages/plugin-sdk`、代付（`behalf`）、外部 MCP/OAuth（`connect`）、CF 应用内自更新器、`systemd` 脚本
- [x] 语言包精简为仅保留 `zh-CN` 与 `en`
- [x] 重塑品牌标识：`package.json`、`wrangler.jsonc`、页面标题、PWA Manifest、默认图标与配置项切换为 `SubPulse`
- [x] 保持内置 AI 助手、拼车（`family`）、权益回血（`perks`）、Docker + 容器自更新完整可用
- [x] 验收：`npm run build`、`npm test`、Worker/前端打包体积对比明显下降

## M2：核心业务增强（Web + Worker / Docker，已完成）

- [x] 周期模型升级：完善按天保号周期（每 N 天）与多年付（2/3/5/10 年）计算、展示与日历/报表适配
- [x] 快捷录入体验：两阶段价格（首期优惠价 → 续费原价）+ `VPS / 域名 / 手机卡 / 常规订阅` 预设模板
- [x] 资产轻属性：续费直达 URL、地区/机房/运营商、自动续费 / 计划到期放生标记及对应提醒文案
- [x] 多节点梯度提醒：支持单订阅多档提前提醒天数（如 `30, 7, 3, 0`）与后端 Cron 调度去重
- [x] 精简并固化 App Sync API v1（去掉裁剪实体，覆盖新增字段与快捷确认状态，见 `docs/SYNC_API.md`）
- [x] 验证 CF Workers + D1 与 Docker + SQLite 的全量 JSON 备份互通与 Docker 应用内自更新链路

## M3：原生 Android 客户端（`android/`，已完成，CI 验证通过）

- [x] 初始化 Gradle（Kotlin DSL）+ Jetpack Compose + Material 3 + Room + Glance 工程
- [x] 实现扫码配对（`subpulse://connect?...`）与精简 Sync API 双向离线同步引擎
- [x] 核心页面：概览、订阅列表、详情、钱包、日历/报表与快速记一笔（离线可用）
- [x] 本地精确提醒：`AlarmManager` 调度 + 开机自启恢复 + 通知栏“已续费 / 稍后提醒”动作 + 保活/权限引导
- [x] 桌面小组件（Jetpack Glance）：近期续费卡片 + 月/年支出卡片（含金额打码开关）
- [x] 隐私保护：BiometricPrompt 指纹/面容锁 + 切后台隐私遮罩
- [x] 启用 R8/ProGuard 资源压缩与 JUnit 单元测试，GitHub Actions 构建通过：**Release APK 3.4 MB**（`app-release-unsigned.apk`）

## M4：双端联调与部署发布（已完成）

- [x] Worker 路由、Android Sync v1 模拟请求与 SQLite 迁移集成测试（见 `shared/m4-e2e.test.ts`）
- [x] 编写最终自托管部署与 CF Workers ↔ Docker 迁移文档（`docs/DEPLOY.md`）与 GitHub Actions 构建/发布流（`ci.yml`、`android.yml`、`release.yml`）

## 第一阶段复审

见[审查与优先级](review-v1.3.3.md)及[发布检查单](RELEASE.md)。M0–M4 记录保留当时的验收范围与构建数据。

## 1.3.3 第二阶段

- TypeScript 和 Kotlin 共用[计费样例](../shared/fixtures/billing-parity.json)，维护计费行为时同步更新两端断言。
- Android 支持逐项查看拒绝原因、解绑后导出和本地提醒测试。
- Web 月历按支付方式检查含今天在内的 30 天资金风险。交付范围和测试证据见[复审记录](review-v1.3.3.md)。
