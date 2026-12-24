package dev.subpulse.app.data.sync

import dev.subpulse.app.data.model.CycleDto
import dev.subpulse.app.data.model.IntroOfferDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.domain.BillingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit

data class AssistantConfigInfo(
    val configured: Boolean,
    val provider: String? = null,
    val model: String? = null,
)

@Serializable
data class ToolCallUi(
    val id: String,
    val name: String,
    val status: String, // "running" | "done" | "error"
    val error: String? = null,
)

@Serializable
data class ProposalUi(
    val id: String,
    val tool: String,
    val argsJson: String,
    val previewJson: String = "",
    val state: String = "pending", // "pending" | "applying" | "applied" | "dismissed" | "error"
    val error: String? = null,
    val idempotencyKey: String = UUID.randomUUID().toString(),
)

@Serializable
data class ChatMessageUi(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // "user" | "assistant"
    val text: String = "",
    val images: List<String> = emptyList(),
    val reasoning: String = "",
    val tools: List<ToolCallUi> = emptyList(),
    val proposals: List<ProposalUi> = emptyList(),
    val error: String? = null,
    val streaming: Boolean = false,
)

@Serializable
data class SavedChatThread(
    val id: String,
    val title: String,
    val updatedAtMs: Long,
    val messages: List<ChatMessageUi>,
    val apiHistoryJson: List<String> = emptyList(),
)

sealed class AssistantStreamEvent {
    data class Reasoning(val delta: String) : AssistantStreamEvent()
    data class TextDelta(val delta: String) : AssistantStreamEvent()
    data object Step : AssistantStreamEvent()
    data class ToolUpdate(val id: String, val name: String, val status: String, val error: String?) : AssistantStreamEvent()
    data class Proposal(val id: String, val tool: String, val argsJson: String, val previewJson: String) : AssistantStreamEvent()
    data class Error(val message: String, val kind: String? = null) : AssistantStreamEvent()
    data class Done(val addedMessagesJson: List<String>, val aborted: Boolean = false) : AssistantStreamEvent()
}

/**
 * Streaming SSE & proposal-execution client for SubPulse Worker `/api/sync/v1/assistant/` endpoints.
 */
class AssistantClient(private val http: OkHttpClient = defaultHttp()) {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    @Volatile
    private var activeCall: Call? = null

    fun cancelActiveStream() {
        runCatching { activeCall?.cancel() }
        activeCall = null
    }

