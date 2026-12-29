package dev.subpulse.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.data.model.TopUpDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.domain.calibrationDate
import dev.subpulse.app.domain.walletInputError
import dev.subpulse.app.domain.walletNumber
import dev.subpulse.app.domain.walletWebsite
import dev.subpulse.app.domain.WalletRunway
import dev.subpulse.app.ui.components.CircleActionButton
import dev.subpulse.app.ui.components.EmptyStateCard
import dev.subpulse.app.ui.components.GroupCell
import dev.subpulse.app.ui.components.MethodMarkIcon
import dev.subpulse.app.ui.components.MetricTile
import dev.subpulse.app.ui.components.OptionPickerSheet
import dev.subpulse.app.ui.components.PayCardFace
import dev.subpulse.app.ui.components.PickerOption
import dev.subpulse.app.ui.components.PickerPill
import dev.subpulse.app.ui.components.PrimaryPillButton
import dev.subpulse.app.ui.components.SectionGroup
import dev.subpulse.app.ui.components.SegmentedControl
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubAvatar
import dev.subpulse.app.ui.components.SubPulseCard
import dev.subpulse.app.ui.components.SubPulseTopBar
import dev.subpulse.app.ui.components.WalletBrandCatalog
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

private val WALLET_COMMON_CURRENCIES = listOf(
    "CNY", "USD", "TRY", "EUR", "GBP", "HKD", "TWD", "JPY", "KRW", "SGD",
    "NGN", "PHP", "INR", "MYR", "THB", "VND", "IDR", "AUD", "CAD", "BRL",
    "ARS", "EGP", "PKR", "RUB", "UAH", "KZT", "CHF", "MXN",
)

private val WALLET_REGIONS = listOf(
    "" to "不区分",
    "CN" to "中国大陆",
    "HK" to "中国香港",
    "TW" to "中国台湾",
    "US" to "美国",
    "TR" to "土耳其",
    "JP" to "日本",
    "GB" to "英国",
    "SG" to "新加坡",
    "NG" to "尼日利亚",
    "PH" to "菲律宾",
    "IN" to "印度",
    "MY" to "马来西亚",
    "DE" to "德国",
    "NL" to "荷兰",
    "KR" to "韩国",
    "AU" to "澳大利亚",
    "CA" to "加拿大",
    "EU" to "欧盟",
)

private fun paysWith(sub: SubscriptionDto, method: PaymentMethodDto, today: LocalDate): Boolean {
    if (sub.proxy != null) return false
    if (!BillingEngine.isActive(sub, today)) return false
    return BillingEngine.currentPhase(sub, today).methodId == method.id
}

