package dev.subpulse.app.data.sync

import android.os.Build
import dev.subpulse.app.data.local.KvEntity
import dev.subpulse.app.data.local.MethodEntity
import dev.subpulse.app.data.local.OutboxEntity
import dev.subpulse.app.data.local.SecureStore
import androidx.room.withTransaction
import dev.subpulse.app.data.local.SubPulseDatabase
import dev.subpulse.app.data.local.SubscriptionEntity
import dev.subpulse.app.data.model.FxHistoryMap
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.PersonDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncCookieDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.data.model.TopUpDto
import dev.subpulse.app.domain.BillingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDate
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

private class SyncHttpFailure(val status: Int) : java.io.IOException()

private fun Throwable.syncFailure(action: String): SyncResult.Error {
    val hint = when (this) {
        is SyncHttpFailure -> if (status == 401 || status == 403) "认证失败，请检查设备授权" else "HTTP $status"
        is javax.net.ssl.SSLException -> "请检查服务器证书"
        is java.io.IOException -> "请检查网络和服务器地址"
        else -> "请检查账本数据并重试"
    }
    return SyncResult.Error("$action 失败（$hint）")
}

sealed class SyncResult {
    data class Success(val updatedCount: Int, val rejectedCount: Int) : SyncResult()
    data class Error(val message: String) : SyncResult()
}

/**
 * Offline-first single source of truth repository backed by Room (SQLite)
 * and synchronized via SubPulse App Sync API v1 (subs, methods, settings, people, fx & fxHistory).
 */
