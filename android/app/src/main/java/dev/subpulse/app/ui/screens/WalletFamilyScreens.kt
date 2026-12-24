package dev.subpulse.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.ui.components.CircleActionButton
import dev.subpulse.app.ui.components.EmptyStateCard
import dev.subpulse.app.ui.components.MetricTile
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubAvatar
import dev.subpulse.app.ui.components.SubPulseCard
import dev.subpulse.app.ui.components.SubPulseTopBar
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(
    methods: List<PaymentMethodDto>,
    subs: List<SubscriptionDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    hideAmounts: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenSubDetail: (SubscriptionDto) -> Unit,
    onSaveMethod: (previous: PaymentMethodDto?, updated: PaymentMethodDto) -> Unit,
    onDeleteMethod: (String) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val today = BillingEngine.todayIn(settings.timezone)
    val base = settings.baseCurrency

    var editingMethod by remember { mutableStateOf<PaymentMethodDto?>(null) }
    var addingMethod by remember { mutableStateOf(false) }
    var viewingMethod by remember { mutableStateOf<PaymentMethodDto?>(null) }

    val runways = remember(methods, subs, fx) {
        methods.associate { it.id to BillingEngine.runwayFor(it, subs, fx, today) }
    }
    val totalBalanceBase = remember(methods, base, fx) {
        methods.mapNotNull { m -> m.balance?.let { BillingEngine.convert(it, m.currency, base, fx) } }.sum()
    }
    val lowCount = remember(runways) {
        runways.values.count { it != null && it.daysLeft != null && it.daysLeft <= (it.method.lowRunwayDays ?: 30) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sp.bg),
    ) {
        SubPulseTopBar(
            title = "钱包",
            subtitle = "${methods.size} 张支付方式与余额账户",
            onOpenDrawer = onOpenDrawer,
            actions = {
                CircleActionButton(onClick = { addingMethod = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "新增支付方式", tint = sp.label, modifier = Modifier.size(20.dp))
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (methods.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = "还没有支付方式或余额卡",
                        body = "添加银行卡、余额账户、礼品卡或海外手机卡话费余额，即可自动推演余额续航与断供预警。",
                        actionLabel = "新增支付方式",
                        onAction = { addingMethod = true },
                    )
                }
            } else {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile(
                            label = "账户总余额",
                            value = BillingEngine.formatMoney(totalBalanceBase, base, hideAmounts),
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            label = "支付方式",
                            value = "${methods.size} 项",
                            sub = if (lowCount > 0) "$lowCount 项余额偏低" else "状态正常",
                            valueColor = if (lowCount > 0) sp.orange else sp.label,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                items(methods, key = { it.id }) { m ->
                    val rw = runways[m.id]
                    val linked = subs.filter { it.methodId == m.id && BillingEngine.isActive(it) }
                    val drainBase = linked.sumOf { BillingEngine.monthlyCost(it, m.currency, fx, today) }

                    WalletCardItem(
                        method = m,
                        runway = rw,
                        linkedCount = linked.size,
                        monthlyDrain = drainBase,
                        hideAmounts = hideAmounts,
                        onClick = { viewingMethod = m },
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    viewingMethod?.let { m ->
        val rw = runways[m.id]
        val linked = subs.filter { it.methodId == m.id && BillingEngine.isActive(it) }
        ModalBottomSheet(onDismissRequest = { viewingMethod = null }, containerColor = sp.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.headlineSmall, color = sp.label)
                        Text(
                            listOfNotNull(
                                BillingEngine.methodKindLabelZh(m.kind),
                                m.currency,
                                m.last4?.let { "•••• $it" },
                                m.balanceExpires?.let { "余额到期 $it" },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = sp.label2,
                        )
                    }
                    IconButton(
                        onClick = {
                            viewingMethod = null
                            editingMethod = m
                        },
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "编辑", tint = sp.accent)
                    }
                }

                m.balance?.let { bal ->
                    SubPulseCard(containerColor = sp.card2) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("当前余额", style = MaterialTheme.typography.labelSmall, color = sp.label2)
                            Text(
                                BillingEngine.formatMoney(bal, m.currency, hideAmounts),
                                style = MaterialTheme.typography.headlineMedium,
                                color = sp.label,
                            )
                            rw?.let { r ->
                                Text(
                                    text = if (r.runsOutOn != null) {
                                        "按当前扣款节奏可覆盖 ${r.coveredCharges} 期，预计 ${BillingEngine.formatDate(r.runsOutOn)} 不足（12月需补 ${BillingEngine.formatMoney(r.topUp12m, m.currency, hideAmounts)}）"
                                    } else {
                                        "未来 12 个月余额充足（覆盖 ${r.coveredCharges} 期）"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sp.label2,
                                )
                            }
                        }
                    }
                }

                Text("关联在用订阅 (${linked.size})", style = MaterialTheme.typography.titleSmall, color = sp.label)
                if (linked.isEmpty()) {
                    Text("暂无关联的在用订阅。", style = MaterialTheme.typography.bodySmall, color = sp.label3)
                } else {
                    linked.forEach { sub ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewingMethod = null
                                    onOpenSubDetail(sub)
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            SubAvatar(sub = sub, size = 30.dp)
                            Text(sub.name, style = MaterialTheme.typography.bodyMedium, color = sp.label, modifier = Modifier.weight(1f))
                            Text(
                                BillingEngine.formatMoney(sub.price, sub.currency, hideAmounts),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                color = sp.label2,
                            )
                        }
                    }
                }

                m.notes?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = sp.label2)
                }

                HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(
                        onClick = {
                            viewingMethod = null
                            onDeleteMethod(m.id)
                        },
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, tint = sp.loss, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("删除", color = sp.loss)
                    }
                    Button(
                        onClick = {
                            viewingMethod = null
                            editingMethod = m
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = sp.accentSolid),
                    ) {
                        Text("编辑 / 更新余额")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (addingMethod || editingMethod != null) {
        MethodEditorSheet(
            initial = editingMethod,
            defaultCurrency = base,
            onDismiss = {
                addingMethod = false
                editingMethod = null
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

@Composable
private fun WalletCardItem(
    method: PaymentMethodDto,
    runway: dev.subpulse.app.domain.WalletRunway?,
    linkedCount: Int,
    monthlyDrain: Double,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val isBalanceCard = method.balance != null || method.kind in BillingEngine.BALANCE_KINDS
    val gradientColors = when (method.kind.lowercase()) {
        "credit" -> listOf(Color(0xFF1E293B), Color(0xFF334155))
        "debit" -> listOf(Color(0xFF1E3A5F), Color(0xFF2563EB))
        "carrier" -> listOf(Color(0xFF115E59), Color(0xFF0D9488))
        "giftcard" -> listOf(Color(0xFF5B21B6), Color(0xFF7C3AED))
        "balance" -> listOf(Color(0xFF312E81), Color(0xFF4F46E5))
        else -> listOf(Color(0xFF27272A), Color(0xFF3F3F46))
    }

    SubPulseCard(onClick = onClick) {
        // Stylized Card Face Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            if (method.kind == "carrier") Icons.Rounded.PhoneAndroid else Icons.Rounded.CreditCard,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            method.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.16f)) {
                        Text(
                            BillingEngine.methodKindLabelZh(method.kind),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column {
                        if (method.balance != null) {
                            Text("当前余额", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                            Text(
                                BillingEngine.formatMoney(method.balance, method.currency, hideAmounts),
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                            )
                        } else {
                            Text(
                                method.last4?.let { "•••• •••• •••• $it" } ?: method.currency,
                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                color = Color.White.copy(alpha = 0.88f),
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("$linkedCount 项订阅", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                        if (monthlyDrain > 0.01) {
                            Text(
                                "月消耗 ${BillingEngine.formatCompactMoney(monthlyDrain, method.currency, hideAmounts)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        // Balance Runway Bar (matching Web RunwayCard)
        if (runway != null && isBalanceCard) {
            val days = runway.daysLeft
            val pct = when {
                runway.monthlyDrain <= 0 && runway.runsOutOn == null -> 1f
                days == null -> 1f
                else -> (days.coerceIn(0, 365) / 365f).coerceAtLeast(0.04f)
            }
            val barColor = when {
                days != null && days <= 7 -> sp.loss
                days != null && days <= (method.lowRunwayDays ?: 30) -> sp.orange
                else -> sp.gain
            }
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { pct },
                    color = barColor,
                    trackColor = sp.card2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("今天", "3月", "6月", "9月", "1年").forEach { tick ->
                        Text(tick, style = MaterialTheme.typography.labelSmall, color = sp.label3)
                    }
                }
                Text(
                    text = if (runway.runsOutOn != null) {
                        "可覆盖 ${runway.coveredCharges} 期 · 预计 ${BillingEngine.formatDate(runway.runsOutOn)} 不足"
                    } else if (runway.monthlyDrain <= 0) {
                        "暂无扣款消耗"
                    } else {
                        "未来 12 个月充足（覆盖 ${runway.coveredCharges} 期）"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = sp.label2,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MethodEditorSheet(
    initial: PaymentMethodDto?,
    defaultCurrency: String,
    onDismiss: () -> Unit,
    onSave: (PaymentMethodDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var kind by remember { mutableStateOf(initial?.kind ?: "credit") }
    var currency by remember { mutableStateOf(initial?.currency ?: defaultCurrency) }
    var balanceText by remember { mutableStateOf(initial?.balance?.toString().orEmpty()) }
    var balanceExpires by remember { mutableStateOf(initial?.balanceExpires.orEmpty()) }
    var last4 by remember { mutableStateOf(initial?.last4.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }

    val kinds = listOf(
        "credit" to "信用卡",
        "debit" to "借记卡",
        "balance" to "余额账户",
        "giftcard" to "礼品卡",
        "carrier" to "话费/SIM",
        "other" to "其他",
    )
    val currencies = listOf("CNY", "USD", "EUR", "GBP", "HKD", "JPY", "TWD", "SGD")

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = sp.card) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (initial == null) "新增支付方式" else "编辑支付方式", style = MaterialTheme.typography.titleLarge, color = sp.label)

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("名称") },
                placeholder = { Text("如 招商 Visa、Apple 余额、Giffgaff") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("类型", style = MaterialTheme.typography.labelLarge, color = sp.label2)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                kinds.forEach { (k, label) ->
                    PillChip(label = label, selected = kind == k, onClick = { kind = k })
                }
            }

            Text("币种", style = MaterialTheme.typography.labelLarge, color = sp.label2)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                currencies.forEach { code ->
                    PillChip(label = code, selected = currency == code, onClick = { currency = code })
                }
            }

            if (kind in BillingEngine.BALANCE_KINDS || balanceText.isNotBlank()) {
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    label = { Text("当前余额 ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = balanceExpires,
                    onValueChange = { balanceExpires = it },
                    label = { Text("余额到期日（可选 YYYY-MM-DD）") },
                    placeholder = { Text("2027-01-01") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(
                    value = last4,
                    onValueChange = { if (it.length <= 4) last4 = it },
                    label = { Text("卡号后 4 位（可选）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("备注（可选）") },
                singleLine = false,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = name.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = sp.accentSolid),
                    onClick = {
                        val todayStr = BillingEngine.formatDate(LocalDate.now())
                        val bal = balanceText.trim().toDoubleOrNull()
                        onSave(
                            (initial ?: PaymentMethodDto(id = "pm_" + UUID.randomUUID().toString().take(8), name = name.trim())).copy(
                                name = name.trim(),
                                kind = kind,
                                currency = currency,
                                balance = bal,
                                balanceAsOf = if (bal != null) todayStr else null,
                                balanceExpires = balanceExpires.trim().ifEmpty { null },
                                last4 = last4.trim().ifEmpty { null },
                                notes = notes.trim().ifEmpty { null },
                            ),
                        )
                    },
                ) {
                    Text("保存")
                }
            }
            Spacer(Modifier.height(20.dp))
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
