# SubPulse 自托管部署说明

[← README](../README.md) · [English](self-hosting.md) · [完整部署与迁移指南](DEPLOY.md)

SubPulse 完整的 Cloudflare Workers / Docker 部署、环境变量、双端无损迁移与 Android 扫码配对文档已统一维护在 [docs/DEPLOY.md](DEPLOY.md)。

## 速查

- **Docker 预构建多架构镜像**：`ghcr.io/judgementbutcher/subpulse:latest`（`linux/amd64`、`linux/arm64`），启动命令：`docker compose -f docker/compose.prebuilt.yml up -d`（首次初始化令牌见 `docker compose -f docker/compose.prebuilt.yml logs subpulse`）。
- **Docker 升级**：`docker compose -f docker/compose.prebuilt.yml pull && docker compose -f docker/compose.prebuilt.yml up -d`。
- **Cloudflare Workers + D1**：执行 `npm run deploy`，首次部署后执行 `npx wrangler secret put SETUP_TOKEN`。如需推送后自动重新部署，可在 Cloudflare Dashboard 将 Worker 绑定到 `judgementbutcher/SubPulse` 仓库的 `main` 分支（Workers Builds）。
- **版本发布与 Android APK**：https://github.com/judgementbutcher/SubPulse/releases
