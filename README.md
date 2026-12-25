# SubPulse

[![Release](https://img.shields.io/github/v/release/judgementbutcher/SubPulse?style=flat-square&label=Release)](https://github.com/judgementbutcher/SubPulse/releases)
[![Web & Worker CI](https://img.shields.io/github/actions/workflow/status/judgementbutcher/SubPulse/ci.yml?branch=main&style=flat-square&label=Web%20%26%20Worker%20CI)](https://github.com/judgementbutcher/SubPulse/actions/workflows/ci.yml)
[![Android CI](https://img.shields.io/github/actions/workflow/status/judgementbutcher/SubPulse/android.yml?branch=main&style=flat-square&label=Android%20CI)](https://github.com/judgementbutcher/SubPulse/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg?style=flat-square)](LICENSE)

SubPulse 帮你管理每隔一段时间就要付的钱。可以把手机卡的 90 天保号、VPS 的首年折扣、域名的多年续费和家庭订阅放进同一本账，查看本月实际扣了多少、下一笔何时到期，以及哪些服务准备停用。

[部署服务端](#快速开始) · [下载 Android](https://github.com/judgementbutcher/SubPulse/releases) · [备份与迁移](docs/DEPLOY.md) · [阶段审查](docs/review-v1.3.3.md)

| 想做的事             | 从哪里开始                                                                     |
| -------------------- | ------------------------------------------------------------------------------ |
| 用浏览器管理账本     | 选 Docker 或 Cloudflare Workers 部署一套服务，首次打开时设置管理员密码         |
| 让手机与网页共用账本 | 先在 Web 生成配对码，再在 Android 核对服务器地址并确认。手机需要能访问这个地址 |
| 外出时记一笔         | Android 支持离线编辑。换服务器或迁移账本前先联网同步，检查待处理和被拒绝的操作 |
| 只想收到续费提醒     | 在 Web 设置推送渠道，或在手机授予通知与闹钟权限。两边都启用时可能收到两次提醒  |

> **开源归属说明**：本项目基于 [imetn/calends](https://github.com/imetn/calends)（`v1.104.0` / commit `20b3193`，MIT License）进行深度精简与二次开发，裁去重型与低频模块、强化个人基础设施周期与提醒能力，并新增原生 Android 客户端。

---

## 核心特性

- 在 Web 月历查看从今天起 30 天的预计扣款。资金检查按支付方式分别列出首次余额不足日期、缺失汇率和没有余额可核对的扣款。切换月份不改变检查区间。
- 在 Android「设置 → 设备同步」逐条核对拒绝原因，解绑后仍可导出待处理修改。JSON 含敏感账本内容，请妥善保管。在「提醒与通知」可发送测试提醒并检查本机权限。

### 1. 面向个人基础设施与常规订阅的精细计费

- **全周期覆盖**：支持按天 / 按周 / 按月 / 按年任意间隔，原生适配海外手机卡 **90/180 天保号**、VPS 季付/半年付/多年付、域名 **1–10 年付**。
- **复杂计费口径**：支持**首期优惠价 → 续费原价**两阶段价格模型、多阶段调价历史（`phases`）、先付费 / 后付费、自动续费 / 手动续费、主子套餐关联、附带权益与闲置转卖回血净成本核算。
- **快捷模板与「到期放生」**：内置 `常规订阅 / VPS 服务器 / 域名 / 手机卡保活` 四类预设模板，支持记录机房/地区、管理面板直达 URL 及**计划到期放生**标记（到期时提醒取消与备份数据，而非提示续费）。
- **多币种与历史汇率**：支持实时与按扣款日追溯的历史汇率（FX）折算，列表支持原币优先展示与自定义本位币。

### 2. 账本、日历与报告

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
- **离线优先与双向同步**：基于 [App Sync API v1](docs/SYNC_API.md)，支持扫码配对（Camera2 + ZXing，无 Play Services 依赖）、离线读写队列与增量双向同步。
- **图标代理与格式兼容**：支持服务端鉴权图标代理、站点直连抓取、SVG 栅格化、纯 Kotlin `.ico` 解码及本地磁盘缓存，解决国内网络环境下图标缺失或陈旧问题。
- **桌面小组件与隐私保护**：提供近期续费倒计时、月/年支出汇总两款 Glance 小组件（支持一键金额打码）；内置生物识别（指纹/面容）应用锁与切后台隐私遮罩。

### 6. 双部署形态与账本备份迁移

- **Cloudflare Workers + D1** 与 **Docker + 本地 SQLite** 共享同一套后端代码与同构 SQL Schema。
- 支持全量 JSON 账本备份/恢复（并支持 WebDAV / S3 自动备份），可在 Cloudflare Workers 与 Docker 自托管之间迁移业务数据。登录会话和 Android 同步令牌不随备份迁移，目标实例需要重新登录并配对。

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

### 方式二：Cloudflare Workers + D1（托管部署）

要求本地已安装 Node.js 24+ 并登录 Cloudflare 账号：

```bash
npm ci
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
3. 在手机端进入 **「设置 → 扫码配对」**（或手动输入配对码），核对服务器地址并确认。也可使用 Web 生成的长期设备令牌进行手动连接。
4. 建议在 Android **「设置 → 通知与提醒」** 中开启**精确闹钟权限**并将应用加入**电池优化白名单**，减少系统省电策略对提醒的影响。

> 更多部署细节、反向代理配置及 Workers ↔ Docker 迁移步骤请参阅 [自托管部署与迁移指南](docs/DEPLOY.md)。

---

## 本地开发

### 环境要求

- **Web / Worker / Docker**：Node.js `24+`、npm
- **Android**：JDK `17`、Android SDK（API 35）、Gradle `8.11.1`（与 CI 一致）

### 常用命令

```bash
# 安装依赖
npm ci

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

## 版本与更新

- [GitHub Releases](https://github.com/judgementbutcher/SubPulse/releases) 同时收录双端版本和 Android 单独更新。Web 会跳过仅含 APK 的版本，因此网页与手机显示不同版本有时是正常的。
- Docker 拉取镜像前请先导出备份。使用应用内升级时，保留升级包原名及配套签名清单。升级包沿用上游的 `calends-*.tar.gz` 命名。
- Android 在交给系统安装器前检查下载来源、大小、摘要、应用标识、版本和签名。请选择相同签名的正式 APK 覆盖安装，卸载会清除本地数据。

维护者可查看[发布流程与检查项](docs/RELEASE.md)。仓库中的版本号表示源码构建版本，实际可下载版本以 Releases 为准。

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
| **Android 客户端** | Kotlin 2.0、Jetpack Compose (Material 3)、Room、WorkManager、Jetpack Glance、AlarmManager、BiometricPrompt、Camera2 + ZXing、AndroidSVG、OkHttp |
| **质量保障**       | Oxlint、Prettier、Node Test Runner（1600+ 用例）、JUnit、Android 模拟器 UI/锁屏集成测试                                                         |

---

## 文档索引

- [自托管部署与迁移指南](docs/DEPLOY.md)：Cloudflare Workers / Docker 部署、环境变量、迁移核对与扫码配对
- [Android 客户端说明](android/README.md)：Android 架构、核心页面、图标与同步机制、本地构建方式
- [App Sync API v1 规格](docs/SYNC_API.md)：移动端双向同步协议、实体键空间与离线写队列约定
- [需求规格说明书](docs/REQUIREMENTS.md)：功能保留/裁剪边界与核心增强设计
- [开发路线图](docs/ROADMAP.md)：M0–M4 里程碑与验收记录
- [v1.3.3 审查与优化记录](docs/review-v1.3.3.md)：Web、Worker、Docker、Android 与工作流的维护审查
- [架构说明（上游基线）](ARCHITECTURE.md) · [安全说明](SECURITY.md)

---

## 许可协议

本项目采用 [MIT License](LICENSE) 开源许可协议。
