package dev.subpulse.app.data.sync

import android.os.Build
import dev.subpulse.app.data.local.KvEntity
import dev.subpulse.app.data.local.MethodEntity
import dev.subpulse.app.data.local.OutboxEntity
import dev.subpulse.app.data.local.SecureStore
import dev.subpulse.app.data.local.SubPulseDao
import dev.subpulse.app.data.local.SubscriptionEntity
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncCookieDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed class SyncResult {
    data class Success(val updatedCount: Int, val rejectedCount: Int) : SyncResult()
    data class Error(val message: String) : SyncResult()
}

/**
 * Offline-first single source of truth repository backed by Room (SQLite)
 * and synchronized via SubPulse App Sync API v1.
 */
class SubPulseRepository(
    private val dao: SubPulseDao,
    private val secureStore: SecureStore,
) {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    val subscriptionsFlow: Flow<List<SubscriptionDto>> =
        dao.observeSubscriptions().map { rows ->
            rows.mapNotNull { runCatching { json.decodeFromString<SubscriptionDto>(it.json) }.getOrNull() }
        }

    val methodsFlow: Flow<List<PaymentMethodDto>> =
        dao.observeMethods().map { rows ->
            rows.mapNotNull { runCatching { json.decodeFromString<PaymentMethodDto>(it.json) }.getOrNull() }
        }

    val settingsFlow: Flow<SyncedSettingsDto> =
        dao.observeKv(KV_SETTINGS).map { raw ->
            raw?.let { runCatching { json.decodeFromString<SyncedSettingsDto>(it) }.getOrNull() } ?: SyncedSettingsDto()
        }

    val fxFlow: Flow<FxTableDto> =
        dao.observeKv(KV_FX).map { raw ->
            raw?.let { runCatching { json.decodeFromString<FxTableDto>(it) }.getOrNull() } ?: FxTableDto()
        }

    val outboxFlow: Flow<List<OutboxEntity>> = dao.observeOutbox()

    suspend fun getAllSubscriptions(): List<SubscriptionDto> =
        dao.getAllSubscriptions().mapNotNull { runCatching { json.decodeFromString<SubscriptionDto>(it.json) }.getOrNull() }

    suspend fun getAllMethods(): List<PaymentMethodDto> =
        dao.getAllMethods().mapNotNull { runCatching { json.decodeFromString<PaymentMethodDto>(it.json) }.getOrNull() }

    suspend fun getSettings(): SyncedSettingsDto =
        dao.getKv(KV_SETTINGS)?.let { runCatching { json.decodeFromString<SyncedSettingsDto>(it) }.getOrNull() } ?: SyncedSettingsDto()

    suspend fun getFx(): FxTableDto =
        dao.getKv(KV_FX)?.let { runCatching { json.decodeFromString<FxTableDto>(it) }.getOrNull() } ?: FxTableDto()

    suspend fun getSubscriptionById(id: String): SubscriptionDto? =
        dao.getSubscription(id)?.let { runCatching { json.decodeFromString<SubscriptionDto>(it.json) }.getOrNull() }

    /** Redeem a one-time QR pairing code (`subpulse://connect?server=...&code=...`). */
    suspend fun pair(serverUrl: String, code: String, deviceName: String = defaultDeviceName()): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = serverUrl.trim().trimEnd('/')
                val reqBody = json.encodeToString(PairRedeemRequest(code = code.trim(), name = deviceName))
                val req = Request.Builder()
                    .url("$base/api/sync/v1/pair/redeem")
                    .post(reqBody.toRequestBody(jsonMedia))
                    .build()
                http.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("Pairing failed (${resp.code}): $text")
                    }
                    val parsed = json.decodeFromString<PairRedeemResponse>(text)
                    secureStore.serverUrl = base
                    secureStore.syncToken = parsed.token
                    secureStore.clearSyncState()
                }
            }
        }

    /** Connect manually with an explicit Sync Token issued in Web Settings. */
    fun connectWithToken(serverUrl: String, token: String) {
        secureStore.serverUrl = serverUrl.trim().trimEnd('/')
        secureStore.syncToken = token.trim()
        secureStore.clearSyncState()
    }

    suspend fun disconnect() {
        secureStore.disconnect()
    }

    /**
     * Save a new subscription locally (instant offline feedback) and enqueue
     * `create_subscription@1` for the next sync.
     */
    suspend fun addSubscriptionOffline(sub: SubscriptionDto) {
        dao.upsertSubscription(sub.toEntity())
        val op = buildJsonObject {
            put("name", "create_subscription@1")
            put("at", buildJsonObject { put("date", BillingEngine.formatDate(LocalDate.now())) })
            put("args", buildJsonObject {
                put("id", sub.id)
                put("name", sub.name)
                put("category", sub.category)
                put("price", sub.price)
                put("currency", sub.currency)
                put("cycle", buildJsonObject {
                    put("unit", sub.cycle.unit)
                    put("every", sub.cycle.every)
                })
                put("start", sub.start)
                if (sub.renewal == "manual") put("renewal", "manual")
                sub.nextDue?.let { put("next_due", it) }
                sub.datacenter?.takeIf { it.isNotBlank() }?.let { put("datacenter", it) }
                sub.manageUrl?.takeIf { it.isNotBlank() }?.let { put("manage_url", it) }
                if (sub.planToDrop == true) put("plan_to_drop", true)
                sub.remindSchedule?.let { list ->
                    put("remind_schedule", buildJsonArray { list.forEach { add(JsonPrimitive(it)) } })
                }
                sub.intro?.let { intro ->
                    put("intro", buildJsonObject {
                        put("price", intro.price)
                        put("until", intro.until)
                    })
                }
                sub.notes?.takeIf { it.isNotBlank() }?.let { put("notes", it) }
                put("force", true)
            })
        }
        enqueueOp(op)
    }

    /** Toggle M2 `planToDrop` flag offline via guarded `patch@1`. */
    suspend fun togglePlanToDropOffline(subId: String, nextValue: Boolean) {
        val current = getSubscriptionById(subId) ?: return
        val fromVal = current.planToDrop ?: false
        val updated = current.copy(planToDrop = if (nextValue) true else null)
        dao.upsertSubscription(updated.toEntity())
        val op = buildJsonObject {
            put("name", "patch@1")
            put("target", "sub/$subId")
            put("at", buildJsonObject { put("date", BillingEngine.formatDate(LocalDate.now())) })
            put("fields", buildJsonObject {
                put("planToDrop", buildJsonObject {
                    put("from", if (fromVal) JsonPrimitive(true) else JsonNull)
                    put("to", if (nextValue) JsonPrimitive(true) else JsonNull)
                })
            })
        }
        enqueueOp(op)
    }

    /**
     * Quick-confirm renewal from notification action or Detail screen.
     * - For manual-renewal / keep-alive plans: enqueues `change_plan@1` (`action="renew"`)
     *   with all `PLAN_KEYS` frozen from the raw stored JSON so the backend atomically
     *   records the payment and extends `nextDue`.
     * - For auto-renew plans: enqueues `record_payment@1`.
     */
    suspend fun markRenewedOffline(subId: String, today: LocalDate = LocalDate.now()): SubscriptionDto? {
        val row = dao.getSubscription(subId) ?: return null
        val rawObj = runCatching { json.parseToJsonElement(row.json).jsonObject }.getOrNull() ?: return null
        val current = runCatching { json.decodeFromString<SubscriptionDto>(row.json) }.getOrNull() ?: return null
        val todayStr = BillingEngine.formatDate(today)
        val payDate = BillingEngine.nextDueDate(current, today) ?: today
        val payAmount = BillingEngine.priceAt(current, payDate)
        val newPayments = (current.payments ?: emptyList()) + PaymentDto(date = todayStr, amount = payAmount)

        val updated = if (current.renewal == "manual" && current.cycle.unit != "lifetime") {
            val planKeys = listOf(
                "price", "currency", "cycle", "billing", "start", "end",
                "stop", "status", "priceHistory", "phases", "methodId", "region", "planned",
            )
            val renewOp = buildJsonObject {
                put("name", "change_plan@1")
                put("target", "sub/$subId")
                put("at", buildJsonObject { put("date", todayStr) })
                put("expect", buildJsonObject {
                    for (k in planKeys) {
                        put(k, rawObj[k] ?: JsonNull)
                    }
                })
                put("args", buildJsonObject {
                    put("subscription", subId)
                    put("action", "renew")
                    put("at", todayStr)
                    put("renew", buildJsonObject {
                        put("price", payAmount)
                        put("currency", current.currency)
                        put("anchor", "due")
                        put("renewal", "manual")
                    })
                })
            }
            enqueueOp(renewOp)
            val baseDue = BillingEngine.parseDate(current.nextDue) ?: today
            val nextDue = BillingEngine.formatDate(BillingEngine.nthCharge(baseDue, current.cycle, 1))
            current.copy(payments = newPayments, nextDue = nextDue, updatedAt = todayStr)
        } else {
            val payOp = buildJsonObject {
                put("name", "record_payment@1")
                put("target", "sub/$subId")
                put("at", buildJsonObject { put("date", todayStr) })
                put("args", buildJsonObject {
                    put("subscription", subId)
                    put("date", todayStr)
                    put("amount", payAmount)
                })
            }
            enqueueOp(payOp)
            current.copy(payments = newPayments, updatedAt = todayStr)
        }
        dao.upsertSubscription(updated.toEntity())
        return updated
    }

    suspend fun deleteSubscriptionOffline(subId: String) {
        dao.deleteSubscription(subId)
        val op = buildJsonObject {
            put("name", "delete@1")
            put("target", "sub/$subId")
            put("at", buildJsonObject { put("date", BillingEngine.formatDate(LocalDate.now())) })
        }
        enqueueOp(op)
    }

    private suspend fun enqueueOp(op: JsonObject) {
        val mid = secureStore.allocateMid()
        dao.insertOutbox(OutboxEntity(mid = mid, opJson = op.toString(), createdAtMs = System.currentTimeMillis()))
    }

    /** Full bidirectional sync (push queued offline mutations + paginated pull). */
    suspend fun syncNow(): SyncResult = withContext(Dispatchers.IO) {
        val base = secureStore.serverUrl ?: return@withContext SyncResult.Error("Not paired")
        val token = secureStore.syncToken ?: return@withContext SyncResult.Error("Missing sync token")

        runCatching {
            // Register once if ledgerId is not yet bound.
            if (secureStore.ledgerId == null) {
                val reg = postSync(
                    base, token,
                    SyncRequestDto(
                        reqId = UUID.randomUUID().toString(),
                        installId = secureStore.installId,
                        register = true,
                    ),
                )
                secureStore.ledgerId = reg.ledgerId
                secureStore.drEpoch = reg.drEpoch
                reg.cookie?.let {
                    secureStore.cookieGen = it.gen
                    secureStore.cookieSeq = it.seq
                }
                applyResponsePage(reg)
            }

            var updated = 0
            var rejected = 0
            var loopGuard = 0
            while (loopGuard < 20) {
                loopGuard++
                val pending = dao.pendingOutbox(300)
                val mutations = pending.mapNotNull { row ->
                    runCatching { SyncMutationDto(mid = row.mid, op = json.parseToJsonElement(row.opJson).jsonObject) }.getOrNull()
                }
                val cookie = secureStore.cookieGen?.let { SyncCookieDto(gen = it, seq = secureStore.cookieSeq) }
                val resp = postSync(
                    base, token,
                    SyncRequestDto(
                        reqId = UUID.randomUUID().toString(),
                        installId = secureStore.installId,
                        ledgerId = secureStore.ledgerId,
                        drEpoch = secureStore.drEpoch,
                        cookie = cookie,
                        ackedMid = secureStore.ackedMid,
                        mutations = mutations,
                    ),
                )

                if (resp.ledgerMismatch) {
                    secureStore.clearSyncState()
                    return@runCatching SyncResult.Error("Server ledger changed. Please re-sync.")
                }
                if (resp.gone != null) {
                    secureStore.clearSyncState()
                    return@runCatching SyncResult.Error("Device registration expired. Please re-pair.")
                }

                resp.ledgerId?.let { secureStore.ledgerId = it }
                resp.drEpoch?.let { secureStore.drEpoch = it }

                for (rej in resp.rejections) {
                    dao.markOutboxRejected(rej.mid, rej.code, rej.detail)
                    rejected++
                }
                if (resp.lastMutationId > secureStore.ackedMid) {
                    secureStore.ackedMid = resp.lastMutationId
                    dao.deleteAckedOutbox(resp.lastMutationId)
                }

                updated += applyResponsePage(resp)
                resp.cookie?.let {
                    secureStore.cookieGen = it.gen
                    secureStore.cookieSeq = it.seq
                }
                if (!resp.more) break
            }

            secureStore.lastSyncedAtMs = System.currentTimeMillis()
            SyncResult.Success(updatedCount = updated, rejectedCount = rejected)
        }.getOrElse { err ->
            SyncResult.Error(err.message ?: "Sync failed")
        }
    }

    private suspend fun applyResponsePage(resp: SyncResponseDto): Int {
        var count = 0
        if (resp.full) {
            dao.clearSubscriptions()
            dao.clearMethods()
        }
        resp.fx?.let { fx ->
            dao.putKv(KvEntity(KV_FX, json.encodeToString(fx)))
        }
        for (pair in resp.objects) {
            if (pair.size < 2) continue
            val key = pair[0].jsonPrimitive.content
            val doc = pair[1]
            val slash = key.indexOf('/')
            if (slash <= 0) continue
            val kind = key.substring(0, slash)
            val id = key.substring(slash + 1)
            when (kind) {
                "sub" -> {
                    if (doc is JsonNull) dao.deleteSubscription(id)
                    else {
                        val dto = json.decodeFromJsonElement(SubscriptionDto.serializer(), doc)
                        dao.upsertSubscription(dto.toEntity())
                        count++
                    }
                }
                "method" -> {
                    if (doc is JsonNull) dao.deleteMethod(id)
                    else {
                        val dto = json.decodeFromJsonElement(PaymentMethodDto.serializer(), doc)
                        dao.upsertMethod(dto.toEntity())
                        count++
                    }
                }
                "kv" -> {
                    if (id == "settings") {
                        if (doc is JsonNull) dao.deleteKv(KV_SETTINGS)
                        else dao.putKv(KvEntity(KV_SETTINGS, doc.toString()))
                    }
                }
            }
        }
        return count
    }

    private fun postSync(base: String, token: String, reqDto: SyncRequestDto): SyncResponseDto {
        val body = json.encodeToString(reqDto).toRequestBody(jsonMedia)
        val req = Request.Builder()
            .url("$base/api/sync/v1/sync")
            .header("Authorization", "Bearer $token")
            .post(body)
            .build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Sync HTTP ${resp.code}: $text")
            }
            return json.decodeFromString(text)
        }
    }

    private fun SubscriptionDto.toEntity() = SubscriptionEntity(
        id = id,
        name = name,
        category = category,
        price = price,
        currency = currency,
        cycleUnit = cycle.unit,
        cycleEvery = cycle.every,
        start = start,
        status = status,
        datacenter = datacenter,
        planToDrop = planToDrop == true,
        manageUrl = manageUrl,
        json = json.encodeToString(this),
        updatedAt = updatedAt ?: BillingEngine.formatDate(LocalDate.now()),
    )

    private fun PaymentMethodDto.toEntity() = MethodEntity(
        id = id,
        name = name,
        kind = kind,
        currency = currency,
        balance = balance,
        balanceExpires = balanceExpires,
        json = json.encodeToString(this),
    )

    private fun defaultDeviceName(): String =
        "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".take(40)

    companion object {
        const val KV_SETTINGS = "settings"
        const val KV_FX = "fx"
    }
}
