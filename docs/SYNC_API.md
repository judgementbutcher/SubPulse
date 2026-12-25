# SubPulse App Sync API v1 Specification

> Current SubPulse contract for Android, Workers/D1 and Docker/SQLite.
> Implementation: [shared/sync-check.ts](../shared/sync-check.ts), [worker/sync.ts](../worker/sync.ts), [worker/sync-ops.ts](../worker/sync-ops.ts), [worker/sync-store.ts](../worker/sync-store.ts).

---

## 1. Endpoints & Authentication

| Method                    | Path                                         | Auth                                                         | Purpose                                                                                                                                      |
| :------------------------ | :------------------------------------------- | :----------------------------------------------------------- | :------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET`                     | `/api/sync/v1/hello`                         | Optional Bearer Sync Token                                   | Protocol version (`1`), supported op versions (`ops`), server capabilities. When authenticated, also returns `ledgerId` and entity `counts`. |
| `POST`                    | `/api/sync/v1/sync`                          | Required Bearer Sync Token (`Authorization: Bearer <token>`) | Device registration, atomic mutation push (exact-once by monotonic `mid`), and cursor-based incremental pull (`cookie` + `generation`).      |
| `GET` / `POST` / `DELETE` | `/api/sync/tokens[/:id]`                     | Web Session Cookie                                           | Manage per-device sync tokens (stored hashed in `sync_tokens`).                                                                              |
| POST                      | `/api/sync/pair` and `/api/sync/pair/status` | Web session                                                  | Create a single-use code valid for five minutes, or poll the pairing status.                                                                 |
| POST                      | `/api/sync/v1/pair/redeem`                   | One-time code                                                | Exchange the code for a device token.                                                                                                        |

The sync POST requires a dedicated device token. A Web session alone cannot authorize a device. Authenticated clients also use the assistant and image routes in [the API router](../worker/index.ts).

Workers (D1) and Docker (Node `node:sqlite`) use the same core routes and SQL schema. Only Docker advertises the optional live SSE route.

---

## 2. Synchronized Entities & Key Space

| Key Pattern       | Value Type                                          | Notes                                                                                                                                                                                                |
| :---------------- | :-------------------------------------------------- | :--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `sub/<id>`        | `Subscription` JSON (or `null` tombstone on delete) | Includes all M2 fields: `cycle` (for example `{ "unit": "day", "every": 90 }`), `intro`, `datacenter`, `manageUrl`, `planToDrop`, `remindSchedule`, `renewal`, `nextDue`, `payments`, `phases`, etc. |
| `method/<id>`     | `PaymentMethod` JSON (or `null` tombstone)          | Cards, wallets, balances, top-ups.                                                                                                                                                                   |
| `kv/settings`     | Projected `Settings` JSON                           | Whitelisted synced settings only (see §3). Server-private fields (notification channel credentials, auth, prefs) remain local to the server.                                                         |
| `kv/people`       | `Person[]` JSON                                     | Shared-plan member roster.                                                                                                                                                                           |
| `fx/<YYYY-MM-DD>` | `{ rates, source }`                                 | Historical daily FX rates.                                                                                                                                                                           |

---

## 3. Synced Settings Whitelist (`SYNC_SETTINGS`)

`baseCurrency`, `collectCurrency`, `defaultMethodId`, `categories`, `signedAmounts`, `gainColor`, `weekStart`, `timezone`, `remindDays`, `remindSchedule`, `notifyHour`, `monthlyDigest`, `displayName`, `avatar`.

---

## 4. Supported Operations (`hello.ops`)

All operations use `@1` suffix (`protocol: 1`). Maximum `300` mutations per `POST /api/sync/v1/sync`.

### Generic Operations

- `noop@1`: Connectivity / cursor heartbeat.
- `patch@1`: Optimistic field-level patch with `{ from, to }` per field on `sub/<id>` or `method/<id>`.
  - `sub` patchable fields: `name`, `icon`, `url`, `manageUrl`, `category`, `tags`, `methodId`, `region`, `remindDays`, `remindSchedule`, `datacenter`, `planToDrop`, `account`, `notes`, `expires`, `trialEnd`, `chargeLeadDays`, `cancelLeadDays`.
  - Nullable on `sub`: `icon`, `url`, `manageUrl`, `datacenter`, `planToDrop`, `methodId`, `region`, `remindDays`, `remindSchedule`, `account`, `notes`, `expires`, `trialEnd`, `chargeLeadDays`, `cancelLeadDays`.
- `create@1`: Create full entity by target key (`sub/<id>`, `method/<id>`).
- `delete@1`: Delete `sub/<id>` or `method/<id>` (optional `into` migration target or `clear: true`).
- `replace@1`: Full-document replacement guarded by SHA-256 `expect: { hash }` of `canonicalJson(doc)`.
- `fx_fill@1`: Fill missing historical FX rates for a date (server wins on same date).
- `import_ledger@1`: Whole-ledger replacement from device copy (rotates `generation`).

### Domain Intents (`SYNC_INTENTS`)

- Subscriptions: `create_subscription@1`, `update_subscription@1`, `change_price@1`, `change_plan@1`, `set_status@1`, `delete_subscription@1`
- Payments & Transfers: `record_payment@1`, `delete_payment@1`, `record_transfer@1`
- Meters: `set_meters@1`, `add_readings@1`
- Shared Plans & Roster: `set_share@1`, `save_share_member@1`, `remove_share_member@1`, `record_receivable@1`, `save_person@1`
- Methods, Categories & Settings: `update_payment_method@1`, `save_category@1`, `update_settings@1`

### M2 Subscription Field Mapping (`create_subscription@1` / `update_subscription@1`)

| Document Field   | Tool Arg / `set` Key | Type                                                                                      |
| :--------------- | :------------------- | :---------------------------------------------------------------------------------------- |
| `datacenter`     | `datacenter`         | `string` (empty clears)                                                                   |
| `manageUrl`      | `manage_url`         | `string` (empty clears)                                                                   |
| `planToDrop`     | `plan_to_drop`       | `boolean` (`false` clears)                                                                |
| `remindSchedule` | `remind_schedule`    | `number[] \| null` (`0..365`, max 8, descending; `[]` disables; `null` restores fallback) |

---

## 5. Android synchronization

1. Register with `protocol: 1`, a unique `reqId`, a stable `installId` and `register: true`. Registration carries no mutations. Keep `ledgerId` and `drEpoch`. If edits are pending, keep the local rows until the first push returns a valid page.
2. Commit the local edit and its ordered mutations together. IDs start at one and stay consecutive for the installation. Manual renewal uses `change_plan@1` with the due date as anchor. Automatic renewal records a payment.
3. Send the current cookie, acknowledged mutation ID and up to 300 pending mutations. The server skips processed IDs. A business rejection advances the ID and appears in `rejections`. A gap returns `expected` and stops that batch.
4. Check request identity, ledger, epoch and progress. The first page or a new generation sets `full: true`. Commit the page, rejections and acknowledged outbox changes together before advancing the cursor. Continue until `more` is false and the queue is empty. The transaction boundary is one page.
5. On `ledgerMismatch` or `gone`, keep pending work for reconciliation. Do not blindly replay it on a new ledger or installation. The app can register again automatically after expiration when no edits are pending.

See [Android repository](../android/app/src/main/java/dev/subpulse/app/data/sync/SubPulseRepository.kt) and [server state machine](../worker/sync.ts).

## Android offline review export

The local JSON file uses format `subpulse-offline-changes`, version 1. It contains `exportedAt`, optional `currentLedgerId` (last known sync target) and `changes`. Each row includes `mid`, `status`, `createdAt`, `op` and optional `rejectCode` / `rejectDetail`. Archived rejections can predate the current ledger. The export omits connection credentials but contains sensitive operation data. Use it for manual review only. Exporting leaves acknowledgments and queue state unchanged. Sync v1 has no import endpoint for this file.