private fun cardHint(method: PaymentMethodDto, rw: WalletRunway?): String {
    if (rw != null && method.balance != null) {
        if (rw.monthlyDrain <= 0.0 && rw.runsOutOn == null) return "暂无扣款"
        if (rw.runsOutOn == null) return "余额充足"
        return if (rw.coveredCharges > 0) "还能扣 ${rw.coveredCharges} 期" else "余额不足"
    }
    if (!method.last4.isNullOrBlank()) return "•••• ${method.last4}"
    return if (method.kind.lowercase() in WalletBrandCatalog.BALANCE_KINDS) "未设余额" else ""
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(
    methods: List<PaymentMethodDto>,
    subs: List<SubscriptionDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    fxHistory: dev.subpulse.app.data.model.FxHistoryMap = emptyMap(),
    hideAmounts: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenSubDetail: (SubscriptionDto) -> Unit,
    onOpenFamily: () -> Unit = {},
    onSaveMethod: (previous: PaymentMethodDto?, updated: PaymentMethodDto) -> Unit,
    onDeleteMethod: (String) -> Unit,
    onAddTopUp: (methodId: String, topUp: TopUpDto?, newBalance: Double, balanceExpires: String?) -> Unit = { _, _, _, _ -> },
    onDeleteTopUp: (methodId: String, index: Int) -> Unit = { _, _ -> },
) {
    val sp = LocalSubPulseColors.current
    val uriHandler = LocalUriHandler.current
    val today = remember(settings.timezone) { BillingEngine.todayIn(settings.timezone) }
    val base = settings.baseCurrency
    val signed = settings.signedAmounts

    var editingMethod by remember { mutableStateOf<PaymentMethodDto?>(null) }
    var addingMethod by remember { mutableStateOf(false) }
    var viewingMethodId by remember { mutableStateOf<String?>(null) }
    var topUpMethodId by remember { mutableStateOf<String?>(null) }
    val viewingMethod = viewingMethodId?.let { id -> methods.find { it.id == id } }
    val topUpMethod = topUpMethodId?.let { id -> methods.find { it.id == id } }

    val runways = remember(methods, subs, fx, today, fxHistory) {
        methods.associate { it.id to BillingEngine.runwayFor(it, subs, fx, today, fxHistory) }
    }
    val current = remember(subs, today) { subs.map { BillingEngine.currentPhase(it, today) } }
    val live = remember(current, today) { current.filter { BillingEngine.isActive(it, today) } }
    val unassigned = remember(live, methods) {
        live.filter { s -> s.proxy == null && (s.methodId.isNullOrBlank() || methods.none { m -> m.id == s.methodId }) }
    }
    val sharedCount = remember(subs) { subs.count { it.share != null } }
    val activeRunways = remember(methods, runways) {
        methods.mapNotNull { m ->
            val r = runways[m.id]
            if (r != null && m.balance != null && r.monthlyDrain > 0.0) r else null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sp.bg),
    ) {
        SubPulseTopBar(
            title = "钱包",
            subtitle = if (methods.isNotEmpty()) "${methods.size} 种支付方式" else null,
            onOpenDrawer = onOpenDrawer,
            actions = {
                CircleActionButton(onClick = { addingMethod = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "添加支付方式", tint = sp.label, modifier = Modifier.size(20.dp))
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (methods.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = "0 种支付方式",
                        body = "添加银行卡、微信/支付宝、App Store 余额或手机话费，即可管理支出分布与余额续航。",
                        actionLabel = "添加",
                        onAction = { addingMethod = true },
                    )
                }
            } else {
                item {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val cols = if (maxWidth >= 560.dp) 2 else 1
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            val entries: List<PaymentMethodDto?> = methods + listOf<PaymentMethodDto?>(null)
                            entries.chunked(cols).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    rowItems.forEach { m ->
                                        if (m != null) {
                                            val liveHere = live.filter { paysWith(it, m, today) }
                                            val rw = runways[m.id]
                                            val hasBalance = rw != null && m.balance != null
                                            val monthly = liveHere.sumOf { BillingEngine.monthlyCost(it, m.currency, fx, today) }
                                            val cardLabel = if (hasBalance) "余额" else "每月支出"
                                            val cardValue = if (hasBalance) {
                                                BillingEngine.formatMoneyFixed2(rw!!.currentBalance, m.currency, hideAmounts)
                                            } else {
                                                BillingEngine.formatMoneyFixed2(monthly, m.currency, hideAmounts, signedExpense = signed)
                                            }
                                            val cardRight = if (hasBalance && rw!!.monthlyDrain > 0.0) {
                                                "每月约扣 ${BillingEngine.formatMoneyFixed2(rw.monthlyDrain, m.currency, hideAmounts, signedExpense = signed)}"
                                            } else {
                                                "${liveHere.size} 个订阅"
                                            }
                                            val cardRightSub = if (hasBalance && rw!!.monthlyDrain > 0.0) {
                                                "${liveHere.size} 个订阅"
                                            } else {
                                                cardHint(m, rw)
                                            }
                                            PayCardFace(
                                                method = m,
                                                label = cardLabel,
                                                value = cardValue,
                                                right = cardRight,
                                                rightSub = cardRightSub,
                                                modifier = Modifier.weight(1f),
                                                onClick = { viewingMethodId = m.id },
                                            )
                                        } else {
                                            // Web mobile dashed "+ 添加" card placeholder
                                            val dashColor = sp.label3.copy(alpha = 0.55f)
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1.586f)
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .clickable { addingMethod = true }
                                                    .drawBehind {
                                                        drawRoundRect(
                                                            color = dashColor,
                                                            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                                                            style = Stroke(
                                                                width = 1.dp.toPx(),
                                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
                                                            ),
                                                        )
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = sp.label2, modifier = Modifier.size(22.dp))
                                                    Text("添加", style = MaterialTheme.typography.bodyMedium, color = sp.label2)
                                                }
                                            }
                                        }
                                    }
                                    if (rowItems.size < cols) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Runway section (only shown when any balance method has active drain)
            if (activeRunways.isNotEmpty()) {
                item {
                    SectionGroup(title = "余额续航") {
                        activeRunways.forEachIndexed { idx, rw ->
                            val days = rw.daysLeft
                            val pct = when {
                                rw.monthlyDrain <= 0.0 -> 1f
                                days == null -> 1f
                                else -> (days.coerceIn(0L, 365L) / 365f).coerceAtLeast(0.04f)
                            }
                            val barColor = when {
                                days != null && days <= 7 -> sp.loss
                                days != null && days <= (rw.method.lowRunwayDays ?: 30) -> sp.orange
                                else -> sp.gain
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewingMethodId = rw.method.id }
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MethodMarkIcon(method = rw.method, size = 28.dp)
                                    Text(rw.method.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = sp.label, modifier = Modifier.weight(1f))
                                    Text(
                                        BillingEngine.formatMoneyFixed2(rw.currentBalance, rw.method.currency, hideAmounts),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold,
                                        color = sp.label,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { pct },
                                    color = barColor,
                                    trackColor = sp.card2,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    listOf("今天", "3 个月", "半年", "9 个月", "1 年").forEach { tick ->
                                        Text(tick, style = MaterialTheme.typography.labelSmall, color = sp.label3)
                                    }
                                }
                                Text(
                                    text = if (rw.runsOutOn != null) {
                                        "还能扣 ${rw.coveredCharges} 期，预计 ${BillingEngine.formatDate(rw.runsOutOn)} 不足；撑满一年需补 ${BillingEngine.formatMoneyFixed2(rw.topUp12m, rw.method.currency, hideAmounts)}"
                                    } else {
                                        "未来 3 年够用，覆盖 ${rw.coveredCharges} 期扣款"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sp.label2,
                                )
                            }
                            if (idx < activeRunways.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.6.dp, color = sp.sep)
                            }
                        }
                    }
                }
            }

            // Shared plans shortcut (matching Web Wallet.tsx)
            if (sharedCount > 0) {
                item {
                    SectionGroup {
                        GroupCell(
                            label = "合租与分摊",
                            leading = { Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = sp.label2, modifier = Modifier.size(19.dp)) },
                            valueText = "$sharedCount 个",
                            showChevron = true,
                            showDivider = false,
                            onClick = onOpenFamily,
                        )
                    }
                }
            }

            // Unassigned active subscriptions (matching Web Wallet.tsx)
            if (unassigned.isNotEmpty()) {
                item {
                    SectionGroup(title = "未指定支付方式  ${unassigned.size}") {
                        unassigned.forEachIndexed { idx, s ->
                            GroupCell(
                                label = s.name,
                                leading = { SubAvatar(sub = s, size = 28.dp) },
                                valueText = BillingEngine.formatMoneyFixed2(s.price, s.currency, hideAmounts),
                                showDivider = idx < unassigned.lastIndex,
                                onClick = { onOpenSubDetail(s) },
                            )
                        }
                    }
                }
            }
        }
    }

    // Method detail sheet (matching Web MethodSheet)
    viewingMethod?.let { m ->
        val rw = runways[m.id]
        val liveCount = live.count { paysWith(it, m, today) }
        val allLinked = current
            .filter { it.proxy == null && it.methodId == m.id }
            .sortedBy { if (BillingEngine.isActive(it, today)) 0 else 1 }

        ModalBottomSheet(onDismissRequest = { viewingMethodId = null }, containerColor = sp.bg) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        m.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = sp.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    m.url?.let(::walletWebsite)?.let { u ->
                        CircleActionButton(onClick = { runCatching { uriHandler.openUri(u) } }) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = "官网", tint = sp.label, modifier = Modifier.size(18.dp))
                        }
                    }
                    CircleActionButton(
                        onClick = { topUpMethodId = m.id },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "充值或校准余额", tint = sp.label, modifier = Modifier.size(18.dp))
                    }
                    CircleActionButton(
                        onClick = {
                            viewingMethodId = null
                            editingMethod = m
                        },
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "编辑", tint = sp.accent, modifier = Modifier.size(18.dp))
                    }
                }

                // Mini card face header
                PayCardFace(
                    method = m,
                    label = if (rw != null && m.balance != null) "余额" else "每月支出",
                    value = if (rw != null && m.balance != null) {
                        BillingEngine.formatMoneyFixed2(rw.currentBalance, m.currency, hideAmounts)
                    } else {
                        val mo = live.filter { paysWith(it, m, today) }.sumOf { BillingEngine.monthlyCost(it, m.currency, fx, today) }
                        BillingEngine.formatMoneyFixed2(mo, m.currency, hideAmounts, signedExpense = signed)
                    },
                    right = if (rw != null && m.balance != null && rw.monthlyDrain > 0) {
                        "每月约扣 ${BillingEngine.formatMoneyFixed2(rw.monthlyDrain, m.currency, hideAmounts)}"
                    } else "$liveCount 个订阅",
                    rightSub = cardHint(m, rw),
                )

                if (rw != null && m.balance != null) {
                    SectionGroup(title = "余额续航") {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = if (rw.runsOutOn != null) {
                                    "可覆盖 ${rw.coveredCharges} 期，预计 ${BillingEngine.formatDate(rw.runsOutOn)} 不足；撑满一年需补 ${BillingEngine.formatMoneyFixed2(rw.topUp12m, m.currency, hideAmounts)}"
                                } else {
                                    "未来 12 个月余额充足（覆盖 ${rw.coveredCharges} 期）"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = sp.label2,
                            )
                            m.balanceExpires?.takeIf { it.isNotBlank() }?.let { exp ->
                                Text("余额到期：$exp", style = MaterialTheme.typography.labelSmall, color = sp.orange)
                            }
                        }
                    }
                }

                SectionGroup(title = "关联订阅  $liveCount") {
                    if (allLinked.isEmpty()) {
                        Box(modifier = Modifier.padding(16.dp)) {
                            Text("暂无", style = MaterialTheme.typography.bodySmall, color = sp.label3)
                        }
                    } else {
                        allLinked.forEachIndexed { idx, sub ->
                            val isActiveSub = BillingEngine.isActive(sub, today)
                            GroupCell(
                                label = sub.name,
                                leading = {
                                    Box(modifier = Modifier.alpha(if (isActiveSub) 1f else 0.45f)) {
                                        SubAvatar(sub = sub, size = 28.dp)
                                    }
                                },
                                valueText = "${BillingEngine.formatMoneyFixed2(sub.price, sub.currency, hideAmounts)} ${BillingEngine.cycleShortLabel(sub.cycle, true)}",
                                valueColor = if (isActiveSub) sp.label2 else sp.label3,
                                showDivider = idx < allLinked.lastIndex,
                                onClick = {
                                    viewingMethodId = null
                                    onOpenSubDetail(sub)
                                },
                            )
                        }
                    }
                }

                val tops = m.topUps.orEmpty()
                if (tops.isNotEmpty()) {
                    SectionGroup(title = "充值记录  ${tops.size}") {
                        tops.withIndex().reversed().forEachIndexed { rowIdx, (origIdx, tp) ->
                            val costSub = listOfNotNull(
                                tp.cost?.let { c -> "花费 ${BillingEngine.formatMoneyFixed2(c, tp.costCurrency ?: base, hideAmounts)}" },
                                tp.note?.takeIf { it.isNotBlank() },
                            ).joinToString(" · ").ifBlank { null }
                            GroupCell(
                                label = tp.date.ifBlank { "未填日期" },
                                subtitle = costSub,
                                showDivider = rowIdx < tops.lastIndex,
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "+${BillingEngine.formatMoneyFixed2(tp.amount, m.currency, hideAmounts)}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                            color = sp.gain,
                                        )
                                        IconButton(
                                            onClick = { onDeleteTopUp(m.id, origIdx) },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "删除充值记录", tint = sp.label3, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                },
                            )
                        }
                    }
                }

                m.notes?.takeIf { it.isNotBlank() }?.let { note ->
                    SectionGroup(title = "备注") {
                        Text(note, style = MaterialTheme.typography.bodySmall, color = sp.label2, modifier = Modifier.padding(16.dp))
                    }
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }

    topUpMethod?.let { m ->
        val rw = runways[m.id]
        TopUpSheet(
            method = m,
            currentBalance = rw?.currentBalance ?: (m.balance ?: 0.0),
            defaultCostCurrency = base,
            fx = fx,
            today = today,
            hideAmounts = hideAmounts,
            onDismiss = { topUpMethodId = null },
            onSubmit = { topUp, newBalance, expires ->
                topUpMethodId = null
                onAddTopUp(m.id, topUp, newBalance, expires)
            },
            onDeleteTopUp = { idx -> onDeleteTopUp(m.id, idx) },
        )
    }

    if (addingMethod || editingMethod != null) {
        MethodEditorSheet(
            initial = editingMethod,
            defaultCurrency = base,
            fx = fx,
            today = today,
            onDismiss = {
                addingMethod = false
                editingMethod = null
            },
            onDelete = editingMethod?.let { m ->
                {
                    editingMethod = null
                    onDeleteMethod(m.id)
                }
            },
            onSave = { updated ->
                val prev = editingMethod
                addingMethod = false
                editingMethod = null
                onSaveMethod(prev, updated)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopUpSheet(
    method: PaymentMethodDto,
    currentBalance: Double,
    defaultCostCurrency: String,
    fx: FxTableDto,
    today: LocalDate,
    hideAmounts: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (topUp: TopUpDto?, newBalance: Double, balanceExpires: String?) -> Unit,
    onDeleteTopUp: (Int) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val todayStr = BillingEngine.formatDate(today)
    var mode by remember { mutableStateOf("add") }
    var amountText by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(todayStr) }
    var costText by remember { mutableStateOf("") }
    var costCurrency by remember { mutableStateOf(defaultCostCurrency) }
    var note by remember { mutableStateOf("") }
    var expires by remember { mutableStateOf(method.balanceExpires.orEmpty()) }
    var dateTarget by remember { mutableStateOf<String?>(null) }
    var pickingCostCcy by remember { mutableStateOf(false) }

    val parsedAmount = amountText.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    val parsedCost = if (costText.isBlank()) null else costText.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
    val costInvalid = costText.isNotBlank() && parsedCost == null
    val nextBalance = when {
        parsedAmount == null -> currentBalance
        mode == "add" -> kotlin.math.round((currentBalance + parsedAmount) * 100.0) / 100.0
        else -> parsedAmount
    }
    val canSave = parsedAmount != null && (mode == "set" || parsedAmount > 0.0) && !costInvalid && nextBalance.isFinite()
    val currencyList = remember(fx, costCurrency) {
        (WALLET_COMMON_CURRENCIES + listOf(costCurrency) + fx.rates.keys.sorted()).filter { it.isNotBlank() }.distinct()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = sp.bg, dragHandle = null) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(method.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = sp.label)
                CircleActionButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = sp.label, modifier = Modifier.size(18.dp))
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SegmentedControl(
                    options = listOf("add" to "充值", "set" to "校准余额"),
                    selected = mode,
                    onSelect = { mode = it },
                )
                SectionGroup {
                    WalletInlineInputCell(
                        label = if (mode == "add") "充值金额 (${method.currency})" else "实际余额 (${method.currency})",
                        value = amountText,
                        placeholder = "0.00",
                        keyboardType = KeyboardType.Decimal,
                        onValueChange = { amountText = it },
                    )
                    GroupCell(label = "当前估算", valueText = BillingEngine.formatMoneyFixed2(currentBalance, method.currency, hideAmounts))
                    GroupCell(
                        label = "保存后余额",
                        valueText = BillingEngine.formatMoneyFixed2(nextBalance, method.currency, hideAmounts),
                        valueColor = sp.label,
                    )
                    GroupCell(
                        label = "余额到期",
                        showDivider = false,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (expires.isNotBlank()) {
                                    Text(
                                        "清除",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sp.label3,
                                        modifier = Modifier.clickable { expires = "" }.padding(4.dp),
                                    )
                                }
                                PickerPill(text = expires.ifBlank { "可选" }, onClick = { dateTarget = "expires" })
                            }
                        },
                    )
                }
                if (mode == "add") {
                    SectionGroup(title = "充值明细（可选）") {
                        GroupCell(
                            label = "日期",
                            trailing = { PickerPill(text = date, onClick = { dateTarget = "date" }) },
                        )
                        WalletInlineInputCell(
                            label = "实际花费",
                            value = costText,
                            placeholder = "可选（用于折算购汇成本）",
                            keyboardType = KeyboardType.Decimal,
                            onValueChange = { costText = it },
                        )
                        GroupCell(
                            label = "花费币种",
                            trailing = {
                                PickerPill(
                                    text = "${BillingEngine.currencyFlag(costCurrency)} $costCurrency",
                                    onClick = { pickingCostCcy = true },
                                )
                            },
                        )
                        WalletInlineInputCell(
                            label = "备注",
                            value = note,
                            placeholder = "如 礼品卡 / 优惠渠道",
                            showDivider = false,
                            onValueChange = { note = it },
                        )
                    }
                }
                val tops = method.topUps.orEmpty()
                if (tops.isNotEmpty()) {
                    SectionGroup(title = "历史充值  ${tops.size}") {
                        tops.withIndex().reversed().forEachIndexed { rowIdx, (origIdx, tp) ->
                            val sub = listOfNotNull(
                                tp.cost?.let { c -> "花费 ${BillingEngine.formatMoneyFixed2(c, tp.costCurrency ?: defaultCostCurrency, hideAmounts)}" },
                                tp.note?.takeIf { it.isNotBlank() },
                            ).joinToString(" · ").ifBlank { null }
                            GroupCell(
                                label = tp.date.ifBlank { "未填日期" },
                                subtitle = sub,
                                showDivider = rowIdx < tops.lastIndex,
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "+${BillingEngine.formatMoneyFixed2(tp.amount, method.currency, hideAmounts)}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                            color = sp.gain,
                                        )
                                        IconButton(onClick = { onDeleteTopUp(origIdx) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "删除", tint = sp.label3, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
            Row(
                modifier = Modifier.fillMaxWidth().background(sp.bg).padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(999.dp), border = BorderStroke(0.8.dp, sp.border)) {
                    Text("取消", color = sp.label)
                }
                Spacer(Modifier.width(8.dp))
                PrimaryPillButton(
                    text = if (mode == "add") "记入充值" else "保存余额",
                    enabled = canSave,
                    onClick = {
                        val top = if (mode == "add" && parsedAmount != null && parsedAmount > 0.0) {
                            TopUpDto(
                                date = date,
                                amount = parsedAmount,
                                cost = parsedCost,
                                costCurrency = if (parsedCost != null) costCurrency else null,
                                note = note.trim().ifEmpty { null },
                            )
                        } else null
                        onSubmit(top, nextBalance, expires.trim().ifEmpty { null })
                    },
                )
            }
        }
    }

    if (pickingCostCcy) {
        OptionPickerSheet(
            title = "花费币种",
            options = currencyList.map { code ->
                PickerOption(code, code, subtitle = BillingEngine.currencyNameZh(code), leadingText = BillingEngine.currencyFlag(code))
            },
            selected = costCurrency,
            searchable = true,
            searchPlaceholder = "搜索币种...",
            onSelect = { costCurrency = it },
            onDismiss = { pickingCostCcy = false },
        )
    }

    dateTarget?.let { target ->
        val initialIso = if (target == "date") date else expires
        val initialMillis = (BillingEngine.parseDate(initialIso) ?: today)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val dpState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { dateTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        dpState.selectedDateMillis?.let { ms ->
                            val iso = BillingEngine.formatDate(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate())
                            if (target == "date") date = iso else expires = iso
                        }
                        dateTarget = null
                    },
                ) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { dateTarget = null }) { Text("取消") } },
        ) { DatePicker(state = dpState) }
    }
}

