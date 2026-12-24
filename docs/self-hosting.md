# SubPulse Self-Hosting Guide

[← README](../README.md) · [简体中文](self-hosting.zh-CN.md) · [Deploy & Migration Guide](DEPLOY.md)

The full deployment, migration, and Android pairing guide for SubPulse lives in [docs/DEPLOY.md](DEPLOY.md).

## Quick Summary

- **Docker (prebuilt multi-arch image)**: `ghcr.io/judgementbutcher/subpulse:latest` (`linux/amd64`, `linux/arm64`). Run `docker compose -f docker/compose.prebuilt.yml up -d` and check `docker compose -f docker/compose.prebuilt.yml logs subpulse` for the initial `SETUP_TOKEN`.
- **Docker (upgrade)**: `docker compose -f docker/compose.prebuilt.yml pull && docker compose -f docker/compose.prebuilt.yml up -d`.
- **Cloudflare Workers + D1**: run `npm run deploy`, then `npx wrangler secret put SETUP_TOKEN` on first install. Connect the repository `judgementbutcher/SubPulse` to Cloudflare Workers Builds to redeploy automatically on pushes to `main`.
- **Releases & Android APK**: https://github.com/judgementbutcher/SubPulse/releases
