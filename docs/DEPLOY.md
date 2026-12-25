# SubPulse 自托管部署与双端迁移指南

SubPulse 支持 **Cloudflare Workers + D1** 与 **Docker + 本地 SQLite** 两种完全同构的后端部署形态，并可无缝配合原生 Android 客户端（`dev.subpulse.app`）使用。

---

## 方式一：Cloudflare Workers + D1 部署（推荐，零服务器成本）

1. **安装依赖与登录 Wrangler**：
   ```bash
   npm install
   npx wrangler login
   ```
2. **首次部署与自动建库**：
   `wrangler.jsonc` 已配置 `subpulse` D1 绑定与每 15 分钟一次的提醒 Cron（`*/15 * * * *`）：
   ```bash
   npm run deploy
   ```
3. **设置初始化密码令牌**（仅首次）：
   ```bash
   npx wrangler secret put SETUP_TOKEN
   ```
   打开部署后的 Workers 域名，输入 `SETUP_TOKEN` 完成管理员密码设置。
4. **（可选）邮件提醒**：
   在 `wrangler.jsonc` 中取消注释 `send_email` 与 `vars.MAIL_FROM`，绑定 Cloudflare Email Sending 验证过的发件域名后重新执行 `npm run deploy`。
   其他渠道（Telegram / Bark / ntfy / 飞书 / 钉钉 / 企业微信 / Discord / Slack / Server酱 / Webhook）可直接在 Web **「设置 → 通知渠道」** 中配置。

---

## 方式二：Docker + SQLite 自托管部署

### 使用源码构建（`docker/docker-compose.yml`）

```bash
cd docker
docker compose up -d --build
# 查看首次初始化令牌
docker compose logs subpulse
```

浏览器访问 `http://localhost:8787` 完成初始化。

### 关键环境变量

| 变量                                                  | 说明                                       | 默认值                     |
| :---------------------------------------------------- | :----------------------------------------- | :------------------------- |
| `PORT`                                                | 监听端口                                   | `8787`                     |
| `DATA_DIR`                                            | SQLite 数据库挂载目录                      | `/data`                    |
| `SITE_URL`                                            | 外部访问地址（用于提醒链接与 `.ics` 订阅） | 自动推断                   |
| `TZ`                                                  | 容器时区                                   | `UTC`                      |
| `NODE_OPTIONS`                                        | 内存上限控制                               | `--max-old-space-size=192` |
| `SMTP_HOST` / `SMTP_PORT` / `SMTP_USER` / `SMTP_PASS` | （可选）自托管邮件发送                     | 未启用                     |

- 健康检查端点：`GET /healthz`（返回 HTTP `200`，不进入 Worker）。
- 内存占用：默认限制 `mem_limit: 512m`，常驻约 100–150 MB。

---

## CF Workers ↔ Docker 100% 无损迁移

两套部署使用完全同构的 SQLite Schema 与统一 JSON 备份格式（`subpulse-backup` v4，同时兼容上游 `calends-backup`）：

1. 在源实例打开 **「设置 → 数据 → 导出完整备份」**，下载 `.json` 备份文件。
   - 备份包含：全部订阅（含多年付/保活周期、两段价、机房、`planToDrop`、多节点提醒）、钱包/支付方式、拼车成员名册、分类、通知渠道设置、当前与历史汇率。
   - 不包含：登录会话、同步令牌（出于安全考虑，新实例需重新生成/扫码配对）。
2. 在目标实例完成初始化登录，打开 **「设置 → 数据 → 从备份恢复」**，选择该 `.json` 文件并确认覆盖。
3. （可选）如果启用了 Android 同步，在目标实例重新扫码配对手机客户端即可完成数据切换。

---

## Android 客户端构建与配对

1. **下载或构建 APK**：
   - 推送至 `main` 的 `android/` 变更会自动触发 [`.github/workflows/android.yml`](../.github/workflows/android.yml)，生成经 R8 压缩的 Release APK（约 **3.4 MB**）。
   - 推送版本标签（如 `git tag v0.1.0 && git push origin v0.1.0`）会自动触发 [`.github/workflows/release.yml`](../.github/workflows/release.yml)，同时发布 multi-arch Docker 镜像（GHCR）与 Android APK 到 GitHub Release。
   - 若需签名 APK，在仓库 Secrets 中配置：
     `ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`。
2. **扫码配对**：
   - 在 Web **「设置 → 设备连接」** 点击生成配对二维码（`subpulse://connect?server=...&code=...`，5 分钟有效、单次兑换）。
   - 在 Android **「设置 → 扫码配对」** 扫码（或直接点击手机浏览器上的「在 App 中打开」按钮）即可完成绑定与首次全量同步。
3. **防漏提醒权限建议**：
   - 在 Android **「设置 → 本地精确提醒与保活」** 中授予 **精确闹钟权限** 并将 SubPulse 加入 **电池优化白名单**，确保国产 ROM 下 `AlarmManager` 定时提醒与开机自启恢复稳定触发。
