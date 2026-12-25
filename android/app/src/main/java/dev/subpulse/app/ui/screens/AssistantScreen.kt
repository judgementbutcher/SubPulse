package dev.subpulse.app.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.data.sync.AssistantClient
import dev.subpulse.app.data.sync.AssistantConfigInfo
import dev.subpulse.app.data.sync.AssistantStreamEvent
import dev.subpulse.app.data.sync.ChatMessageUi
import dev.subpulse.app.data.sync.ProposalUi
import dev.subpulse.app.data.sync.SavedChatThread
import dev.subpulse.app.data.sync.SubPulseRepository
import dev.subpulse.app.data.sync.ToolCallUi
import dev.subpulse.app.data.sync.chatStorageKey
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.ui.components.CircleActionButton
import dev.subpulse.app.ui.components.ClaudeMenuGlyph
import dev.subpulse.app.ui.components.PrimaryPillButton
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubPulseCard
import dev.subpulse.app.ui.components.SubPulseLogoMark
import dev.subpulse.app.ui.components.imageSampleSize
import dev.subpulse.app.ui.components.maskServerEndpoint
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.random.Random

private data class WelcomeVariant(val title: String, val body: String)

/** Aligned with Web `shared/locales/zh-CN/assistant.json` `welcome.variants`. */
private val WELCOME_VARIANTS = listOf(
    WelcomeVariant("把账单、截图直接丢给我", "粘贴 App Store 收据、扣款短信、订阅截图或任意文字，我整理成草稿，你确认后记进账本。"),
    WelcomeVariant("这个月的钱都去哪了？", "问我本月要扣多少、哪几笔最贵，或今年一共花了多少，我直接从账本里查给你。"),
    WelcomeVariant("扣款短信，交给我就行", "银行、支付宝或运营商的扣款通知直接贴进来，我认出订阅与金额，帮你记一笔。"),
    WelcomeVariant("一张截图，记下一整页订阅", "App Store 订阅列表、会员中心页面都可以发我，我会逐项拆成草稿等你确认。"),
    WelcomeVariant("涨价了？告诉我从哪天起", "说一句「Netflix 下个月起 17.99」，我就从那天起改价，之前的扣款记录保持原样。"),
    WelcomeVariant("不想续了，说一声就好", "到期不续、立即停用还是被服务方封号，我都能区分，退款也能一起记上。"),
    WelcomeVariant("合租的账，我来算", "告诉我每人多少、谁交了钱，我帮你记成员和收款，谁还欠多少一目了然。"),
    WelcomeVariant("翻出一年的账单表？", "按月份排好的账单表格直接贴进来，每一列都会建成订阅并记进历史扣款。"),
    WelcomeVariant("哪些订阅可以砍掉？", "问我最近没在用的、重复的或涨价最多的订阅，我从账本里帮你挑出来。"),
    WelcomeVariant("下周有哪些要扣款？", "问我接下来几天或本月剩下的扣款，按日期列给你，提前把钱准备好。"),
    WelcomeVariant("把外币订阅也算清楚", "外币价格照原币记，按当天汇率换算成本位币，卡上实扣金额也能一并记下。"),
    WelcomeVariant("收据邮件，复制全文就行", "Apple、Google、Spotify 的收据邮件不用挑重点，整段复制进来我自己找。"),
    WelcomeVariant("记录用了好几年的老订阅", "说「从 2021 年开始用，后来涨价到 18」，我按时间补齐历史，累计花费才准确。"),
    WelcomeVariant("今年订阅花了多少？", "问我今年、去年或任意一段时间的支出，按分类或支付方式拆开给你看。"),
    WelcomeVariant("试用期别忘了取消", "告诉我试用到哪天，我把试用结束日记上，到期前你就能收到提醒。"),
    WelcomeVariant("帮别人代付也记得清", "替家人或朋友付的订阅，说一声我就记成代付，付了多少、收回多少分开算。"),
    WelcomeVariant("换了地区或套餐？", "从美区换到土区、从个人版升到家庭版，告诉我哪天换的，我按新套餐继续算，旧的历史保留。"),
    WelcomeVariant("随口一问也行", "「我订阅最久的是哪个」「哪张卡扣得最多」，我查完账本再回答你。"),
    WelcomeVariant("每一笔都由你确认", "我只出草稿，新增、改价、停用都会先变成卡片，你点确认才真正写进账本。"),
    WelcomeVariant("从这里开始记账", "发一条收据、一张截图，或者直接告诉我你订了什么，剩下的整理交给我。"),
)

private data class SuggestionItem(
    val icon: ImageVector,
    val title: String,
    val hint: String,
    val action: String, // "prefill" | "image" | "send"
    val prompt: String = "",
)

