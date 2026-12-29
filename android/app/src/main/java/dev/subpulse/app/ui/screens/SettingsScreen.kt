package dev.subpulse.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.subpulse.app.BuildConfig
import dev.subpulse.app.data.model.FxHistoryMap
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.local.OutboxEntity
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.reminder.ReminderScheduler
import dev.subpulse.app.ui.components.GroupCell
import dev.subpulse.app.ui.components.NavRoute
import dev.subpulse.app.ui.components.OptionPickerSheet
import dev.subpulse.app.ui.components.PickerOption
import dev.subpulse.app.ui.components.PickerPill
import dev.subpulse.app.ui.components.PrimaryPillButton
import dev.subpulse.app.ui.components.SectionGroup
import dev.subpulse.app.ui.components.SegmentedControl
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubIconLoader
import dev.subpulse.app.ui.components.SubPulseLogoMark
import dev.subpulse.app.ui.components.SubPulseTopBar
import dev.subpulse.app.ui.components.maskServerEndpoint
import dev.subpulse.app.data.sync.PairingParser
import androidx.compose.ui.text.input.PasswordVisualTransformation
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.update.AppUpdateInfo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SETTINGS_CURRENCIES = listOf(
    "CNY", "USD", "EUR", "GBP", "HKD", "JPY", "TWD", "SGD",
    "KRW", "TRY", "CAD", "AUD", "CHF", "MYR", "THB", "PHP", "INR", "NGN", "BRL", "RUB",
)

private val SETTINGS_TIMEZONES = listOf(
    "Asia/Shanghai" to "🇨🇳 中国标准时间 · Shanghai",
    "Asia/Hong_Kong" to "🇭🇰 香港时间 · Hong Kong",
    "Asia/Taipei" to "🇹🇼 台北时间 · Taipei",
    "Asia/Tokyo" to "🇯🇵 日本标准时间 · Tokyo",
    "Asia/Singapore" to "🇸🇬 新加坡时间 · Singapore",
    "Asia/Seoul" to "🇰🇷 韩国标准时间 · Seoul",
    "America/Los_Angeles" to "🇺🇸 太平洋时间 · Los Angeles",
    "America/New_York" to "🇺🇸 东部时间 · New York",
    "Europe/London" to "🇬🇧 格林威治时间 · London",
    "Europe/Berlin" to "🇩🇪 中欧时间 · Berlin",
    "Australia/Sydney" to "🇦🇺 悉尼时间 · Sydney",
    "UTC" to "🌐 协调世界时 · UTC",
)

