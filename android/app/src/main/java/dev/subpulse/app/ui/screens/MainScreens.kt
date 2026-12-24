package dev.subpulse.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.reminder.ReminderScheduler
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun OverviewScreen(
    subs: List<SubscriptionDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    hideAmounts: Boolean,
    syncing: Boolean,
    pendingOutboxCount: Int,
    onToggleMask: () -> Unit,
    onSync: () -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val today = LocalDate.now()
    val base = settings.baseCurrency
    val mrr = BillingEngine.totalMonthly(subs, base, fx, today)
    val arr = mrr * 12.0
    val activeSubs = subs.filter { !BillingEngine.isStopped(it) && it.status != "paused" }
    val dropCount = activeSubs.count { it.planToDrop == true }
    val upcoming = activeSubs.mapNotNull { sub ->
        val due = BillingEngine.nextDueDate(sub, today) ?: return@mapNotNull null
        Triple(sub, due, BillingEngine.daysUntil(due, today))
    }.sortedBy { it.second }.take(10)

    // Simple 12-month category breakdown for quick offline reporting.
    val byCategory = activeSubs
        .groupBy { it.category }
        .mapValues { (_, list) -> list.sumOf { BillingEngine.monthlyCost(it, base, fx, today) } }
        .entries
        .sortedByDescending { it.value }
        .take(5)
    val maxCat = byCategory.maxOfOrNull { it.value }?.coerceAtLeast(0.01) ?: 1.0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "每月固定支出",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onToggleMask) {
                            Icon(
                                if (hideAmounts) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = "隐藏/显示金额",
                            )
                        }
                        IconButton(onClick = onSync, enabled = !syncing) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "立即同步")
                        }
                    }
                    Text(
                        BillingEngine.formatMoney(mrr, base, hideAmounts),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "预计每年 ${BillingEngine.formatMoney(arr, base, hideAmounts)} · ${activeSubs.size} 项在用" +
                            if (dropCount > 0) " · $dropCount 项计划放生" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                    if (pendingOutboxCount > 0) {
                        Text(
                            "待同步离线更改：$pendingOutboxCount 条",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
            }
        }

        item {
            Text("近期续费倒计时", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }

        if (upcoming.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "暂无即将到期的订阅。点击右下角「+」快速录入或前往「设置」扫码同步。",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(upcoming, key = { it.first.id }) { (sub, due, days) ->
                SubscriptionRowCard(
                    sub = sub,
                    due = due,
                    days = days,
                    hideAmounts = hideAmounts,
                    onClick = { onOpenDetail(sub) },
                )
            }
        }

        if (byCategory.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text("分类支出占比", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        byCategory.forEach { (cat, value) ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(cat, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${BillingEngine.formatMoney(value, base, hideAmounts)}/月",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (value / maxCat).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
fun SubscriptionListScreen(
    subs: List<SubscriptionDto>,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    val today = LocalDate.now()

    val filtered = subs.filter { sub ->
        val matchesQuery = query.isBlank() ||
            listOfNotNull(sub.name, sub.category, sub.datacenter, sub.region, sub.notes)
                .any { it.contains(query, ignoreCase = true) }
        val due = BillingEngine.nextDueDate(sub, today)
        val days = due?.let { BillingEngine.daysUntil(it, today) }
        val matchesFilter = when (filter) {
            "soon" -> days != null && days <= 30 && !BillingEngine.isStopped(sub)
            "drop" -> sub.planToDrop == true && !BillingEngine.isStopped(sub)
            "asset" -> sub.cycle.unit == "day" || (sub.cycle.unit == "year" && sub.cycle.every >= 2)
            "stopped" -> BillingEngine.isStopped(sub) || sub.status == "paused"
            else -> true
        }
        matchesQuery && matchesFilter
    }.sortedBy { BillingEngine.nextDueDate(it, today) ?: LocalDate.MAX }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索名称、机房、运营商或备注") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "all" to "全部 (${subs.size})",
                "soon" to "30天内",
                "drop" to "计划放生",
                "asset" to "保活/多年",
                "stopped" to "暂停/停用",
            ).forEach { (key, label) ->
                FilterChip(
                    selected = filter == key,
                    onClick = { filter = key },
                    label = { Text(label) },
                )
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(filtered, key = { it.id }) { sub ->
                val due = BillingEngine.nextDueDate(sub, today)
                val days = due?.let { BillingEngine.daysUntil(it, today) }
                SubscriptionRowCard(
                    sub = sub,
                    due = due,
                    days = days,
                    hideAmounts = hideAmounts,
                    onClick = { onOpenDetail(sub) },
                )
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun SubscriptionRowCard(
    sub: SubscriptionDto,
    due: LocalDate?,
    days: Long?,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val drop = sub.planToDrop == true && !BillingEngine.isStopped(sub)
    val displayPrice = due?.let { BillingEngine.priceAt(sub, it) } ?: sub.price
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        sub.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (drop) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.extraSmall,
                        ) {
                            Text(
                                "计划放生",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    listOfNotNull(
                        BillingEngine.cycleShortLabel(sub.cycle, zh = true),
                        sub.datacenter,
                        if (sub.renewal == "manual") "手动续费" else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    BillingEngine.formatMoney(displayPrice, sub.currency, hideAmounts),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                if (days != null) {
                    val label = when {
                        days < 0 -> "逾期 ${-days} 天"
                        days == 0L -> "今天到期"
                        else -> "${days} 天后"
                    }
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (drop || days <= 3) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionDetailSheet(
    sub: SubscriptionDto,
    hideAmounts: Boolean,
    onDismiss: () -> Unit,
    onMarkRenewed: () -> Unit,
    onTogglePlanToDrop: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val due = BillingEngine.nextDueDate(sub, today)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(sub.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "${BillingEngine.formatMoney(sub.price, sub.currency, hideAmounts)} · ${BillingEngine.cycleShortLabel(sub.cycle, true)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            sub.intro?.let { intro ->
                Text(
                    "首期优惠价 ${BillingEngine.formatMoney(intro.price, sub.currency, hideAmounts)}，至 ${intro.until} 后恢复原价",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            if (due != null) {
                Text("下次到期 / 扣款日：${BillingEngine.formatDate(due)}", style = MaterialTheme.typography.bodyMedium)
            }
            sub.datacenter?.let { Text("机房 / 运营商：$it", style = MaterialTheme.typography.bodyMedium) }
            sub.remindSchedule?.let {
                Text("多节点提醒：${if (it.isEmpty()) "已关闭" else it.joinToString(" / ") + " 天"}", style = MaterialTheme.typography.bodyMedium)
            }
            sub.notes?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("计划到期放生（提醒取消/备份）", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = sub.planToDrop == true, onCheckedChange = onTogglePlanToDrop)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onMarkRenewed, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("确认已续费")
                }
                sub.manageUrl?.takeIf { it.startsWith("http") }?.let { url ->
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("管理")
                    }
                }
            }
            TextButton(onClick = onDelete, modifier = Modifier.align(Alignment.End)) {
                Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun WalletScreen(
    methods: List<PaymentMethodDto>,
    hideAmounts: Boolean,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("钱包与话费余额", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        if (methods.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "尚未同步支付方式或余额卡。",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(methods, key = { it.id }) { m ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                listOfNotNull(m.kind, m.currency, m.balanceExpires?.let { "到期 $it" }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        m.balance?.let {
                            Text(
                                BillingEngine.formatMoney(it, m.currency, hideAmounts),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    isPaired: Boolean,
    serverUrl: String?,
    lastSyncedAtMs: Long,
    syncStatus: String?,
    syncing: Boolean,
    biometricEnabled: Boolean,
    widgetHideAmounts: Boolean,
    onScanQr: () -> Unit,
    onManualConnect: (server: String, token: String) -> Unit,
    onSyncNow: () -> Unit,
    onDisconnect: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleWidgetHide: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var showManual by remember { mutableStateOf(false) }
    var serverInput by remember { mutableStateOf(serverUrl.orEmpty()) }
    var tokenInput by remember { mutableStateOf("") }
    val exactOk = ReminderScheduler.canScheduleExactAlarms(context)
    val lastSyncLabel = if (lastSyncedAtMs > 0L) {
        DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(lastSyncedAtMs))
    } else "从未"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("服务器同步（App Sync v1）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (isPaired) {
                        Text("已绑定：$serverUrl", style = MaterialTheme.typography.bodySmall)
                        Text("上次同步：$lastSyncLabel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        syncStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onSyncNow, enabled = !syncing) { Text(if (syncing) "同步中…" else "立即同步") }
                            OutlinedButton(onClick = onDisconnect) { Text("断开连接") }
                        }
                    } else {
                        Text(
                            "支持 Cloudflare Workers 与 Docker 自托管后端，请在 Web「设置 → 设备连接」生成二维码。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onScanQr) {
                                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("扫码配对")
                            }
                            OutlinedButton(onClick = { showManual = !showManual }) { Text("手动令牌") }
                        }
                        if (showManual) {
                            OutlinedTextField(
                                value = serverInput,
                                onValueChange = { serverInput = it },
                                label = { Text("服务器地址") },
                                placeholder = { Text("https://subpulse.example.com") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = tokenInput,
                                onValueChange = { tokenInput = it },
                                label = { Text("Sync Token (cal_sync_...)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                enabled = serverInput.startsWith("http") && tokenInput.isNotBlank(),
                                onClick = { onManualConnect(serverInput, tokenInput) },
                            ) { Text("连接并同步") }
                        }
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("隐私与小组件", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("指纹 / 面容应用锁", style = MaterialTheme.typography.bodyMedium)
                            Text("切回后台自动隐藏账本内容", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = biometricEnabled, onCheckedChange = onToggleBiometric)
                    }
                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("桌面小组件金额打码", style = MaterialTheme.typography.bodyMedium)
                            Text("小组件右上角亦可一键切换", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = widgetHideAmounts, onCheckedChange = onToggleWidgetHide)
                    }
                }
            }
        }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            if (exactOk) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = if (exactOk) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text("本地精确提醒与保活", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        if (exactOk) "精确闹钟权限已就绪。重启手机后将自动恢复全部多节点提醒。"
                        else "请授予「闹钟和提醒」精确权限，避免系统省电延迟保活/放生提醒。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            AssistChip(
                                onClick = {
                                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                                },
                                label = { Text("精确闹钟设置") },
                            )
                        }
                        AssistChip(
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
                            label = { Text("电池优化白名单") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PrivacyLockOverlay(onUnlock: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                Text("SubPulse 已锁定", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Button(onClick = onUnlock) { Text("生物识别解锁") }
            }
        }
    }
}