/** Aligned with Web `shared/locales/zh-CN/assistant.json` `suggest.*`. */
private val ASSISTANT_SUGGESTIONS = listOf(
    SuggestionItem(
        icon = Icons.Rounded.ReceiptLong,
        title = "粘贴一封收据",
        hint = "App Store 或扣款邮件",
        action = "prefill",
        prompt = "帮我把这封收据记成订阅：\n",
    ),
    SuggestionItem(
        icon = Icons.Rounded.Image,
        title = "发一张截图",
        hint = "订阅管理或账单页面",
        action = "image",
    ),
    SuggestionItem(
        icon = Icons.Rounded.CalendarMonth,
        title = "这个月要扣多少？",
        hint = "列出本月剩下的扣款",
        action = "send",
        prompt = "这个月还要扣哪些订阅？一共多少钱？",
    ),
    SuggestionItem(
        icon = Icons.Rounded.TrendingUp,
        title = "最近谁涨价了？",
        hint = "找出过去一年涨价项",
        action = "send",
        prompt = "过去一年哪些订阅涨价了？各涨了多少？",
    ),
)

/**
 * Android AI Assistant screen combining Claude mobile's calm dark canvas & capsule composer
 * with 1:1 SubPulse Web `Assistant.tsx` capabilities:
 * - Centered glowing emblem, rotating contextual greeting, compact translucent status pill
 * - Grouped top-right circular pill actions (history / AI setup / new chat)
 * - Floating bottom rounded capsule composer with `+`, borderless expanding input, circular `↑`/`■`, model chip & disclaimer
 * - Streams reasoning, tool calls, clean canvas Markdown prose, and interactive draft confirmation cards via SSE
 * - Auto-rechecks server AI config when returning from Web configuration in the browser
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AssistantScreen(
    repository: SubPulseRepository,
    settings: SyncedSettingsDto,
    serverUrl: String?,
    syncToken: String?,
    isPaired: Boolean,
    initialPrompt: String? = null,
    onConsumeInitialPrompt: () -> Unit = {},
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditDraftSub: (SubscriptionDto) -> Unit,
    onAfterApply: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val storageKey = remember(serverUrl, syncToken) { chatStorageKey(serverUrl, syncToken) }
    val client = remember(storageKey) { AssistantClient() }
    val today = remember(settings.timezone) { BillingEngine.todayIn(settings.timezone) }
    val welcome = remember { WELCOME_VARIANTS[Random.nextInt(WELCOME_VARIANTS.size)] }

    var config by remember(storageKey) { mutableStateOf<AssistantConfigInfo?>(null) }
    var loadingConfig by remember(storageKey) { mutableStateOf(false) }

    var threads by remember(storageKey) { mutableStateOf<List<SavedChatThread>>(emptyList()) }
    var legacyThreads by remember(storageKey) { mutableStateOf<List<SavedChatThread>>(emptyList()) }
    var activeThreadId by remember(storageKey) { mutableStateOf(UUID.randomUUID().toString()) }
    var messages by remember(storageKey) { mutableStateOf<List<ChatMessageUi>>(emptyList()) }
    var apiHistory by remember(storageKey) { mutableStateOf<List<String>>(emptyList()) }
    var inputText by remember(storageKey) { mutableStateOf("") }
    var pendingImages by remember(storageKey) { mutableStateOf<List<String>>(emptyList()) }
    var streaming by remember(storageKey) { mutableStateOf(false) }
    var applyingBatch by remember(storageKey) { mutableStateOf(false) }
    var streamJob by remember(storageKey) { mutableStateOf<Job?>(null) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showSetupSheet by remember { mutableStateOf(false) }
    var copiedWebUrl by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val historyLock = remember(storageKey) { Mutex() }
    val threadsSerializer = remember { ListSerializer(SavedChatThread.serializer()) }
    val isConfigured = isPaired && config?.configured == true
    val webAssistantUrl = remember(serverUrl) {
        serverUrl?.trim()?.trimEnd('/')?.takeIf { it.startsWith("http") }?.let { "$it/assistant" }
    }

    DisposableEffect(client) {
        onDispose { streamJob?.cancel(); client.cancelActiveStream() }
    }

    suspend fun refreshConfig() {
        if (isPaired && !serverUrl.isNullOrBlank() && !syncToken.isNullOrBlank()) {
            loadingConfig = true
            config = client.fetchConfig(serverUrl, syncToken)
            loadingConfig = false
        } else {
            config = AssistantConfigInfo(configured = false)
        }
    }

    suspend fun accessHistory(action: suspend () -> Unit) {
        try {
            historyLock.withLock { action() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: android.database.sqlite.SQLiteException) {
            android.widget.Toast.makeText(context, "读写本机对话失败，请检查存储空间后重试", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    suspend fun persistCurrentThread(threadId: String) = accessHistory {
        if (threadId != activeThreadId || messages.isEmpty()) return@accessHistory
        val title = messages.firstOrNull { it.role == "user" }?.text?.trim()?.take(26).orEmpty().ifBlank { "图片账单识别" }
        val updated = SavedChatThread(
            id = threadId,
            title = title,
            updatedAtMs = System.currentTimeMillis(),
            messages = messages.map { message ->
                message.copy(streaming = false, proposals = message.proposals.map {
                    if (it.state == "applying") it.copy(state = "error", error = "上次保存结果待核对，请先同步账本") else it
                })
            },
            apiHistoryJson = apiHistory,
        )
        val merged = (listOf(updated) + threads.filter { it.id != threadId }).take(20)
        withContext(Dispatchers.IO) {
            repository.putKvRaw(storageKey, client.json.encodeToString(threadsSerializer, merged))
        }
        if (threadId == activeThreadId) threads = merged
    }

    LaunchedEffect(storageKey) {
        accessHistory {
            suspend fun load(key: String) = withContext(Dispatchers.IO) {
                val raw = repository.getKvRaw(key) ?: return@withContext emptyList<SavedChatThread>()
                runCatching { client.json.decodeFromString(threadsSerializer, raw) }.getOrDefault(emptyList())
            }
            threads = load(storageKey)
            legacyThreads = load(SubPulseRepository.KV_LOCAL_CHATS)
        }
    }

    LaunchedEffect(serverUrl, syncToken, isPaired) {
        refreshConfig()
    }

    // Automatically re-check AI config when returning from configuring in the browser
    DisposableEffect(lifecycleOwner, serverUrl, syncToken, isPaired) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && isPaired && config?.configured != true) {
                scope.launch { refreshConfig() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(initialPrompt) {
        if (!initialPrompt.isNullOrBlank()) {
            inputText = initialPrompt
            onConsumeInitialPrompt()
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length, messages.lastOrNull()?.proposals?.size) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.lastIndex) }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val destination = activeThreadId
        scope.launch {
            val encoded = withContext(Dispatchers.IO) {
                uris.take(4).mapNotNull { uri -> encodeImageUriToDataUrl(context, uri) }
            }
            if (destination == activeThreadId && encoded.isNotEmpty()) {
                pendingImages = (pendingImages + encoded).take(4)
            }
        }
    }

    fun startNewChat() {
        streamJob?.cancel()
        client.cancelActiveStream()
        streaming = false
        activeThreadId = UUID.randomUUID().toString()
        messages = emptyList()
        apiHistory = emptyList()
        inputText = ""
        pendingImages = emptyList()
    }

    fun sendMessage(overrideText: String? = null) {
        if (!isConfigured) {
            showSetupSheet = true
            return
        }
        val textToSend = (overrideText ?: inputText).trim()
        val imgsToSend = if (overrideText != null) emptyList() else pendingImages
        if (applyingBatch || streaming || (textToSend.isEmpty() && imgsToSend.isEmpty())) return
        val baseUrl = serverUrl ?: return
        val token = syncToken ?: return

        val userMsg = ChatMessageUi(role = "user", text = textToSend, images = imgsToSend)
        val assistantMsgId = UUID.randomUUID().toString()
        val assistantPlaceholder = ChatMessageUi(id = assistantMsgId, role = "assistant", streaming = true)
        messages = messages + userMsg + assistantPlaceholder
        if (overrideText == null) {
            inputText = ""
            pendingImages = emptyList()
        }
        streaming = true

        val threadId = activeThreadId
        val historyBefore = apiHistory
        streamJob = scope.launch {
            try {
                var newHistory = historyBefore
                client.streamChat(
                    serverUrl = baseUrl,
                    token = token,
                    historyJson = historyBefore,
                    text = textToSend,
                    images = imgsToSend,
                    sessionId = threadId,
                ).collect { ev ->
                    if (activeThreadId != threadId) return@collect
                    messages = messages.map { m ->
                        if (m.id != assistantMsgId) return@map m
                        when (ev) {
                            is AssistantStreamEvent.Reasoning -> m.copy(reasoning = m.reasoning + ev.delta)
                            is AssistantStreamEvent.TextDelta -> m.copy(text = m.text + ev.delta)
                            is AssistantStreamEvent.Step -> m
                            is AssistantStreamEvent.ToolUpdate -> {
                                val exists = m.tools.any { it.id == ev.id }
                                val updatedTools = if (exists) {
                                    m.tools.map { t -> if (t.id == ev.id) t.copy(status = ev.status, error = ev.error) else t }
                                } else {
                                    m.tools + ToolCallUi(ev.id, ev.name, ev.status, ev.error)
                                }
                                m.copy(tools = updatedTools)
                            }
                            is AssistantStreamEvent.Proposal -> {
                                m.copy(
                                    proposals = m.proposals + ProposalUi(
                                        id = ev.id,
                                        tool = ev.tool,
                                        argsJson = ev.argsJson,
                                        previewJson = ev.previewJson,
                                    ),
                                )
                            }
                            is AssistantStreamEvent.Error -> m.copy(error = safeAssistantError(ev.message), streaming = false)
                            is AssistantStreamEvent.Done -> {
                                if (ev.addedMessagesJson.isNotEmpty()) {
                                    newHistory = historyBefore + ev.addedMessagesJson
                                }
                                m.copy(streaming = false)
                            }
                        }
                    }
                }
                if (activeThreadId != threadId) return@launch
                apiHistory = newHistory
                persistCurrentThread(threadId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } finally {
                if (activeThreadId == threadId) {
                    streaming = false
                    messages = messages.map { if (it.id == assistantMsgId) it.copy(streaming = false) else it }
                }
            }
        }
    }

    fun applySingleProposal(msgId: String, proposal: ProposalUi) {
        if (applyingBatch || streaming) return
        val threadId = activeThreadId
        val baseUrl = serverUrl ?: return
        val token = syncToken ?: return
        val current = messages.find { it.id == msgId }?.proposals?.find { it.id == proposal.id } ?: return
        if (current.state != "pending" && current.state != "error") return

        fun updateProposal(transform: (ProposalUi) -> ProposalUi) {
            messages = messages.map { m ->
                if (m.id != msgId) m
                else m.copy(proposals = m.proposals.map { p -> if (p.id == proposal.id) transform(p) else p })
            }
        }

        updateProposal { it.copy(state = "applying", error = null) }
        scope.launch {
            val res = client.applyProposal(baseUrl, token, proposal.tool, proposal.argsJson, proposal.idempotencyKey)
            if (threadId != activeThreadId) {
                onAfterApply()
                return@launch
            }
            res.fold(
                onSuccess = { response ->
                    updateProposal { it.copy(state = "applied", error = AssistantClient.verificationWarning(response)) }
                    val confirmNote = """{"role":"user","content":"[note] The user confirmed ${proposal.tool} (${proposal.id})."}"""
                    apiHistory = apiHistory + confirmNote
                    persistCurrentThread(threadId)
                    onAfterApply()
                },
                onFailure = { _ ->
                    updateProposal { it.copy(state = "error", error = "保存结果未知，请先同步账本核对") }
                },
            )
        }
    }

    fun dismissProposal(msgId: String, proposalId: String) {
        messages = messages.map { m ->
            if (m.id != msgId) m
            else m.copy(proposals = m.proposals.map { p -> if (p.id == proposalId && p.state in listOf("pending", "error")) p.copy(state = "dismissed") else p })
        }
        val destination = activeThreadId
        scope.launch { persistCurrentThread(destination) }
    }

    fun applyAllInMessage(msgId: String) {
        val threadId = activeThreadId
        val msg = messages.firstOrNull { it.id == msgId } ?: return
        val pending = msg.proposals.filter { it.state == "pending" || it.state == "error" }
        val baseUrl = serverUrl ?: return
        val token = syncToken ?: return
        if (pending.isEmpty() || applyingBatch || streaming) return
        applyingBatch = true

        scope.launch {
            var anyApplied = false
            for (p in pending) {
                if (threadId != activeThreadId) return@launch
                val current = messages.find { it.id == msgId }?.proposals?.find { it.id == p.id } ?: continue
                if (current.state != "pending" && current.state != "error") continue
                messages = messages.map { m ->
                    if (m.id != msgId) m else m.copy(proposals = m.proposals.map { if (it.id == p.id) it.copy(state = "applying", error = null) else it })
                }
                val res = client.applyProposal(baseUrl, token, p.tool, p.argsJson, p.idempotencyKey)
                if (threadId != activeThreadId) {
                    onAfterApply()
                    return@launch
                }
                res.fold(
                    onSuccess = { response ->
                        anyApplied = true
                        messages = messages.map { m ->
                            if (m.id != msgId) m else m.copy(proposals = m.proposals.map { if (it.id == p.id) it.copy(state = "applied", error = AssistantClient.verificationWarning(response)) else it })
                        }
                        apiHistory = apiHistory + """{"role":"user","content":"[note] The user confirmed ${p.tool} (${p.id})."}"""
                    },
                    onFailure = { _ ->
                        messages = messages.map { m ->
                            if (m.id != msgId) m else m.copy(proposals = m.proposals.map { if (it.id == p.id) it.copy(state = "error", error = "保存结果未知，请先同步账本核对") else it })
                        }
                    },
                )
            }
            persistCurrentThread(threadId)
            if (anyApplied) onAfterApply()
        }.invokeOnCompletion { applyingBatch = false }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sp.bg)
            .imePadding(),
    ) {
        // Minimal Claude-inspired top bar: `=` circle left, grouped pill actions right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CircleActionButton(onClick = onOpenDrawer) {
                ClaudeMenuGlyph(tint = sp.label)
            }

            if (messages.isNotEmpty()) {
                val activeTitle = remember(threads, activeThreadId, messages.firstOrNull()?.text) {
                    threads.firstOrNull { it.id == activeThreadId }?.title
                        ?: messages.firstOrNull { it.role == "user" }?.text?.trim()?.take(20)
                        ?: "AI 助手"
                }
                Text(
                    text = activeTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = sp.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }

            // Grouped circular action capsule (exact Claude mobile aesthetic)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = sp.card2,
                border = BorderStroke(0.6.dp, sp.border),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (threads.isNotEmpty() || legacyThreads.isNotEmpty()) {
                        IconButton(
                            onClick = { showHistorySheet = true },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = "历史对话", tint = sp.label, modifier = Modifier.size(20.dp))
                        }
                    }
                    IconButton(
                        onClick = {
                            copiedWebUrl = false
                            showSetupSheet = true
                        },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "AI 设置", tint = sp.label, modifier = Modifier.size(19.dp))
                    }
                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = ::startNewChat,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "新对话", tint = sp.label, modifier = Modifier.size(21.dp))
                        }
                    }
                }
            }
        }

        // Main breathing canvas
        if (messages.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Soft ambient radial glow behind SubPulse emblem (matching Web Assistant)
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(104.dp)) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        sp.accent.copy(alpha = 0.24f),
                                        Color(0xFF0EA5E9).copy(alpha = 0.08f),
                                        Color.Transparent,
                                    ),
                                ),
                                shape = CircleShape,
                            ),
                    )
                    SubPulseLogoMark(size = 56.dp)
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = welcome.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 23.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp,
                    ),
                    color = sp.label,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = welcome.body,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                    color = sp.label2,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 310.dp),
                )

                Spacer(Modifier.height(20.dp))

                // Claude-inspired translucent status/action pill (`Free 套餐 · 升级` / Web `配置 AI 服务`)
                when {
                    !isPaired -> {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = sp.card2,
                            border = BorderStroke(0.7.dp, sp.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onOpenSettings),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("离线模式", style = MaterialTheme.typography.labelLarge, color = sp.label2)
                                Text("·", color = sp.label3)
                                Text("连接服务器", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = sp.label)
                            }
                        }
                    }
                    loadingConfig && config == null -> {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = sp.card2,
                            border = BorderStroke(0.7.dp, sp.border),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = sp.label2)
                                Text("正在检测 AI 服务…", style = MaterialTheme.typography.labelLarge, color = sp.label2)
                            }
                        }
                    }
                    !isConfigured -> {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = sp.card2,
                            border = BorderStroke(0.7.dp, sp.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    copiedWebUrl = false
                                    showSetupSheet = true
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Icon(Icons.Rounded.Key, contentDescription = null, tint = sp.label2, modifier = Modifier.size(15.dp))
                                Text("未配置 AI 服务", style = MaterialTheme.typography.labelLarge, color = sp.label2)
                                Text("·", color = sp.label3)
                                Text("配置说明", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = sp.label)
                            }
                        }
                    }
                    else -> {
                        // Subtle configured model pill + 2×2 Web-aligned suggestion grid
                        val modelLabel = config?.model?.takeIf { it.isNotBlank() }
                        if (modelLabel != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = sp.card2,
                                border = BorderStroke(0.6.dp, sp.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        copiedWebUrl = false
                                        showSetupSheet = true
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(sp.gain),
                                    )
                                    Text(
                                        text = modelLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = sp.label2,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.height(22.dp))
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ASSISTANT_SUGGESTIONS.chunked(2).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    rowItems.forEach { item ->
                                        SuggestionCard(
                                            item = item,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                when (item.action) {
                                                    "image" -> imagePicker.launch("image/*")
                                                    "prefill" -> inputText = item.prompt
                                                    else -> sendMessage(item.prompt)
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(messages, key = { it.id }) { msg ->
                    if (msg.role == "user") {
                        UserBubble(msg)
                    } else {
                        AssistantBubble(
                            msg = msg,
                            client = client,
                            onCopy = { clipboard.setText(AnnotatedString(msg.text)) },
                            onConfirmProposal = { p -> applySingleProposal(msg.id, p) },
                            onDismissProposal = { pid -> dismissProposal(msg.id, pid) },
                            onEditProposal = { p ->
                                client.draftToSubscription(p, settings.baseCurrency, today)?.let(onEditDraftSub)
                            },
                            onConfirmAll = { applyAllInMessage(msg.id) },
                        )
                    }
                }
            }
        }

        // Bottom floating Claude-style rounded capsule composer + tiny disclaimer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = sp.card,
                border = BorderStroke(0.8.dp, sp.border),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (pendingImages.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pendingImages.forEachIndexed { idx, dataUrl ->
                                val bmp = remember(dataUrl) { decodeDataUrlThumb(dataUrl) }
                                Box(modifier = Modifier.size(56.dp)) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp,
                                            contentDescription = "附件图片",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(19.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.72f))
                                            .clickable { pendingImages = pendingImages.filterIndexed { i, _ -> i != idx } },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "移除", tint = Color.White, modifier = Modifier.size(12.dp))
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Left `+` attach button (tapping when unconfigured opens AI setup sheet)
                        IconButton(
                            onClick = {
                                when {
                                    !isPaired -> onOpenSettings()
                                    !isConfigured -> {
                                        copiedWebUrl = false
                                        showSetupSheet = true
                                    }
                                    else -> imagePicker.launch("image/*")
                                }
                            },
                            enabled = !streaming && (!isConfigured || pendingImages.size < 4),
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "添加截图",
                                tint = if (isConfigured && !streaming) sp.label else sp.label3,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        // Borderless expanding input matching Claude mobile capsule
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (inputText.isEmpty()) {
                                Text(
                                    text = when {
                                        !isPaired -> "先连接服务器"
                                        !isConfigured -> "先配置 AI API Key"
                                        else -> "粘贴文字或截图，或问点什么…"
                                    },
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                                    color = sp.label3,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                enabled = isConfigured && !streaming,
                                maxLines = 5,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.5.sp,
                                    color = sp.label,
                                    lineHeight = 22.sp,
                                ),
                                cursorBrush = SolidColor(sp.accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        // Right circular send (`↑`) / stop (`■`) button
                        if (streaming) {
                            Surface(
                                shape = CircleShape,
                                color = sp.pillBg,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .clickable { client.cancelActiveStream() },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Stop, contentDescription = "停止", tint = sp.pillText, modifier = Modifier.size(18.dp))
                                }
                            }
                        } else {
                            val canSend = isConfigured && !applyingBatch && (inputText.isNotBlank() || pendingImages.isNotEmpty())
                            Surface(
                                shape = CircleShape,
                                color = if (canSend) sp.pillBg else sp.card2,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        when {
                                            !isPaired -> onOpenSettings()
                                            !isConfigured -> {
                                                copiedWebUrl = false
                                                showSetupSheet = true
                                            }
                                            canSend -> sendMessage()
                                        }
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.ArrowUpward,
                                        contentDescription = "发送",
                                        tint = if (canSend) sp.pillText else sp.label3,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Quiet model chip inside capsule bottom when messages exist (matching Web composer)
                    if (messages.isNotEmpty() && !config?.model.isNullOrBlank()) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = sp.card2,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        copiedWebUrl = false
                                        showSetupSheet = true
                                    },
                            ) {
                                Text(
                                    text = config?.model.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = sp.label3,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "由 AI 生成，添加前请核对金额与日期。",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = sp.label3,
                textAlign = TextAlign.Center,
            )
        }
    }

    // AI Model Status & Web Config Sheet (sync token intentionally cannot write API keys)
    if (showSetupSheet) {
        ModalBottomSheet(onDismissRequest = { showSetupSheet = false }, containerColor = sp.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("AI 服务状态", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                    StatusPill(
                        text = when {
                            !isPaired -> "未连接"
                            isConfigured -> "已就绪"
                            else -> "未配置"
                        },
                        color = when {
                            isConfigured -> sp.gain
                            !isPaired -> sp.orange
                            else -> sp.label2
                        },
                        containerColor = when {
                            isConfigured -> sp.gainSoft
                            !isPaired -> sp.orangeSoft
                            else -> sp.card2
                        },
                    )
                }

                SubPulseCard(cornerRadius = 16.dp) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!serverUrl.isNullOrBlank()) {
                            Text("服务器", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                            Text(maskServerEndpoint(serverUrl), style = MaterialTheme.typography.bodySmall, color = sp.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (isConfigured) {
                            Spacer(Modifier.height(2.dp))
                            Text("当前模型", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                            Text(
                                listOfNotNull(config?.provider?.takeIf { it.isNotBlank() }, config?.model?.takeIf { it.isNotBlank() })
                                    .joinToString(" · ")
                                    .ifBlank { "服务端默认模型" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = sp.label,
                            )
                        } else {
                            Text(
                                if (!isPaired) "扫码配对 SubPulse Web 端后，即可在手机上使用与 Web 端相同的 AI 助手。"
                                else "为保障安全，设备同步令牌不能修改服务端 API Key。请前往 SubPulse Web 端的「AI 助手 → AI 设置」完成配置，切回本应用后会自动重新检测。",
                                style = MaterialTheme.typography.bodySmall,
                                color = sp.label2,
                                lineHeight = 19.sp,
                            )
                        }
                    }
                }

                if (!isPaired) {
                    PrimaryPillButton(
                        text = "前往设置配对",
                        onClick = {
                            showSetupSheet = false
                            onOpenSettings()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    PrimaryPillButton(
                        text = if (loadingConfig) "检测中…" else "重新检测",
                        leadingIcon = Icons.Rounded.Refresh,
                        enabled = !loadingConfig,
                        onClick = {
                            scope.launch { refreshConfig() }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (webAssistantUrl != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(webAssistantUrl))
                                    copiedWebUrl = true
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f).height(44.dp),
                            ) {
                                Icon(
                                    if (copiedWebUrl) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (copiedWebUrl) "已复制" else "复制地址", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webAssistantUrl)))
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f).height(44.dp),
                            ) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("浏览器配置", maxLines = 1)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showHistorySheet) {
        ModalBottomSheet(onDismissRequest = { showHistorySheet = false }, containerColor = sp.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("历史对话 (${threads.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                    TextButton(
                        onClick = {
                            startNewChat()
                            threads = emptyList()
                            scope.launch {
                                accessHistory {
                                    repository.deleteKvRaw(storageKey)
                                    threads = emptyList()
                                }
                            }
                            showHistorySheet = false
                        },
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = sp.loss, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("清空", color = sp.loss)
                    }
                }
                if (legacyThreads.isNotEmpty()) {
                    Text("旧版对话仍保存在本机，可能来自其他服务器。导入后可在当前服务器中继续使用。", style = MaterialTheme.typography.bodySmall, color = sp.label2)
                    TextButton(
                        onClick = {
                            val imported = legacyThreads
                            scope.launch {
                                accessHistory {
                                    val merged = (threads + imported).distinctBy { it.id }.take(20)
                                    repository.putKvRaw(storageKey, client.json.encodeToString(threadsSerializer, merged))
                                    threads = merged
                                    legacyThreads = emptyList()
                                }
                            }
                        },
                    ) { Text("导入本机旧版对话") }
                }
                threads.forEach { t ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (t.id == activeThreadId) sp.accentSoft else sp.card2)
                            .clickable {
                                streamJob?.cancel()
                                client.cancelActiveStream()
                                streaming = false
                                inputText = ""
                                pendingImages = emptyList()
                                activeThreadId = t.id
                                messages = t.messages
                                apiHistory = t.apiHistoryJson
                                showHistorySheet = false
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(t.title, style = MaterialTheme.typography.bodyMedium, color = sp.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${t.messages.size} 条", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SuggestionCard(
    item: SuggestionItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = sp.card,
        border = BorderStroke(0.6.dp, sp.border),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(item.icon, contentDescription = null, tint = sp.label2, modifier = Modifier.size(17.dp))
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = sp.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.hint,
                style = MaterialTheme.typography.labelSmall,
                color = sp.label3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun UserBubble(msg: ChatMessageUi) {
    val sp = LocalSubPulseColors.current
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Surface(
            shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
            color = sp.card2,
            border = BorderStroke(0.6.dp, sp.border),
            modifier = Modifier.widthIn(max = 310.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (msg.images.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        msg.images.take(3).forEach { dataUrl ->
                            val bmp = remember(dataUrl) { decodeDataUrlThumb(dataUrl) }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)),
                                )
                            }
                        }
                    }
                }
                if (msg.text.isNotBlank()) {
                    Text(msg.text, style = MaterialTheme.typography.bodyMedium, color = sp.label, lineHeight = 21.sp)
                }
            }
        }
    }
}

@Composable
private fun AssistantBubble(
    msg: ChatMessageUi,
    client: AssistantClient,
    onCopy: () -> Unit,
    onConfirmProposal: (ProposalUi) -> Unit,
    onDismissProposal: (String) -> Unit,
    onEditProposal: (ProposalUi) -> Unit,
    onConfirmAll: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    var showReasoning by remember { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Collapsible Reasoning block
        if (msg.reasoning.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = sp.card,
                border = BorderStroke(0.6.dp, sp.border),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { showReasoning = !showReasoning },
            ) {
                Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null, tint = sp.label3, modifier = Modifier.size(16.dp))
                        Text(
                            if (msg.streaming && msg.text.isBlank()) "思考中…" else "思考过程",
                            style = MaterialTheme.typography.labelMedium,
                            color = sp.label2,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(if (showReasoning) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = sp.label3, modifier = Modifier.size(16.dp))
                    }
                    if (showReasoning) {
                        Text(msg.reasoning.trim(), style = MaterialTheme.typography.bodySmall, color = sp.label3, lineHeight = 18.sp)
                    }
                }
            }
        }

        // Collapsible Tool Calls summary
        if (msg.tools.isNotEmpty()) {
            val runningCount = msg.tools.count { it.status == "running" }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = sp.card,
                border = BorderStroke(0.6.dp, sp.border),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { showTools = !showTools },
            ) {
                Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (runningCount > 0) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = sp.accent)
                        } else {
                            Icon(Icons.Rounded.Build, contentDescription = null, tint = sp.accent, modifier = Modifier.size(15.dp))
                        }
                        Text(
                            if (runningCount > 0) "正在调用工具 (${AssistantClient.toolLabelZh(msg.tools.last().name)})…"
                            else "已调用 ${msg.tools.size} 项账本工具",
                            style = MaterialTheme.typography.labelMedium,
                            color = sp.label2,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(if (showTools) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = sp.label3, modifier = Modifier.size(16.dp))
                    }
                    if (showTools) {
                        msg.tools.forEach { t ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    when (t.status) {
                                        "done" -> Icons.Rounded.CheckCircle
                                        "error" -> Icons.Rounded.ErrorOutline
                                        else -> Icons.Rounded.Build
                                    },
                                    contentDescription = null,
                                    tint = when (t.status) {
                                        "done" -> sp.gain
                                        "error" -> sp.loss
                                        else -> sp.accent
                                    },
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(AssistantClient.toolLabelZh(t.name), style = MaterialTheme.typography.labelSmall, color = sp.label)
                                if (!t.error.isNullOrBlank()) {
                                    Text("工具调用失败", style = MaterialTheme.typography.labelSmall, color = sp.loss, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Proposal Draft Confirmation Cards
        if (msg.proposals.isNotEmpty() && !msg.streaming) {
            val pendingCount = msg.proposals.count { it.state == "pending" || it.state == "error" }
            if (pendingCount >= 2 && msg.proposals.none { it.state == "applying" }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("还有 $pendingCount 张草稿待确认", style = MaterialTheme.typography.labelMedium, color = sp.label2)
                    Button(
                        onClick = onConfirmAll,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = sp.accentSolid),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("全部确认", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            msg.proposals.forEach { p ->
                ProposalCard(
                    proposal = p,
                    client = client,
                    onConfirm = { onConfirmProposal(p) },
                    onDismiss = { onDismissProposal(p.id) },
                    onEdit = if (p.tool == "create_subscription") ({ onEditProposal(p) }) else null,
                )
            }
        }

        // Assistant Markdown prose directly on the canvas (clean Claude mobile reading feel)
        if (msg.text.isNotBlank() || (msg.streaming && msg.reasoning.isBlank() && msg.tools.isEmpty())) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (msg.text.isBlank() && msg.streaming) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SubPulseLogoMark(size = 20.dp)
                        Text("正在回复…", style = MaterialTheme.typography.bodySmall, color = sp.label2)
                    }
                } else {
                    SimpleMarkdownText(msg.text.trim())
                    if (!msg.streaming) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onCopy)
                                    .padding(horizontal = 4.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "复制", tint = sp.label3, modifier = Modifier.size(14.dp))
                                Text("复制", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                            }
                        }
                    }
                }
            }
        }

        if (!msg.error.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = sp.lossSoft,
                border = BorderStroke(0.7.dp, sp.loss.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = sp.loss, modifier = Modifier.size(18.dp))
                    Text(safeAssistantError(msg.error), style = MaterialTheme.typography.bodySmall, color = sp.loss)
                }
            }
        }
    }
}

@Composable
private fun ProposalCard(
    proposal: ProposalUi,
    client: AssistantClient,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onEdit: (() -> Unit)?,
) {
    val sp = LocalSubPulseColors.current
    val (title, lines) = remember(proposal.argsJson, proposal.previewJson) {
        AssistantClient.summarizeProposal(client.json, proposal)
    }

    SubPulseCard(
        cornerRadius = 16.dp,
        borderColor = when (proposal.state) {
            "applied" -> sp.gain.copy(alpha = 0.5f)
            "error" -> sp.loss.copy(alpha = 0.5f)
            else -> sp.accent.copy(alpha = 0.45f)
        },
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    StatusPill(AssistantClient.toolLabelZh(proposal.tool), sp.accent, sp.accentSoft)
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = sp.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                when (proposal.state) {
                    "applied" -> if (proposal.error == null) StatusPill("已记进账本", sp.gain, sp.gainSoft)
                        else StatusPill("待核实", sp.loss, sp.card2)
                    "dismissed" -> StatusPill("已忽略", sp.label3, sp.card2)
                    "applying" -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = sp.accent)
                }
            }
            if (lines.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    lines.forEach { line ->
                        Text(line, style = MaterialTheme.typography.bodySmall, color = sp.label2)
                    }
                }
            }
            if (!proposal.error.isNullOrBlank()) {
                Text(if (proposal.state == "applied") "服务端已执行，请同步后核实结果" else "保存结果未知，请先同步账本核对", style = MaterialTheme.typography.labelSmall, color = sp.loss)
            }
            if (proposal.state == "pending" || proposal.state == "error") {
                HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss) { Text("忽略", color = sp.label3) }
                    if (onEdit != null) {
                        OutlinedButton(
                            onClick = onEdit,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("编辑", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = sp.accentSolid),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("确认保存", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleMarkdownText(raw: String) {
    val sp = LocalSubPulseColors.current
    val lines = raw.split("\n")
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        lines.forEach { line ->
            val trimmed = line.trimStart()
            val isHeading = trimmed.startsWith("#")
            val clean = trimmed.removePrefix("### ").removePrefix("## ").removePrefix("# ")
            val display = if (clean.startsWith("- ") || clean.startsWith("* ")) "• " + clean.drop(2) else clean
            val styled = buildAnnotatedString {
                var i = 0
                while (i < display.length) {
                    if (display.startsWith("**", i)) {
                        val end = display.indexOf("**", i + 2)
                        if (end > i + 2) {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = sp.label)) {
                                append(display.substring(i + 2, end))
                            }
                            i = end + 2
                            continue
                        }
                    }
                    if (display[i] == '`') {
                        val end = display.indexOf('`', i + 1)
                        if (end > i + 1) {
                            withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = sp.card2, color = sp.accent)) {
                                append(" ${display.substring(i + 1, end)} ")
                            }
                            i = end + 1
                            continue
                        }
                    }
                    append(display[i])
                    i++
                }
            }
            Text(
                text = styled,
                style = if (isHeading) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                fontWeight = if (isHeading) FontWeight.Bold else FontWeight.Normal,
                color = sp.label,
                lineHeight = 23.sp,
            )
        }
    }
}

private fun encodeImageUriToDataUrl(context: Context, uri: Uri): String? = runCatching {
    val maxEdge = 1280
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val boundsInput = context.contentResolver.openInputStream(uri) ?: return null
    boundsInput.use { BitmapFactory.decodeStream(it, null, bounds) }
    val sample = imageSampleSize(bounds.outWidth, bounds.outHeight, maxEdge) ?: return null
    val original = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val scale = minOf(1f, maxEdge.toFloat() / maxOf(original.width, original.height).coerceAtLeast(1))
    val scaled = if (scale < 0.99f) {
        Bitmap.createScaledBitmap(original, (original.width * scale).toInt().coerceAtLeast(1), (original.height * scale).toInt().coerceAtLeast(1), true)
    } else original
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
    if (scaled !== original) scaled.recycle()
    original.recycle()
    "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}.getOrNull()

private fun decodeDataUrlThumb(dataUrl: String): ImageBitmap? = runCatching {
    val comma = dataUrl.indexOf(',')
    if (comma <= 0) return null
    val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val sample = imageSampleSize(bounds.outWidth, bounds.outHeight, 256) ?: return null
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
        inSampleSize = sample
    })?.asImageBitmap()
}.getOrNull()

// Old chat history can contain raw network exceptions and server responses.
internal fun safeAssistantError(message: String): String = when {
    message in setOf("空响应流", "连接中断，回复未完成", "连接中断，请检查网络和服务器配置") -> message
    Regex("""请求失败 \(HTTP [0-9]{3}\)""").matches(message) -> message
    message == "provider unavailable" || message == "模型服务暂不可用" -> "模型服务暂不可用"
    else -> "助手请求失败，请检查服务配置"
}
