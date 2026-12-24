# SubPulse

[![Release](https://img.shields.io/github/v/release/judgementbutcher/SubPulse?style=flat-square&label=Release)](https://github.com/judgementbutcher/SubPulse/releases)
[![Web & Worker CI](https://img.shields.io/github/actions/workflow/status/judgementbutcher/SubPulse/ci.yml?branch=main&style=flat-square&label=Web%20%26%20Worker%20CI)](https://github.com/judgementbutcher/SubPulse/actions/workflows/ci.yml)
[![Android CI](https://img.shields.io/github/actions/workflow/status/judgementbutcher/SubPulse/android.yml?branch=main&style=flat-square&label=Android%20CI)](https://github.com/judgementbutcher/SubPulse/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg?style=flat-square)](LICENSE)

轻量、低占用的个人周期支出与续费管家（**Web + Cloudflare Workers / Docker + 原生 Android App** Monorepo），面向**手机卡月租/保号、VPS、域名及各类定期订阅**，聚焦月度/年度支出核算与防漏续费提醒。

> **开源归属说明**：本项目基于 [imetn/calends](https://github.com/imetn/calends)（`v1.104.0` / commit `20b3193`，MIT License）进行深度精简与二次开发，裁去重型与低频模块、强化个人基础设施周期与提醒能力，并新增功能对齐 Web 端的原生 Android 客户端。

---

## 核心特性

### 1. 面向个人基础设施与常规订阅的精细计费

- **全周期覆盖**：支持按天 / 按周 / 按月 / 按年任意间隔，原生适配海外手机卡 **90/180 天保号**、VPS 季付/半年付/多年付、域名 **1–10 年付**。
- **复杂计费口径**：支持**首期优惠价 → 续费原价**两阶段价格模型、多阶段调价历史（`phases`）、先付费 / 后付费、自动续费 / 手动续费、主子套餐关联、附带权益与闲置转卖回血净成本核算。
- **快捷模板与「到期放生」**：内置 `常规订阅 / VPS 服务器 / 域名 / 手机卡保活` 四类预设模板，支持记录机房/地区、管理面板直达 URL 及**计划到期放生**标记（到期时提醒取消与备份数据，而非提示续费）。
- **多币种与历史汇率**：支持实时与按扣款日追溯的历史汇率（FX）精准折算，列表支持原币优先展示与自定义本位币。

### 2. Web & Android 全维度统计对齐

- **概览（Overview）**：当月实付现金流与日均支出、按金额比例排布的气泡星图、可横向滚动刻度时间线、月/年支出柱状与河流图、底部智能洞察（提示 / 事实 / 警告）。
- **日历（Calendar）**：月/年双视图、当日支出总额与订阅叠加图标、近 6 个月趋势预测、全月按日分组扣款清单，以及私有 `.ics` 日历订阅源。
- **报告（Report）**：年度与全期账目分析、累计支出面积图、两级 Squarified Treemap（按分类 / 支付方式 / 币种 / 周期）、现金 vs 权责对比、52 周每日热力图、3 层 Sankey 资金流向、消费结构雷达图、地区分布、MRR 瀑布图、在用时长、健康体检与账本变更记录。
- **钱包与合租（Wallet & Family）**：管理银行卡 / 储值卡 / 手机卡余额与消耗到期预警；支持家庭拼车成员名册、分摊占比计算与收款结算。

### 3. 内置 AI 助手（双端流式交互）

- 基于 Vercel AI SDK，支持 **DeepSeek、OpenAI、Anthropic、Google Gemini** 及任意 **OpenAI 兼容端点**。
- Web 与 Android 均支持多轮会话、自然语言查账/记账与**账单截图识别**，流式返回交互式订阅草稿卡片，支持单条编辑或批量确认入账。

### 4. 防漏续费双保险

- **服务端梯度推送**：单条订阅可配置多档提前提醒（如 `30, 7, 3, 0` 天），定时任务每 15 分钟检查，内置 **11 个通知渠道**：
  - 邮件（Cloudflare Email Sending / Docker SMTP）、Telegram、飞书、钉钉、企业微信、Bark、ntfy、Server酱、Discord、Slack、通用 Webhook。
- **Android 本地精确闹钟**：基于本地账本使用 `AlarmManager` 调度精确提醒（支持开机/换时区自动重建），通知栏提供**「已续费 / 稍后提醒 / 去管理」**快捷动作。

### 5. 原生低占用 Android 客户端（`dev.subpulse.app`）

- **纯原生实现**：Kotlin + Jetpack Compose + Material 3 + Room + Jetpack Glance，无跨平台引擎或 WebView，Release 启用 R8 混淆与资源压缩。
- **离线优先与双向同步**：基于 [App Sync API v1](docs/SYNC_API.md)，支持扫码配对（CameraX + ZXing，无 Play Services 依赖）、离线读写队列与增量双向同步。
- **图标代理与格式兼容**：支持服务端鉴权图标代理、站点直连抓取、SVG 栅格化、纯 Kotlin `.ico` 解码及本地磁盘缓存，解决国内网络环境下图标缺失或陈旧问题。
- **桌面小组件与隐私保护**：提供近期续费倒计时、月/年支出汇总两款 Glance 小组件（支持一键金额打码）；内置生物识别（指纹/面容）应用锁与切后台隐私遮罩。

### 6. 双部署形态与 100% 无损迁移

- **Cloudflare Workers + D1** 与 **Docker + 本地 SQLite** 共享同一套后端代码与同构 SQL Schema。
- 支持全量 JSON 备份/恢复（并支持 WebDAV / S3 自动备份），可在 Cloudflare Workers 与 Docker 自托管之间一键无损迁移。

---

## 快速开始

### 方式一：Docker 自托管（推荐）

#### 使用预构建多架构镜像（`linux/amd64`、`linux/arm64`）

```bash
# 下载 docker/compose.prebuilt.yml 或在仓库根目录执行：
docker compose -f docker/compose.prebuilt.yml up -d

# 查看首次设置管理员密码所需的初始化令牌（SETUP_TOKEN）
docker compose -f docker/compose.prebuilt.yml logs subpulse
```

浏览器打开 `http://localhost:8787`，输入日志中的令牌即可完成初始化。

#### 从源码本地构建运行

```bash
cd docker
docker compose up -d --build
docker compose logs subpulse
```

#### 常用环境变量

| 变量                                                  | 说明                                                      | 默认值                     |
| :---------------------------------------------------- | :-------------------------------------------------------- | :------------------------- |
| `PORT`                                                | 服务监听端口                                              | `8787`                     |
| `DATA_DIR`                                            | SQLite 数据与持久化目录（挂载到容器 `/data`）             | `/data`                    |
| `SITE_URL`                                            | 对外访问完整 URL（用于提醒跳转链接与 `.ics` 订阅）        | 自动推断                   |
| `TZ`                                                  | 容器时区（如 `Asia/Shanghai`）                            | `UTC`                      |
| `TRUST_PROXY`                                         | 反向代理可信头模式（反代部署建议仅监听 `127.0.0.1:8787`） | 自动判断                   |
| `NODE_OPTIONS`                                        | Node 内存上限控制（容器常驻约 100–150 MB）                | `--max-old-space-size=192` |
| `SMTP_HOST` / `SMTP_PORT` / `SMTP_USER` / `SMTP_PASS` | 可选：自托管 SMTP 邮件提醒配置                            | 未启用                     |

- 健康检查端点：`GET /healthz`（返回 HTTP `200`）。
- 镜像更新：`docker compose -f docker/compose.prebuilt.yml pull && docker compose -f docker/compose.prebuilt.yml up -d`。

---

### 方式二：Cloudflare Workers + D1（零服务器成本）

要求本地已安装 Node.js 24+ 并登录 Cloudflare 账号：

```bash
npm install
npx wrangler login

# 构建前端、部署 Worker 并自动创建/迁移 subpulse D1 数据库
npm run deploy

# 首次设置管理员密码所需的初始化令牌
npx wrangler secret put SETUP_TOKEN
```

部署完成后打开 Workers 域名完成初始化即可。`wrangler.jsonc` 默认配置每 15 分钟触发一次提醒 Cron（`*/15 * * * *`）；如需邮件提醒，可在 [wrangler.jsonc](wrangler.jsonc) 中启用 `send_email` 绑定。

---

### 方式三：安装与配对 Android 客户端

1. 前往 [GitHub Releases](https://github.com/judgementbutcher/SubPulse/releases) 下载最新 `subpulse-android-v*.apk` 并安装（要求 Android 8.0 / API 26 及以上）。
2. 在 Web 端进入 **「设置 → 设备连接」**，生成配对二维码（`subpulse://connect?...`，单次有效、5 分钟过期）。
3. 在手机端进入 **「设置 → 扫码配对」**（或手动输入配对码）即可完成绑定与首次全量同步。
4. 建议在 Android **「设置 → 通知与提醒」** 中开启**精确闹钟权限**并将应用加入**电池优化白名单**，保证后台到期提醒可靠触发。

> 更多部署细节、反向代理配置及 Workers ↔ Docker 无损迁移步骤请参阅 [自托管部署与迁移指南](docs/DEPLOY.md)。

---

## 本地开发

### 环境要求

- **Web / Worker / Docker**：Node.js `24+`、npm
- **Android**：JDK `17`、Android SDK（API 35）、Gradle `8.11+`

### 常用命令

```bash
# 安装依赖
npm install

# 本地同时启动 Web（Vite）与 Worker（Wrangler local D1）
npm run dev

# 类型检查 / 代码检查 / 格式检查 / 国际化一致性检查
npm run typecheck
npm run lint
npm run format:check
npm run i18n:check

# 运行全部测试套件（共享计费、同步协议、版本检测、脚本测试）
npm test

# 构建 Web 产物与 Docker 入口包
npm run build
npm run build:docker
```

Android 单元测试与 Release 构建：

```bash
cd android
gradle testDebugUnitTest assembleRelease
```

---

## 版本发布与更新检查机制

项目通过 [`.github/workflows/release.yml`](.github/workflows/release.yml) 实现自动化按需发布：

- **通用发版（推送 `v*` 标签，如 `v1.2.0`）**：
  - 自动比对上一标签的改动范围：若 `app/`、`shared/`、`worker/`、`docker/`、`scripts/` 或 `wrangler.jsonc` 有变更，则构建并发布 **多架构 Docker 镜像（GHCR）**、**Web 升级包与 manifest**（Release 写入 `<!-- subpulse-web: yes -->`）及 **Android Release APK**。
  - 若仅改动 `android/`，则跳过 Docker 与 Web 打包并写入 `<!-- subpulse-web: none -->`；Web 端更新检查会自动跳过此类发版，不会误报更新。
- **纯 Android 发版（推送 `android-v*` 标签）**：仅构建并发布 Android APK，不触发 Web/Docker 构建与更新提示。
- **可选签名 Secrets**：
  - Android APK 签名：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`
  - Web 自更新清单签名：`RELEASE_SIGNING_KEY`

---

## Monorepo 目录结构

```text
SubPulse/
├── app/                  # Web 前端（React 19 + Vite 8 + TypeScript + HeroUI，中英双语）
├── worker/               # Cloudflare Workers / Docker 共用后端、AI 工具层、通知渠道与 D1/SQLite 迁移
├── shared/               # 计费引擎、多周期/两段价、历史汇率、同步校验、版本检测等共享领域逻辑与测试
├── docker/               # Docker 镜像、Compose 配置（预构建 & 源码构建）、容器入口与自更新器
├── android/              # 原生 Android 客户端（Kotlin + Jetpack Compose + Room + Glance + AlarmManager）
├── scripts/              # 迁移代码生成、i18n 构建、tarball / manifest 打包与开发辅助脚本
├── docs/                 # 需求规格、开发路线图、自托管迁移指南与 App Sync API 规格
└── .github/workflows/    # Web & Worker CI、Android CI（含 API 29/35 模拟器测试）与自动发版流水线
```

---

## 技术栈一览

| 模块               | 核心技术                                                                                                                                        |
| :----------------- | :---------------------------------------------------------------------------------------------------------------------------------------------- |
| **Web 前端**       | React 19、TypeScript、Vite 8、Tailwind CSS 4、HeroUI、Lucide Icons                                                                              |
| **后端运行时**     | Cloudflare Workers + D1 / Node.js 24 (`node:sqlite`) + Docker                                                                                   |
| **AI 助手**        | Vercel AI SDK (`@ai-sdk/deepseek`, `openai`, `anthropic`, `google`, `openai-compatible`)                                                        |
| **Android 客户端** | Kotlin 2.0、Jetpack Compose (Material 3)、Room、WorkManager、Jetpack Glance、AlarmManager、BiometricPrompt、CameraX + ZXing、AndroidSVG、OkHttp |
| **质量保障**       | Oxlint、Prettier、Node Test Runner（1600+ 用例）、JUnit、Android 模拟器 UI/锁屏集成测试                                                         |

---

## 文档索引

- [自托管部署与迁移指南](docs/DEPLOY.md)：Cloudflare Workers / Docker 部署、环境变量、无损迁移与扫码配对
- [Android 客户端说明](android/README.md)：Android 架构、核心页面、图标与同步机制、本地构建方式
- [App Sync API v1 规格](docs/SYNC_API.md)：移动端双向同步协议、实体键空间与离线写队列约定
- [需求规格说明书](docs/REQUIREMENTS.md)：功能保留/裁剪边界与核心增强设计
- [开发路线图](docs/ROADMAP.md)：M0–M4 里程碑与验收记录
- [架构说明（上游基线）](ARCHITECTURE.md) · [安全说明](SECURITY.md)

---

## 许可协议

本项目采用 [MIT License](LICENSE) 开源许可协议。
