package dev.subpulse.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.subpulse.app.data.model.CycleDto
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.IntroOfferDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.ui.components.GroupCell
import dev.subpulse.app.ui.components.SectionGroup
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubAvatar
import dev.subpulse.app.ui.components.SubPulseCard
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.ui.theme.categoryColor
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionDetailSheet(
    sub: SubscriptionDto,
    methods: List<PaymentMethodDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    hideAmounts: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onMarkRenewed: () -> Unit,
    onSetStatus: (String) -> Unit,
    onTogglePlanToDrop: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val context = LocalContext.current
    val today = LocalDate.now()
    val base = settings.baseCurrency
    val due = BillingEngine.nextDueDate(sub, today)
    val days = due?.let { BillingEngine.daysUntil(it, today) }
    val curPrice = due?.let { BillingEngine.priceAt(sub, it) } ?: BillingEngine.priceAt(sub, today)
    val monthlyBase = BillingEngine.monthlyCost(sub, base, fx, today)
    val methodName = sub.methodId?.let { id -> methods.find { it.id == id }?.name }
    val stopped = BillingEngine.isStopped(sub)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmDelete by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sp.bg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SubAvatar(sub = sub, size = 46.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(sub.name, style = MaterialTheme.typography.headlineSmall, color = sp.label)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(sub.category, categoryColor(sub.category), categoryColor(sub.category).copy(alpha = 0.14f))
                        StatusPill(
                            BillingEngine.statusLabelZh(sub),
                            if (stopped) sp.label3 else sp.accent,
                            if (stopped) sp.card2 else sp.accentSoft,
                        )
                        if (sub.planToDrop == true && !stopped) {
                            StatusPill("计划放生", sp.loss, sp.lossSoft)
                        }
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "编辑", tint = sp.accent)
                }
            }

            // Big Price Card
            SubPulseCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            BillingEngine.formatMoney(curPrice, sub.currency, hideAmounts),
                            style = MaterialTheme.typography.headlineLarge,
                            color = sp.label,
                        )
                        Text(
                            "/ ${BillingEngine.cycleShortLabel(sub.cycle, true)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = sp.label2,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    if (!stopped && monthlyBase > 0 && !hideAmounts) {
                        Text(
                            "折合月均 ${BillingEngine.formatMoney(monthlyBase, base)} · 每年 ${BillingEngine.formatMoney(monthlyBase * 12.0, base)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = sp.label2,
                        )
                    }
                    sub.intro?.let { intro ->
                        Text(
                            "首期优惠 ${BillingEngine.formatMoney(intro.price, sub.currency, hideAmounts)}，至 ${intro.until} 后恢复 ${BillingEngine.formatMoney(sub.price, sub.currency, hideAmounts)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = sp.orange,
                        )
                    }
                }
            }

            // Key Facts Group
            SectionGroup(title = "账单信息") {
                if (due != null) {
                    GroupCell(
                        label = "下次到期 / 扣款",
                        valueText = "${BillingEngine.formatDate(due)} (${days?.let { BillingEngine.relativeDueLabel(it) } ?: ""})",
                        valueColor = if ((days ?: 99) <= 3) sp.loss else sp.label,
                    )
                }
                GroupCell(label = "起始日期", valueText = sub.start)
                GroupCell(
                    label = "续费方式",
                    valueText = if (sub.renewal == "manual") "手动续费" else "自动续费",
                )
                GroupCell(
                    label = "支付方式",
                    valueText = methodName ?: "未指定",
                )
                sub.datacenter?.takeIf { it.isNotBlank() }?.let {
                    GroupCell(label = "机房 / 运营商", valueText = it)
                }
                sub.region?.takeIf { it.isNotBlank() }?.let {
                    GroupCell(label = "地区", valueText = it)
                }
                sub.account?.takeIf { it.isNotBlank() }?.let {
                    GroupCell(label = "账号", valueText = it)
                }
                val remindText = when {
                    sub.remindSchedule != null && sub.remindSchedule.isEmpty() -> "已关闭"
                    sub.remindSchedule != null -> sub.remindSchedule.joinToString(" / ") + " 天"
                    else -> "跟随全局 (${BillingEngine.effectiveRemindDays(sub, settings).joinToString("/")} 天)"
                }
                GroupCell(
                    label = "本地提醒节点",
                    valueText = remindText,
                    showDivider = false,
                )
            }

            // Plan to drop toggle
            if (!stopped) {
                SectionGroup {
                    GroupCell(
                        label = "计划到期放生",
                        subtitle = "提醒时提示取消自动续费与备份数据",
                        showDivider = false,
                        trailing = {
                            Switch(checked = sub.planToDrop == true, onCheckedChange = onTogglePlanToDrop)
                        },
                    )
                }
            }

            // Action Buttons
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!stopped && sub.cycle.unit != "lifetime") {
                    Button(
                        onClick = onMarkRenewed,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = sp.accentSolid),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("确认已续费")
                    }
                }
                sub.manageUrl?.takeIf { it.startsWith("http") }?.let { url ->
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("管理页")
                    }
                }
            }

            // Status Lifecycle Actions (Pause / Resume / Cancel)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (sub.status == "paused" || stopped) {
                    OutlinedButton(
                        onClick = { onSetStatus("reactivate") },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("恢复在用")
                    }
                } else {
                    OutlinedButton(
                        onClick = { onSetStatus("pause") },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("暂停")
                    }
                    OutlinedButton(
                        onClick = { onSetStatus("cancel") },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("退订")
                    }
                }
            }

            // Payment History
            val payments = sub.payments.orEmpty().sortedByDescending { it.date }
            if (payments.isNotEmpty()) {
                SectionGroup(title = "付款记录 (${payments.size})") {
                    payments.take(8).forEachIndexed { idx, p ->
                        GroupCell(
                            label = p.date,
                            subtitle = p.note,
                            valueText = BillingEngine.formatMoney(p.amount, sub.currency, hideAmounts),
                            showDivider = idx < payments.take(8).lastIndex,
                        )
                    }
                }
            }

            // Notes
            sub.notes?.takeIf { it.isNotBlank() }?.let { note ->
                SectionGroup(title = "备注") {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = sp.label2,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = sp.loss, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("删除订阅", color = sp.loss)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("确认删除「${sub.name}」？") },
            text = { Text("删除后将同步移除该订阅及本地提醒，无法撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                ) {
                    Text("删除", color = sp.loss)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
}

/**
 * Full Web-aligned Create & Edit Subscription Bottom Sheet
 * featuring M2 templates, keep-alive / multi-year / lifetime cycles,
 * payment method selector, two-stage intro pricing, and multi-node reminders.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionEditorSheet(
    initial: SubscriptionDto?,
    methods: List<PaymentMethodDto>,
    defaultCurrency: String,
    defaultMethodId: String?,
    onDismiss: () -> Unit,
    onSave: (previous: SubscriptionDto?, updated: SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = initial != null

    var template by remember { mutableStateOf(BillingEngine.Template.REGULAR) }
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: BillingEngine.Template.REGULAR.categoryZh) }
    var priceText by remember { mutableStateOf(initial?.price?.let { if (it == 0.0) "" else it.toString() }.orEmpty()) }
    var currency by remember { mutableStateOf(initial?.currency ?: defaultCurrency) }
    var cycle by remember { mutableStateOf(initial?.cycle ?: CycleDto("month", 1)) }
    var startDate by remember { mutableStateOf(initial?.start ?: BillingEngine.formatDate(LocalDate.now())) }
    var nextDueText by remember { mutableStateOf(initial?.nextDue.orEmpty()) }
    var methodId by remember { mutableStateOf(initial?.methodId ?: if (isEdit) null else defaultMethodId) }
    var manual by remember { mutableStateOf(initial?.renewal == "manual") }
    var hasIntro by remember { mutableStateOf(initial?.intro != null) }
    var introPriceText by remember { mutableStateOf(initial?.intro?.price?.toString().orEmpty()) }
    var introUntilText by remember { mutableStateOf(initial?.intro?.until.orEmpty()) }
    var datacenter by remember { mutableStateOf(initial?.datacenter.orEmpty()) }
    var region by remember { mutableStateOf(initial?.region.orEmpty()) }
    var manageUrl by remember { mutableStateOf(initial?.manageUrl.orEmpty()) }
    var account by remember { mutableStateOf(initial?.account.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var planToDrop by remember { mutableStateOf(initial?.planToDrop == true) }
    var remindSchedule by remember { mutableStateOf(initial?.remindSchedule) }

    val categoryPresets = listOf("工具", "服务器", "域名", "通信", "影音", "AI", "办公", "生活", "其他")
    val currencies = listOf("CNY", "USD", "EUR", "GBP", "HKD", "JPY", "TWD", "SGD", "TRY")
    val cyclePresets = listOf(
        "月" to CycleDto("month", 1),
        "季" to CycleDto("month", 3),
        "半年" to CycleDto("month", 6),
        "90天" to CycleDto("day", 90),
        "180天" to CycleDto("day", 180),
        "年" to CycleDto("year", 1),
        "2年" to CycleDto("year", 2),
        "3年" to CycleDto("year", 3),
        "5年" to CycleDto("year", 5),
        "10年" to CycleDto("year", 10),
        "买断" to CycleDto("lifetime", 1),
    )
    val remindPresets = listOf(
        "默认" to null,
        "30/7/3/0" to listOf(30, 7, 3, 0),
        "14/7/3/0" to listOf(14, 7, 3, 0),
        "7/3/1/0" to listOf(7, 3, 1, 0),
        "不提醒" to emptyList(),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sp.bg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (isEdit) "编辑订阅" else "新建订阅",
                style = MaterialTheme.typography.headlineSmall,
                color = sp.label,
            )

            if (!isEdit) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    listOf(
                        BillingEngine.Template.REGULAR to "常规订阅",
                        BillingEngine.Template.VPS to "VPS / 服务器",
                        BillingEngine.Template.DOMAIN to "域名",
                        BillingEngine.Template.SIM to "手机卡保活",
                    ).forEach { (tpl, label) ->
                        PillChip(
                            label = label,
                            selected = template == tpl,
                            onClick = {
                                template = tpl
                                category = tpl.categoryZh
                                cycle = tpl.cycle
                                manual = tpl.manual
                                remindSchedule = tpl.remindSchedule
                            },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("订阅名称") },
                placeholder = { Text("如 Claude Pro、DMIT Tokyo、Giffgaff") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("分类", style = MaterialTheme.typography.labelLarge, color = sp.label2)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                val cats = if (category in categoryPresets) categoryPresets else listOf(category) + categoryPresets
                cats.forEach { cat ->
                    PillChip(
                        label = cat,
                        selected = category == cat,
                        dotColor = categoryColor(cat),
                        onClick = { category = cat },
                    )
                }
            }

            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it },
                label = { Text(if (hasIntro) "续费原价 ($currency)" else "金额 ($currency)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                currencies.forEach { code ->
                    PillChip(label = code, selected = currency == code, onClick = { currency = code })
                }
            }

            Text("周期", style = MaterialTheme.typography.labelLarge, color = sp.label2)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                cyclePresets.forEach { (label, c) ->
                    PillChip(label = label, selected = cycle == c, onClick = { cycle = c })
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = startDate,
                    onValueChange = { startDate = it },
                    label = { Text("起始日") },
                    placeholder = { Text("YYYY-MM-DD") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = nextDueText,
                    onValueChange = { nextDueText = it },
                    label = { Text("下次到期(可选)") },
                    placeholder = { Text("自动推算") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            if (methods.isNotEmpty()) {
                Text("支付方式", style = MaterialTheme.typography.labelLarge, color = sp.label2)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PillChip(label = "未指定", selected = methodId == null, onClick = { methodId = null })
                    methods.forEach { m ->
                        PillChip(label = m.name, selected = methodId == m.id, onClick = { methodId = m.id })
                    }
                }
            }

            SectionGroup {
                GroupCell(
                    label = "首期优惠价 → 续费原价",
                    subtitle = "适合首年特价 VPS / 域名",
                    trailing = { Switch(checked = hasIntro, onCheckedChange = { hasIntro = it }) },
                )
                GroupCell(
                    label = "手动续费",
                    subtitle = "到期不自动扣款，确认续费后推进周期",
                    trailing = { Switch(checked = manual, onCheckedChange = { manual = it }) },
                )
                GroupCell(
                    label = "计划到期放生",
                    subtitle = "到期提醒改为确认取消与备份数据",
                    showDivider = false,
                    trailing = { Switch(checked = planToDrop, onCheckedChange = { planToDrop = it }) },
                )
            }

            if (hasIntro) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = introPriceText,
                        onValueChange = { introPriceText = it },
                        label = { Text("首期优惠价") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = introUntilText,
                        onValueChange = { introUntilText = it },
                        label = { Text("恢复原价日(可选)") },
                        placeholder = { Text("默认下个周期") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            OutlinedTextField(
                value = datacenter,
                onValueChange = { datacenter = it },
                label = { Text("机房 / 运营商 / 注册商（可选）") },
                placeholder = { Text("如 Tokyo IIJ、Giffgaff UK、Cloudflare") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = region,
                    onValueChange = { region = it },
                    label = { Text("地区（可选）") },
                    placeholder = { Text("US / JP / UK") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = account,
                    onValueChange = { account = it },
                    label = { Text("账号（可选）") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = manageUrl,
                onValueChange = { manageUrl = it },
                label = { Text("管理 / 续费直达链接（可选）") },
                placeholder = { Text("https://...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("多节点提醒", style = MaterialTheme.typography.labelLarge, color = sp.label2)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                remindPresets.forEach { (label, list) ->
                    PillChip(label = label, selected = remindSchedule == list, onClick = { remindSchedule = list })
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("备注（可选）") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) { Text("取消") }
                Spacer(Modifier.width(8.dp))
                Button(
                    enabled = name.isNotBlank() && (priceText.toDoubleOrNull() ?: 0.0) >= 0.0,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = sp.accentSolid),
                    onClick = {
                        val today = LocalDate.now()
                        val validStart = BillingEngine.parseDate(startDate)?.let { BillingEngine.formatDate(it) }
                            ?: BillingEngine.formatDate(today)
                        val startLd = BillingEngine.parseDate(validStart) ?: today
                        val price = priceText.toDoubleOrNull() ?: 0.0
                        val defaultNext = BillingEngine.formatDate(BillingEngine.nthCharge(startLd, cycle, 1))
                        val introUntil = BillingEngine.parseDate(introUntilText)?.let { BillingEngine.formatDate(it) } ?: defaultNext
                        val intro = if (hasIntro) {
                            introPriceText.toDoubleOrNull()?.let { IntroOfferDto(price = it, until = introUntil) }
                        } else null
                        val finalNextDue = BillingEngine.parseDate(nextDueText)?.let { BillingEngine.formatDate(it) }
                            ?: if (manual && cycle.unit != "lifetime") defaultNext else null

                        val baseSub = initial ?: SubscriptionDto(
                            id = UUID.randomUUID().toString(),
                            name = name.trim(),
                            start = validStart,
                            createdAt = BillingEngine.formatDate(today),
                        )
                        val updated = baseSub.copy(
                            name = name.trim(),
                            category = category,
                            price = price,
                            currency = currency,
                            cycle = cycle,
                            renewal = if (manual) "manual" else null,
                            start = validStart,
                            nextDue = finalNextDue,
                            methodId = methodId,
                            region = region.trim().ifEmpty { null },
                            datacenter = datacenter.trim().ifEmpty { null },
                            manageUrl = manageUrl.trim().ifEmpty { null },
                            account = account.trim().ifEmpty { null },
                            notes = notes.trim().ifEmpty { null },
                            planToDrop = if (planToDrop) true else null,
                            remindSchedule = remindSchedule,
                            intro = intro,
                            updatedAt = BillingEngine.formatDate(today),
                        )
                        onSave(initial, updated)
                    },
                ) {
                    Text(if (isEdit) "保存修改" else "保存（离线同步）")
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}
