# SubPulse

轻量、低占用的个人周期支出与续费管家（Web + Cloudflare Workers / Docker + 原生 Android App Monorepo），面向**手机卡月租、VPS、域名及各类定期订阅**，聚焦月度/年度支出核算与防漏续费提醒。

> **开源归属说明**：本项目基于 [imetn/calends](https://github.com/imetn/calends)（`v1.104.0` / commit `20b3193`，MIT License）进行深度精简与二次开发，并新增原生 Android 客户端与面向个人基础设施（手机卡/VPS/域名）的增强能力。

## Monorepo 目录结构

```text
SubPulse/
├── app/        # Web 前端（React 19 + Vite + TypeScript，中英双语）
├── worker/     # Cloudflare Workers / Docker 共用后端与 D1/SQLite 迁移
├── shared/     # 计费、周期、多币种汇率、类型定义等共享领域逻辑
├── docker/     # Docker 镜像入口与容器内自更新器
├── android/    # 原生 Android 客户端（Kotlin + Jetpack Compose + Glance + Room）
├── scripts/    # 构建与运维辅助脚本
└── docs/       # 需求规格、路线图与同步协议文档
```

## 文档索引

- [需求规格说明书](docs/REQUIREMENTS.md)：功能保留/裁剪边界、6 项增强需求、低占用约束与 Android 客户端设计目标
- [开发路线图](docs/ROADMAP.md)：M0–M4 里程碑与完成状态
- [自托管部署与迁移指南](docs/DEPLOY.md)：Cloudflare Workers / Docker 部署、无损备份迁移与 Android 扫码配对
- [App Sync API v1 规格](docs/SYNC_API.md) · [Android 客户端说明](android/README.md) · [架构说明（上游基线）](ARCHITECTURE.md)

## 许可协议

采用 [MIT License](LICENSE)。