class SubPulseRepository(
    private val database: SubPulseDatabase,
    private val secureStore: SecureStore,
) {
    private val syncMutex = Mutex()
    private val dao = database.dao()

    // Serialize with pulls. A failed multi-op edit must roll back both the row and all its mids.
    private suspend fun <T> edit(block: suspend () -> T): T =
        syncMutex.withLock { database.withTransaction(block) }

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val fxHistorySerializer = MapSerializer(
        String.serializer(),
        MapSerializer(String.serializer(), Double.serializer()),
    )
    private val peopleSerializer = ListSerializer(PersonDto.serializer())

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

    val fxHistoryFlow: Flow<FxHistoryMap> =
        dao.observeKvSize(KV_FX_HISTORY).map { withContext(Dispatchers.Default) { getFxHistory() } }

    val peopleFlow: Flow<List<PersonDto>> =
        dao.observeKv(KV_PEOPLE).map { raw ->
            raw?.let { runCatching { json.decodeFromString(peopleSerializer, it) }.getOrNull() } ?: emptyList()
        }

    val outboxFlow: Flow<List<OutboxEntity>> = dao.observeOutbox()

    suspend fun exportOfflineChangesJson(): String = withContext(Dispatchers.IO) {
        val (ledger, rows) = database.withTransaction {
            (dao.getKv("sync_ledger") ?: secureStore.ledgerId) to dao.allOutbox()
        }
        check(rows.isNotEmpty()) { "没有待导出修改" }
        val changes = rows.map { item ->
            buildJsonObject {
                put("mid", item.mid)
                put("status", item.status)
                put("createdAt", Instant.ofEpochMilli(item.createdAtMs).toString())
                put("op", json.parseToJsonElement(item.opJson))
                item.rejectCode?.let { put("rejectCode", it) }
                item.rejectDetail?.let { put("rejectDetail", it) }
            }
        }
        buildJsonObject {
            put("format", "subpulse-offline-changes")
            put("version", 1)
            put("exportedAt", Instant.now().toString())
            ledger?.let { put("currentLedgerId", it) }
            put("changes", buildJsonArray { changes.forEach(::add) })
        }.toString()
    }

    suspend fun getAllSubscriptions(): List<SubscriptionDto> =
        dao.getAllSubscriptions().mapNotNull { runCatching { json.decodeFromString<SubscriptionDto>(it.json) }.getOrNull() }

    suspend fun getAllMethods(): List<PaymentMethodDto> =
        dao.getAllMethods().mapNotNull { runCatching { json.decodeFromString<PaymentMethodDto>(it.json) }.getOrNull() }

    suspend fun getSettings(): SyncedSettingsDto =
        dao.getKv(KV_SETTINGS)?.let { runCatching { json.decodeFromString<SyncedSettingsDto>(it) }.getOrNull() } ?: SyncedSettingsDto()

    suspend fun getFx(): FxTableDto =
        dao.getKv(KV_FX)?.let { runCatching { json.decodeFromString<FxTableDto>(it) }.getOrNull() } ?: FxTableDto()

    suspend fun getFxHistory(): FxHistoryMap =
        dao.readHistory(KV_FX_HISTORY)?.let { runCatching { json.decodeFromString(fxHistorySerializer, it) }.getOrNull() } ?: emptyMap()

    suspend fun getPeople(): List<PersonDto> =
        dao.getKv(KV_PEOPLE)?.let { runCatching { json.decodeFromString(peopleSerializer, it) }.getOrNull() } ?: emptyList()

    suspend fun getSubscriptionById(id: String): SubscriptionDto? =
        dao.getSubscription(id)?.let { runCatching { json.decodeFromString<SubscriptionDto>(it.json) }.getOrNull() }

    suspend fun getKvRaw(key: String): String? = dao.readHistory(key)

    suspend fun putKvRaw(key: String, value: String) = dao.putKv(KvEntity(key, value))

    suspend fun deleteKvRaw(key: String) = dao.deleteKv(key)

    /** Redeem a one-time QR pairing code (`subpulse://connect?server=...&code=...`) or manual code. */
    suspend fun pair(serverUrl: String, code: String, deviceName: String = defaultDeviceName()): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                check(!secureStore.isPaired)
                val base = requireNotNull(PairingParser.serverBase(serverUrl))
                val reqBody = json.encodeToString(PairRedeemRequest(code = code.trim(), name = deviceName))
                val req = Request.Builder()
                    .url("$base/api/sync/v1/pair/redeem")
                    .post(reqBody.toRequestBody(jsonMedia))
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("配对失败")
                    val text = resp.body?.string().orEmpty()
                    val parsed = json.decodeFromString<PairRedeemResponse>(text)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    secureStore.bind(base, parsed.token)
                }
            }
        }

    /** Probe `/api/sync/v1/hello` to check assistant availability and server runtime. */
    suspend fun fetchHello(): HelloResponseDto? = withContext(Dispatchers.IO) {
        val base = secureStore.serverUrl ?: return@withContext null
        val token = secureStore.syncToken ?: return@withContext null
        runCatching {
            val req = Request.Builder()
                .url("$base/api/sync/v1/hello")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string().orEmpty()
                val hello = json.decodeFromString<HelloResponseDto>(body)
                hello.assistant?.let { a ->
                    secureStore.assistantConfigured = a.configured
                    secureStore.assistantModel = a.model
                }
                hello
            }
        }.getOrNull()
    }

    /** Connect manually with an explicit Sync Token issued in Web Settings. */
    fun connectWithToken(serverUrl: String, token: String) {
        secureStore.bind(requireNotNull(PairingParser.serverBase(serverUrl)), token.trim())
    }

    suspend fun disconnect() {
        syncMutex.withLock {
            if (dao.getKv("sync_ledger") == null) secureStore.ledgerId?.let { ledger ->
                database.withTransaction {
                    dao.putKv(KvEntity("sync_ledger", ledger))
                    dao.putKv(KvEntity("sync_ack", secureStore.ackedMid.toString()))
                }
            }
            secureStore.disconnect()
        }
    }

    /**
     * Save a new subscription locally (instant offline feedback) and enqueue
     * `create_subscription@1` (plus optional `set_status@1` if initially paused) for the next sync.
     */
    suspend fun addSubscriptionOffline(sub: SubscriptionDto): Unit = edit {
        val today = BillingEngine.todayIn(getSettings().timezone)
        val todayStr = BillingEngine.formatDate(today)
        dao.upsertSubscription(sub.toEntity())
        val initialStatus = if (sub.status == "paused") "active" else sub.status
        val op = buildJsonObject {
            put("name", "create_subscription@1")
            put("at", buildJsonObject { put("date", todayStr) })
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
                if (sub.billing == "postpaid") put("billing", "postpaid")
                if (sub.renewal == "manual") put("renewal", "manual")
                sub.nextDue?.takeIf { it.isNotBlank() }?.let { put("next_due", it) }
                sub.bundle?.let { b ->
                    put("bundle", buildJsonObject {
                        put("parent", b.parentId)
                        if (b.follow == false) put("follow", false)
                    })
                }
                if (initialStatus != "active") put("status", initialStatus)
                sub.trialEnd?.takeIf { it.isNotBlank() }?.let { put("trial_end", it) }
                sub.end?.takeIf { it.isNotBlank() }?.let { put("end", it) }
                if (sub.methodId != null && sub.methodId.isNotBlank()) {
                    put("method", sub.methodId)
                } else {
                    put("method", JsonNull)
                }
                sub.region?.takeIf { it.isNotBlank() }?.let { put("region", it) }
                sub.datacenter?.takeIf { it.isNotBlank() }?.let { put("datacenter", it) }
                sub.manageUrl?.takeIf { it.isNotBlank() }?.let { put("manage_url", it) }
                sub.url?.takeIf { it.isNotBlank() }?.let { put("url", it) }
                sub.icon?.takeIf { it.isNotBlank() }?.let { put("icon", it) }
                sub.account?.takeIf { it.isNotBlank() }?.let { put("account", it) }
                if (sub.tags.isNotEmpty()) {
                    put("tags", buildJsonArray { sub.tags.forEach { add(JsonPrimitive(it)) } })
                }
                if (sub.planToDrop == true) put("plan_to_drop", true)
                sub.remindDays?.let { put("remind_days", it) }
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
        if (sub.status == "paused") {
            enqueueOp(
                buildJsonObject {
                    put("name", "set_status@1")
                    put("target", "sub/${sub.id}")
                    put("at", buildJsonObject { put("date", todayStr) })
                    put("expect", buildJsonObject { put("status", JsonPrimitive("active")) })
                    put("args", buildJsonObject {
                        put("subscription", sub.id)
                        put("action", "pause")
                        put("at", sub.pausedAt ?: todayStr)
                    })
                },
            )
        }
    }

    /**
     * Edit an existing subscription offline with guarded sync ops (`update_subscription@1`,
     * `change_price@1` / `change_plan@1`, and `set_status@1` if status changed).
     */
    suspend fun updateSubscriptionOffline(previous: SubscriptionDto, updated: SubscriptionDto): Boolean = edit {
        if (previous.id != updated.id || getSubscriptionById(previous.id) != previous) return@edit false
        val today = BillingEngine.todayIn(getSettings().timezone)
        val todayStr = BillingEngine.formatDate(today)
        val current = BillingEngine.currentPhase(previous, today)
        val rawObj = dao.getSubscription(previous.id)
            ?.let { runCatching { json.parseToJsonElement(it.json).jsonObject }.getOrNull() }
        val stamped = applyPhaseForm(previous, updated, today).copy(updatedAt = todayStr)
        saveSubscriptionLocal(stamped)

        val setMap = linkedMapOf<String, JsonElement>()
        val expectMap = linkedMapOf<String, JsonElement>()
        fun rawField(key: String): JsonElement = rawObj?.get(key) ?: JsonNull

        if (previous.start != updated.start && previous.phases.isNullOrEmpty()) {
            setMap["start"] = JsonPrimitive(updated.start)
            expectMap["start"] = rawField("start")
        }
        if (previous.end != updated.end && previous.status == updated.status) {
            setMap["end"] = updated.end?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["end"] = rawField("end")
        }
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
        if (previous.billing != updated.billing) {
            setMap["billing"] = updated.billing?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["billing"] = rawField("billing")
        }
        if (previous.nextDue != updated.nextDue) {
            setMap["next_due"] = updated.nextDue?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["nextDue"] = rawField("nextDue")
        }
        if (previous.trialEnd != updated.trialEnd) {
            setMap["trial_end"] = updated.trialEnd?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["trialEnd"] = rawField("trialEnd")
        }
        if (previous.methodId != updated.methodId) {
            setMap["method"] = updated.methodId?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["methodId"] = rawField("methodId")
        }
        if (previous.region != updated.region) {
            setMap["region"] = JsonPrimitive(updated.region.orEmpty())
            expectMap["region"] = rawField("region")
        }
        if (previous.url != updated.url) {
            setMap["url"] = JsonPrimitive(updated.url.orEmpty())
            expectMap["url"] = rawField("url")
        }
        if (previous.icon != updated.icon) {
            setMap["icon"] = updated.icon?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["icon"] = rawField("icon")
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
        if (previous.tags != updated.tags) {
            setMap["tags"] = buildJsonArray { updated.tags.forEach { add(JsonPrimitive(it)) } }
            expectMap["tags"] = rawField("tags")
        }
        if (previous.notes != updated.notes) {
            setMap["notes"] = JsonPrimitive(updated.notes.orEmpty())
            expectMap["notes"] = rawField("notes")
        }
        if (previous.bundle != updated.bundle) {
            setMap["bundle"] = updated.bundle?.let { b ->
                buildJsonObject {
                    put("parent", b.parentId)
                    if (b.follow == false) put("follow", false)
                }
            } ?: JsonNull
            expectMap["bundle"] = rawField("bundle")
        }
        if ((previous.planToDrop == true) != (updated.planToDrop == true)) {
            setMap["plan_to_drop"] = JsonPrimitive(updated.planToDrop == true)
            expectMap["planToDrop"] = rawField("planToDrop")
        }
        if (previous.remindDays != updated.remindDays) {
            setMap["remind_days"] = updated.remindDays?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["remindDays"] = rawField("remindDays")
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

        val planKeys = listOf(
            "price", "currency", "cycle", "billing", "start", "end",
            "stop", "status", "priceHistory", "phases", "methodId", "region", "planned",
        )
        val isMultiPhase = !previous.phases.isNullOrEmpty()
        val singlePhasePlanEdit = !isMultiPhase && (previous.currency != updated.currency || previous.cycle != updated.cycle)
        val singlePhasePriceChange = !isMultiPhase && previous.currency == updated.currency && previous.cycle == updated.cycle && previous.price != updated.price
        val todayInSinglePhase = previous.start <= todayStr && (previous.end == null || todayStr <= previous.end)
        val needsPhaseEdit = isMultiPhase || singlePhasePlanEdit || (singlePhasePriceChange && !todayInSinglePhase)

        // 若本次要通过 set_status@1 写入 trial_end 或修改已停用/终止订阅的停用日，从 update_subscription@1 中移除避免冲突
        val statusChanged = previous.status != updated.status
        val editingStoppedEnd = !statusChanged &&
            previous.end != updated.end &&
            updated.status in setOf("cancelled", "terminated") &&
            (previous.stop != null || updated.status == "terminated")
        if (statusChanged && updated.status == "trial") {
            setMap.remove("trial_end")
            expectMap.remove("trialEnd")
        }
        if (editingStoppedEnd) {
            setMap.remove("end")
            expectMap.remove("end")
        }

        if (needsPhaseEdit) {
            val phaseSet = linkedMapOf<String, JsonElement>()
            val beforePhase = json.encodeToJsonElement(SubscriptionDto.serializer(), current).jsonObject
            val form = json.encodeToJsonElement(SubscriptionDto.serializer(), updated).jsonObject
            val fields = buildMap {
                if (!isMultiPhase) put("start", "start")
                put("price", "price")
                put("currency", "currency")
                put("cycle", "cycle")
                put("billing", "billing")
                put("renewal", "renewal")
                put("methodId", "method")
                put("region", "region")
                put("nextDue", "nextDue")
                put("intro", "intro")
                put("bundle", "bundle")
            }
            for ((field, arg) in fields) {
                if (beforePhase[field] != form[field]) {
                    phaseSet[arg] = if (field == "bundle") updated.bundle?.let { b -> buildJsonObject {
                        put("parent", b.parentId)
                        if (b.follow == false) put("follow", false)
                    } } ?: JsonNull else form[field] ?: JsonNull
                }
            }
            for (arg in listOf("start", "billing", "renewal", "method", "region", "next_due", "intro", "bundle")) setMap.remove(arg)
            for (field in listOf("start", "billing", "renewal", "methodId", "region", "nextDue", "intro", "bundle")) expectMap.remove(field)
            if (phaseSet.isNotEmpty()) enqueueOp(buildJsonObject {
                put("name", "change_plan@1")
                put("target", "sub/${previous.id}")
                put("at", buildJsonObject { put("date", todayStr) })
                put("expect", buildJsonObject {
                    for (k in planKeys) put(k, rawField(k))
                })
                put("args", buildJsonObject {
                    put("subscription", previous.id)
                    put("action", "edit")
                    put("at", current.start)
                    put("set", JsonObject(phaseSet))
                })
            })
        } else if (singlePhasePriceChange) {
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
                    put("amount", updated.price)
                    put("from", todayStr)
                })
            }
            enqueueOp(priceOp)
        }

        if (setMap.isNotEmpty()) {
            enqueueOp(
                buildJsonObject {
                    put("name", "update_subscription@1")
                    put("target", "sub/${previous.id}")
                    put("at", buildJsonObject { put("date", todayStr) })
                    put("expect", JsonObject(expectMap))
                    put("args", buildJsonObject {
                        put("subscription", previous.id)
                        put("create_category", true)
                        put("set", JsonObject(setMap))
                    })
                },
            )
        }

        val wasStopped = previous.status in setOf("cancelled", "terminated") || previous.stop != null
        val endDate = updated.end
        suspend fun enqueueStatus(action: String, expectStatus: JsonElement, extra: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}) {
            enqueueOp(
                buildJsonObject {
                    put("name", "set_status@1")
                    put("target", "sub/${previous.id}")
                    put("at", buildJsonObject { put("date", todayStr) })
                    put("expect", buildJsonObject { put("status", expectStatus) })
                    put("args", buildJsonObject {
                        put("subscription", previous.id)
                        put("action", action)
                        extra()
                    })
                },
            )
        }

        if (statusChanged) {
            when (updated.status) {
                "active" -> {
                    enqueueStatus("reactivate", rawField("status"))
                    if (endDate != null) {
                        enqueueOp(
                            buildJsonObject {
                                put("name", "update_subscription@1")
                                put("target", "sub/${previous.id}")
                                put("at", buildJsonObject { put("date", todayStr) })
                                put("expect", buildJsonObject { put("end", JsonNull) })
                                put("args", buildJsonObject {
                                    put("subscription", previous.id)
                                    put("set", buildJsonObject { put("end", endDate) })
                                })
                            },
                        )
                    }
                }
                "trial" -> {
                    if (wasStopped) {
                        enqueueStatus("reactivate", rawField("status"))
                        enqueueStatus("trial", JsonPrimitive("active")) {
                            put("trial_end", updated.trialEnd?.let { JsonPrimitive(it) } ?: JsonNull)
                        }
                    } else {
                        enqueueStatus("trial", rawField("status")) {
                            put("trial_end", updated.trialEnd?.let { JsonPrimitive(it) } ?: JsonNull)
                        }
                    }
                }
                "paused" -> {
                    if (wasStopped) {
                        enqueueStatus("reactivate", rawField("status"))
                        enqueueStatus("pause", JsonPrimitive("active")) {
                            put("at", updated.pausedAt ?: todayStr)
                        }
                    } else {
                        enqueueStatus("pause", rawField("status")) {
                            put("at", updated.pausedAt ?: todayStr)
                        }
                    }
                }
                "cancelled", "terminated" -> {
                    val action = if (updated.status == "terminated") "terminate" else "cancel"
                    if (wasStopped) {
                        if (endDate != null) {
                            enqueueStatus(action, rawField("status")) {
                                put("edit", true)
                                put("at", endDate)
                            }
                        } else {
                            enqueueStatus("reactivate", rawField("status"))
                            enqueueStatus(action, JsonPrimitive("active")) {
                                put("at", JsonNull)
                            }
                        }
                    } else {
                        enqueueStatus(action, rawField("status")) {
                            put("at", endDate?.let { JsonPrimitive(it) } ?: JsonNull)
                        }
                    }
                }
            }
        } else if (updated.status == "paused" && previous.pausedAt != updated.pausedAt) {
            enqueueStatus("pause", rawField("status")) {
                put("at", updated.pausedAt ?: todayStr)
            }
        } else if (editingStoppedEnd) {
            val action = if (updated.status == "terminated") "terminate" else "cancel"
            if (endDate != null) {
                enqueueStatus(action, rawField("status")) {
                    put("edit", true)
                    put("at", endDate)
                    if (action == "cancel" && previous.stop?.kind == "cancel") put("immediate", true)
                }
            } else {
                enqueueStatus("reactivate", rawField("status"))
                enqueueStatus(action, JsonPrimitive("active")) {
                    put("at", JsonNull)
                }
            }
        }
        true
    }

    /** Change status offline (`pause`, `reactivate`, `cancel`, `terminate`) via `set_status@1`. */
    suspend fun setSubscriptionStatusOffline(subId: String, action: String): Unit = edit {
        val current = getSubscriptionById(subId) ?: return@edit
        val todayStr = BillingEngine.formatDate(BillingEngine.todayIn(getSettings().timezone))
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
        saveSubscriptionLocal(updated)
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
    suspend fun togglePlanToDropOffline(subId: String, nextValue: Boolean): Unit = edit {
        val current = getSubscriptionById(subId) ?: return@edit
        val fromVal = current.planToDrop ?: false
        val updated = current.copy(planToDrop = if (nextValue) true else null)
        saveSubscriptionLocal(updated)
        val op = buildJsonObject {
            put("name", "patch@1")
            put("target", "sub/$subId")
            put("at", buildJsonObject { put("date", BillingEngine.formatDate(BillingEngine.todayIn(getSettings().timezone))) })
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
     */
    suspend fun markRenewedOffline(subId: String, date: LocalDate? = null): SubscriptionDto? = edit {
        val today = date ?: BillingEngine.todayIn(getSettings().timezone)
        val row = dao.getSubscription(subId) ?: return@edit null
        val rawObj = runCatching { json.parseToJsonElement(row.json).jsonObject }.getOrNull() ?: return@edit null
        val current = runCatching { json.decodeFromString<SubscriptionDto>(row.json) }.getOrNull() ?: return@edit null
        val curPhase = BillingEngine.currentPhase(current, today)
        val todayStr = BillingEngine.formatDate(today)
        val payDate = BillingEngine.nextDueDate(current, today) ?: today
        val payAmount = BillingEngine.priceAt(curPhase, payDate)
        val newPayments = (curPhase.payments ?: emptyList()) + PaymentDto(date = todayStr, amount = payAmount, serviceDate = BillingEngine.formatDate(payDate))

        val updated = if (curPhase.renewal == "manual" && curPhase.cycle.unit != "lifetime") {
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
                        put("currency", curPhase.currency)
                        put("anchor", "due")
                        put("renewal", "manual")
                    })
                })
            }
            enqueueOp(renewOp)
            val baseDue = BillingEngine.manualDueOf(curPhase) ?: today
            val nextDue = BillingEngine.formatDate(BillingEngine.nthCharge(baseDue, curPhase.cycle, 1))
            if (current.phases.isNullOrEmpty()) {
                current.copy(payments = newPayments, nextDue = nextDue, updatedAt = todayStr)
            } else {
                val updatedPhases = current.phases.map { ph ->
                    if (ph.start == curPhase.start) ph.copy(payments = newPayments, nextDue = nextDue) else ph
                }
                current.copy(phases = updatedPhases, nextDue = nextDue, updatedAt = todayStr)
            }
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
            if (current.phases.isNullOrEmpty()) {
                current.copy(payments = newPayments, updatedAt = todayStr)
            } else {
                val updatedPhases = current.phases.map { ph ->
                    if (ph.start == curPhase.start) ph.copy(payments = newPayments) else ph
                }
                current.copy(phases = updatedPhases, updatedAt = todayStr)
            }
        }
        saveSubscriptionLocal(updated)
        updated
    }

    suspend fun deleteSubscriptionOffline(subId: String): Unit = edit {
        dao.deleteSubscription(subId)
        val op = buildJsonObject {
            put("name", "delete@1")
            put("target", "sub/$subId")
            put("at", buildJsonObject { put("date", BillingEngine.formatDate(BillingEngine.todayIn(getSettings().timezone))) })
        }
        enqueueOp(op)
    }

    /** Create or update a payment method / wallet offline via `update_payment_method@1`. */
    suspend fun saveMethodOffline(previous: PaymentMethodDto?, updated: PaymentMethodDto): Boolean = syncMutex.withLock {
        val existing = dao.getAllMethods().find { it.id == updated.id }
        if (existing?.let { json.decodeFromString<PaymentMethodDto>(it.json) } != previous) return@withLock false
        saveMethodLocked(previous, updated, existing)
        true
    }

    private suspend fun saveMethodLocked(previous: PaymentMethodDto?, updated: PaymentMethodDto, existing: MethodEntity?) {
        val todayStr = BillingEngine.formatDate(BillingEngine.todayIn(getSettings().timezone))
        val finalMethod = if (updated.balance != null && updated.balanceAsOf.isNullOrBlank() && previous?.balance != updated.balance) {
            updated.copy(balanceAsOf = todayStr)
        } else updated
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
                finalMethod.bank?.takeIf { it.isNotBlank() }?.let { put("bank", it) }
                finalMethod.network?.takeIf { it.isNotBlank() }?.let { put("network", it) }
                finalMethod.logo?.takeIf { it.isNotBlank() }?.let { put("logo", it) }
                if (finalMethod.logoWide == true) put("logoWide", true)
                finalMethod.cashback?.let { put("cashback", it) }
                finalMethod.url?.takeIf { it.isNotBlank() }?.let { put("url", it) }
                finalMethod.lowRunwayDays?.let { put("lowRunwayDays", it) }
                finalMethod.color?.takeIf { it.isNotBlank() }?.let { put("color", it) }
                finalMethod.region?.takeIf { it.isNotBlank() }?.let { put("region", it) }
                finalMethod.notes?.takeIf { it.isNotBlank() }?.let { put("notes", it) }
                finalMethod.phone?.takeIf { it.isNotBlank() }?.let { put("phone", it) }
            }
            enqueueOp(finalMethod.id, finalMethod.toEntity(),
                buildJsonObject {
                    put("name", "update_payment_method@1")
                    put("target", "method/${finalMethod.id}")
                    put("at", buildJsonObject { put("date", todayStr) })
                    put("args", buildJsonObject {
                        put("action", "create")
                        put("id", finalMethod.id)
                        put("set", setObj)
                    })
                },
            )
        } else {
            val rawObj = existing
                ?.let { runCatching { json.parseToJsonElement(it.json).jsonObject }.getOrNull() }
            val merged = mergeJsonChanges(rawObj,
                json.encodeToJsonElement(PaymentMethodDto.serializer(), previous),
                json.encodeToJsonElement(PaymentMethodDto.serializer(), finalMethod))
            val entity = finalMethod.toEntity().copy(json = merged.toString())
            val setMap = linkedMapOf<String, JsonElement>()
            val expectMap = linkedMapOf<String, JsonElement>()
            if (previous.name != finalMethod.name) {
                setMap["name"] = JsonPrimitive(finalMethod.name)
                expectMap["name"] = JsonPrimitive(previous.name)
            }
            if (previous.kind != finalMethod.kind) {
                setMap["kind"] = JsonPrimitive(finalMethod.kind)
                expectMap["kind"] = JsonPrimitive(previous.kind)
            }
            if (previous.currency != finalMethod.currency) {
                setMap["currency"] = JsonPrimitive(finalMethod.currency)
                expectMap["currency"] = JsonPrimitive(previous.currency)
            }
            if (previous.balance != finalMethod.balance || previous.balanceAsOf != finalMethod.balanceAsOf) {
                setMap["balance"] = finalMethod.balance?.let { JsonPrimitive(it) } ?: JsonNull
                if (finalMethod.balance != null) {
                    setMap["balanceAsOf"] = JsonPrimitive(finalMethod.balanceAsOf?.takeIf { it.isNotBlank() } ?: todayStr)
                } else {
                    setMap["balanceAsOf"] = JsonNull
                }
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
            if (previous.bank != finalMethod.bank) {
                setMap["bank"] = finalMethod.bank?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["bank"] = previous.bank?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (previous.network != finalMethod.network) {
                setMap["network"] = finalMethod.network?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["network"] = previous.network?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (previous.region != finalMethod.region) {
                setMap["region"] = finalMethod.region?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["region"] = previous.region?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (previous.phone != finalMethod.phone) {
                setMap["phone"] = finalMethod.phone?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["phone"] = previous.phone?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (previous.url != finalMethod.url) {
                setMap["url"] = finalMethod.url?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["url"] = previous.url?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (previous.cashback != finalMethod.cashback) {
                setMap["cashback"] = finalMethod.cashback?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["cashback"] = previous.cashback?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (previous.lowRunwayDays != finalMethod.lowRunwayDays) {
                setMap["lowRunwayDays"] = finalMethod.lowRunwayDays?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["lowRunwayDays"] = previous.lowRunwayDays?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (previous.logo != finalMethod.logo) {
                setMap["logo"] = finalMethod.logo?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["logo"] = previous.logo?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if ((previous.logoWide == true) != (finalMethod.logoWide == true)) {
                setMap["logoWide"] = JsonPrimitive(finalMethod.logoWide == true)
                expectMap["logoWide"] = rawObj?.get("logoWide") ?: JsonNull
            }
            if (previous.color != finalMethod.color) {
                setMap["color"] = finalMethod.color?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["color"] = previous.color?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (previous.notes != finalMethod.notes) {
                setMap["notes"] = finalMethod.notes?.takeIf { it.isNotBlank() }?.let { JsonPrimitive(it) } ?: JsonNull
                expectMap["notes"] = previous.notes?.let { JsonPrimitive(it) } ?: JsonNull
            }
            if (setMap.isNotEmpty()) {
                enqueueOp(finalMethod.id, entity,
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

    suspend fun addTopUpOffline(
        methodId: String,
        topUp: TopUpDto?,
        newBalance: Double,
        balanceExpires: String?,
    ): Boolean = syncMutex.withLock {
        val existing = dao.getAllMethods().find { it.id == methodId } ?: return@withLock false
        val previous = runCatching { json.decodeFromString<PaymentMethodDto>(existing.json) }.getOrNull() ?: return@withLock false
        val todayStr = BillingEngine.formatDate(BillingEngine.todayIn(getSettings().timezone))
        val cleanExpires = balanceExpires?.trim()?.ifEmpty { null }
        val nextTopUps = if (topUp != null) (previous.topUps.orEmpty() + topUp) else previous.topUps
        val finalMethod = previous.copy(
            balance = newBalance,
            balanceAsOf = todayStr,
            balanceExpires = cleanExpires,
            topUps = nextTopUps,
        )
        val rawObj = runCatching { json.parseToJsonElement(existing.json).jsonObject }.getOrNull()
        val merged = mergeJsonChanges(
            rawObj,
            json.encodeToJsonElement(PaymentMethodDto.serializer(), previous),
            json.encodeToJsonElement(PaymentMethodDto.serializer(), finalMethod),
        )
        val entity = finalMethod.toEntity().copy(json = merged?.toString() ?: json.encodeToString(finalMethod))

        val setMap = linkedMapOf<String, JsonElement>(
            "balance" to JsonPrimitive(newBalance),
            "balanceAsOf" to JsonPrimitive(todayStr),
        )
        val expectMap = linkedMapOf<String, JsonElement>(
            "balance" to (rawObj?.get("balance") ?: JsonNull),
            "balanceAsOf" to (rawObj?.get("balanceAsOf") ?: JsonNull),
        )
        if (previous.balanceExpires != cleanExpires) {
            setMap["balanceExpires"] = cleanExpires?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["balanceExpires"] = rawObj?.get("balanceExpires") ?: JsonNull
        }

        enqueueOp(
            finalMethod.id,
            entity,
            buildJsonObject {
                put("name", "update_payment_method@1")
                put("target", "method/$methodId")
                put("at", buildJsonObject { put("date", todayStr) })
                put("expect", JsonObject(expectMap))
                put("args", buildJsonObject {
                    put("action", "update")
                    put("method", methodId)
                    put("set", JsonObject(setMap))
                    if (topUp != null) {
                        put("top_up", buildJsonObject {
                            put("date", topUp.date.ifBlank { todayStr })
                            put("amount", topUp.amount)
                            topUp.cost?.let { put("cost", it) }
                            topUp.costCurrency?.takeIf { it.isNotBlank() }?.let { put("costCurrency", it) }
                            topUp.note?.takeIf { it.isNotBlank() }?.let { put("note", it) }
                        })
                    }
                })
            },
        )
        true
    }

    suspend fun deleteTopUpOffline(methodId: String, index: Int): Boolean = syncMutex.withLock {
        val existing = dao.getAllMethods().find { it.id == methodId } ?: return@withLock false
        val previous = runCatching { json.decodeFromString<PaymentMethodDto>(existing.json) }.getOrNull() ?: return@withLock false
        val tops = previous.topUps.orEmpty()
        if (index !in tops.indices) return@withLock false
        val todayStr = BillingEngine.formatDate(BillingEngine.todayIn(getSettings().timezone))
        val remaining = tops.filterIndexed { i, _ -> i != index }.ifEmpty { null }
        val finalMethod = previous.copy(topUps = remaining)
        val rawObj = runCatching { json.parseToJsonElement(existing.json).jsonObject }.getOrNull()
        val expectedRaw = rawObj?.get("topUps")?.jsonArray?.getOrNull(index)
            ?: json.encodeToJsonElement(TopUpDto.serializer(), tops[index])
        val merged = mergeJsonChanges(
            rawObj,
            json.encodeToJsonElement(PaymentMethodDto.serializer(), previous),
            json.encodeToJsonElement(PaymentMethodDto.serializer(), finalMethod),
        )
        val entity = finalMethod.toEntity().copy(json = merged?.toString() ?: json.encodeToString(finalMethod))
        enqueueOp(
            finalMethod.id,
            entity,
            buildJsonObject {
                put("name", "update_payment_method@1")
                put("target", "method/$methodId")
                put("at", buildJsonObject { put("date", todayStr) })
                put("args", buildJsonObject {
                    put("action", "update")
                    put("method", methodId)
                    put("top_up_action", "delete")
                    put("top_up_index", index)
                    put("expected_top_up", expectedRaw)
                })
            },
        )
        true
    }

    suspend fun deleteMethodOffline(methodId: String): Boolean = syncMutex.withLock {
        val settings = getSettings()
        fun referenced(payments: List<PaymentDto>?) = payments.orEmpty().any { payment ->
            payment.methodId == methodId || payment.funding.orEmpty().any { it.methodId == methodId }
        }
        if (settings.defaultMethodId == methodId || getAllSubscriptions().any { sub ->
                sub.methodId == methodId || referenced(sub.payments) ||
                    sub.phases.orEmpty().any { it.methodId == methodId || referenced(it.payments) }
            }) return@withLock false
        val todayStr = BillingEngine.formatDate(BillingEngine.todayIn(settings.timezone))
        enqueueOp(methodId, null,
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
        true
    }

    /**
     * Patch synced business settings offline (all fields whitelisted in shared/sync-check.ts SYNC_SETTINGS).
     */
    suspend fun updateSettingsOffline(transform: (SyncedSettingsDto) -> SyncedSettingsDto): Unit = edit {
        val prevRaw = dao.getKv(KV_SETTINGS)?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
        val prev = getSettings()
        val next = transform(prev)
        val prevElem = json.encodeToJsonElement(SyncedSettingsDto.serializer(), prev)
        val nextElem = json.encodeToJsonElement(SyncedSettingsDto.serializer(), next)
        val merged = mergeJsonChanges(prevRaw, prevElem, nextElem) ?: nextElem
        dao.putKv(KvEntity(KV_SETTINGS, merged.toString()))

        val setMap = linkedMapOf<String, JsonElement>()
        val expectMap = linkedMapOf<String, JsonElement>()
        // 服务端缺省未写入的设置键在 kv/settings 中为 null，expect 必须与原始文档一致，不能填 Kotlin 默认值
        fun oldOf(k: String): JsonElement = prevRaw?.get(k) ?: JsonNull

        if (prev.baseCurrency != next.baseCurrency) {
            setMap["baseCurrency"] = JsonPrimitive(next.baseCurrency)
            expectMap["baseCurrency"] = oldOf("baseCurrency")
        }
        if (prev.collectCurrency != next.collectCurrency) {
            setMap["collectCurrency"] = next.collectCurrency?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["collectCurrency"] = oldOf("collectCurrency")
        }
        if (prev.defaultMethodId != next.defaultMethodId) {
            setMap["defaultMethodId"] = next.defaultMethodId?.let { JsonPrimitive(it) } ?: JsonNull
            expectMap["defaultMethodId"] = oldOf("defaultMethodId")
        }
        if (prev.timezone != next.timezone) {
            setMap["timezone"] = JsonPrimitive(next.timezone)
            expectMap["timezone"] = oldOf("timezone")
        }
        if (prev.displayName != next.displayName) {
            setMap["displayName"] = JsonPrimitive(next.displayName)
            expectMap["displayName"] = oldOf("displayName")
        }
        if (prev.signedAmounts != next.signedAmounts) {
            setMap["signedAmounts"] = JsonPrimitive(next.signedAmounts)
            expectMap["signedAmounts"] = oldOf("signedAmounts")
        }
        if (prev.gainColor != next.gainColor) {
            setMap["gainColor"] = JsonPrimitive(next.gainColor)
            expectMap["gainColor"] = oldOf("gainColor")
        }
        if (prev.weekStart != next.weekStart) {
            setMap["weekStart"] = JsonPrimitive(next.weekStart)
            expectMap["weekStart"] = oldOf("weekStart")
        }
        if (prev.remindDays != next.remindDays) {
            setMap["remindDays"] = JsonPrimitive(next.remindDays)
            expectMap["remindDays"] = oldOf("remindDays")
        }
        if (prev.remindSchedule != next.remindSchedule) {
            setMap["remindSchedule"] = next.remindSchedule?.let { list ->
                buildJsonArray { list.forEach { add(JsonPrimitive(it)) } }
            } ?: JsonNull
            expectMap["remindSchedule"] = oldOf("remindSchedule")
        }
        if (prev.notifyHour != next.notifyHour) {
            setMap["notifyHour"] = JsonPrimitive(next.notifyHour)
            expectMap["notifyHour"] = oldOf("notifyHour")
        }
        if (prev.monthlyDigest != next.monthlyDigest) {
            setMap["monthlyDigest"] = JsonPrimitive(next.monthlyDigest)
            expectMap["monthlyDigest"] = oldOf("monthlyDigest")
        }

        if (setMap.isNotEmpty() && secureStore.isPaired) {
            enqueueOp(
                buildJsonObject {
                    put("name", "update_settings@1")
                    put("target", "kv/settings")
                    put("at", buildJsonObject { put("date", BillingEngine.formatDate(BillingEngine.todayIn(next.timezone))) })
                    put("expect", JsonObject(expectMap))
                    put("args", buildJsonObject {
                        put("set", JsonObject(setMap))
                    })
                },
            )
        }
    }

    private suspend fun enqueueOp(op: JsonObject) = enqueueOp(null, null, op)

    private suspend fun enqueueOp(walletId: String?, wallet: MethodEntity?, op: JsonObject) {
        val lastAck = dao.getKv("sync_ack")?.toLongOrNull() ?: secureStore.ackedMid
        val mid = maxOf(dao.maxOutboxMid(), lastAck) + 1L
        val mutation = OutboxEntity(mid = mid, opJson = op.toString(), createdAtMs = System.currentTimeMillis())
        if (walletId == null) dao.insertOutbox(mutation)
        else dao.commitWalletMutation(walletId, wallet, mutation)
    }

    /** Read FX with a separate cursor. Never advance the ledger cursor or submit queued edits. */
    suspend fun refreshFx(): SyncResult = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val base = secureStore.serverUrl ?: return@withLock SyncResult.Error("尚未配对服务器")
            val token = secureStore.syncToken ?: return@withLock SyncResult.Error("缺少同步令牌")
            if (secureStore.ledgerId == null) return@withLock SyncResult.Error("请先同步账本以完成注册")
            runCatching { SyncResult.Success(pullFx(base, token), 0) }
                .getOrElse { it.syncFailure("汇率同步") }
        }
    }

    private suspend fun pullFx(base: String, token: String): Int {
        val request = SyncRequestDto(
            reqId = UUID.randomUUID().toString(), installId = secureStore.installId,
            ledgerId = secureStore.ledgerId, drEpoch = secureStore.drEpoch, ackedMid = secureStore.ackedMid,
        )
        return replaceFxHistory { cursor ->
            check(secureStore.syncToken == token && secureStore.serverUrl == base) { "配对已变更" }
            val page = postSync(base, token, request.copy(reqId = UUID.randomUUID().toString(), cookie = cursor))
            check(secureStore.syncToken == token && secureStore.ledgerId == request.ledgerId &&
                page.ledgerId == request.ledgerId && !page.ledgerMismatch && page.gone == null) { "请重新同步账本" }
            page
        }
    }

    internal suspend fun replaceFxHistory(fetch: (SyncCookieDto?) -> SyncResponseDto): Int {
        var cursor: SyncCookieDto? = null
        val history = linkedMapOf<String, Map<String, Double>>()
        var pages = 0
        while (pages++ < 100) {
            val page = fetch(cursor)
            val next = checkNotNull(page.cookie) { "缺少汇率分页信息" }
            check(if (cursor == null) page.full else !page.full && next.gen == cursor.gen && next.seq > cursor.seq) {
                "汇率分页已变更，请重试"
            }
            for (pair in page.objects) {
                val key = pair.first().jsonPrimitive.content
                if (!key.startsWith("fx/")) continue
                val day = key.removePrefix("fx/")
                val doc = pair[1]
                val rates = if (doc is JsonNull) emptyMap() else parseFxRatesObject(doc.jsonObject)
                if (rates.isEmpty()) history.remove(day) else history[day] = rates
            }
            cursor = next
            if (!page.more) {
                val entries = mutableListOf(KvEntity(KV_FX_HISTORY, json.encodeToString(fxHistorySerializer, history)))
                page.fx?.let { entries.add(KvEntity(KV_FX, json.encodeToString(it))) }
                dao.applySyncPage(false, emptyList(), emptyList(), emptyList(), emptyList(), entries, emptyList())
                return history.size
            }
        }
        error("汇率分页过多，已保留原有记录")
    }

    /** Full bidirectional sync (push queued offline mutations + paginated pull). */
    suspend fun syncNow(): SyncResult = withContext(Dispatchers.IO) {
        syncMutex.withLock { syncLocked() }
    }

    private suspend fun syncLocked(): SyncResult {
        val base = secureStore.serverUrl ?: return SyncResult.Error("尚未配对服务器")
        val token = secureStore.syncToken ?: return SyncResult.Error("缺少同步令牌")

        return runCatching {
            val upgrading = secureStore.cookieGen != null
            val hasPending = dao.pendingOutbox(1).isNotEmpty()
            val pendingLedger = dao.getKv("sync_ledger") ?: secureStore.ledgerId
            var ledger = secureStore.ledgerId
            var epoch = secureStore.drEpoch
            if (ledger == null) {
                val reg = postSync(
                    base, token,
                    SyncRequestDto(reqId = UUID.randomUUID().toString(), installId = secureStore.installId, register = true),
                )
                if (reg.gone != null) return@runCatching expiredInstall()
                check(!reg.ledgerMismatch)
                ledger = requireNotNull(reg.ledgerId)
                epoch = requireNotNull(reg.drEpoch)
                // With pending changes, pull from zero together with the first push. A
                // failed network request must not clear the only local copy of the edit.
                if (!hasPending) commitPage(reg)
            }
            if (pendingLedger != null && pendingLedger != ledger && hasPending) {
                return@runCatching SyncResult.Error("存在其他账本的待同步修改，请先连接原账本。")
            }
            // Keep the first target even if the response to the first push is lost.
            if (pendingLedger == null && hasPending) {
                dao.putKv(KvEntity("sync_ledger", requireNotNull(ledger)))
            }

            var updated = 0
            var rejected = 0
            var loopGuard = 0
            var complete = false
            while (loopGuard < 20) {
                loopGuard++
                val pending = dao.pendingOutbox(300)
                val mutations = pending.map { row ->
                    SyncMutationDto(mid = row.mid, op = json.parseToJsonElement(row.opJson).jsonObject)
                }
                val cookie = secureStore.cookieGen?.let { SyncCookieDto(gen = it, seq = secureStore.cookieSeq) }
                val resp = postSync(
                    base, token,
                    SyncRequestDto(
                        reqId = UUID.randomUUID().toString(),
                        installId = secureStore.installId,
                        ledgerId = ledger,
                        drEpoch = epoch,
                        cookie = cookie,
                        ackedMid = secureStore.ackedMid,
                        mutations = mutations,
                    ),
                )

                if (resp.ledgerMismatch) return@runCatching SyncResult.Error("服务器账本已变更，请核对原账本。")
                if (resp.gone != null) return@runCatching expiredInstall()
                updated += commitPage(resp)
                rejected += resp.rejections.size
                if (!resp.more && dao.pendingOutbox(1).isEmpty()) {
                    complete = true
                    break
                }
            }

            if (!complete) return@runCatching SyncResult.Error("同步尚未完成，请继续同步")

            val repairKey = "fx_rates_unwrap_v1"
            if (dao.getKv(repairKey) == null) {
                if (upgrading && getFxHistory().isEmpty()) pullFx(base, token)
                dao.putKv(KvEntity(repairKey, "1"))
            }
            secureStore.lastSyncedAtMs = System.currentTimeMillis()
            // Refresh hello capabilities opportunistically so assistant availability stays up to date
            fetchHello()
            SyncResult.Success(updatedCount = updated, rejectedCount = rejected)
        }.getOrElse { err ->
            err.syncFailure("同步")
        }
    }

    private suspend fun expiredInstall(): SyncResult.Error {
        if (dao.pendingOutbox(1).isNotEmpty()) {
            return SyncResult.Error("设备注册已过期，已暂停上传以保留待同步修改。")
        }
        database.withTransaction {
            dao.archiveRejections()
            dao.putKv(KvEntity("sync_ack", "0"))
        }
        secureStore.resetInstallation()
        return SyncResult.Error("设备注册已过期，请重新同步。")
    }

    private suspend fun commitPage(resp: SyncResponseDto): Int {
        val ledger = requireNotNull(resp.ledgerId)
        val epoch = requireNotNull(resp.drEpoch)
        val cookie = requireNotNull(resp.cookie)
        val count = database.withTransaction {
            if (resp.lastMutationId < dao.maxOutboxMid() && dao.pendingOutbox(1).isEmpty()) {
                dao.archiveRejections()
            }
            val applied = applyResponsePage(resp)
            for (rej in resp.rejections) dao.markOutboxRejected(rej.mid, rej.code, rej.detail)
            dao.deleteAckedOutbox(resp.lastMutationId)
            dao.putKv(KvEntity("sync_ack", resp.lastMutationId.toString()))
            dao.putKv(KvEntity("sync_ledger", ledger))
            applied
        }
        // A crash before this checkpoint can replay a committed page, never skip one.
        secureStore.recordSync(ledger, epoch, resp.lastMutationId, cookie.gen, cookie.seq)
        return count
    }

    internal suspend fun applyResponsePage(resp: SyncResponseDto): Int {
        var count = 0
        val subscriptions = mutableListOf<SubscriptionEntity>()
        val deletedSubscriptions = mutableListOf<String>()
        val methods = mutableListOf<MethodEntity>()
        val deletedMethods = mutableListOf<String>()
        val kv = mutableListOf<KvEntity>()
        val deletedKv = mutableListOf<String>()
        var fxHistoryMap: MutableMap<String, Map<String, Double>>? = null
        var fxHistoryDirty = false

        if (resp.full) {
            fxHistoryMap = linkedMapOf()
            fxHistoryDirty = true
        }
        resp.fx?.let { fx ->
            kv.add(KvEntity(KV_FX, json.encodeToString(fx)))
        }
        for (pair in resp.objects) {
            require(pair.size == 2)
            val key = pair[0].jsonPrimitive.content
            val doc = pair[1]
            val slash = key.indexOf('/')
            require(slash > 0 && slash < key.lastIndex)
            val kind = key.substring(0, slash)
            val id = key.substring(slash + 1)
            when (kind) {
                "sub" -> {
                    if (doc is JsonNull) deletedSubscriptions.add(id)
                    else {
                        val dto = json.decodeFromJsonElement(SubscriptionDto.serializer(), doc)
                        require(dto.id == id)
                        subscriptions.add(dto.toEntity().copy(json = doc.toString()))
                        count++
                    }
                }
                "method" -> {
                    if (doc is JsonNull) deletedMethods.add(id)
                    else {
                        val dto = json.decodeFromJsonElement(PaymentMethodDto.serializer(), doc)
                        require(dto.id == id)
                        methods.add(dto.toEntity().copy(json = doc.toString()))
                        count++
                    }
                }
                "kv" -> {
                    when (id) {
                        "settings" -> {
                            if (doc is JsonNull) deletedKv.add(KV_SETTINGS)
                            else {
                                require(doc is JsonObject)
                                kv.add(KvEntity(KV_SETTINGS, doc.toString()))
                            }
                        }
                        "people" -> {
                            if (doc is JsonNull) deletedKv.add(KV_PEOPLE)
                            else {
                                json.decodeFromJsonElement(peopleSerializer, doc)
                                kv.add(KvEntity(KV_PEOPLE, doc.toString()))
                            }
                        }
                    }
                }
                "fx" -> {
                    if (fxHistoryMap == null) {
                        fxHistoryMap = getFxHistory().toMutableMap()
                    }
                    if (doc is JsonNull) {
                        fxHistoryMap.remove(id)
                        fxHistoryDirty = true
                    } else if (doc is JsonObject) {
                        val rates = parseFxRatesObject(doc)
                        if (rates.isNotEmpty()) {
                            fxHistoryMap[id] = rates
                            fxHistoryDirty = true
                        } else if (fxHistoryMap.remove(id) != null) {
                            fxHistoryDirty = true
                        }
                    }
                }
            }
        }
        if (fxHistoryDirty && fxHistoryMap != null) {
            kv.add(KvEntity(KV_FX_HISTORY, json.encodeToString(fxHistorySerializer, fxHistoryMap)))
        }
        dao.applySyncPage(resp.full, subscriptions, deletedSubscriptions, methods, deletedMethods, kv, deletedKv)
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
            if (!resp.isSuccessful) throw SyncHttpFailure(resp.code)
            val text = resp.body?.string().orEmpty()
            val document = json.parseToJsonElement(text).jsonObject
            val page = json.decodeFromJsonElement(SyncResponseDto.serializer(), document)
            page.validateFor(reqDto)
            if (!page.ledgerMismatch && page.gone == null) {
                require(document.keys.containsAll(listOf("objects", "more", "full", "lastMutationId", "rejections")))
            }
            return page
        }
    }

    private suspend fun saveSubscriptionLocal(updated: SubscriptionDto) {
        val raw = dao.getSubscription(updated.id)?.json?.let { json.parseToJsonElement(it) }
        val before = raw?.let { json.decodeFromJsonElement(SubscriptionDto.serializer(), it) }
        val merged = if (before != null) mergeJsonChanges(raw, json.encodeToJsonElement(SubscriptionDto.serializer(), before),
            json.encodeToJsonElement(SubscriptionDto.serializer(), updated)) else null
        dao.upsertSubscription(updated.toEntity().copy(json = merged?.toString() ?: json.encodeToString(updated)))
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
        const val KV_FX_HISTORY = "fx_history"
        const val KV_PEOPLE = "people"
        const val KV_LOCAL_CHATS = "assistant_local_chats"

        /** Unwrap server `fx/<date>` payload `{ "rates": { "CNY": ... }, "source": "..." }` (or flat rate map). */
        internal fun parseFxRatesObject(doc: JsonObject): Map<String, Double> {
            val ratesObj = if ("rates" in doc) doc["rates"] as? JsonObject ?: return emptyMap() else doc
            val rates = linkedMapOf<String, Double>()
            for ((k, v) in ratesObj) {
                if (k.length != 3 || !k.all { it in 'A'..'Z' || it in 'a'..'z' }) continue
                val prim = v as? JsonPrimitive ?: continue
                val num = runCatching { prim.doubleOrNull }.getOrNull()
                if (num != null && num.isFinite() && num > 0.0) {
                    rates[k.uppercase()] = num
                }
            }
            return rates
        }
    }
}
