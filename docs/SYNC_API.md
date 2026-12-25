# SubPulse App Sync API v1 Specification

> Status: **Finalized (M2)** — Contract for SubPulse Android Client (M3) and self-hosted backends (Cloudflare Workers D1 & Docker SQLite).
> Implementation: [shared/sync-check.ts](../shared/sync-check.ts), [worker/sync.ts](../worker/sync.ts), [worker/sync-ops.ts](../worker/sync-ops.ts), [worker/sync-store.ts](../worker/sync-store.ts).

---

## 1. Endpoints & Authentication

| Method                    | Path                     | Auth                                                         | Purpose                                                                                                                                      |
| :------------------------ | :----------------------- | :----------------------------------------------------------- | :------------------------------------------------------------------------------------------------------------------------------------------- |
| `GET`                     | `/api/sync/v1/hello`     | Optional Bearer Sync Token                                   | Protocol version (`1`), supported op versions (`ops`), server capabilities. When authenticated, also returns `ledgerId` and entity `counts`. |
| `POST`                    | `/api/sync/v1/sync`      | Required Bearer Sync Token (`Authorization: Bearer <token>`) | Device registration, atomic mutation push (exact-once by monotonic `mid`), and cursor-based incremental pull (`cookie` + `generation`).      |
| `GET` / `POST` / `DELETE` | `/api/sync/tokens[/:id]` | Web Session Cookie                                           | Manage per-device sync tokens (stored hashed in `sync_tokens`).                                                                              |

- Sync endpoints **only** accept dedicated Sync Tokens (not Web cookies or `DEV_BYPASS_AUTH`).
- Both Cloudflare Workers (D1) and Docker (Node `node:sqlite`) expose the exact same routes and SQL schema.

---

## 2. Synchronized Entities & Key Space

| Key Pattern       | Value Type                                          | Notes                                                                                                                                                                                       |
| :---------------- | :-------------------------------------------------- | :------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `sub/<id>`        | `Subscription` JSON (or `null` tombstone on delete) | Includes all M2 fields: `cycle` (`d90`/`d180`/`y3`/`y5`/`y10`/custom), `intro`, `datacenter`, `manageUrl`, `planToDrop`, `remindSchedule`, `renewal`, `nextDue`, `payments`, `phases`, etc. |
| `method/<id>`     | `PaymentMethod` JSON (or `null` tombstone)          | Cards, wallets, balances, top-ups.                                                                                                                                                          |
| `kv/settings`     | Projected `Settings` JSON                           | Whitelisted synced settings only (see §3). Server-private fields (notification channel credentials, auth, prefs) remain local to the server.                                                |
| `kv/people`       | `Person[]` JSON                                     | Shared-plan member roster.                                                                                                                                                                  |
| `fx/<YYYY-MM-DD>` | `{ rates, source }`                                 | Historical daily FX rates.                                                                                                                                                                  |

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

## 5. Offline-First & Quick-Renewal Workflow (Android M3)

1. **Bootstrap**: Call `POST /api/sync/v1/sync` with `{ protocol: 1, installId, register: true }` to bind `ledgerId`, `drEpoch`, and initial `cookie`, then paginate `objects` until `hasMore === false`.
2. **Offline Edits**: Queue mutations locally in Room with monotonically increasing `mid` (`1, 2, 3...`).
   - Quick-confirm manual renewal / keep-alive from notification or widget: enqueue `change_plan@1` with `args: { subscription, action: "renew", at: "YYYY-MM-DD", renew: { price, currency, anchor: "due", renewal: "manual" } }` and all 13 `PLAN_KEYS` frozen in `expect`; for auto-renew subscriptions, enqueue `record_payment@1`.
   - Toggle `planToDrop` or update `remindSchedule` / `datacenter`: enqueue `patch@1` with `{ from, to }` guard.
3. **Reconnect Push & Pull**: Send queued `mutations` with `ackedMid` and current `cookie`.
   - Server executes mutations atomically with optimistic CAS retry; already-applied `mid`s are skipped idempotently.
   - Rejected mutations return in `rejections[]` (`target_deleted`, `field_changed`, `expect_failed`, `id_conflict`, `invalid`) without rolling back other valid mutations.
   - Apply returned `objects` (and handle `generation` change / `drEpoch` rotation by full re-pull) to converge local Room DB with server state.
