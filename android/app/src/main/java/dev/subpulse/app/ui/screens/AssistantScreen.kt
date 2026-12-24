package dev.subpulse.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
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
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import dev.subpulse.app.ui.components.EmptyStateCard
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubPulseCard
import dev.subpulse.app.ui.components.SubPulseTopBar
import dev.subpulse.app.ui.components.imageSampleSize
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * Full-featured Android AI Assistant screen aligned with Web `Assistant.tsx`:
 * - Streams reasoning, tool calls, Markdown text, and interactive write-draft proposals via SSE
 * - Supports multi-image bill screenshot attachment, draft confirmation / batch confirm / edit-in-editor
 * - Persists conversation threads locally in Room KV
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
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val storageKey = remember(serverUrl, syncToken) { chatStorageKey(serverUrl, syncToken) }
    val client = remember(storageKey) { AssistantClient() }
    val today = remember(settings.timezone) { BillingEngine.todayIn(settings.timezone) }

    var config by remember { mutableStateOf<AssistantConfigInfo?>(null) }
    var loadingConfig by remember { mutableStateOf(false) }

    var threads by remember(storageKey) { mutableStateOf<List<SavedChatThread>>(emptyList()) }
    var legacyThreads by remember(storageKey) { mutableStateOf<List<SavedChatThread>>(emptyList()) }
    var activeThreadId by remember(storageKey) { mutableStateOf(UUID.randomUUID().toString()) }
    var messages by remember(storageKey) { mutableStateOf<List<ChatMessageUi>>(emptyList()) }
    var apiHistory by remember(storageKey) { mutableStateOf<List<String>>(emptyList()) }
    var inputText by remember(storageKey) { mutableStateOf("") }
    var pendingImages by remember(storageKey) { mutableStateOf<List<String>>(emptyList()) }
    var streaming by remember { mutableStateOf(false) }
    var streamJob by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(client) {
        onDispose { client.cancelActiveStream() }
    }
    var showHistorySheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val threadsSerializer = remember { ListSerializer(SavedChatThread.serializer()) }

    suspend fun persistCurrentThread(
        curId: String,
        curMsgs: List<ChatMessageUi>,
        curHistory: List<String>,
        existing: List<SavedChatThread>,
    ): List<SavedChatThread> {
        if (curMsgs.isEmpty()) return existing
        val title = curMsgs.firstOrNull { it.role == "user" }?.text?.trim()?.take(26).orEmpty().ifBlank { "图片账单识别" }
        val updated = SavedChatThread(
            id = curId,
            title = title,
            updatedAtMs = System.currentTimeMillis(),
            messages = curMsgs.map { it.copy(streaming = false) },
            apiHistoryJson = curHistory,
        )
        val merged = (listOf(updated) + existing.filter { it.id != curId }).take(20)
        runCatching {
            repository.putKvRaw(
                storageKey,
                client.json.encodeToString(threadsSerializer, merged),
            )
        }
        return merged
    }

    LaunchedEffect(storageKey) {
        val raw = repository.getKvRaw(storageKey)
        if (!raw.isNullOrBlank()) {
            runCatching { client.json.decodeFromString(threadsSerializer, raw) }.getOrNull()?.let { saved ->
                threads = saved
            }
        }
        val legacy = repository.getKvRaw(SubPulseRepository.KV_LOCAL_CHATS)
        if (!legacy.isNullOrBlank()) {
            legacyThreads = runCatching { client.json.decodeFromString(threadsSerializer, legacy) }.getOrDefault(emptyList())
        }
    }

    LaunchedEffect(serverUrl, syncToken, isPaired) {
        if (isPaired && !serverUrl.isNullOrBlank() && !syncToken.isNullOrBlank()) {
            loadingConfig = true
            config = client.fetchConfig(serverUrl, syncToken)
            loadingConfig = false
        } else {
            config = AssistantConfigInfo(configured = false)
        }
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
        scope.launch {
            val encoded = withContext(Dispatchers.IO) {
                uris.take(4).mapNotNull { uri -> encodeImageUriToDataUrl(context, uri) }
            }
            if (encoded.isNotEmpty()) {
                pendingImages = (pendingImages + encoded).take(4)
            }
        }
    }

    fun sendMessage(overrideText: String? = null) {
        val textToSend = (overrideText ?: inputText).trim()
        val imgsToSend = if (overrideText != null) emptyList() else pendingImages
        if (streaming || (textToSend.isEmpty() && imgsToSend.isEmpty())) return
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
                        is AssistantStreamEvent.Error -> m.copy(error = ev.message, streaming = false)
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
            threads = persistCurrentThread(threadId, messages, apiHistory, threads)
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
        val threadId = activeThreadId
        val baseUrl = serverUrl ?: return
        val token = syncToken ?: return
        if (proposal.state == "applying" || proposal.state == "applied") return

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
                    threads = persistCurrentThread(activeThreadId, messages, apiHistory, threads)
                    onAfterApply()
                },
                onFailure = { err ->
                    updateProposal { it.copy(state = "error", error = err.message ?: "保存失败") }
                },
            )
        }
    }

    fun dismissProposal(msgId: String, proposalId: String) {
        messages = messages.map { m ->
            if (m.id != msgId) m
            else m.copy(proposals = m.proposals.map { p -> if (p.id == proposalId) p.copy(state = "dismissed") else p })
        }
        scope.launch { threads = persistCurrentThread(activeThreadId, messages, apiHistory, threads) }
    }

    fun applyAllInMessage(msgId: String) {
        val threadId = activeThreadId
        val msg = messages.firstOrNull { it.id == msgId } ?: return
        val pending = msg.proposals.filter { it.state == "pending" || it.state == "error" }
        val baseUrl = serverUrl ?: return
        val token = syncToken ?: return
        if (pending.isEmpty()) return

        scope.launch {
            var anyApplied = false
            for (p in pending) {
                if (threadId != activeThreadId) break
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
                    onFailure = { err ->
                        messages = messages.map { m ->
                            if (m.id != msgId) m else m.copy(proposals = m.proposals.map { if (it.id == p.id) it.copy(state = "error", error = err.message) else it })
                        }
                    },
                )
            }
            threads = persistCurrentThread(activeThreadId, messages, apiHistory, threads)
            if (anyApplied) onAfterApply()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sp.bg)
            .imePadding(),
    ) {
        SubPulseTopBar(
            title = "AI 助手",
            subtitle = when {
                !isPaired -> "需配对服务器后使用"
                config?.configured == true -> config?.model?.takeIf { it.isNotBlank() } ?: "已连接服务端模型"
                loadingConfig -> "正在检测服务端配置..."
                else -> "未配置 AI 模型"
            },
            onOpenDrawer = onOpenDrawer,
            actions = {
                if (threads.isNotEmpty() || legacyThreads.isNotEmpty()) {
                    CircleActionButton(onClick = { showHistorySheet = true }) {
                        Icon(Icons.Rounded.History, contentDescription = "历史对话", tint = sp.label, modifier = Modifier.size(20.dp))
                    }
                }
                CircleActionButton(
                    onClick = {
                        streamJob?.cancel()
                        client.cancelActiveStream()
                        streaming = false
                        activeThreadId = UUID.randomUUID().toString()
                        messages = emptyList()
                        apiHistory = emptyList()
                    },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "新对话", tint = sp.label, modifier = Modifier.size(20.dp))
                }
            },
        )

        if (!isPaired) {
            Box(modifier = Modifier.weight(1f).padding(16.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "连接服务器即可使用 AI 助手",
                    body = "扫码配对 SubPulse Web 端后，可直接把账单文字、邮件或截图发给 AI 助手，自动识别并生成订阅草稿。",
                    actionLabel = "前往设置配对",
                    onAction = onOpenSettings,
                )
            }
        } else if (!loadingConfig && config?.configured == false) {
            Box(modifier = Modifier.weight(1f).padding(16.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "服务端尚未配置 AI 助手",
                    body = "请先在 SubPulse Web 端的「设置 → AI 助手」中配置模型供应商与 API Key，配置完成后这里即可直接使用。",
                    actionLabel = "重新检测",
                    onAction = {
                        scope.launch {
                            if (!serverUrl.isNullOrBlank() && !syncToken.isNullOrBlank()) {
                                loadingConfig = true
                                config = client.fetchConfig(serverUrl, syncToken)
                                loadingConfig = false
                            }
                        }
                    },
                )
            }
        } else {
            // Chat Area
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF6366F1), Color(0xFF0EA5E9)),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("有什么订阅想整理？", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = sp.label)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "粘贴账单邮件、发张扣款截图，或者直接问我本月的开销与涨价记录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = sp.label2,
                    )
                    Spacer(Modifier.height(20.dp))

                    val suggestions = listOf(
                        "本月一共花了多少，和上月比怎样？",
                        "哪些订阅最近涨价或优惠快结束了？",
                        "帮我看看接下来 30 天有哪些待扣款",
                        "列出我目前所有按年付费的订阅",
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        suggestions.forEach { prompt ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = sp.card,
                                border = BorderStroke(0.7.dp, sp.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { sendMessage(prompt) },
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = sp.label2,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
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

            // Bottom Composer Bar
            Surface(
                color = sp.card,
                border = BorderStroke(0.7.dp, sp.border),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (pendingImages.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pendingImages.forEachIndexed { idx, dataUrl ->
                                val bmp = remember(dataUrl) { decodeDataUrlThumb(dataUrl) }
                                Box(modifier = Modifier.size(58.dp)) {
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
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.7f))
                                            .clickable { pendingImages = pendingImages.filterIndexed { i, _ -> i != idx } },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "移除", tint = Color.White, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(
                            onClick = { imagePicker.launch("image/*") },
                            enabled = !streaming && pendingImages.size < 4,
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = "上传账单截图", tint = sp.label2)
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = { Text("粘贴账单、截图或向助手提问...", style = MaterialTheme.typography.bodyMedium, color = sp.label3) },
                            maxLines = 4,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = sp.border,
                                focusedBorderColor = sp.accent,
                                unfocusedContainerColor = sp.card2,
                                focusedContainerColor = sp.card2,
                            ),
                            modifier = Modifier.weight(1f),
                        )

                        if (streaming) {
                            Surface(
                                shape = CircleShape,
                                color = sp.loss,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable { client.cancelActiveStream() },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Stop, contentDescription = "停止", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                        } else {
                            val canSend = inputText.isNotBlank() || pendingImages.isNotEmpty()
                            Surface(
                                shape = CircleShape,
                                color = if (canSend) sp.pillBg else sp.card2,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = canSend) { sendMessage() },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.ArrowUpward,
                                        contentDescription = "发送",
                                        tint = if (canSend) sp.pillText else sp.label3,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHistorySheet) {
        ModalBottomSheet(onDismissRequest = { showHistorySheet = false }, containerColor = sp.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("历史对话 (${threads.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                    TextButton(
                        onClick = {
                            threads = emptyList()
                            scope.launch { repository.deleteKvRaw(storageKey) }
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
                    TextButton(onClick = {
                        val imported = legacyThreads
                        scope.launch {
                            val merged = (threads + imported).distinctBy { it.id }.take(20)
                            repository.putKvRaw(storageKey, client.json.encodeToString(threadsSerializer, merged))
                            threads = merged
                            legacyThreads = emptyList()
                        }
                    }) { Text("导入本机旧版对话") }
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
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun UserBubble(msg: ChatMessageUi) {
    val sp = LocalSubPulseColors.current
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Surface(
            shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
            color = sp.accentSolid,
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
                    Text(msg.text, style = MaterialTheme.typography.bodyMedium, color = Color.White, lineHeight = 20.sp)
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

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            if (msg.streaming && msg.text.isBlank()) "正在思考..." else "思考过程",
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
                            if (runningCount > 0) "正在调用工具 (${AssistantClient.toolLabelZh(msg.tools.last().name)})..."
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
                                    Text(t.error, style = MaterialTheme.typography.labelSmall, color = sp.loss, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Proposal Draft Confirmation Cards
        if (msg.proposals.isNotEmpty()) {
            val pendingCount = msg.proposals.count { it.state == "pending" || it.state == "error" }
            if (pendingCount >= 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("共 $pendingCount 张待确认草稿", style = MaterialTheme.typography.labelMedium, color = sp.label2)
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

        // Assistant Markdown Text Body
        if (msg.text.isNotBlank() || (msg.streaming && msg.reasoning.isBlank() && msg.tools.isEmpty())) {
            SubPulseCard(cornerRadius = 18.dp) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (msg.text.isBlank() && msg.streaming) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = sp.accent)
                            Text("正在回复...", style = MaterialTheme.typography.bodySmall, color = sp.label2)
                        }
                    } else {
                        SimpleMarkdownText(msg.text.trim())
                        if (!msg.streaming) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = onCopy)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "复制", tint = sp.label3, modifier = Modifier.size(13.dp))
                                    Text("复制", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Error card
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
                    Text(msg.error, style = MaterialTheme.typography.bodySmall, color = sp.loss)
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
                    "applied" -> StatusPill("已保存", sp.gain, sp.gainSoft)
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
                Text(proposal.error, style = MaterialTheme.typography.labelSmall, color = sp.loss)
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                style = if (isHeading) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                fontWeight = if (isHeading) FontWeight.Bold else FontWeight.Normal,
                color = sp.label,
                lineHeight = 21.sp,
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
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}.getOrNull()