/**
 * Web-aligned Add / Edit Payment Method Sheet (`app/src/views/Wallet.tsx` `MethodEditor`):
 * - Live `PayCardFace` preview at top
 * - Grouped 2-column cell rows (`Label | PickerPill / borderless inline input`)
 * - Conditional fields for Bank/Credit/Crypto (bank, network, last4), Phone/SIM (phone), and Balance kinds (balance, asOf, expires, lowAlert)
 * - Sticky bottom Cancel / Save footer
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MethodEditorSheet(
    initial: PaymentMethodDto?,
    defaultCurrency: String,
    fx: FxTableDto = FxTableDto(),
    today: LocalDate,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (PaymentMethodDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isNew = initial == null

    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember { mutableStateOf(initial?.url.orEmpty()) }
    var kind by remember { mutableStateOf(initial?.kind ?: "appstore") }
    var bank by remember { mutableStateOf(initial?.bank.orEmpty()) }
    var currency by remember { mutableStateOf(initial?.currency ?: defaultCurrency) }
    var network by remember { mutableStateOf(initial?.network.orEmpty()) }
    var last4 by remember { mutableStateOf(initial?.last4.orEmpty()) }
    var region by remember { mutableStateOf(initial?.region.orEmpty()) }
    var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }
    var logo by remember { mutableStateOf(initial?.logo.orEmpty()) }
    var logoWide by remember { mutableStateOf(initial?.logoWide == true) }
    var color by remember { mutableStateOf(initial?.color.orEmpty()) }
    var cashbackText by remember { mutableStateOf(initial?.cashback?.let { walletNumber(it) }.orEmpty()) }
    var balanceText by remember { mutableStateOf(initial?.balance?.let { walletNumber(it) }.orEmpty()) }
    var balanceAsOf by remember { mutableStateOf(initial?.balanceAsOf.orEmpty()) }
    var datePicked by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var balanceExpires by remember { mutableStateOf(initial?.balanceExpires.orEmpty()) }
    var lowRunwayDays by remember { mutableStateOf(initial?.lowRunwayDays ?: 30) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }

    var activePicker by remember { mutableStateOf<String?>(null) }
    var datePickerTarget by remember { mutableStateOf<String?>(null) } // "asOf" | "expires"

    val isCardKind = kind.lowercase() in WalletBrandCatalog.CARD_KINDS
    val isBankKind = kind.lowercase() == "debit" || kind.lowercase() == "credit"
    val isBalanceKind = kind.lowercase() in WalletBrandCatalog.BALANCE_KINDS
    val isSimKind = kind.lowercase() == "phone" || kind.lowercase() == "carrier"

    val previewDto = remember(
        name, url, kind, bank, currency, network, last4, region, phone, logo, logoWide, color, cashbackText, initial,
    ) {
        PaymentMethodDto(
            id = initial?.id ?: "preview",
            name = name.ifBlank { "新的支付方式" },
            kind = kind,
            currency = currency,
            bank = bank.trim().ifEmpty { null },
            network = network.trim().ifEmpty { null },
            last4 = last4.trim().ifEmpty { null },
            region = region.trim().ifEmpty { null },
            phone = phone.trim().ifEmpty { null },
            url = url.trim().ifEmpty { null },
            logo = logo.trim().ifEmpty { null },
            logoWide = if (logo.isNotBlank() && logoWide) true else null,
            color = color.trim().takeIf { Regex("^#[0-9a-fA-F]{6}$").matches(it) },
            cashback = cashbackText.toDoubleOrNull()?.takeIf { it.isFinite() },
        )
    }

    val inputError = walletInputError(balanceText, cashbackText)
    val hasBuiltInBrand = WalletBrandCatalog.brandOf(previewDto) != null
    val detectedBank = WalletBrandCatalog.bankOf(previewDto)
    val currencyOptions = remember(fx, currency) {
        (WALLET_COMMON_CURRENCIES + listOf(currency) + fx.rates.keys.sorted()).filter { it.isNotBlank() }.distinct()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sp.bg,
        dragHandle = null,
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            // Sheet Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (isNew) "添加支付方式" else "编辑支付方式",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = sp.label,
                )
                CircleActionButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = sp.label, modifier = Modifier.size(18.dp))
                }
            }

            // Scrollable form body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Live physical card preview (matching Web Screenshot 2!)
                PayCardFace(
                    method = previewDto,
                    label = "",
                    value = "",
                    right = region.uppercase(),
                    rightSub = if (last4.isNotBlank()) "•••• $last4" else "",
                )

                // Primary grouped form card
                SectionGroup {
                    WalletInlineInputCell(
                        label = "名称",
                        value = name,
                        placeholder = "招商银行、App Store 土耳其区…",
                        onValueChange = { name = it },
                    )
                    WalletInlineInputCell(
                        label = "官网 / 充值页",
                        value = url,
                        placeholder = "https://，可选",
                        onValueChange = { url = it },
                        keyboardType = KeyboardType.Uri,
                    )
                    GroupCell(
                        label = "类型",
                        trailing = {
                            PickerPill(
                                text = BillingEngine.methodKindLabelZh(kind),
                                onClick = { activePicker = "kind" },
                            )
                        },
                    )
                    if (isBankKind || bank.isNotBlank()) {
                        val bankName = if (bank.isNotBlank()) {
                            WalletBrandCatalog.BANKS.firstOrNull { it.second == bank }?.first ?: bank
                        } else if (detectedBank != null) {
                            "自动识别"
                        } else "按名称自动识别"
                        GroupCell(
                            label = "银行",
                            subtitle = if (bank.isBlank() && detectedBank != null) "已按名称自动识别" else null,
                            trailing = {
                                PickerPill(text = bankName, onClick = { activePicker = "bank" })
                            },
                        )
                    }
                    GroupCell(
                        label = "Logo",
                        subtitle = when {
                            hasBuiltInBrand && logo.isBlank() -> "${BillingEngine.methodKindLabelZh(kind)} 自带官方标"
                            logo.isNotBlank() -> "已自定义图标"
                            detectedBank != null -> "已匹配银行图标"
                            else -> "未设置，显示名称首字"
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (logo.isNotBlank()) {
                                    Text(
                                        "清除",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sp.label3,
                                        modifier = Modifier.clickable {
                                            logo = ""
                                            logoWide = false
                                        }.padding(4.dp),
                                    )
                                }
                                MethodMarkIcon(method = previewDto, size = 28.dp)
                            }
                        },
                    )
                    if (!hasBuiltInBrand || logo.isNotBlank()) {
                        WalletInlineInputCell(
                            label = "图标链接 / Emoji",
                            value = logo,
                            placeholder = "可选，图片链接或 Emoji",
                            onValueChange = {
                                logo = it
                                if (it.isBlank()) logoWide = false
                            },
                        )
                        if (logo.isNotBlank()) {
                            GroupCell(
                                label = "宽标（横幅图标）",
                                trailing = { Switch(checked = logoWide, onCheckedChange = { logoWide = it }) },
                            )
                        }
                    }
                    GroupCell(
                        label = "币种",
                        trailing = {
                            PickerPill(
                                text = "${BillingEngine.currencyFlag(currency)} $currency",
                                onClick = { activePicker = "currency" },
                            )
                        },
                    )
                    if (isCardKind || network.isNotBlank()) {
                        GroupCell(
                            label = "卡组织",
                            trailing = {
                                PickerPill(
                                    text = if (network.isBlank()) "不显示" else WalletBrandCatalog.networkLabel(network),
                                    onClick = { activePicker = "network" },
                                )
                            },
                        )
                    }
                    if (isCardKind || last4.isNotBlank()) {
                        WalletInlineInputCell(
                            label = "卡号尾号",
                            value = last4,
                            placeholder = "后 4 位，可选",
                            keyboardType = KeyboardType.Number,
                            onValueChange = { if (it.length <= 4) last4 = it.filter(Char::isDigit) },
                        )
                    }
                    GroupCell(
                        label = "地区",
                        trailing = {
                            val regionLabel = WALLET_REGIONS.firstOrNull { it.first == region.uppercase() }?.let { (cc, label) ->
                                if (cc.isEmpty()) label else "${BillingEngine.countryFlag(cc)} $label"
                            } ?: if (region.isBlank()) "不区分" else "${BillingEngine.countryFlag(region)} ${region.uppercase()}"
                            PickerPill(text = regionLabel, onClick = { activePicker = "region" })
                        },
                    )
                    if (isSimKind || phone.isNotBlank()) {
                        WalletInlineInputCell(
                            label = "手机号",
                            value = phone,
                            placeholder = "+63 9xx xxx xxxx",
                            keyboardType = KeyboardType.Phone,
                            onValueChange = { phone = it },
                        )
                    }
                    WalletInlineInputCell(
                        label = "返现 / 积分",
                        value = cashbackText,
                        placeholder = "% 可选",
                        keyboardType = KeyboardType.Decimal,
                        onValueChange = { cashbackText = it },
                    )
                    GroupCell(
                        label = "卡面颜色",
                        showDivider = false,
                        trailing = {
                            val presetColors = listOf("#1f2937", "#1e3a8a", "#0f766e", "#047857", "#7c2d12", "#6d28d9", "#9f1239")
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    "默认",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (color.isBlank()) sp.accent else sp.label3,
                                    fontWeight = if (color.isBlank()) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.clickable { color = "" }.padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                                presetColors.forEach { hex ->
                                    val selected = color.equals(hex, ignoreCase = true)
                                    val swatchColor = Color(android.graphics.Color.parseColor(hex))
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(if (selected) 2.dp else 0.7.dp, if (selected) sp.accent else sp.border, CircleShape)
                                            .clickable { color = hex },
                                    )
                                }
                                if (color.isNotBlank() && presetColors.none { it.equals(color, true) }) {
                                    Text(color, style = MaterialTheme.typography.labelSmall, color = sp.label2)
                                }
                            }
                        },
                    )
                }

                // Balance group (all payment method kinds may optionally track balance)
                SectionGroup(title = "余额") {
                    WalletInlineInputCell(
                        label = "当前余额",
                        value = balanceText,
                        placeholder = "可选",
                        keyboardType = KeyboardType.Decimal,
                        showDivider = isBalanceKind || balanceText.isNotBlank(),
                        onValueChange = {
                            balanceText = it
                            if (!datePicked) balanceAsOf = calibrationDate(
                                initial, it.trim().toDoubleOrNull(), null, BillingEngine.formatDate(today),
                            ).orEmpty()
                        },
                    )
                    if (isBalanceKind || balanceText.isNotBlank()) {
                        GroupCell(
                            label = "校准日",
                            trailing = {
                                PickerPill(
                                    text = balanceAsOf.ifBlank { "YYYY-MM-DD" },
                                    onClick = { datePickerTarget = "asOf" },
                                )
                            },
                        )
                        if (balanceText.isNotBlank()) {
                            GroupCell(
                                label = "余额到期",
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (balanceExpires.isNotBlank()) {
                                            Text(
                                                "清除",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = sp.label3,
                                                modifier = Modifier.clickable { balanceExpires = "" }.padding(4.dp),
                                            )
                                        }
                                        PickerPill(
                                            text = balanceExpires.ifBlank { "可选" },
                                            onClick = { datePickerTarget = "expires" },
                                        )
                                    }
                                },
                            )
                        }
                        GroupCell(
                            label = "不足提醒",
                            showDivider = false,
                            trailing = {
                                PickerPill(
                                    text = "提前 $lowRunwayDays 天",
                                    onClick = { activePicker = "lowAlert" },
                                )
                            },
                        )
                    }
                }

                // Notes group
                SectionGroup(title = "备注") {
                    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        if (notes.isEmpty()) {
                            Text("可选备注", style = MaterialTheme.typography.bodyMedium, color = sp.label3)
                        }
                        BasicTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = sp.label),
                            cursorBrush = SolidColor(sp.accent),
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
            }

            if (inputError != null) Text(inputError, color = sp.loss, modifier = Modifier.padding(horizontal = 16.dp))
            HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(sp.bg)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("删除", color = sp.loss, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(0.8.dp, sp.border),
                ) {
                    Text("取消", color = sp.label)
                }
                PrimaryPillButton(
                    text = if (isNew) "添加" else "保存",
                    enabled = name.isNotBlank() && inputError == null,
                    onClick = {
                        val todayStr = BillingEngine.formatDate(today)
                        val bal = balanceText.trim().toDoubleOrNull()
                        val cb = cashbackText.trim().toDoubleOrNull()
                        onSave(
                            (initial ?: PaymentMethodDto(id = "pm_" + UUID.randomUUID().toString().take(8), name = name.trim())).copy(
                                name = name.trim(),
                                url = url.trim().ifEmpty { null },
                                kind = kind,
                                bank = bank.trim().ifEmpty { null },
                                currency = currency,
                                network = network.trim().ifEmpty { null },
                                last4 = last4.trim().ifEmpty { null },
                                region = region.trim().uppercase().ifEmpty { null },
                                phone = phone.trim().ifEmpty { null },
                                logo = logo.trim().ifEmpty { null },
                                logoWide = if (logo.isNotBlank() && logoWide) true else null,
                                color = color.trim().takeIf { Regex("^#[0-9a-fA-F]{6}$").matches(it) },
                                cashback = cb,
                                balance = bal,
                                balanceAsOf = calibrationDate(initial, bal, balanceAsOf.takeIf { datePicked }, todayStr),
                                balanceExpires = if (bal != null) balanceExpires.trim().ifEmpty { null } else null,
                                lowRunwayDays = lowRunwayDays.takeUnless { it == 30 && initial?.lowRunwayDays == null },
                                notes = notes.trim().ifEmpty { null },
                            ),
                        )
                    },
                )
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除支付方式？") },
            text = { Text("删除后该账户的充值记录也将被移除。") },
            confirmButton = { TextButton(onClick = onDelete) { Text("删除", color = sp.loss) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }

    // Option pickers
    when (activePicker) {
        "kind" -> OptionPickerSheet(
            title = "选择类型",
            options = WalletBrandCatalog.METHOD_KINDS.map { (k, label) -> PickerOption(k, label) },
            selected = kind,
            onSelect = { newKind ->
                kind = newKind
                val nk = newKind.lowercase()
                if (nk != "debit" && nk != "credit") bank = ""
                if (nk !in WalletBrandCatalog.CARD_KINDS) {
                    network = ""
                    last4 = ""
                }
                if (nk != "phone" && nk != "carrier") phone = ""
                if (WalletBrandCatalog.brandOf(PaymentMethodDto(id = "", name = "", kind = newKind)) != null) {
                    logo = ""
                    logoWide = false
                }
            },
            onDismiss = { activePicker = null },
        )
        "bank" -> OptionPickerSheet(
            title = "选择银行",
            options = listOf(PickerOption("", "按名称自动识别")) +
                WalletBrandCatalog.BANKS.distinctBy { it.second }.sortedBy { it.first }.map { (n, code) -> PickerOption(code, n, subtitle = code) },
            selected = bank,
            searchable = true,
            searchPlaceholder = "搜索银行名称...",
            onSelect = { bank = it },
            onDismiss = { activePicker = null },
        )
        "currency" -> OptionPickerSheet(
            title = "选择币种",
            options = currencyOptions.map { code ->
                PickerOption(code, code, subtitle = BillingEngine.currencyNameZh(code), leadingText = BillingEngine.currencyFlag(code))
            },
            selected = currency,
            searchable = true,
            searchPlaceholder = "搜索币种...",
            onSelect = { currency = it },
            onDismiss = { activePicker = null },
        )
        "network" -> OptionPickerSheet(
            title = "选择卡组织",
            options = listOf(PickerOption("", "不显示")) +
                WalletBrandCatalog.NETWORKS.map { (code, label) -> PickerOption(code, label) },
            selected = network,
            onSelect = { network = it },
            onDismiss = { activePicker = null },
        )
        "region" -> OptionPickerSheet(
            title = "选择地区",
            options = WALLET_REGIONS.map { (cc, label) ->
                PickerOption(cc, label, leadingText = if (cc.isEmpty()) "🌐" else BillingEngine.countryFlag(cc))
            },
            selected = region.uppercase(),
            searchable = true,
            searchPlaceholder = "搜索国家或地区...",
            onSelect = { region = it },
            onDismiss = { activePicker = null },
        )
        "lowAlert" -> {
            val alertDays = (listOf(7, 14, 30, 60) + listOf(lowRunwayDays).filter { it >= 0 }).distinct().sorted()
            OptionPickerSheet(
                title = "余额不足提醒",
                options = alertDays.map { d -> PickerOption(d, if (d == 0) "不提醒" else "提前 $d 天") },
                selected = lowRunwayDays,
                onSelect = { lowRunwayDays = it },
                onDismiss = { activePicker = null },
            )
        }
    }

    // Native Material3 DatePickerDialog for balanceAsOf / balanceExpires
    datePickerTarget?.let { target ->
        val initialIso = if (target == "asOf") balanceAsOf else balanceExpires
        val initialMillis = (BillingEngine.parseDate(initialIso) ?: today)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val dpState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { datePickerTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        dpState.selectedDateMillis?.let { ms ->
                            val picked = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            val iso = BillingEngine.formatDate(picked)
                            if (target == "asOf") {
                                balanceAsOf = iso
                                datePicked = true
                            } else balanceExpires = iso
                        }
                        datePickerTarget = null
                    },
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { datePickerTarget = null }) { Text("取消") }
            },
        ) {
            DatePicker(state = dpState)
        }
    }
}

@Composable
private fun WalletInlineInputCell(
    label: String,
    value: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    showDivider: Boolean = true,
    onValueChange: (String) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = sp.label,
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = sp.label3,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = sp.label,
                        fontSize = 15.sp,
                        textAlign = TextAlign.End,
                        fontFeatureSettings = if (keyboardType == KeyboardType.Number || keyboardType == KeyboardType.Decimal) "tnum" else null,
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    cursorBrush = SolidColor(sp.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.6.dp, color = sp.sep)
        }
    }
}

/** Shared Plans / Carpool screen aligned with Web Carpool.tsx */
@Composable
fun FamilyScreen(
    subs: List<SubscriptionDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    hideAmounts: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val today = BillingEngine.todayIn(settings.timezone)
    val base = settings.baseCurrency

    val shared = remember(subs) { subs.filter { it.share != null } }
    val owned = remember(shared) { shared.filter { it.share?.role == "owner" && BillingEngine.isActive(it, today) } }
    val joined = remember(shared) { shared.filter { it.share?.role == "member" && BillingEngine.isActive(it, today) } }
    val totalSeats = remember(owned) { owned.sumOf { it.share?.seats ?: (it.share?.members?.size ?: 0) + 1 } }
    val occupied = remember(owned) { owned.sumOf { (it.share?.members?.count { m -> m.effectiveLeft == null } ?: 0) + 1 } }
    val openSeats = (totalSeats - occupied).coerceAtLeast(0)
    val ownedMonthly = remember(owned, base, fx) { owned.sumOf { BillingEngine.monthlyCost(it, base, fx, today) } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sp.bg),
    ) {
        SubPulseTopBar(
            title = "合租",
            subtitle = "${owned.size} 辆主理车 · ${joined.size} 项参团",
            onOpenDrawer = onOpenDrawer,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (shared.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Groups,
                        title = "还没有合租订阅",
                        body = "在 Web 端为订阅开启「家庭/合租」分摊并同步后，可在这里随时查看每辆车的成员车位、分摊金额与到期情况。",
                    )
                }
            } else {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("进行中车队", "${owned.size + joined.size} 项", modifier = Modifier.weight(1f))
                        MetricTile("在座 / 空位", "$occupied / $openSeats", modifier = Modifier.weight(1f))
                        MetricTile("月总账面", BillingEngine.formatCompactMoney(ownedMonthly, base, hideAmounts), modifier = Modifier.weight(1f))
                    }
                }

                items(shared, key = { it.id }) { sub ->
                    val share = sub.share!!
                    val members = share.members.filter { it.effectiveLeft == null }
                    val seats = share.seats ?: (members.size + 1)
                    val due = BillingEngine.nextDueDate(sub, today)
                    val days = due?.let { BillingEngine.daysUntil(it, today) }

                    SubPulseCard(onClick = { onOpenDetail(sub) }) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SubAvatar(sub = sub, size = 36.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(sub.name, style = MaterialTheme.typography.titleSmall, color = sp.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        StatusPill(
                                            if (share.role == "owner") "车主" else "乘客",
                                            if (share.role == "owner") sp.accent else sp.teal,
                                            if (share.role == "owner") sp.accentSoft else sp.card2,
                                        )
                                    }
                                    Text(
                                        "${BillingEngine.formatMoney(sub.price, sub.currency, hideAmounts)} · ${BillingEngine.cycleShortLabel(sub.cycle, true)}" +
                                            (days?.let { " · ${BillingEngine.relativeDueLabel(it)}" } ?: ""),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = sp.label2,
                                    )
                                }
                                StatusPill("${members.size + 1}/$seats 座", sp.label2, sp.card2)
                            }
                            if (members.isNotEmpty()) {
                                HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    members.forEach { m ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(sp.accentSoft),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        m.name.take(1).uppercase().ifEmpty { "?" },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = sp.accent,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                                Text(m.name.ifBlank { "成员" }, style = MaterialTheme.typography.bodySmall, color = sp.label)
                                            }
                                            m.fee?.let { fee ->
                                                Text(
                                                    BillingEngine.formatMoney(fee, m.effectiveCurrency ?: sub.currency, hideAmounts),
                                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                    color = sp.gain,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