private val DEFAULT_SIDEBAR_ORDER = listOf(
    NavRoute.OVERVIEW,
    NavRoute.LIST,
    NavRoute.CALENDAR,
    NavRoute.REPORT,
    NavRoute.WALLET,
    NavRoute.FAMILY,
    NavRoute.ASSISTANT,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: SyncedSettingsDto,
    subs: List<SubscriptionDto> = emptyList(),
    methods: List<PaymentMethodDto> = emptyList(),
    fx: FxTableDto = FxTableDto(),
    fxHistory: FxHistoryMap = emptyMap(),
    fxHistoryDays: Int = fxHistory.size,
    isPaired: Boolean,
    serverUrl: String?,
    lastSyncedAtMs: Long,
    syncStatus: String?,
    syncing: Boolean,
    pendingOutboxCount: Int,
    outbox: List<OutboxEntity> = emptyList(),
    onExportOfflineChanges: () -> Unit = {},
    onTestReminder: () -> Unit = {},
    checkingUpdate: Boolean,
    availableUpdate: AppUpdateInfo?,
    updateCheckedUpToDate: Boolean,
    themeMode: String,
    showOriginalCurrency: Boolean,
    startPage: String = "OVERVIEW",
    hiddenNavIds: Set<String> = emptySet(),
    navOrderIds: List<String> = emptyList(),
    biometricEnabled: Boolean,
    widgetHideAmounts: Boolean,
    onOpenDrawer: () -> Unit,
    onScanQr: () -> Unit,
    onPairWithCode: (server: String, code: String) -> Unit,
    onManualConnect: (server: String, token: String) -> Unit,
    onSyncNow: () -> Unit,
    onForceSyncFx: () -> Unit = onSyncNow,
    onDisconnect: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onChangeTheme: (String) -> Unit,
    onToggleOriginalCurrency: (Boolean) -> Unit,
    onChangeStartPage: (String) -> Unit = {},
    onToggleHiddenNav: (String, Boolean) -> Unit = { _, _ -> },
    onUpdateNavOrder: (List<String>) -> Unit = {},
    onUpdateSettings: ((SyncedSettingsDto) -> SyncedSettingsDto) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleWidgetHide: (Boolean) -> Unit,
    onClearIconCache: () -> Unit = {},
) {
    val sp = LocalSubPulseColors.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var connectMode by remember(isPaired) { mutableStateOf("none") } // "none" | "code" | "token"
    var serverInput by remember(isPaired) { mutableStateOf("") }
    var codeInput by remember(isPaired) { mutableStateOf("") }
    var tokenInput by remember(isPaired) { mutableStateOf("") }
    val validServer = PairingParser.serverBase(serverInput)
    var displayNameDraft by remember { mutableStateOf(settings.displayName) }

    LaunchedEffect(settings.displayName) {
        if (displayNameDraft != settings.displayName) displayNameDraft = settings.displayName
    }

    // Active Picker Sheets
    var activePicker by remember { mutableStateOf<String?>(null) }
    var showMultiNodeSheet by remember { mutableStateOf(false) }

    var notificationState by remember { mutableStateOf(ReminderScheduler.notificationState(context)) }
    var exactOk by remember { mutableStateOf(ReminderScheduler.canScheduleExactAlarms(context)) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        notificationState = ReminderScheduler.notificationState(context)
        exactOk = ReminderScheduler.canScheduleExactAlarms(context)
    }
    val lastSyncLabel = if (lastSyncedAtMs > 0L) {
        DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(lastSyncedAtMs))
    } else "从未"

    val orderedRoutes = remember(navOrderIds) {
        buildList {
            navOrderIds.forEach { id -> DEFAULT_SIDEBAR_ORDER.firstOrNull { it.name == id }?.let { add(it) } }
            DEFAULT_SIDEBAR_ORDER.forEach { r -> if (r !in this) add(r) }
        }
    }

    val tzLabel = remember(settings.timezone) {
        SETTINGS_TIMEZONES.firstOrNull { it.first == settings.timezone }?.second
            ?: settings.timezone.substringAfterLast('/')
    }
    val startPageLabel = remember(startPage) {
        DEFAULT_SIDEBAR_ORDER.firstOrNull { it.name == startPage }?.label ?: "概览"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sp.bg),
    ) {
        SubPulseTopBar(
            title = "设置",
            onOpenDrawer = onOpenDrawer,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. Device Sync Card (preserving exact button labels for instrumentation tests!)
            item {
                SectionGroup(
                    title = "设备同步",
                    footer = "支持 Cloudflare Workers 与 Docker 自托管后端。请在 Web 端「设置 → 设备连接」扫码或复制配对码连接。",
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SubPulseLogoMark(size = 40.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("SubPulse 同步", style = MaterialTheme.typography.titleMedium, color = sp.label)
                                    StatusPill(
                                        text = if (isPaired) "已连接" else "离线模式",
                                        color = if (isPaired) sp.gain else sp.orange,
                                        containerColor = if (isPaired) sp.gainSoft else sp.orangeSoft,
                                    )
                                }
                                Text(
                                    text = if (isPaired) "${maskServerEndpoint(serverUrl)} · $lastSyncLabel" else "未绑定服务器，扫码即可实时双向同步",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sp.label2,
                                )
                            }
                        }

                        if (pendingOutboxCount > 0) {
                            Text("待同步离线更改：$pendingOutboxCount 条", style = MaterialTheme.typography.labelSmall, color = sp.orange)
                        }
                        val rejected = outbox.filter { it.status == "rejected" }
                        if (rejected.isNotEmpty()) {
                            Text("有 ${rejected.size} 条修改被服务器拒绝，原始操作仍保存在本机。请核对说明后再处理。", style = MaterialTheme.typography.bodySmall, color = sp.orange)
                            rejected.forEach { item ->
                                Text("#${item.mid} · ${item.rejectCode ?: "冲突"} · ${item.rejectDetail.orEmpty().ifBlank { "服务器未提供说明" }}", style = MaterialTheme.typography.labelSmall, color = sp.label2)
                            }
                        }
                        if (outbox.isNotEmpty()) {
                            Text("文件含账本修改和拒绝原因，请妥善保管。导出不会清除队列。", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = onExportOfflineChanges, shape = RoundedCornerShape(999.dp), modifier = Modifier.fillMaxWidth().height(42.dp)) {
                                Text("导出待处理修改（JSON）")
                            }
                        }
                        if (isPaired) {
                            syncStatus?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = sp.accent)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                PrimaryPillButton(
                                    text = if (syncing) "同步中…" else "立即同步",
                                    leadingIcon = Icons.Rounded.Refresh,
                                    enabled = !syncing,
                                    onClick = onSyncNow,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedButton(
                                    onClick = onDisconnect,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.height(44.dp),
                                ) {
                                    Text("断开")
                                }
                            }
                        } else {
                            PrimaryPillButton(
                                text = "扫码配对",
                                leadingIcon = Icons.Rounded.QrCodeScanner,
                                onClick = onScanQr,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { connectMode = if (connectMode == "code") "none" else "code" },
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.weight(1f).height(42.dp),
                                ) {
                                    Text("手动配对码", maxLines = 1, softWrap = false)
                                }
                                OutlinedButton(
                                    onClick = { connectMode = if (connectMode == "token") "none" else "token" },
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.weight(1f).height(42.dp),
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("手动令牌", maxLines = 1, softWrap = false)
                                }
                            }

                            if (connectMode == "code" || connectMode == "token") {
                                OutlinedTextField(
                                    value = serverInput,
                                    onValueChange = { serverInput = it },
                                    label = { Text("服务器地址") },
                                    placeholder = { Text("https://subpulse.example.com") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (connectMode == "code") {
                                    OutlinedTextField(
                                        value = codeInput,
                                        visualTransformation = PasswordVisualTransformation(),
                                        onValueChange = { codeInput = it },
                                        label = { Text("一次性配对码") },
                                        placeholder = { Text("XXXX-XXXX-XXXX") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    PrimaryPillButton(
                                        text = "配对并同步",
                                        enabled = validServer != null && codeInput.trim().length >= 6,
                                        onClick = { validServer?.let { onPairWithCode(it, codeInput) } },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = tokenInput,
                                        visualTransformation = PasswordVisualTransformation(),
                                        onValueChange = { tokenInput = it },
                                        label = { Text("同步令牌 (cal_sync_...)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    PrimaryPillButton(
                                        text = "使用令牌连接",
                                        enabled = validServer != null && tokenInput.isNotBlank() && tokenInput.trim().all { it.code in 33..126 },
                                        onClick = { validServer?.let { onManualConnect(it, tokenInput) } },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. General Section — exact 2-column cell layout matching Web Image 11!
            item {
                SectionGroup(title = "通用") {
                    GroupCell(
                        label = "外观主题",
                        trailing = {
                            PickerPill(
                                text = when (themeMode) {
                                    "light" -> "亮色"
                                    "dark" -> "暗色"
                                    else -> "跟随系统"
                                },
                                onClick = { activePicker = "theme" },
                            )
                        },
                    )
                    // Inline borderless Display Name cell matching Web Image 11 ("名字 | 分享图、公开页上显示")
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text("名字", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = sp.label)
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                if (displayNameDraft.isEmpty()) {
                                    Text("分享图、公开页上显示", style = MaterialTheme.typography.bodyMedium, color = sp.label3)
                                }
                                BasicTextField(
                                    value = displayNameDraft,
                                    onValueChange = { displayNameDraft = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = sp.label, textAlign = TextAlign.End),
                                    cursorBrush = SolidColor(sp.accent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            focusManager.clearFocus()
                                            if (displayNameDraft.trim() != settings.displayName) {
                                                onUpdateSettings { it.copy(displayName = displayNameDraft.trim()) }
                                            }
                                        },
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (displayNameDraft.trim() != settings.displayName) {
                                IconButton(
                                    onClick = {
                                        focusManager.clearFocus()
                                        onUpdateSettings { it.copy(displayName = displayNameDraft.trim()) }
                                    },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = "保存名字", tint = sp.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.6.dp, color = sp.sep)
                    }
                    GroupCell(
                        label = "打开后先看",
                        trailing = {
                            PickerPill(text = startPageLabel, onClick = { activePicker = "startPage" })
                        },
                    )
                    GroupCell(
                        label = "本位币",
                        trailing = {
                            PickerPill(
                                text = "${BillingEngine.currencyFlag(settings.baseCurrency)} ${settings.baseCurrency}",
                                onClick = { activePicker = "baseCurrency" },
                            )
                        },
                    )
                    GroupCell(
                        label = "列表优先显示原币",
                        trailing = {
                            Switch(checked = showOriginalCurrency, onCheckedChange = onToggleOriginalCurrency)
                        },
                    )
                    GroupCell(
                        label = "收支正负号",
                        trailing = {
                            Switch(
                                checked = settings.signedAmounts,
                                onCheckedChange = { v -> onUpdateSettings { it.copy(signedAmounts = v) } },
                            )
                        },
                    )
                    GroupCell(
                        label = "盈亏颜色",
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "+12",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = sp.gain,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "−12",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = sp.loss,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                PickerPill(
                                    text = if (settings.gainColor == "red") "红盈绿亏" else "绿盈红亏",
                                    onClick = { activePicker = "gainColor" },
                                )
                            }
                        },
                    )
                    GroupCell(
                        label = "时区",
                        trailing = {
                            PickerPill(text = tzLabel, onClick = { activePicker = "timezone" })
                        },
                    )
                    GroupCell(
                        label = "每周从",
                        trailing = {
                            PickerPill(
                                text = if (settings.weekStart == 0) "周日开始" else "周一开始",
                                onClick = { activePicker = "weekStart" },
                            )
                        },
                    )
                    GroupCell(
                        label = "当前版本",
                        showDivider = false,
                        onClick = if (availableUpdate != null) onOpenUpdateDialog else onCheckUpdate,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = sp.label2,
                                )
                                when {
                                    availableUpdate != null -> StatusPill("可更新 v${availableUpdate.version}", sp.accent, sp.accentSoft)
                                    checkingUpdate -> Text("检查中…", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                                    updateCheckedUpToDate -> StatusPill("最新", sp.gain, sp.gainSoft)
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = sp.label3, modifier = Modifier.size(18.dp))
                            }
                        },
                    )
                }
            }

            // 3. Sidebar Section — exact match to Web Image 11 bottom!
            item {
                SectionGroup(title = "侧边栏") {
                    orderedRoutes.forEachIndexed { idx, route ->
                        val pinned = route == NavRoute.OVERVIEW || route == NavRoute.LIST
                        val enabled = pinned || route.name !in hiddenNavIds
                        GroupCell(
                            label = route.label,
                            showDivider = idx < orderedRoutes.lastIndex,
                            leading = {
                                Icon(Icons.Rounded.DragIndicator, contentDescription = null, tint = sp.label3, modifier = Modifier.size(18.dp))
                            },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    if (!pinned) {
                                        if (idx > 2) {
                                            IconButton(
                                                onClick = {
                                                    val list = orderedRoutes.map { it.name }.toMutableList()
                                                    val tmp = list[idx - 1]
                                                    list[idx - 1] = list[idx]
                                                    list[idx] = tmp
                                                    onUpdateNavOrder(list)
                                                },
                                                modifier = Modifier.size(30.dp),
                                            ) {
                                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "上移", tint = sp.label3, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                        if (idx < orderedRoutes.lastIndex) {
                                            IconButton(
                                                onClick = {
                                                    val list = orderedRoutes.map { it.name }.toMutableList()
                                                    val tmp = list[idx + 1]
                                                    list[idx + 1] = list[idx]
                                                    list[idx] = tmp
                                                    onUpdateNavOrder(list)
                                                },
                                                modifier = Modifier.size(30.dp),
                                            ) {
                                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "下移", tint = sp.label3, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                        Switch(
                                            checked = enabled,
                                            onCheckedChange = { shown -> onToggleHiddenNav(route.name, !shown) },
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }

            // 4. Reminders & Notifications
            item {
                val multiNodeLabel = when {
                    settings.remindSchedule == null -> "跟随默认"
                    settings.remindSchedule.isEmpty() -> "已关闭"
                    else -> settings.remindSchedule.joinToString("/") + " 天"
                }
                SectionGroup(
                    title = "提醒与通知",
                    footer = "测试仅检查本机通知。定时提醒还受闹钟权限和省电策略影响。",
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("通知权限：${if (notificationState.allowed) "已开启" else "未开启"} · 提醒渠道：${if (notificationState.channel) "已开启" else "未开启"}", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = onTestReminder, modifier = Modifier.fillMaxWidth()) {
                            Text("发送测试提醒")
                        }
                    }
                    GroupCell(
                        label = "默认提前天数",
                        trailing = {
                            PickerPill(
                                text = when {
                                    settings.remindDays < 0 -> "关闭"
                                    settings.remindDays == 0 -> "当天"
                                    else -> "提前 ${settings.remindDays} 天"
                                },
                                onClick = { activePicker = "remindDays" },
                            )
                        },
                    )
                    GroupCell(
                        label = "全局多节点提醒",
                        trailing = {
                            PickerPill(text = multiNodeLabel, onClick = { showMultiNodeSheet = true })
                        },
                    )
                    GroupCell(
                        label = "提醒时间",
                        trailing = {
                            PickerPill(
                                text = "${String.format(java.util.Locale.US, "%02d", settings.notifyHour)}:00",
                                onClick = { activePicker = "notifyHour" },
                            )
                        },
                    )
                    GroupCell(
                        label = "月度账单摘要",
                        trailing = {
                            Switch(
                                checked = settings.monthlyDigest,
                                onCheckedChange = { v -> onUpdateSettings { it.copy(monthlyDigest = v) } },
                            )
                        },
                    )
                    GroupCell(
                        label = "精确闹钟权限",
                        subtitle = if (exactOk) "已就绪，重启后自动恢复提醒" else "建议开启以避免省电策略延迟",
                        valueText = if (exactOk) "已开启" else "去开启",
                        valueColor = if (exactOk) sp.gain else sp.accent,
                        onClick = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)) }
                        } else null,
                    )
                    GroupCell(
                        label = "电池优化白名单",
                        valueText = "去设置",
                        valueColor = sp.accent,
                        showDivider = false,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    },
                                )
                            }.onFailure {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        },
                    )
                }
            }

            // 5. Ledger & FX (split to match Web Settings)
            item {
                val defaultMethodLabel = settings.defaultMethodId?.let { id -> methods.find { it.id == id }?.name } ?: "未指定"
                val collectLabel = settings.collectCurrency?.let { "${BillingEngine.currencyFlag(it)} $it" } ?: "跟随本位币"
                SectionGroup(title = "账本") {
                    GroupCell(
                        label = "默认支付方式",
                        trailing = {
                            PickerPill(text = defaultMethodLabel, onClick = { activePicker = "defaultMethod" })
                        },
                    )
                    GroupCell(
                        label = "合租默认收款币种",
                        trailing = {
                            PickerPill(text = collectLabel, onClick = { activePicker = "collectCurrency" })
                        },
                    )
                    GroupCell(
                        label = "刷新图标与 Favicon 缓存",
                        subtitle = "重新拉取所有订阅网站图标",
                        valueText = "清除",
                        valueColor = sp.accent,
                        showDivider = false,
                        onClick = {
                            SubIconLoader.clearCache()
                            onClearIconCache()
                        },
                    )
                }
            }

            item {
                val tz = remember(settings.timezone) {
                    runCatching { ZoneId.of(settings.timezone) }.getOrDefault(ZoneId.systemDefault())
                }
                val today = remember(settings.timezone) { BillingEngine.todayIn(settings.timezone) }
                val cov = remember(subs, methods, fxHistory, today) {
                    BillingEngine.fxCoverage(subs, methods, fxHistory, today)
                }
                val updatedLabel = remember(fx.fetchedAt, tz) {
                    val raw = fx.fetchedAt.trim()
                    if (raw.isEmpty()) "尚未获取汇率"
                    else {
                        val parsed = runCatching { Instant.parse(raw) }.getOrNull()
                        if (parsed != null) {
                            val fmt = DateTimeFormatter.ofPattern("yyyy年M月d日 H:mm", Locale.CHINA).withZone(tz)
                            "更新于 ${fmt.format(parsed)}"
                        } else {
                            "更新于 $raw"
                        }
                    }
                }
                val earliestLabel = remember(cov.earliestDate) {
                    val d = runCatching { LocalDate.parse(cov.earliestDate) }.getOrNull()
                    if (d != null) "最早 ${d.year}年${d.monthValue}月${d.dayOfMonth}日" else "最早 ${cov.earliestDate}"
                }
                val rateLabel = remember(fx, settings.baseCurrency) {
                    val base = settings.baseCurrency.uppercase()
                    val quote = when {
                        base != "USD" && (fx.rates[base] ?: 0.0) > 0.0 -> base
                        (fx.rates["CNY"] ?: 0.0) > 0.0 -> "CNY"
                        else -> fx.rates.keys.firstOrNull { it != "USD" }
                    }
                    val valNum = quote?.let { fx.rates[it] }
                    if (quote != null && valNum != null && valNum > 0.0) {
                        val fmtVal = if (valNum >= 100.0) String.format(Locale.US, "%.0f", valNum)
                        else String.format(Locale.US, "%.2f", valNum)
                        "1 USD = $fmtVal $quote"
                    } else {
                        "${fx.rates.size} 种货币"
                    }
                }
                val missingDays = (cov.needed - cov.covered).coerceAtLeast(0)
                val showBackfill = isPaired && missingDays > 0

                SectionGroup(title = "汇率") {
                    GroupCell(
                        label = "当前汇率",
                        subtitle = updatedLabel,
                        showChevron = true,
                        onClick = if (isPaired && !syncing) onForceSyncFx else null,
                        trailing = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (syncing) "同步中…" else rateLabel,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = sp.label2,
                                )
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = sp.label3,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                    )
                    GroupCell(
                        label = "历史汇率覆盖",
                        subtitle = if (cov.storedDays > 0) earliestLabel else "暂无历史数据",
                        showDivider = showBackfill,
                        trailing = {
                            Text(
                                text = "${cov.covered} / ${cov.needed} 天",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                color = if (missingDays > 0 && cov.needed > 0) sp.orange else sp.label2,
                            )
                        },
                    )
                    if (showBackfill) {
                        GroupCell(
                            label = "重新同步历史汇率",
                            subtitle = "缺少 $missingDays 天。仅拉取已有数据，服务器缺失时请在 Web 端补齐。",
                            valueText = if (syncing) "同步中…" else "重新同步",
                            valueColor = sp.accent,
                            showDivider = false,
                            onClick = if (!syncing) onForceSyncFx else null,
                        )
                    }
                }
            }

            // 6. Privacy & Security
            item {
                SectionGroup(title = "隐私与安全") {
                    GroupCell(
                        label = "指纹 / 面容应用锁",
                        subtitle = "打开应用或从后台切回时自动解锁",
                        trailing = { Switch(checked = biometricEnabled, onCheckedChange = onToggleBiometric) },
                    )
                    GroupCell(
                        label = "金额打码（含桌面小组件）",
                        subtitle = "开启后应用内与桌面小组件金额均以星号隐藏",
                        showDivider = false,
                        trailing = { Switch(checked = widgetHideAmounts, onCheckedChange = onToggleWidgetHide) },
                    )
                }
            }
        }
    }

    // ---- Modal Picker Sheets ----
    when (activePicker) {
        "theme" -> OptionPickerSheet(
            title = "外观主题",
            options = listOf(
                PickerOption("system", "跟随系统"),
                PickerOption("light", "亮色"),
                PickerOption("dark", "暗色"),
            ),
            selected = themeMode,
            onSelect = onChangeTheme,
            onDismiss = { activePicker = null },
        )
        "startPage" -> OptionPickerSheet(
            title = "打开后先看",
            options = DEFAULT_SIDEBAR_ORDER.map { PickerOption(it.name, it.label) },
            selected = startPage,
            onSelect = onChangeStartPage,
            onDismiss = { activePicker = null },
        )
        "baseCurrency" -> {
            val allCurrencies = remember(fx, settings.baseCurrency) {
                (SETTINGS_CURRENCIES + listOf(settings.baseCurrency) + fx.rates.keys.sorted()).filter { it.isNotBlank() }.distinct()
            }
            OptionPickerSheet(
                title = "选择本位币",
                options = allCurrencies.map { c ->
                    PickerOption(c, c, BillingEngine.currencyNameZh(c), BillingEngine.currencyFlag(c))
                },
                selected = settings.baseCurrency,
                searchable = true,
                searchPlaceholder = "搜索货币代码或名称...",
                onSelect = { code -> onUpdateSettings { it.copy(baseCurrency = code) } },
                onDismiss = { activePicker = null },
            )
        }
        "collectCurrency" -> {
            val allCurrencies = remember(fx, settings.baseCurrency, settings.collectCurrency) {
                (SETTINGS_CURRENCIES + listOfNotNull(settings.baseCurrency, settings.collectCurrency) + fx.rates.keys.sorted()).filter { it.isNotBlank() }.distinct()
            }
            OptionPickerSheet(
                title = "合租默认收款币种",
                options = listOf(PickerOption<String?>(null, "跟随本位币", "默认使用 ${settings.baseCurrency}")) +
                    allCurrencies.map { c -> PickerOption<String?>(c, c, BillingEngine.currencyNameZh(c), BillingEngine.currencyFlag(c)) },
                selected = settings.collectCurrency,
                searchable = true,
                onSelect = { code -> onUpdateSettings { it.copy(collectCurrency = code) } },
                onDismiss = { activePicker = null },
            )
        }
        "gainColor" -> OptionPickerSheet(
            title = "盈亏颜色",
            options = listOf(
                PickerOption("green", "绿盈红亏", "国际习惯：支出上升为红，下降为绿"),
                PickerOption("red", "红盈绿亏", "国内习惯：支出上升为绿，下降为红"),
            ),
            selected = settings.gainColor,
            onSelect = { v -> onUpdateSettings { it.copy(gainColor = v) } },
            onDismiss = { activePicker = null },
        )
        "timezone" -> {
            val allZones = remember(settings.timezone) {
                val presetIds = SETTINGS_TIMEZONES.map { it.first }.toSet()
                val extra = ZoneId.getAvailableZoneIds()
                    .filter { it !in presetIds && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
                    .sorted()
                    .map { it to it }
                val currentExtra = if (settings.timezone !in presetIds && extra.none { it.first == settings.timezone }) {
                    listOf(settings.timezone to settings.timezone)
                } else emptyList()
                currentExtra + SETTINGS_TIMEZONES + extra
            }
            OptionPickerSheet(
                title = "选择时区",
                options = allZones.map { (id, lbl) -> PickerOption(id, lbl, id) },
                selected = settings.timezone,
                searchable = true,
                searchPlaceholder = "搜索城市或时区...",
                onSelect = { tz -> onUpdateSettings { it.copy(timezone = tz) } },
                onDismiss = { activePicker = null },
            )
        }
        "weekStart" -> OptionPickerSheet(
            title = "每周起始日",
            options = listOf(PickerOption(1, "周一开始"), PickerOption(0, "周日开始")),
            selected = settings.weekStart,
            onSelect = { w -> onUpdateSettings { it.copy(weekStart = w) } },
            onDismiss = { activePicker = null },
        )
        "remindDays" -> {
            val leadDays = (listOf(0, 1, 3, 7, 14, 30) + if (settings.remindDays >= 0) listOf(settings.remindDays) else emptyList()).distinct().sorted()
            OptionPickerSheet(
                title = "默认提前提醒天数",
                options = listOf(PickerOption(-1, "关闭提醒")) + leadDays.map { d ->
                    PickerOption(d, if (d == 0) "扣款当天" else "提前 $d 天")
                },
                selected = settings.remindDays,
                onSelect = { d -> onUpdateSettings { it.copy(remindDays = d) } },
                onDismiss = { activePicker = null },
            )
        }
        "notifyHour" -> OptionPickerSheet(
            title = "每日提醒时间",
            options = (0..23).map { h -> PickerOption(h, "${String.format(java.util.Locale.US, "%02d", h)}:00") },
            selected = settings.notifyHour,
            onSelect = { h -> onUpdateSettings { it.copy(notifyHour = h) } },
            onDismiss = { activePicker = null },
        )
        "defaultMethod" -> OptionPickerSheet(
            title = "默认支付方式",
            options = listOf(PickerOption<String?>(null, "未指定")) +
                methods.map { m -> PickerOption<String?>(m.id, m.name, "${BillingEngine.methodKindLabelZh(m.kind)} · ${m.currency}") },
            selected = settings.defaultMethodId,
            onSelect = { mid -> onUpdateSettings { it.copy(defaultMethodId = mid) } },
            onDismiss = { activePicker = null },
        )
    }

    if (showMultiNodeSheet) {
        val nodes = remember(settings.remindSchedule) {
            (listOf(90, 60, 30, 14, 7, 3, 1, 0) + (settings.remindSchedule ?: emptyList())).distinct().sortedDescending()
        }
        var mode by remember(settings.remindSchedule) {
            mutableStateOf(
                when {
                    settings.remindSchedule == null -> "default"
                    settings.remindSchedule.isEmpty() -> "off"
                    else -> "custom"
                },
            )
        }
        var picked by remember(settings.remindSchedule) {
            mutableStateOf((settings.remindSchedule ?: emptyList()).toSet())
        }
        ModalBottomSheet(onDismissRequest = { showMultiNodeSheet = false }, containerColor = sp.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("全局多节点提醒", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                Text("选择「跟随默认」将恢复使用上方默认提前天数；勾选节点则按多节点触发。", style = MaterialTheme.typography.bodySmall, color = sp.label2)
                SegmentedControl(
                    options = listOf(
                        "default" to "跟随默认",
                        "custom" to "多节点",
                        "off" to "不提醒",
                    ),
                    selected = mode,
                    onSelect = { mode = it },
                )
                nodes.forEach { d ->
                    val checked = mode == "custom" && d in picked
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                mode = "custom"
                                picked = if (checked) picked - d else picked + d
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { c ->
                                mode = "custom"
                                picked = if (c) picked + d else picked - d
                            },
                        )
                        Text(if (d == 0) "到期当天" else "提前 $d 天", style = MaterialTheme.typography.bodyMedium, color = sp.label)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showMultiNodeSheet = false }) { Text("取消") }
                    TextButton(
                        onClick = {
                            val nextSchedule = when (mode) {
                                "default" -> null
                                "off" -> emptyList()
                                else -> picked.sortedDescending().ifEmpty { null }
                            }
                            onUpdateSettings { it.copy(remindSchedule = nextSchedule) }
                            showMultiNodeSheet = false
                        },
                    ) {
                        Text("保存", color = sp.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun PrivacyLockOverlay(showRetry: Boolean, error: String?, onUnlock: () -> Unit) {
    val sp = LocalSubPulseColors.current
    Surface(modifier = Modifier.fillMaxSize(), color = sp.bg) {
        if (!showRetry) return@Surface
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SubPulseLogoMark(size = 68.dp)
                Text("SubPulse 已锁定", style = MaterialTheme.typography.headlineSmall, color = sp.label)
                Text(error ?: "验证身份以查看订阅账本", style = MaterialTheme.typography.bodySmall, color = sp.label2)
                Spacer(Modifier.height(6.dp))
                PrimaryPillButton(
                    text = "生物识别解锁",
                    leadingIcon = Icons.Rounded.Lock,
                    onClick = onUnlock,
                )
            }
        }
    }
}