    suspend fun fetchConfig(serverUrl: String, token: String): AssistantConfigInfo = withContext(Dispatchers.IO) {
        val base = serverUrl.trimEnd('/')
        // Try dedicated assistant config endpoint first (v1.2.0+)
        runCatching {
            val req = Request.Builder()
                .url("$base/api/sync/v1/assistant/config")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                    val configured = obj["configured"]?.jsonPrimitive?.booleanOrNull == true
                    val provider = obj["provider"]?.jsonPrimitive?.contentOrNull
                    val model = obj["model"]?.jsonPrimitive?.contentOrNull
                    return@withContext AssistantConfigInfo(configured, provider, model)
                }
            }
        }
        // Fallback to /api/sync/v1/hello (works on v1.0.0+ servers!)
        runCatching {
            val req = Request.Builder()
                .url("$base/api/sync/v1/hello")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val hello = json.decodeFromString<HelloResponseDto>(resp.body?.string().orEmpty())
                    val a = hello.assistant
                    return@withContext AssistantConfigInfo(
                        configured = a?.configured == true,
                        provider = a?.provider,
                        model = a?.model,
                    )
                }
            }
        }
        AssistantConfigInfo(configured = false)
    }

    fun streamChat(
        serverUrl: String,
        token: String,
        historyJson: List<String>,
        text: String,
        images: List<String>,
        sessionId: String,
    ): Flow<AssistantStreamEvent> = callbackFlow {
        val base = serverUrl.trimEnd('/')
        val bodyObj = buildJsonObject {
            put("history", buildJsonArray {
                historyJson.forEach { raw ->
                    runCatching { json.parseToJsonElement(raw) }.getOrNull()?.let { add(it) }
                }
            })
            put("text", text)
            if (images.isNotEmpty()) {
                put("images", buildJsonArray { images.forEach { add(JsonPrimitive(it)) } })
            }
            put("sessionId", sessionId)
        }

        val req = Request.Builder()
            .url("$base/api/sync/v1/assistant/chat")
            .header("Authorization", "Bearer $token")
            .header("Accept", "text/event-stream")
            .header("X-Locale", "zh-CN")
            .post(bodyObj.toString().toRequestBody(jsonMedia))
            .build()

        val call = http.newCall(req)
        activeCall = call
        fun publish(event: AssistantStreamEvent) {
            if (trySendBlocking(event).isFailure) throw IOException("stream closed")
        }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, error: IOException) {
                if (call.isCanceled()) trySend(AssistantStreamEvent.Done(emptyList(), aborted = true))
                else trySend(AssistantStreamEvent.Error(error.message ?: "连接中断"))
                close()
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use { resp ->
                if (!resp.isSuccessful) {
                    val errText = resp.body?.string().orEmpty().take(240)
                    val msg = runCatching {
                        json.parseToJsonElement(errText).jsonObject["error"]?.jsonPrimitive?.contentOrNull
                    }.getOrNull() ?: "请求失败 (HTTP ${resp.code})"
                    publish(AssistantStreamEvent.Error(msg))
                    return
                }
                val body = resp.body ?: run {
                    publish(AssistantStreamEvent.Error("空响应流"))
                    return
                }
                var completed = false
                val reader = BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8))
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val cur = line ?: break
                    if (cur.isBlank() || cur.startsWith(":")) continue
                    if (!cur.startsWith("data:")) continue
                    val payload = cur.removePrefix("data:").trim()
                    if (payload.isEmpty() || payload == "[DONE]") continue
                    val ev = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: continue
                    val type = ev["type"]?.jsonPrimitive?.contentOrNull ?: continue
                    when (type) {
                        "reasoning" -> {
                            val d = ev["delta"]?.jsonPrimitive?.contentOrNull ?: ev["text"]?.jsonPrimitive?.contentOrNull
                            if (!d.isNullOrEmpty()) publish(AssistantStreamEvent.Reasoning(d))
                        }
                        "text" -> {
                            val d = ev["delta"]?.jsonPrimitive?.contentOrNull ?: ev["text"]?.jsonPrimitive?.contentOrNull
                            if (!d.isNullOrEmpty()) publish(AssistantStreamEvent.TextDelta(d))
                        }
                        "step" -> publish(AssistantStreamEvent.Step)
                        "tool" -> {
                            publish(
                                AssistantStreamEvent.ToolUpdate(
                                    id = ev["id"]?.jsonPrimitive?.contentOrNull ?: UUID.randomUUID().toString(),
                                    name = ev["name"]?.jsonPrimitive?.contentOrNull ?: "",
                                    status = ev["status"]?.jsonPrimitive?.contentOrNull ?: "running",
                                    error = ev["error"]?.jsonPrimitive?.contentOrNull,
                                ),
                            )
                        }
                        "proposal" -> {
                            publish(
                                AssistantStreamEvent.Proposal(
                                    id = ev["id"]?.jsonPrimitive?.contentOrNull ?: UUID.randomUUID().toString(),
                                    tool = ev["tool"]?.jsonPrimitive?.contentOrNull ?: "",
                                    argsJson = ev["args"]?.toString() ?: "{}",
                                    previewJson = ev["preview"]?.toString() ?: "{}",
                                ),
                            )
                        }
                        "error" -> {
                            completed = true
                            publish(
                                AssistantStreamEvent.Error(
                                    message = ev["message"]?.jsonPrimitive?.contentOrNull ?: "助手出错",
                                    kind = ev["kind"]?.jsonPrimitive?.contentOrNull,
                                ),
                            )
                        }
                        "done" -> {
                            completed = true
                            val added = ev["messages"]?.let { m ->
                                if (m is JsonArray) m.map { it.toString() } else emptyList()
                            } ?: emptyList()
                            val aborted = ev["aborted"]?.jsonPrimitive?.booleanOrNull == true
                            publish(AssistantStreamEvent.Done(added, aborted))
                        }
                    }
                    if (completed) break
                }
                if (!completed && !call.isCanceled()) publish(AssistantStreamEvent.Error("连接中断，回复未完成"))
                    }
                } catch (error: Exception) {
                    if (call.isCanceled()) trySend(AssistantStreamEvent.Done(emptyList(), aborted = true))
                    else trySend(AssistantStreamEvent.Error(error.message ?: "连接中断"))
                } finally {
                    close()
                }
            }
        })
        awaitClose {
            call.cancel()
            if (activeCall === call) activeCall = null
        }
    }

    suspend fun applyProposal(
        serverUrl: String,
        token: String,
        tool: String,
        argsJson: String,
        idempotencyKey: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = serverUrl.trimEnd('/')
            val argsObj = runCatching { json.parseToJsonElement(argsJson).jsonObject }.getOrElse { buildJsonObject {} }
            val reqBody = buildJsonObject {
                put("tool", tool)
                put("args", argsObj)
                put("key", idempotencyKey)
            }
            val req = Request.Builder()
                .url("$base/api/sync/v1/assistant/apply")
                .header("Authorization", "Bearer $token")
                .header("X-Locale", "zh-CN")
                .post(reqBody.toString().toRequestBody(jsonMedia))
                .build()
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val err = runCatching { json.parseToJsonElement(text).jsonObject["error"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                    error(err ?: "保存失败 (HTTP ${resp.code})")
                }
                text
            }
        }
    }

    /** Convert a `create_subscription` draft proposal into a prefilled `SubscriptionDto` for inline editing. */
    fun draftToSubscription(proposal: ProposalUi, defaultCurrency: String, today: LocalDate): SubscriptionDto? {
        val obj = runCatching { json.parseToJsonElement(proposal.argsJson).jsonObject }.getOrNull() ?: return null
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val price = obj["price"]?.jsonPrimitive?.doubleOrNull ?: 0.0
        val currency = obj["currency"]?.jsonPrimitive?.contentOrNull?.uppercase() ?: defaultCurrency
        val cycObj = obj["cycle"]?.let { if (it is JsonObject) it else null }
        val cycle = CycleDto(
            unit = cycObj?.get("unit")?.jsonPrimitive?.contentOrNull ?: "month",
            every = cycObj?.get("every")?.jsonPrimitive?.intOrNull ?: 1,
        )
        val introObj = obj["intro"]?.let { if (it is JsonObject) it else null }
        val intro = if (introObj != null) {
            val ip = introObj["price"]?.jsonPrimitive?.doubleOrNull
            val iu = introObj["until"]?.jsonPrimitive?.contentOrNull
            if (ip != null && !iu.isNullOrBlank()) IntroOfferDto(ip, iu) else null
        } else null
        return SubscriptionDto(
            id = obj["id"]?.jsonPrimitive?.contentOrNull ?: ("sub_" + UUID.randomUUID().toString().take(8)),
            name = name,
            category = obj["category"]?.jsonPrimitive?.contentOrNull ?: "工具",
            price = price,
            currency = currency,
            cycle = cycle,
            renewal = obj["renewal"]?.jsonPrimitive?.contentOrNull,
            billing = obj["billing"]?.jsonPrimitive?.contentOrNull,
            start = obj["start"]?.jsonPrimitive?.contentOrNull ?: BillingEngine.formatDate(today),
            nextDue = obj["next_due"]?.jsonPrimitive?.contentOrNull,
            status = obj["status"]?.jsonPrimitive?.contentOrNull ?: "active",
            trialEnd = obj["trial_end"]?.jsonPrimitive?.contentOrNull,
            methodId = obj["method"]?.jsonPrimitive?.contentOrNull,
            region = obj["region"]?.jsonPrimitive?.contentOrNull,
            icon = obj["icon"]?.jsonPrimitive?.contentOrNull,
            url = obj["url"]?.jsonPrimitive?.contentOrNull,
            manageUrl = obj["manage_url"]?.jsonPrimitive?.contentOrNull,
            datacenter = obj["datacenter"]?.jsonPrimitive?.contentOrNull,
            account = obj["account"]?.jsonPrimitive?.contentOrNull,
            notes = obj["notes"]?.jsonPrimitive?.contentOrNull,
            planToDrop = obj["plan_to_drop"]?.jsonPrimitive?.booleanOrNull,
            intro = intro,
        )
    }

    companion object {
        fun verificationWarning(response: String): String? = runCatching {
            val result = Json.parseToJsonElement(response).jsonObject
            val verification = result["verification"] as? JsonObject
            if (verification?.get("status")?.jsonPrimitive?.contentOrNull == "unverified")
                "服务端已执行，但保存结果尚未核实，请同步后检查账本。" else null
        }.getOrElse { "服务端已响应，请同步后检查保存结果。" }

        private fun defaultHttp() = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(240, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        fun toolLabelZh(tool: String): String = when (tool) {
            "create_subscription" -> "新建订阅"
            "update_subscription" -> "修改订阅"
            "save_subscription" -> "保存订阅"
            "change_price" -> "调整价格"
            "change_plan" -> "变更方案 / 续费"
            "set_status" -> "更改状态"
            "record_payment" -> "记录付款"
            "delete_payment" -> "删除付款"
            "delete_subscription" -> "删除订阅"
            "record_transfer" -> "记录转让"
            "record_resale" -> "记录转卖"
            "set_share" -> "设置合租"
            "save_share_member" -> "保存合租成员"
            "remove_share_member" -> "移除合租成员"
            "record_receivable" -> "记录收款"
            "update_payment_method" -> "支付方式"
            "save_category" -> "管理分类"
            "save_person" -> "保存联系人"
            "update_settings" -> "更新设置"
            "list_subscriptions" -> "查询订阅列表"
            "get_subscription" -> "读取订阅详情"
            "get_insights" -> "账本分析"
            "spending_stats" -> "支出统计"
            "get_carpool" -> "查询合租"
            "list_categories" -> "读取分类"
            "search_services" -> "匹配服务图标"
            "search_app_store" -> "检索应用商店"
            else -> tool
        }

        /** Extract human-readable summary lines for a proposal card. */
        fun summarizeProposal(json: Json, proposal: ProposalUi): Pair<String, List<String>> {
            val args = runCatching { json.parseToJsonElement(proposal.argsJson).jsonObject }.getOrNull()
            val preview = runCatching { json.parseToJsonElement(proposal.previewJson).jsonObject }.getOrNull()
            val subPreview = preview?.get("subscription")?.let { if (it is JsonObject) it else null }
            val title = args?.get("name")?.jsonPrimitive?.contentOrNull
                ?: subPreview?.get("name")?.jsonPrimitive?.contentOrNull
                ?: args?.get("subscription")?.jsonPrimitive?.contentOrNull
                ?: toolLabelZh(proposal.tool)
            val lines = mutableListOf<String>()
            val price = args?.get("price")?.jsonPrimitive?.doubleOrNull
            val currency = args?.get("currency")?.jsonPrimitive?.contentOrNull
            val cyc = args?.get("cycle")?.let { if (it is JsonObject) it else null }
            if (price != null && !currency.isNullOrBlank()) {
                val unit = cyc?.get("unit")?.jsonPrimitive?.contentOrNull ?: "month"
                val every = cyc?.get("every")?.jsonPrimitive?.intOrNull ?: 1
                val cycText = BillingEngine.cycleShortLabel(CycleDto(unit, every), true)
                lines.add("${BillingEngine.formatMoney(price, currency)} · $cycText")
            }
            args?.get("start")?.jsonPrimitive?.contentOrNull?.let { lines.add("开始日：$it") }
            args?.get("next_due")?.jsonPrimitive?.contentOrNull?.let { lines.add("下次到期：$it") }
            args?.get("category")?.jsonPrimitive?.contentOrNull?.let { lines.add("分类：$it") }
            args?.get("action")?.jsonPrimitive?.contentOrNull?.let { lines.add("动作：$it") }
            args?.get("amount")?.jsonPrimitive?.doubleOrNull?.let { amt ->
                val dt = args["date"]?.jsonPrimitive?.contentOrNull.orEmpty()
                lines.add("金额：$amt" + if (dt.isNotBlank()) "（$dt）" else "")
            }
            val changed = preview?.get("changed")?.let { if (it is JsonArray) it.mapNotNull { x -> x.jsonPrimitive.contentOrNull } else null }
            if (!changed.isNullOrEmpty() && lines.isEmpty()) {
                lines.add("变更字段：${changed.joinToString("、")}")
            }
            return title to lines
        }
    }
}
