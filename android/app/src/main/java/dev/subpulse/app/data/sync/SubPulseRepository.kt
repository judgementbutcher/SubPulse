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
import kotlinx.serialization.json.JsonElement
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

    /** Redeem a one-time QR pairing code (`subpulse://connect?server=...&code=...`) or manual code. */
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
                        error("配对失败 (${resp.code}): $text")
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
                put("create_category", true)
                put("price", sub.price)
                put("currency", sub.currency)
                put("cycle", buildJsonObject {
                    put("unit", sub.cycle.unit)
                    put("every", sub.cycle.every)
                })
                put("start", sub.start)
                if (sub.renewal == "manual") put("renewal", "manual")
                sub.nextDue?.let { put("next_due", it) }
                sub.methodId?.takeIf { it.isNotBlank() }?.let { put("method", it) }
                sub.region?.takeIf { it.isNotBlank() }?.let { put("region", it) }
                sub.datacenter?.takeIf { it.isNotBlank() }?.let { put("datacenter", it) }
                sub.manageUrl?.takeIf { it.isNotBlank() }?.let { put("manage_url", it) }
                sub.url?.takeIf { it.isNotBlank() }?.let { put("url", it) }
                sub.account?.takeIf { it.isNotBlank() }?.let { put("account", it) }
                if (sub.tags.isNotEmpty()) {
                    put("tags", buildJsonArray { sub.tags.forEach { add(JsonPrimitive(it)) } })
                }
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

    /**
     * Edit an existing subscription offline with guarded sync ops (`update_subscription@1`
     * + `change_price@1` if price changed).
     */
    suspend fun updateSubscriptionOffline(previous: SubscriptionDto, updated: SubscriptionDto) {
        val todayStr = BillingEngine.formatDate(LocalDate.now())
        val rawObj = dao.getSubscription(previous.id)
            ?.let { runCatching { json.parseToJsonElement(it.json).jsonObject }.getOrNull() }
        val stamped = updated.copy(updatedAt = todayStr)
        dao.upsertSubscription(stamped.toEntity())

        val setMap = linkedMapOf<String, JsonElement>()
        val expectMap = linkedMapOf<String, JsonElement>()
        fun rawField(key: String): JsonElement = rawObj?.get(key) ?: JsonNull

        if (previous.name != updated.name) {
            setMap["name"] = JsonPrimitive(updated.name)
            expectMap["name"] = rawField("name")
        }
        if (previous.category != updated.category) {
            setMap["category"] = JsonPrimitive(updated.category)
            expectMap["category"] = rawField("category")
        }
        if (previous.renewal != updated.renewal) {
            setMap["renewal"] = updated.renewal?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["renewal"] = rawField("renewal")
        }
        if (previous.nextDue != updated.nextDue) {
            setMap["next_due"] = updated.nextDue?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["nextDue"] = rawField("nextDue")
        }
        if (previous.methodId != updated.methodId) {
            setMap["method"] = updated.methodId?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["methodId"] = rawField("methodId")
        }
        if (previous.region != updated.region) {
            setMap["region"] = JsonPrimitive(updated.region.orEmpty())
            expectMap["region"] = rawField("region")
        }
        if (previous.datacenter != updated.datacenter) {
            setMap["datacenter"] = JsonPrimitive(updated.datacenter.orEmpty())
            expectMap["datacenter"] = rawField("datacenter")
        }
        if (previous.manageUrl != updated.manageUrl) {
            setMap["manage_url"] = JsonPrimitive(updated.manageUrl.orEmpty())
            expectMap["manageUrl"] = rawField("manageUrl")
        }
        if (previous.account != updated.account) {
            setMap["account"] = JsonPrimitive(updated.account.orEmpty())
            expectMap["account"] = rawField("account")
        }
        if (previous.notes != updated.notes) {
            setMap["notes"] = JsonPrimitive(updated.notes.orEmpty())
            expectMap["notes"] = rawField("notes")
        }
        if ((previous.planToDrop == true) != (updated.planToDrop == true)) {
            setMap["plan_to_drop"] = JsonPrimitive(updated.planToDrop == true)
            expectMap["planToDrop"] = rawField("planToDrop")
        }
        if (previous.remindSchedule != updated.remindSchedule) {
            setMap["remind_schedule"] = updated.remindSchedule?.let { list ->
                buildJsonArray { list.forEach { add(JsonPrimitive(it)) } }
            } ?: JsonNull
            expectMap["remindSchedule"] = rawField("remindSchedule")
        }
        if (previous.intro != updated.intro) {
            setMap["intro"] = updated.intro?.let { intro ->
                buildJsonObject {
                    put("price", intro.price)
                    put("until", intro.until)
                }
            } ?: JsonNull
            expectMap["intro"] = rawField("intro")
        }

        if (setMap.isNotEmpty()) {
            val op = buildJsonObject {
                put("name", "update_subscription@1")
                put("target", "sub/${previous.id}")
                put("at", buildJsonObject { put("date", todayStr) })
                put("expect", JsonObject(expectMap))
                put("args", buildJsonObject {
                    put("subscription", previous.id)
                    put("create_category", true)
                    put("set", JsonObject(setMap))
                })
            }
            enqueueOp(op)
        }

        if (previous.price != updated.price || previous.currency != updated.currency || previous.cycle != updated.cycle) {
            val planKeys = listOf(
                "price", "currency", "cycle", "billing", "start", "end",
                "stop", "status", "priceHistory", "phases", "methodId", "region", "planned",
            )
            if (previous.currency == updated.currency && previous.cycle == updated.cycle) {
                val priceOp = buildJsonObject {
                    put("name", "change_price@1")
                    put("target", "sub/${previous.id}")
                    put("at", buildJsonObject { put("date", todayStr) })
                    put("expect", buildJsonObject {
                        put("price", rawField("price"))
                        put("priceHistory", rawField("priceHistory"))
                        put("phases", rawField("phases"))
                    })
                    put("args", buildJsonObject {
                        put("subscription", previous.id)
                        put("price", updated.price)
                        put("effective", todayStr)
                    })
                }
                enqueueOp(priceOp)
            } else {
                val planOp = buildJsonObject {
                    put("name", "change_plan@1")
                    put("target", "sub/${previous.id}")
                    put("at", buildJsonObject { put("date", todayStr) })
                    put("expect", buildJsonObject {
                        for (k in planKeys) put(k, rawField(k))
                    })
                    put("args", buildJsonObject {
                        put("subscription", previous.id)
                        put("action", "switch")
                        put("at", todayStr)
                        put("plan", buildJsonObject {
                            put("price", updated.price)
                            put("currency", updated.currency)
                            put("cycle", buildJsonObject {
                                put("unit", updated.cycle.unit)
                                put("every", updated.cycle.every)
                            })
                        })
                    })
                }
                enqueueOp(planOp)
            }
        }
    }

    /** Change status offline (`pause`, `reactivate`, `cancel`, `terminate`) via `set_status@1`. */
    suspend fun setSubscriptionStatusOffline(subId: String, action: String) {
        val current = getSubscriptionById(subId) ?: return
        val todayStr = BillingEngine.formatDate(LocalDate.now())
        val nextStatus = when (action) {
            "pause" -> "paused"
            "cancel" -> "cancelled"
            "terminate" -> "terminated"
            "reactivate" -> "active"
            else -> current.status
        }
        val updated = current.copy(
            status = nextStatus,
            pausedAt = if (action == "pause") todayStr else if (action == "reactivate") null else current.pausedAt,
            end = if (action == "cancel" || action == "terminate") todayStr else if (action == "reactivate") null else current.end,
            updatedAt = todayStr,
        )
        dao.upsertSubscription(updated.toEntity())
        val op = buildJsonObject {
            put("name", "set_status@1")
            put("target", "sub/$subId")
            put("at", buildJsonObject { put("date", todayStr) })
            put("expect", buildJsonObject { put("status", JsonPrimitive(current.status)) })
            put("args", buildJsonObject {
                put("subscription", subId)
                put("action", action)
                if (action != "reactivate") put("at", todayStr)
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

    /** Create or update a payment method / wallet offline via `update_payment_method@1`. */
    suspend fun saveMethodOffline(previous: PaymentMethodDto?, updated: PaymentMethodDto) {
        val todayStr = BillingEngine.formatDate(LocalDate.now())
        val finalMethod = if (updated.balance != null && updated.balanceAsOf.isNullOrBlank()) {
            updated.copy(balanceAsOf = todayStr)
        } else updated
        dao.upsertMethod(finalMethod.toEntity())

        if (previous == null) {
            val setObj = buildJsonObject {
                put("name", finalMethod.name)
                put("kind", finalMethod.kind)
                put("currency", finalMethod.currency)
                finalMethod.balance?.let {
                    put("balance", it)
                    put("balanceAsOf", finalMethod.balanceAsOf ?: todayStr)
                }
                finalMethod.balanceExpires?.takeIf { it.isNotBlank() }?.let { put("balanceExpires", it) }
                finalMethod.last4?.takeIf { it.isNotBlank() }?.let { put("last4", it) }
                finalMethod.color?.takeIf { it.isNotBlank() }?.let { put("color", it) }
                finalMethod.region?.takeIf { it.isNotBlank() }?.let { put("region", it) }
                finalMethod.notes?.takeIf { it.isNotBlank() }?.let { put("notes", it) }
                finalMethod.phone?.takeIf { it.isNotBlank() }?.let { put("phone", it) }
            }
            enqueueOp(
                buildJsonObject {
                    put("name", "update_payment_method@1")
                    put("at", buildJsonObject { put("date", todayStr) })
                    put("args", buildJsonObject {
                        put("action", "create")
                        put("id", finalMethod.id)
                        put("set", setObj)
                    })
                },
            )
        } else {
            val rawObj = dao.getAllMethods().find { it.id == previous.id }
                ?.let { runCatching { json.parseToJsonElement(it.json).jsonObject }.getOrNull() }
            val setMap = linkedMapOf<String, JsonElement>()
            val expectMap = linkedMapOf<String, JsonElement>()
            fun oldOf(k: String, fallback: JsonElement): JsonElement = rawObj?.get(k) ?: fallback
            if (previous.name != finalMethod.name) {
                setMap["name"] = JsonPrimitive(finalMethod.name)
                expectMap["name"] = oldOf("name", JsonPrimitive(previous.name))
            }
            if (previous.kind != finalMethod.kind) {
                setMap["kind"] = JsonPrimitive(finalMethod.kind)
                expectMap["kind"] = oldOf("kind", JsonPrimitive(previous.kind))
            }
            if (previous.currency != finalMethod.currency) {
                setMap["currency"] = JsonPrimitive(finalMethod.currency)
                expectMap["currency"] = oldOf("currency", JsonPrimitive(previous.currency))
            }
            if (previous.balance != finalMethod.balance) {
                setMap["balance"] = finalMethod.balance?.let { JsonPrimitive(it) } ?: JsonNull
                if (finalMethod.balance != null) setMap["balanceAsOf"] = JsonPrimitive(todayStr)
                expectMap["balance"] = previous.balance?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["balanceAsOf"] = previous.balanceAsOf?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (previous.balanceExpires != finalMethod.balanceExpires) {
                setMap["balanceExpires"] = finalMethod.balanceExpires?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["balanceExpires"] = previous.balanceExpires?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (previous.last4 != finalMethod.last4) {
                setMap["last4"] = finalMethod.last4?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["last4"] = previous.last4?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (previous.notes != finalMethod.notes) {
                setMap["notes"] = finalMethod.notes?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["notes"] = previous.notes?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (setMap.isNotEmpty()) {
                enqueueOp(
                    buildJsonObject {
                        put("name", "update_payment_method@1")
                        put("target", "method/${previous.id}")
                        put("at", buildJsonObject { put("date", todayStr) })
                        put("expect", JsonObject(expectMap))
                        put("args", buildJsonObject {
                            put("action", "update")
                            put("method", previous.id)
                            put("set", JsonObject(setMap))
                        })
                    },
                )
            }
        }
    }

    suspend fun deleteMethodOffline(methodId: String) {
        dao.deleteMethod(methodId)
        val todayStr = BillingEngine.formatDate(LocalDate.now())
        enqueueOp(
            buildJsonObject {
                put("name", "update_payment_method@1")
                put("target", "method/$methodId")
                put("at", buildJsonObject { put("date", todayStr) })
                put("args", buildJsonObject {
                    put("action", "delete")
                    put("method", methodId)
                })
            },
        )
    }

    /** Patch synced business settings offline (baseCurrency, remindDays, remindSchedule, notifyHour, weekStart, gainColor, signedAmounts). */
    suspend fun updateSettingsOffline(transform: (SyncedSettingsDto) -> SyncedSettingsDto) {
        val prevRaw = dao.getKv(KV_SETTINGS)?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
        val prev = getSettings()
        val next = transform(prev)
        dao.putKv(KvEntity(KV_SETTINGS, json.encodeToString(next)))

        val setMap = linkedMapOf<String, JsonElement>()
        val expectMap = linkedMapOf<String, JsonElement>()
        fun oldOf(k: String, fallback: JsonElement): JsonElement = prevRaw?.get(k) ?: fallback

        if (prev.baseCurrency != next.baseCurrency) {
            setMap["baseCurrency"] = JsonPrimitive(next.baseCurrency)
            expectMap["baseCurrency"] = oldOf("baseCurrency", JsonPrimitive(prev.baseCurrency))
        }
        if (prev.signedAmounts != next.signedAmounts) {
            setMap["signedAmounts"] = JsonPrimitive(next.signedAmounts)
            expectMap["signedAmounts"] = oldOf("signedAmounts", JsonPrimitive(prev.signedAmounts))
        }
        if (prev.gainColor != next.gainColor) {
            setMap["gainColor"] = JsonPrimitive(next.gainColor)
            expectMap["gainColor"] = oldOf("gainColor", JsonPrimitive(prev.gainColor))
        }
        if (prev.weekStart != next.weekStart) {
            setMap["weekStart"] = JsonPrimitive(next.weekStart)
            expectMap["weekStart"] = oldOf("weekStart", JsonPrimitive(prev.weekStart))
        }
        if (prev.remindDays != next.remindDays) {
            setMap["remindDays"] = JsonPrimitive(next.remindDays)
            expectMap["remindDays"] = oldOf("remindDays", JsonPrimitive(prev.remindDays))
        }
        if (prev.remindSchedule != next.remindSchedule) {
            setMap["remindSchedule"] = next.remindSchedule?.let { list ->
                buildJsonArray { list.forEach { add(JsonPrimitive(it)) } }
            } ?: JsonNull
            expectMap["remindSchedule"] = prevRaw?.get("remindSchedule") ?: JsonNull
        }
        if (prev.notifyHour != next.notifyHour) {
            setMap["notifyHour"] = JsonPrimitive(next.notifyHour)
            expectMap["notifyHour"] = oldOf("notifyHour", JsonPrimitive(prev.notifyHour))
        }

        if (setMap.isNotEmpty() && secureStore.isPaired) {
            enqueueOp(
                buildJsonObject {
                    put("name", "update_settings@1")
                    put("target", "kv/settings")
                    put("at", buildJsonObject { put("date", BillingEngine.formatDate(LocalDate.now())) })
                    put("expect", JsonObject(expectMap))
                    put("args", buildJsonObject {
                        put("set", JsonObject(setMap))
                    })
                },
            )
        }
    }

    private suspend fun enqueueOp(op: JsonObject) {
        val mid = secureStore.allocateMid()
        dao.insertOutbox(OutboxEntity(mid = mid, opJson = op.toString(), createdAtMs = System.currentTimeMillis()))
    }

    /** Full bidirectional sync (push queued offline mutations + paginated pull). */
    suspend fun syncNow(): SyncResult = withContext(Dispatchers.IO) {
        val base = secureStore.serverUrl ?: return@withContext SyncResult.Error("尚未配对服务器")
        val token = secureStore.syncToken ?: return@withContext SyncResult.Error("缺少同步令牌")

        runCatching {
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
                    return@runCatching SyncResult.Error("服务器账本已变更，请重新同步。")
                }
                if (resp.gone != null) {
                    secureStore.clearSyncState()
                    return@runCatching SyncResult.Error("设备注册已过期，请重新配对。")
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
            SyncResult.Error(err.message ?: "同步失败")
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
                error("同步失败 HTTP ${resp.code}: $text")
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
