# SubPulse 自托管部署与双端迁移指南

SubPulse 支持 **Cloudflare Workers + D1** 与 **Docker + 本地 SQLite** 两种完全同构的后端部署形态，并可无缝配合原生 Android 客户端（`dev.subpulse.app`）使用。

---

## 方式一：Cloudflare Workers + D1 部署

1. **安装依赖与登录 Wrangler**：
   ```bash
   npm ci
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

## CF Workers ↔ Docker 账本迁移

两套部署使用完全同构的 SQLite Schema 与统一 JSON 备份格式（`subpulse-backup` v4，同时兼容上游 `calends-backup`）：

1. 在源实例打开 **「设置 → 数据 → 导出完整备份」**，下载 `.json` 备份文件。
   - 备份包含：全部订阅（含多年付/保活周期、两段价、机房、`planToDrop`、多节点提醒）、钱包/支付方式、拼车成员名册、分类、通知渠道设置、当前与历史汇率。
   - 不包含：登录会话、同步令牌（出于安全考虑，新实例需重新生成/扫码配对）。
2. 登录目标实例，如有旧数据先导出备份，打开 **「设置 → 数据 → 从备份恢复」**，选择该 `.json` 文件并确认覆盖。
3. 核对订阅、钱包、成员数量、历史付款、当前余额、时区与下次提醒。订阅、钱包和名册整体替换，历史汇率按日期合并，同日以备份为准。旧实例可在核对完成后再停用，避免两套定时提醒长期并行。
4. 登录凭据、设备同步令牌、对话、AI 配置、自动备份目的地和提醒发送记录不随账本迁移。按需重新配置，并在目标实例重新配对手机。

> **迁移前先同步手机**。有未处理修改时，先在原账本完成同步。备份可能包含通知渠道密钥与私人日历令牌，请勿通过公开链接传递。用 WebDAV 或 S3 自动备份时另存解密口令。重复 ID 或损坏的名册会导致恢复被拒绝，请保留原文件并重新导出。

---

## Android 客户端构建与配对

1. 在 [Releases](https://github.com/judgementbutcher/SubPulse/releases) 下载正式签名 APK。构建和发布说明见[维护指南](RELEASE.md)。
2. Web 设置中生成一次性配对码，5 分钟内扫码。手机解锁后核对目标地址并确认。手机上的 localhost 指向手机自身，建议通过手机可访问的 HTTPS 域名打开 Web 生成配对码。
3. 检查手机和 Web 中的账本记录。按需开启通知、精确闹钟及后台运行权限。设备遗失或弃用时，在 Web 撤销相应令牌。

## 反向代理

仅供本机代理访问时，将 Compose 的端口映射改为 `127.0.0.1:8787:8787`，并在代理终止 TLS。设置 `SITE_URL` 为实际访问地址，保留原始 Host，正确转发协议和客户端地址。启用子路径时应同时核对构建与运行时的 `BASE_PATH`。助手流式响应和实时变更通知需要关闭代理缓冲。

## 迁移前检查离线设备

先在各设备同步原账本，并在 Android「设备同步」核对拒绝原因。若无法联网，可在解绑前后导出待处理修改，保存在受信任的位置。该文件只供人工比对，请另行制作完整服务端备份。迁移后先核对原账本标识和已入账记录，避免重复补录。
