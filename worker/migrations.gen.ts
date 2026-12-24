// 由 scripts/migrations.mjs 生成，请勿手改
export const MIGRATIONS: Array<{ name: string; statements: string[] }> = [
  {
    "name": "0001_init.sql",
    "statements": [
      "-- 单用户账本：订阅与支付方式以 JSON 文档存储，便于前端模型演进\r\nCREATE TABLE subscriptions (\r\n  id TEXT PRIMARY KEY,\r\n  data TEXT NOT NULL,\r\n  updated_at TEXT NOT NULL DEFAULT (datetime('now'))\r\n)",
      "CREATE TABLE methods (\r\n  id TEXT PRIMARY KEY,\r\n  data TEXT NOT NULL,\r\n  updated_at TEXT NOT NULL DEFAULT (datetime('now'))\r\n)",
      "-- settings / fx 等单值\r\nCREATE TABLE kv (\r\n  key TEXT PRIMARY KEY,\r\n  value TEXT NOT NULL,\r\n  updated_at TEXT NOT NULL DEFAULT (datetime('now'))\r\n)",
      "CREATE TABLE sessions (\r\n  token_hash TEXT PRIMARY KEY,\r\n  expires_at INTEGER NOT NULL,\r\n  created_at TEXT NOT NULL DEFAULT (datetime('now')),\r\n  user_agent TEXT\r\n)",
      "-- 先占位后发信，dedupe_key 保证同一提醒只发一次\r\nCREATE TABLE notify_log (\r\n  dedupe_key TEXT PRIMARY KEY,\r\n  kind TEXT NOT NULL,\r\n  subject TEXT NOT NULL,\r\n  status TEXT NOT NULL,\r\n  error TEXT,\r\n  sent_at TEXT NOT NULL DEFAULT (datetime('now'))\r\n)",
      "CREATE TABLE login_attempts (\r\n  ip TEXT PRIMARY KEY,\r\n  fails INTEGER NOT NULL,\r\n  window_start INTEGER NOT NULL\r\n)"
    ]
  },
  {
    "name": "0002_fx_daily.sql",
    "statements": [
      "-- 历史汇率：每个扣款日一行，USD 为基准（rates JSON 中 1 USD = x 外币）\r\nCREATE TABLE fx_daily (\r\n  date TEXT PRIMARY KEY,\r\n  rates TEXT NOT NULL,\r\n  source TEXT NOT NULL,\r\n  fetched_at TEXT NOT NULL DEFAULT (datetime('now'))\r\n);\r\n"
    ]
  },
  {
    "name": "0003_auth.sql",
    "statements": [
      "-- 登录：Passkey 凭据与一次性挑战（密码哈希存在 kv 的 auth 键里）\r\nCREATE TABLE passkeys (\r\n  id TEXT PRIMARY KEY,\r\n  public_key TEXT NOT NULL,\r\n  counter INTEGER NOT NULL DEFAULT 0,\r\n  transports TEXT,\r\n  name TEXT NOT NULL,\r\n  created_at TEXT NOT NULL DEFAULT (datetime('now')),\r\n  last_used_at TEXT\r\n)",
      "CREATE TABLE auth_challenges (\r\n  id TEXT PRIMARY KEY,\r\n  challenge TEXT NOT NULL,\r\n  kind TEXT NOT NULL,\r\n  expires_at INTEGER NOT NULL\r\n)"
    ]
  },
  {
    "name": "0004_session_devices.sql",
    "statements": [
      "-- 登录设备：记录来源，供设置页列出并单独移出\r\nALTER TABLE sessions ADD COLUMN ip TEXT",
      "ALTER TABLE sessions ADD COLUMN location TEXT",
      "ALTER TABLE sessions ADD COLUMN method TEXT",
      "ALTER TABLE sessions ADD COLUMN last_seen_at INTEGER"
    ]
  },
  {
    "name": "0005_chats.sql",
    "statements": [
      "-- AI 助手的聊天记录：一行一个对话，data 存 { createdAt, turns, history }（图片不存，只留占位）\r\nCREATE TABLE IF NOT EXISTS chats (\r\n  id TEXT PRIMARY KEY,\r\n  data TEXT NOT NULL,\r\n  updated_at TEXT NOT NULL DEFAULT (datetime('now'))\r\n);\r\n"
    ]
  },
  {
    "name": "0006_notify_retry.sql",
    "statements": [
      "-- 保留失败提醒快照；首次发送后最多在之后整点补发三次。\r\nALTER TABLE notify_log ADD COLUMN digest TEXT",
      "ALTER TABLE notify_log ADD COLUMN attempts INTEGER NOT NULL DEFAULT 1",
      "ALTER TABLE notify_log ADD COLUMN retry_at INTEGER",
      "CREATE INDEX notify_retry ON notify_log(status, retry_at)"
    ]
  },
  {
    "name": "0007_state_rev.sql",
    "statements": [
      "-- One ledger revision, shared by Cloudflare D1 and Docker SQLite.\r\nINSERT INTO kv (key, value) VALUES ('rev', '0') ON CONFLICT(key) DO NOTHING",
      "-- Triggers run inside the writer's transaction, including direct SQL and batch writes.\r\n-- The kv allow-list excludes rev, even when recursive_triggers is enabled.\r\nCREATE TRIGGER rev_subscriptions_insert AFTER INSERT ON subscriptions\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_subscriptions_update AFTER UPDATE ON subscriptions\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_subscriptions_delete AFTER DELETE ON subscriptions\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_methods_insert AFTER INSERT ON methods\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_methods_update AFTER UPDATE ON methods\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_methods_delete AFTER DELETE ON methods\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_fx_daily_insert AFTER INSERT ON fx_daily\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_fx_daily_update AFTER UPDATE ON fx_daily\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_fx_daily_delete AFTER DELETE ON fx_daily\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_kv_insert AFTER INSERT ON kv\r\nWHEN NEW.key IN ('settings', 'people', 'prefs', 'fx')\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_kv_update AFTER UPDATE ON kv\r\nWHEN NEW.key IN ('settings', 'people', 'prefs', 'fx') OR OLD.key IN ('settings', 'people', 'prefs', 'fx')\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_kv_delete AFTER DELETE ON kv\r\nWHEN OLD.key IN ('settings', 'people', 'prefs', 'fx')\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND"
    ]
  },
  {
    "name": "0008_session_name.sql",
    "statements": [
      "-- Owner-chosen device name; NULL falls back to the browser and OS parsed from user_agent.\r\nALTER TABLE sessions ADD COLUMN name TEXT"
    ]
  },
  {
    "name": "0009_files.sql",
    "statements": [
      "-- File center metadata. Content lives in object storage (R2 on Cloudflare, the data directory in Docker), keyed by sha256.\r\n-- A file is softly linked to a subscription by (sub_id, kind, date); sub_id NULL means unlinked.\r\nCREATE TABLE files (\r\n  id TEXT PRIMARY KEY,\r\n  sha256 TEXT NOT NULL,\r\n  name TEXT NOT NULL,\r\n  mime TEXT NOT NULL,\r\n  size INTEGER NOT NULL,\r\n  sub_id TEXT,\r\n  kind TEXT,\r\n  date TEXT,\r\n  -- JSON snapshot {name, kind, date} written when the linked subscription is deleted.\r\n  orphan TEXT,\r\n  thumb INTEGER NOT NULL DEFAULT 0,\r\n  created_at TEXT NOT NULL\r\n)",
      "CREATE INDEX files_sub ON files (sub_id)",
      "CREATE INDEX files_sha ON files (sha256)",
      "CREATE TRIGGER rev_files_insert AFTER INSERT ON files\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_files_update AFTER UPDATE ON files\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND",
      "CREATE TRIGGER rev_files_delete AFTER DELETE ON files\r\nBEGIN\r\n  UPDATE kv SET value = CAST(value AS INTEGER) + 1 WHERE key = 'rev';\r\nEND"
    ]
  },
  {
    "name": "0009_sync.sql",
    "statements": [
      "-- App sync (protocol v1, docs/sync-api.md). Tables live beside the ledger but are not part of it:\r\n-- backup restore and replace import only rotate sync_meta.generation, never touch clients or rejections.\r\n-- Sync starts dormant: this migration only creates tables. The change-tracking triggers and the backfill of sync_objects\r\n-- are installed when sync is enabled (first sync token, or the hosting layer's enableSync), see worker/sync-mode.ts.\r\n-- Self-hosted users without the App only get these empty tables.\r\nCREATE TABLE sync_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)",
      "-- Random generation: a counter would collide with values clients saw before a physical rollback.\r\nINSERT INTO sync_meta (key, value) VALUES ('generation', lower(hex(randomblob(8)))) ON CONFLICT(key) DO NOTHING",
      "-- Stable ledger identity, never changes.\r\nINSERT INTO sync_meta (key, value) VALUES ('ledgerId', lower(hex(randomblob(16)))) ON CONFLICT(key) DO NOTHING",
      "-- Disaster-recovery epoch, changes only in the physical rollback procedure.\r\nINSERT INTO sync_meta (key, value) VALUES ('drEpoch', lower(hex(randomblob(8)))) ON CONFLICT(key) DO NOTHING",
      "CREATE TABLE sync_head (seq INTEGER NOT NULL)",
      "CREATE TABLE sync_objects (\r\n  kind TEXT NOT NULL,\r\n  id TEXT NOT NULL,\r\n  seq INTEGER NOT NULL,\r\n  deleted INTEGER NOT NULL DEFAULT 0,\r\n  PRIMARY KEY (kind, id)\r\n) WITHOUT ROWID",
      "CREATE INDEX sync_objects_seq ON sync_objects (seq)",
      "-- One row per installation; rows are never deleted. gone = 1 only comes from the disaster-recovery procedure.\r\nCREATE TABLE sync_clients (\r\n  install_id TEXT PRIMARY KEY,\r\n  last_mutation_id INTEGER NOT NULL DEFAULT 0,\r\n  last_seen TEXT NOT NULL,\r\n  gone INTEGER NOT NULL DEFAULT 0\r\n) WITHOUT ROWID",
      "-- Kept for good; resent to the installation while mutation_id > ackedMid.\r\nCREATE TABLE sync_rejections (\r\n  install_id TEXT NOT NULL,\r\n  mutation_id INTEGER NOT NULL,\r\n  code TEXT NOT NULL,\r\n  detail TEXT NOT NULL,\r\n  PRIMARY KEY (install_id, mutation_id)\r\n) WITHOUT ROWID",
      "-- Commit guard for D1 / Docker batches: a false check aborts the whole batch.\r\nCREATE TABLE sync_cas (ok INTEGER NOT NULL CHECK (ok = 1))",
      "INSERT INTO sync_head (seq) VALUES (0)"
    ]
  },
  {
    "name": "0010_file_pages.sql",
    "statements": [
      "-- Store PDF page count so multi-page documents can render stacked previews without re-reading the file.\r\nALTER TABLE files ADD COLUMN pages INTEGER;\r\n"
    ]
  },
  {
    "name": "0010_sync_tokens.sql",
    "statements": [
      "-- App 同步令牌：每个令牌一行，签发与吊销是单行 INSERT / DELETE，不再读改写整张列表（并发签发不会恢复刚吊销的令牌）。\r\n-- 只存 SHA-256；明文只在签发时返回一次。\r\nCREATE TABLE sync_tokens (\r\n  id TEXT PRIMARY KEY,\r\n  name TEXT NOT NULL,\r\n  hash TEXT NOT NULL UNIQUE,\r\n  prefix TEXT NOT NULL,\r\n  created_at TEXT NOT NULL,\r\n  last_used_at TEXT\r\n)",
      "-- 迁入此前存放在 kv 的令牌（若有），随后删除旧键\r\nINSERT OR IGNORE INTO sync_tokens (id, name, hash, prefix, created_at, last_used_at)\r\nSELECT json_extract(t.value, '$.id'), json_extract(t.value, '$.name'), json_extract(t.value, '$.hash'), json_extract(t.value, '$.prefix'),\r\n  json_extract(t.value, '$.createdAt'),\r\n  (SELECT json_extract(u.value, '$.' || json_quote(json_extract(t.value, '$.id'))) FROM kv u WHERE u.key = 'syncTokenUse')\r\nFROM kv k, json_each(k.value) t\r\nWHERE k.key = 'syncTokens' AND json_valid(k.value)",
      "DELETE FROM kv WHERE key IN ('syncTokens', 'syncTokenUse')"
    ]
  },
  {
    "name": "0011_file_receipts.sql",
    "statements": [
      "-- Link collection receipt attachments directly to a shared-plan member receipt or proxy receipt id.\r\nALTER TABLE files ADD COLUMN receipt_id TEXT",
      "CREATE INDEX files_receipt ON files (sub_id, receipt_id)"
    ]
  },
  {
    "name": "0011_sync_owner.sql",
    "statements": [
      "-- 安装归属（官方托管）：首次写入安装行的已验证主体（设备／令牌家族）。自部署单用户不填，保持 NULL，行为不变。\r\nALTER TABLE sync_clients ADD COLUMN owner TEXT;\r\n"
    ]
  },
  {
    "name": "0012_oauth.sql",
    "statements": [
      "-- OAuth 2.1（MCP 远程授权与原生客户端授权）：动态注册客户端、一次性授权码、授权令牌与注册限流\r\nCREATE TABLE oauth_clients (\r\n  id TEXT PRIMARY KEY,\r\n  name TEXT NOT NULL,\r\n  uri TEXT NOT NULL DEFAULT '',\r\n  logo_uri TEXT NOT NULL DEFAULT '',\r\n  redirect_uris TEXT NOT NULL,\r\n  kind TEXT NOT NULL DEFAULT 'dcr',\r\n  created_at INTEGER NOT NULL,\r\n  last_used_at INTEGER\r\n)",
      "CREATE TABLE oauth_codes (\r\n  code_hash TEXT PRIMARY KEY,\r\n  client_id TEXT NOT NULL,\r\n  client_name TEXT NOT NULL,\r\n  client_uri TEXT NOT NULL DEFAULT '',\r\n  redirect_uri TEXT NOT NULL,\r\n  code_challenge TEXT NOT NULL,\r\n  scope TEXT NOT NULL,\r\n  resource TEXT NOT NULL,\r\n  expires_at INTEGER NOT NULL\r\n)",
      "CREATE TABLE oauth_grants (\r\n  id TEXT PRIMARY KEY,\r\n  client_id TEXT NOT NULL,\r\n  client_name TEXT NOT NULL,\r\n  client_uri TEXT NOT NULL DEFAULT '',\r\n  redirect_uri TEXT NOT NULL,\r\n  scope TEXT NOT NULL,\r\n  resource TEXT NOT NULL,\r\n  access_hash TEXT NOT NULL UNIQUE,\r\n  access_expires_at INTEGER NOT NULL,\r\n  refresh_hash TEXT NOT NULL UNIQUE,\r\n  refresh_expires_at INTEGER NOT NULL,\r\n  created_at TEXT NOT NULL,\r\n  last_used_at TEXT\r\n)",
      "CREATE TABLE oauth_rate_limits (\r\n  ip TEXT PRIMARY KEY,\r\n  hits INTEGER NOT NULL,\r\n  window_start INTEGER NOT NULL\r\n)",
      "CREATE INDEX idx_oauth_codes_exp ON oauth_codes (expires_at)",
      "CREATE INDEX idx_oauth_grants_refresh ON oauth_grants (refresh_expires_at)",
      "CREATE INDEX idx_oauth_clients_kind ON oauth_clients (kind, created_at)"
    ]
  },
  {
    "name": "0012_write_cas.sql",
    "statements": [
      "-- 网页、MCP 读改写守卫（worker/write-guard.ts）的提交核对表：首条 INSERT 核对账本序号未变，否则 CHECK 失败、整批回滚。\r\n-- 与同步的 sync_cas 分开：写守卫是通用并发修复（多标签页、MCP 互相覆盖），不依赖 App 同步是否启用。\r\nCREATE TABLE write_cas (ok INTEGER NOT NULL CHECK (ok = 1));\r\n"
    ]
  },
  {
    "name": "0013_sync_mode.sql",
    "statements": [
      "-- App 同步改为默认休眠（worker/sync-mode.ts）：sync_meta.mode = off | tokens | hosted。\r\n-- 新库的 0009 只建表；此前按旧版 0009 装过触发器的库在这里定状态：\r\n-- 已有同步令牌或已有安装记录（自部署在用，或官方托管已连接过设备）→ tokens，触发器与 sync_objects 原样保留；\r\n-- 否则 → off，迁移之后 reconcileSync 卸掉触发器、清空对象表。托管外层随后调用 enableSync 置为 hosted。\r\nINSERT INTO sync_meta (key, value)\r\nSELECT 'mode', CASE WHEN EXISTS (SELECT 1 FROM sync_tokens) OR EXISTS (SELECT 1 FROM sync_clients) THEN 'tokens' ELSE 'off' END\r\nWHERE 1\r\nON CONFLICT(key) DO NOTHING;\r\n"
    ]
  },
  {
    "name": "0014_sync_pair.sql",
    "statements": [
      "-- 扫码连接 App 的一次性配对码（docs/sync-api.md「扫码配对」）：\r\n-- 至多一个码（id 固定为 1，新码覆盖旧码），只存 SHA-256，5 分钟过期，只能兑换一次。\r\n-- 兑换后保留这一行并记下换出的令牌（token_id、token_name），网页凭配对码查询结果，直到生成下一个码\r\nCREATE TABLE sync_pair (\r\n  id INTEGER PRIMARY KEY CHECK (id = 1),\r\n  hash TEXT NOT NULL,\r\n  expires_at INTEGER NOT NULL,\r\n  token_id TEXT,\r\n  token_name TEXT\r\n);\r\n"
    ]
  },
  {
    "name": "0015_file_receipt_group.sql",
    "statements": [
      "-- 打包收款「一图多绑」：同一次上传挂到多笔收款的几条 files 行共享一个 receipt_group，重复凭证提示把它们算作同一个逻辑凭证。\r\n-- 只加一列，不加索引（查询按 sha256 找行）与触发器；旧版不认识这一列时照常读写（新列缺省为 NULL）。\r\nALTER TABLE files ADD COLUMN receipt_group TEXT;\r\n"
    ]
  }
];
