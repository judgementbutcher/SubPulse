package dev.subpulse.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.subpulse.app.data.model.BundleLinkDto
import dev.subpulse.app.data.model.CategoryDefDto
import dev.subpulse.app.data.model.CycleDto
import dev.subpulse.app.data.model.FxHistoryMap
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.IntroOfferDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.StopDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.ui.components.CompactSegmentedToggle
import dev.subpulse.app.ui.components.GroupCell
import dev.subpulse.app.ui.components.OptionPickerSheet
import dev.subpulse.app.ui.components.PickerOption
import dev.subpulse.app.ui.components.PickerPill
import dev.subpulse.app.ui.components.SectionGroup
import dev.subpulse.app.ui.components.SegmentedControl
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubAvatar
import dev.subpulse.app.ui.components.SubPulseCard
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.ui.theme.categoryColor
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

private val EDITOR_CURRENCIES = listOf(
    "CNY", "USD", "EUR", "GBP", "HKD", "JPY", "TWD", "SGD", "TRY", "KRW", "CAD", "AUD", "CHF", "MYR", "THB", "PHP", "INR", "NGN",
)

private val EDITOR_REGIONS = listOf(
    "" to "不区分",
    "CN" to "中国大陆",
    "HK" to "中国香港",
    "TW" to "中国台湾",
    "US" to "美国",
    "JP" to "日本",
    "SG" to "新加坡",
    "GB" to "英国",
    "DE" to "德国",
    "TR" to "土耳其",
    "NG" to "尼日利亚",
    "IN" to "印度",
    "PH" to "菲律宾",
    "KR" to "韩国",
    "CA" to "加拿大",
    "AU" to "澳大利亚",
)

private val EDITOR_CATEGORIES = listOf("工具", "服务器", "域名", "通信", "影音", "AI", "网络", "办公", "生活", "存储", "其他")

private val EDITOR_CYCLES = listOf(
    "每月" to CycleDto("month", 1),
    "每季（3个月）" to CycleDto("month", 3),
    "每半年（6个月）" to CycleDto("month", 6),
    "每年" to CycleDto("year", 1),
    "每 2 年" to CycleDto("year", 2),
    "每 3 年" to CycleDto("year", 3),
    "每 5 年" to CycleDto("year", 5),
    "每 10 年" to CycleDto("year", 10),
    "每 90 天（保活）" to CycleDto("day", 90),
    "每 180 天（保活）" to CycleDto("day", 180),
    "每周" to CycleDto("week", 1),
    "买断（一次性）" to CycleDto("lifetime", 1),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionDetailSheet(
    sub: SubscriptionDto,
    allSubs: List<SubscriptionDto> = emptyList(),
    methods: List<PaymentMethodDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    fxHistory: FxHistoryMap = emptyMap(),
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
    val today = remember(settings.timezone) { BillingEngine.todayIn(settings.timezone) }
    val base = settings.baseCurrency
    val curPhase = remember(sub, today) { BillingEngine.currentPhase(sub, today) }
    val due = remember(sub, today, allSubs) { BillingEngine.nextDueDate(sub, today, allSubs) }
    val days = due?.let { BillingEngine.daysUntil(it, today) }
    val curPrice = remember(sub, due, today) { due?.let { BillingEngine.priceAt(sub, it) } ?: BillingEngine.currentPrice(sub, today) }
    val monthlyBase = remember(sub, base, fx, today, allSubs) { BillingEngine.monthlyCost(sub, base, fx, today, allSubs) }
    val methodName = curPhase.methodId?.let { id -> methods.find { it.id == id }?.name }
    val parentSub = curPhase.bundle?.parentId?.let { pid -> allSubs.find { it.id == pid } }
    val stopped = BillingEngine.isStopped(sub, today)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmDelete by remember { mutableStateOf(false) }

    val historyCharges = remember(sub, today, allSubs) {
        val start = BillingEngine.parseDate(sub.start) ?: today
        BillingEngine.chargesForSub(sub, start.minusDays(30), today, today, allSubs)
            .filter { it.kind != "failed" }
            .sortedByDescending { it.date }
    }
    val totalSpentBase = remember(historyCharges, base, fx, fxHistory) {
        historyCharges.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) * BillingEngine.myShareFactor(it.sub, it.date) }
    }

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
                SubAvatar(sub = sub, size = 46.dp, whiteTile = true)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(sub.name, style = MaterialTheme.typography.headlineSmall, color = sp.label)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(sub.category, categoryColor(sub.category), categoryColor(sub.category).copy(alpha = 0.14f))
                        StatusPill(
                            BillingEngine.statusLabelZh(sub, today),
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
                            BillingEngine.formatMoney(curPrice, curPhase.currency, hideAmounts),
                            style = MaterialTheme.typography.headlineLarge,
                            color = sp.label,
                        )
                        Text(
                            "/ ${BillingEngine.cycleShortLabel(curPhase.cycle, true)}",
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
                    if (totalSpentBase > 0.005 && !hideAmounts) {
                        Text(
                            "累计已支出 ${BillingEngine.formatMoney(totalSpentBase, base)}（${historyCharges.count { it.kind != "refund" }} 笔）",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = sp.label3,
                        )
                    }
                    curPhase.intro?.let { intro ->
                        Text(
                            "首期优惠 ${BillingEngine.formatMoney(intro.price, curPhase.currency, hideAmounts)}，至 ${intro.until} 后恢复 ${BillingEngine.formatMoney(curPhase.price, curPhase.currency, hideAmounts)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = sp.orange,
                        )
                    }
                }
            }

            // Key Facts Group
            SectionGroup(title = "账单信息") {
                if (parentSub != null) {
                    GroupCell(
                        label = "关联主订阅",
                        valueText = parentSub.name + if (curPhase.bundle?.follow == false) "（独立周期）" else "（跟随主订阅）",
                    )
                }
                if (due != null) {
                    GroupCell(
                        label = if (curPhase.renewal == "manual") "下次到期日" else "下次扣款日",
                        valueText = "${BillingEngine.formatDate(due)} (${days?.let { BillingEngine.relativeDueLabel(it) } ?: ""})",
                        valueColor = if ((days ?: 99) <= 3) sp.loss else sp.label,
                    )
                }
                GroupCell(label = "起始日期", valueText = sub.start)
                GroupCell(
                    label = "付费与续订",
                    valueText = (if (curPhase.billing == "postpaid") "后付费" else "先付费") + " · " +
                        (if (curPhase.renewal == "manual") "手动续订" else "自动续订"),
                )
                GroupCell(label = "支付方式", valueText = methodName ?: "未指定")
                sub.datacenter?.takeIf { it.isNotBlank() }?.let {
                    GroupCell(label = "机房 / 运营商", valueText = it)
                }
                curPhase.region?.takeIf { it.isNotBlank() }?.let {
                    GroupCell(label = "地区", valueText = "${BillingEngine.regionFlag(it)} ${BillingEngine.regionNameZh(it)}".trim())
                }
                sub.account?.takeIf { it.isNotBlank() }?.let {
                    GroupCell(label = "账号", valueText = it)
                }
                val remindText = when {
                    sub.remindSchedule != null && sub.remindSchedule.isEmpty() -> "已关闭"
                    sub.remindSchedule != null -> sub.remindSchedule.joinToString(" / ") + " 天"
                    sub.remindDays != null && sub.remindDays < 0 -> "已关闭"
                    sub.remindDays != null && sub.remindDays == 0 -> "到期当天"
                    sub.remindDays != null -> "提前 ${sub.remindDays} 天"
                    else -> {
                        val eff = BillingEngine.effectiveRemindDays(sub, settings)
                        if (eff.isEmpty()) "跟随全局 (已关闭)" else "跟随全局 (${eff.joinToString("/")} 天)"
                    }
                }
                GroupCell(label = "本地提醒节点", valueText = remindText, showDivider = false)
            }

            // Multi-phase summary if present
            val phases = sub.phases.orEmpty()
            if (phases.size > 1) {
                SectionGroup(title = "历史阶段 (${phases.size})") {
                    phases.sortedByDescending { it.start }.forEachIndexed { idx, ph ->
                        GroupCell(
                            label = "${ph.start}${ph.end?.let { " ~ $it" } ?: " 至今"}",
                            subtitle = listOfNotNull(
                                ph.region?.takeIf { it.isNotBlank() }?.let { BillingEngine.regionNameZh(it) },
                                BillingEngine.cycleShortLabel(ph.cycle, true),
                            ).joinToString(" · "),
                            valueText = BillingEngine.formatMoney(ph.price, ph.currency, hideAmounts),
                            showDivider = idx < phases.lastIndex,
                        )
                    }
                }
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
                if (!stopped && curPhase.cycle.unit != "lifetime") {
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
                val linkUrl = sub.manageUrl?.takeIf { it.startsWith("http") } ?: sub.url?.takeIf { it.startsWith("http") }
                linkUrl?.let { url ->
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (!sub.manageUrl.isNullOrBlank()) "管理页" else "官网")
                    }
                }
            }

            // Status Lifecycle Actions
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

            // Charge / Payment History
            if (historyCharges.isNotEmpty()) {
                SectionGroup(title = "扣款记录 (${historyCharges.size})") {
                    historyCharges.take(10).forEachIndexed { idx, c ->
                        GroupCell(
                            label = BillingEngine.formatDate(c.date),
                            subtitle = c.note ?: if (c.kind == "refund") "退款" else null,
                            valueText = BillingEngine.formatMoney(c.amount, c.currency, hideAmounts),
                            valueColor = if (c.kind == "refund") sp.gain else sp.label,
                            showDivider = idx < historyCharges.take(10).lastIndex,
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
 * Clean Web-aligned Add & Edit Subscription Sheet (matching Web Image 7):
 * - Top AI bill recognition banner (jumps directly to Assistant)
 * - 4 template pills (常规订阅 | VPS/服务器 | 域名 | 手机卡保活)
 * - Icon preview tile + inline borderless Name input
 * - Grouped "计费" card with clean 2-column Label | PickerPill / Toggle rows + native Material3 DatePicker
 * - Grouped "状态" card with 4-seg status bar + "计划到期放生" switch
 * - Collapsible "更多选项" + sticky bottom Cancel/Save footer
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionEditorSheet(
    initial: SubscriptionDto?,
    allSubs: List<SubscriptionDto> = emptyList(),
    methods: List<PaymentMethodDto>,
    categories: List<CategoryDefDto> = emptyList(),
    fx: FxTableDto = FxTableDto(),
    defaultCurrency: String,
    defaultMethodId: String?,
    assistantConfigured: Boolean = false,
    timezone: String = "UTC",
    onDismiss: () -> Unit,
    onOpenAssistant: () -> Unit = {},
    onSave: (previous: SubscriptionDto?, updated: SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = initial != null
    val isMultiPhase = !initial?.phases.isNullOrEmpty()

    val editorToday = BillingEngine.todayIn(timezone)
    val initialPhase = remember(initial, editorToday) { initial?.let { BillingEngine.currentPhase(it, editorToday) } }
    var template by remember { mutableStateOf(BillingEngine.Template.REGULAR) }
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var iconText by remember { mutableStateOf(initial?.icon.orEmpty()) }
    var urlText by remember { mutableStateOf(initial?.url.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: BillingEngine.Template.REGULAR.categoryZh) }
    var parentId by remember { mutableStateOf(initialPhase?.bundle?.parentId) }
    var bundleFollow by remember { mutableStateOf(initialPhase?.bundle?.follow != false) }
    var priceText by remember { mutableStateOf(initialPhase?.price?.let { if (it == 0.0) "" else it.toString() }.orEmpty()) }
    var currency by remember { mutableStateOf(initialPhase?.currency ?: defaultCurrency) }
    var cycle by remember { mutableStateOf(initialPhase?.cycle ?: CycleDto("month", 1)) }
    var billing by remember { mutableStateOf(initialPhase?.billing ?: "prepaid") }
    var manual by remember { mutableStateOf(initialPhase?.renewal == "manual") }
    var startDate by remember { mutableStateOf(initial?.start ?: BillingEngine.formatDate(editorToday)) }
    var nextDueText by remember { mutableStateOf(initialPhase?.nextDue.orEmpty()) }
    var methodId by remember { mutableStateOf(initialPhase?.methodId ?: if (isEdit) null else defaultMethodId) }
    var hasIntro by remember { mutableStateOf(initialPhase?.intro != null) }
    var introPriceText by remember { mutableStateOf(initialPhase?.intro?.price?.toString().orEmpty()) }
    var introUntilText by remember { mutableStateOf(initialPhase?.intro?.until.orEmpty()) }
    var region by remember { mutableStateOf(initialPhase?.region.orEmpty()) }
    var account by remember { mutableStateOf(initial?.account.orEmpty()) }
    var status by remember {
        mutableStateOf(
            when (initial?.status) {
                "trial" -> "trial"
                "paused" -> "paused"
                "cancelled" -> "cancelled"
                "terminated" -> "terminated"
                else -> "active"
            },
        )
    }
    var trialEndText by remember { mutableStateOf(initial?.trialEnd.orEmpty()) }
    var pausedAtText by remember { mutableStateOf(initial?.pausedAt.orEmpty()) }
    var endDateText by remember { mutableStateOf(initial?.stop?.date ?: initial?.end.orEmpty()) }
    var planToDrop by remember { mutableStateOf(initial?.planToDrop == true) }

    var showMore by remember {
        mutableStateOf(
            !initial?.datacenter.isNullOrBlank() ||
                !initial?.manageUrl.isNullOrBlank() ||
                !initial?.url.isNullOrBlank() ||
                !initial?.notes.isNullOrBlank() ||
                !initial?.tags.isNullOrEmpty() ||
                initial?.remindDays != null ||
                initial?.remindSchedule != null,
        )
    }
    var datacenter by remember { mutableStateOf(initial?.datacenter.orEmpty()) }
    var manageUrl by remember { mutableStateOf(initial?.manageUrl.orEmpty()) }
    var tagsText by remember { mutableStateOf(initial?.tags.orEmpty().joinToString(", ")) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var remindDays by remember { mutableStateOf(initial?.remindDays) }
    var remindSchedule by remember { mutableStateOf(initial?.remindSchedule) }

    // Modal pickers state
    var activePicker by remember { mutableStateOf<String?>(null) }
    var datePickerField by remember { mutableStateOf<String?>(null) } // "start" | "nextDue" | "introUntil" | "trialEnd" | "pausedAt" | "end"

    val linkableParents = remember(allSubs, initial) {
        allSubs.filter { s ->
            s.id != initial?.id && s.proxy == null && s.bundle == null
        }
    }
    val parentName = parentId?.let { pid -> linkableParents.find { it.id == pid }?.name } ?: "无（独立订阅）"
    val methodName = methodId?.let { id -> methods.find { it.id == id }?.name } ?: "未指定"
    val regionLabel = if (region.isBlank()) "不区分" else "${BillingEngine.regionFlag(region)} ${BillingEngine.regionNameZh(region)}".trim()
    val remindLabel = when {
        remindSchedule != null && remindSchedule!!.isEmpty() -> "不提醒"
        remindSchedule != null -> remindSchedule!!.joinToString("/") + " 天"
        remindDays != null && remindDays!! < 0 -> "不提醒"
        remindDays != null && remindDays == 0 -> "到期当天"
        remindDays != null -> "提前 $remindDays 天"
        else -> "跟随全局"
    }
    val categoryOptions = remember(categories, allSubs, category) {
        val synced = categories.map { it.name }.filter { it.isNotBlank() }
        val base = synced.ifEmpty { EDITOR_CATEGORIES }
        val fromSubs = allSubs.map { it.category }.filter { it.isNotBlank() }
        (listOf(category).filter { it.isNotBlank() } + base + fromSubs).distinct()
    }
    val currencyOptions = remember(fx, currency) {
        (EDITOR_CURRENCIES + listOf(currency) + fx.rates.keys.sorted()).filter { it.isNotBlank() }.distinct()
    }

    val previewSub = remember(name, iconText, urlText, category) {
        SubscriptionDto(
            id = initial?.id ?: "preview",
            name = name.ifBlank { "S" },
            category = category,
            icon = iconText.trim().ifEmpty { null },
            url = urlText.trim().ifEmpty { null },
            start = startDate,
        )
    }

    fun formatDateZh(raw: String, fallback: String): String {
        val d = BillingEngine.parseDate(raw) ?: return fallback
        return "${d.year}年${d.monthValue}月${d.dayOfMonth}日"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sp.bg,
        dragHandle = null,
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            // Sticky Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (isEdit) "编辑订阅" else "添加订阅",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = sp.label,
                )
                Surface(
                    shape = CircleShape,
                    color = sp.card2,
                    border = BorderStroke(0.6.dp, sp.border),
                    modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onDismiss),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = sp.label2, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Scrollable Clean Form Body
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Top AI Bill Recognition Banner (matching Web Image 7!)
                if (!isEdit) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = sp.card,
                        border = BorderStroke(0.7.dp, sp.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onDismiss()
                                onOpenAssistant()
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = sp.label2, modifier = Modifier.size(17.dp))
                            Text(
                                text = if (assistantConfigured) "交给 AI 助手粘贴账单文字或截图识别" else "配置 AI 助手后可粘贴账单识别",
                                style = MaterialTheme.typography.bodySmall,
                                color = sp.label2,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(Icons.Rounded.NorthEast, contentDescription = null, tint = sp.label3, modifier = Modifier.size(16.dp))
                        }
                    }

                    // 4 Template Pills (matching Web Image 7)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            BillingEngine.Template.REGULAR to "常规订阅",
                            BillingEngine.Template.VPS to "VPS / 服务器",
                            BillingEngine.Template.DOMAIN to "域名",
                            BillingEngine.Template.SIM to "手机卡保活",
                        ).forEach { (tpl, label) ->
                            val active = template == tpl
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) sp.pillBg else sp.card2,
                                border = BorderStroke(0.7.dp, if (active) sp.pillBg else sp.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        template = tpl
                                        category = tpl.categoryZh
                                        cycle = tpl.cycle
                                        manual = tpl.manual
                                        remindSchedule = tpl.remindSchedule
                                        if (tpl != BillingEngine.Template.REGULAR) showMore = true
                                    },
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) sp.pillText else sp.label2,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

                // Icon Preview + Inline Borderless Name Row (matching Web Image 7!)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(modifier = Modifier.clickable { showMore = true }) {
                        if (name.isNotBlank() || iconText.isNotBlank() || urlText.isNotBlank()) {
                            SubAvatar(sub = previewSub, size = 40.dp, whiteTile = true)
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(sp.card2)
                                    .border(0.7.dp, sp.border, RoundedCornerShape(10.dp)),
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        if (name.isEmpty()) {
                            Text(
                                "名称，如 Claude Pro、中国联通、DMIT",
                                style = MaterialTheme.typography.titleMedium,
                                color = sp.label3,
                            )
                        }
                        BasicTextField(
                            value = name,
                            onValueChange = { name = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleMedium.copy(color = sp.label, fontWeight = FontWeight.SemiBold),
                            cursorBrush = SolidColor(sp.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Grouped "计费" Card (exact Web Image 7 2-column cell list!)
                SectionGroup(title = "计费") {
                    if (linkableParents.isNotEmpty() || parentId != null) {
                        GroupCell(
                            label = "关联主订阅",
                            trailing = { PickerPill(text = parentName, onClick = { activePicker = "parent" }) },
                        )
                        if (parentId != null) {
                            GroupCell(
                                label = "跟随主订阅生命周期",
                                trailing = { Switch(checked = bundleFollow, onCheckedChange = { bundleFollow = it }) },
                            )
                        }
                    }

                    // Amount + Currency Picker row
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                if (hasIntro) "续费原价" else "金额",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = sp.label,
                            )
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                if (priceText.isEmpty()) {
                                    Text("0.00", style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = sp.label3)
                                }
                                BasicTextField(
                                    value = priceText,
                                    onValueChange = { priceText = it },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        color = sp.label,
                                        textAlign = TextAlign.End,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    cursorBrush = SolidColor(sp.accent),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            PickerPill(
                                text = "${BillingEngine.currencyFlag(currency)} $currency",
                                onClick = { activePicker = "currency" },
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.6.dp, color = sp.sep)
                    }

                    // Cycle Picker row
                    GroupCell(
                        label = "周期",
                        trailing = {
                            PickerPill(
                                text = BillingEngine.cycleShortLabel(cycle, true),
                                onClick = { activePicker = "cycle" },
                            )
                        },
                    )

                    // Intro Offer toggle + expandable clean fields
                    GroupCell(
                        label = "首期优惠价 → 续费原价",
                        trailing = { Switch(checked = hasIntro, onCheckedChange = { hasIntro = it }) },
                    )
                    if (hasIntro) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(sp.card2.copy(alpha = 0.55f))
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("首期优惠价 ($currency)", style = MaterialTheme.typography.bodyMedium, color = sp.label2)
                                BasicTextField(
                                    value = introPriceText,
                                    onValueChange = { introPriceText = it },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = sp.label, textAlign = TextAlign.End, fontFeatureSettings = "tnum"),
                                    cursorBrush = SolidColor(sp.accent),
                                    decorationBox = { inner ->
                                        Box(contentAlignment = Alignment.CenterEnd) {
                                            if (introPriceText.isEmpty()) Text("0.00", style = MaterialTheme.typography.bodyMedium, color = sp.label3)
                                            inner()
                                        }
                                    },
                                    modifier = Modifier.width(120.dp),
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("恢复原价日", style = MaterialTheme.typography.bodyMedium, color = sp.label2)
                                DatePickerPill(
                                    text = formatDateZh(introUntilText, "默认下个周期"),
                                    onClick = { datePickerField = "introUntil" },
                                )
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.6.dp, color = sp.sep)
                    }

                    // Prepaid / Postpaid toggle (matching Image 7!)
                    if (cycle.unit != "lifetime") {
                        GroupCell(
                            label = "付费方式",
                            trailing = {
                                CompactSegmentedToggle(
                                    options = listOf("prepaid" to "先付费", "postpaid" to "后付费"),
                                    selected = billing,
                                    onSelect = {
                                        billing = it
                                        if (it == "postpaid") manual = false
                                    },
                                )
                            },
                        )

                        // Auto / Manual renewal toggle (matching Image 7!)
                        if (billing != "postpaid") {
                            GroupCell(
                                label = "续订方式",
                                trailing = {
                                    CompactSegmentedToggle(
                                        options = listOf(false to "自动续订", true to "手动续订"),
                                        selected = manual,
                                        onSelect = { manual = it },
                                    )
                                },
                            )
                        }
                    }

                    // Category Picker
                    GroupCell(
                        label = "分类",
                        trailing = {
                            PickerPill(
                                text = category,
                                leading = {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(categoryColor(category)))
                                },
                                onClick = { activePicker = "category" },
                            )
                        },
                    )

                    // Payment Method Picker
                    GroupCell(
                        label = "支付方式",
                        trailing = {
                            PickerPill(text = methodName, onClick = { activePicker = "method" })
                        },
                    )

                    // Start Date Picker (multi-phase edits are read-only here to avoid silently discarding changes)
                    if (isMultiPhase) {
                        GroupCell(
                            label = "开始日期",
                            subtitle = "多阶段订阅请在 Web 端历程中调整各阶段起点",
                            valueText = formatDateZh(startDate, startDate),
                        )
                    } else {
                        GroupCell(
                            label = "开始日期",
                            trailing = {
                                DatePickerPill(
                                    text = formatDateZh(startDate, startDate),
                                    onClick = { datePickerField = "start" },
                                )
                            },
                        )
                    }

                    // Next Due Date Picker (when manual or already present)
                    if (manual || nextDueText.isNotBlank()) {
                        GroupCell(
                            label = "下次到期日",
                            trailing = {
                                DatePickerPill(
                                    text = formatDateZh(nextDueText, "自动推算"),
                                    onClick = { datePickerField = "nextDue" },
                                )
                            },
                        )
                    }

                    // Region Picker
                    GroupCell(
                        label = "地区",
                        trailing = {
                            PickerPill(text = regionLabel, onClick = { activePicker = "region" })
                        },
                    )

                    // Inline Borderless Account row (matching Image 7 bottom of 计费!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("账号", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = sp.label)
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                            if (account.isEmpty()) {
                                Text("登录邮箱、手机号或用户名", style = MaterialTheme.typography.bodySmall, color = sp.label3)
                            }
                            BasicTextField(
                                value = account,
                                onValueChange = { account = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = sp.label, textAlign = TextAlign.End),
                                cursorBrush = SolidColor(sp.accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                // Grouped "状态" Card (matching Web Image 7 bottom!)
                SectionGroup(title = "状态") {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SegmentedControl(
                            options = listOf(
                                "trial" to "试用",
                                "active" to "在用",
                                "paused" to "暂停",
                                "cancelled" to "退订",
                                "terminated" to "停用",
                            ),
                            selected = status,
                            onSelect = { status = it },
                        )
                    }
                    when (status) {
                        "trial" -> GroupCell(
                            label = "试用结束日（首个付费日）",
                            trailing = {
                                DatePickerPill(
                                    text = formatDateZh(trialEndText, "选择日期"),
                                    onClick = { datePickerField = "trialEnd" },
                                )
                            },
                        )
                        "active" -> if (cycle.unit != "lifetime") {
                            GroupCell(
                                label = "最后服务日（到期不续）",
                                trailing = {
                                    DatePickerPill(
                                        text = formatDateZh(endDateText, "自动续期"),
                                        onClick = { datePickerField = "end" },
                                    )
                                },
                            )
                        }
                        "paused" -> GroupCell(
                            label = "暂停日期",
                            trailing = {
                                DatePickerPill(
                                    text = formatDateZh(pausedAtText, "今天"),
                                    onClick = { datePickerField = "pausedAt" },
                                )
                            },
                        )
                        "cancelled" -> GroupCell(
                            label = "最后服务日（可选）",
                            trailing = {
                                DatePickerPill(
                                    text = formatDateZh(endDateText, "不填即日期不详"),
                                    onClick = { datePickerField = "end" },
                                )
                            },
                        )
                        "terminated" -> GroupCell(
                            label = "停用日期（可选）",
                            trailing = {
                                DatePickerPill(
                                    text = formatDateZh(endDateText, "不填即日期不详"),
                                    onClick = { datePickerField = "end" },
                                )
                            },
                        )
                    }
                    GroupCell(
                        label = "计划到期放生",
                        subtitle = "到期提醒改为确认取消与备份数据，避免遗忘扣款",
                        showDivider = false,
                        trailing = { Switch(checked = planToDrop, onCheckedChange = { planToDrop = it }) },
                    )
                }

                // Collapsible "更多选项"
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = sp.card,
                    border = BorderStroke(0.7.dp, sp.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showMore = !showMore }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("更多选项", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = sp.label)
                            Icon(
                                if (showMore) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = sp.label2,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (showMore) {
                            HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedTextField(
                                    value = urlText,
                                    onValueChange = { urlText = it },
                                    label = { Text("官网链接（自动拉取图标）") },
                                    placeholder = { Text("https://example.com") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = manageUrl,
                                    onValueChange = { manageUrl = it },
                                    label = { Text("管理 / 续费直达链接") },
                                    placeholder = { Text("https://...") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = datacenter,
                                    onValueChange = { datacenter = it },
                                    label = { Text("机房 / 运营商 / 注册商") },
                                    placeholder = { Text("如 Tokyo IIJ、中国联通、Cloudflare") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = iconText,
                                    onValueChange = { iconText = it },
                                    label = { Text("自定义图标（Emoji、图片 URL 或站内路径）") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("多节点提醒", style = MaterialTheme.typography.bodyMedium, color = sp.label)
                                    PickerPill(text = remindLabel, onClick = { activePicker = "remind" })
                                }
                                OutlinedTextField(
                                    value = tagsText,
                                    onValueChange = { tagsText = it },
                                    label = { Text("标签（逗号分隔）") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = notes,
                                    onValueChange = { notes = it },
                                    label = { Text("备注") },
                                    maxLines = 3,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
            }

            // Sticky Bottom Footer Bar (matching Web Image 7!)
            HorizontalDivider(thickness = 0.7.dp, color = sp.sep)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(sp.bg)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Text("取消", color = sp.label2)
                }
                Spacer(Modifier.width(10.dp))
                Button(
                    enabled = name.isNotBlank() && (priceText.toDoubleOrNull() ?: 0.0) >= 0.0,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = sp.pillBg, contentColor = sp.pillText),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    onClick = {
                        val today = BillingEngine.todayIn(timezone)
                        val validStart = BillingEngine.parseDate(startDate)?.let { BillingEngine.formatDate(it) }
                            ?: BillingEngine.formatDate(today)
                        val startLd = BillingEngine.parseDate(validStart) ?: today
                        val price = priceText.toDoubleOrNull() ?: 0.0
                        val defaultNext = BillingEngine.formatDate(BillingEngine.nthCharge(startLd, cycle, 1))
                        val introUntil = BillingEngine.parseDate(introUntilText)?.let { BillingEngine.formatDate(it) } ?: defaultNext
                        val intro = if (hasIntro) {
                            introPriceText.toDoubleOrNull()?.let { IntroOfferDto(price = it, until = introUntil) }
                        } else null
                        // 留空保留 null，不再为手动续订捏造 start + 1 cycle 的过期日期
                        val finalNextDue = if (cycle.unit == "lifetime") null else BillingEngine.parseDate(nextDueText)?.let { BillingEngine.formatDate(it) }
                        val parsedEnd = BillingEngine.parseDate(endDateText)?.let { BillingEngine.formatDate(it) }
                        val finalEnd = when (status) {
                            "active" -> if (cycle.unit == "lifetime") null else parsedEnd
                            "cancelled", "terminated" -> parsedEnd
                            else -> null
                        }
                        val finalStop = when (status) {
                            "terminated" -> if (parsedEnd != null) {
                                initial?.stop?.copy(date = parsedEnd, kind = "terminate") ?: StopDto(date = parsedEnd, kind = "terminate")
                            } else null
                            "cancelled" -> if (initial?.stop?.kind == "cancel" && parsedEnd != null) {
                                initial.stop.copy(date = parsedEnd)
                            } else null
                            else -> null
                        }
                        val parsedTags = tagsText.split(",", "，").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                        val bundleLink = parentId?.let { BundleLinkDto(it, if (bundleFollow) null else false) }

                        val baseSub = initial ?: SubscriptionDto(
                            id = UUID.randomUUID().toString(),
                            name = name.trim(),
                            start = validStart,
                            createdAt = BillingEngine.formatDate(today),
                        )
                        val updated = baseSub.copy(
                            name = name.trim(),
                            category = category,
                            tags = parsedTags,
                            price = price,
                            currency = currency,
                            cycle = cycle,
                            billing = if (billing == "postpaid" && cycle.unit != "lifetime") "postpaid" else null,
                            renewal = if (manual && billing != "postpaid" && cycle.unit != "lifetime") "manual" else null,
                            start = if (isMultiPhase && initial != null) initial.start else validStart,
                            nextDue = finalNextDue,
                            status = status,
                            trialEnd = if (status == "trial") BillingEngine.parseDate(trialEndText)?.let { BillingEngine.formatDate(it) } else null,
                            pausedAt = if (status == "paused") (BillingEngine.parseDate(pausedAtText)?.let { BillingEngine.formatDate(it) } ?: BillingEngine.formatDate(today)) else null,
                            end = finalEnd,
                            stop = finalStop,
                            methodId = methodId,
                            region = region.trim().ifEmpty { null },
                            icon = iconText.trim().ifEmpty { null },
                            url = urlText.trim().ifEmpty { null },
                            datacenter = datacenter.trim().ifEmpty { null },
                            manageUrl = manageUrl.trim().ifEmpty { null },
                            account = account.trim().ifEmpty { null },
                            notes = notes.trim().ifEmpty { null },
                            planToDrop = if (planToDrop && cycle.unit != "lifetime" && status !in setOf("cancelled", "terminated")) true else null,
                            remindDays = remindDays,
                            remindSchedule = remindSchedule,
                            intro = intro,
                            bundle = bundleLink,
                            updatedAt = BillingEngine.formatDate(today),
                        )
                        onSave(initial, updated)
                    },
                ) {
                    Text(if (isEdit) "保存" else "添加", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // ---- Modal Picker Sheets ----
    when (activePicker) {
        "parent" -> OptionPickerSheet(
            title = "关联主订阅",
            options = listOf(PickerOption<String?>(null, "无（独立订阅）")) +
                linkableParents.map { s -> PickerOption<String?>(s.id, s.name, "${s.category} · ${BillingEngine.formatMoney(s.price, s.currency)}") },
            selected = parentId,
            searchable = linkableParents.size > 6,
            onSelect = { pid -> parentId = pid },
            onDismiss = { activePicker = null },
        )
        "currency" -> OptionPickerSheet(
            title = "选择币种",
            options = currencyOptions.map { c ->
                PickerOption(c, c, BillingEngine.currencyNameZh(c), BillingEngine.currencyFlag(c))
            },
            selected = currency,
            searchable = true,
            onSelect = { currency = it },
            onDismiss = { activePicker = null },
        )
        "cycle" -> {
            val isPreset = EDITOR_CYCLES.any { it.second == cycle }
            val presetOptions = EDITOR_CYCLES.map { (lbl, c) -> PickerOption<CycleDto?>(c, lbl) } +
                listOf(PickerOption<CycleDto?>(null, if (isPreset) "自定义周期…" else "自定义（${BillingEngine.cycleShortLabel(cycle, true)}）"))
            OptionPickerSheet(
                title = "选择计费周期",
                options = presetOptions,
                selected = if (isPreset) cycle else null,
                onSelect = { picked ->
                    if (picked != null) {
                        cycle = picked
                    } else {
                        activePicker = "customCycle"
                    }
                },
                onDismiss = { if (activePicker == "cycle") activePicker = null },
            )
        }
        "customCycle" -> {
            var everyText by remember(cycle) { mutableStateOf(cycle.every.coerceAtLeast(1).toString()) }
            var unit by remember(cycle) { mutableStateOf(if (cycle.unit == "lifetime") "month" else cycle.unit) }
            val parsedEvery = everyText.trim().toIntOrNull()?.takeIf { it in 1..3650 }
            ModalBottomSheet(onDismissRequest = { activePicker = null }, containerColor = sp.card) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("自定义周期", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                    OutlinedTextField(
                        value = everyText,
                        onValueChange = { everyText = it.filter(Char::isDigit).take(4) },
                        label = { Text("间隔数量") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SegmentedControl(
                        options = listOf("day" to "天", "week" to "周", "month" to "月", "year" to "年"),
                        selected = unit,
                        onSelect = { unit = it },
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { activePicker = null }) { Text("取消") }
                        TextButton(
                            enabled = parsedEvery != null,
                            onClick = {
                                if (parsedEvery != null) cycle = CycleDto(unit, parsedEvery)
                                activePicker = null
                            },
                        ) {
                            Text("确定", color = sp.accent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        "category" -> {
            OptionPickerSheet(
                title = "选择分类",
                options = categoryOptions.map { c -> PickerOption(c, c, dotColor = categoryColor(c)) },
                selected = category,
                searchable = categoryOptions.size > 10,
                onSelect = { category = it },
                onDismiss = { activePicker = null },
            )
        }
        "method" -> OptionPickerSheet(
            title = "选择支付方式",
            options = listOf(PickerOption<String?>(null, "未指定")) +
                methods.map { m -> PickerOption<String?>(m.id, m.name, "${BillingEngine.methodKindLabelZh(m.kind)} · ${m.currency}") },
            selected = methodId,
            onSelect = { methodId = it },
            onDismiss = { activePicker = null },
        )
        "region" -> OptionPickerSheet(
            title = "选择地区",
            options = EDITOR_REGIONS.map { (code, lbl) ->
                PickerOption(code, lbl, code.ifBlank { null }, if (code.isBlank()) "🌐" else BillingEngine.regionFlag(code))
            },
            selected = region,
            searchable = true,
            onSelect = { region = it },
            onDismiss = { activePicker = null },
        )
        "remind" -> {
            val allNodes = remember(remindSchedule) {
                (listOf(90, 60, 30, 14, 7, 3, 1, 0) + (remindSchedule ?: emptyList())).distinct().sortedDescending()
            }
            var draftMode by remember(remindSchedule, remindDays) {
                mutableStateOf(
                    when {
                        remindSchedule != null && remindSchedule!!.isEmpty() -> "off"
                        remindSchedule != null -> "custom"
                        remindDays != null && remindDays!! < 0 -> "off"
                        remindDays != null -> "single"
                        else -> "global"
                    },
                )
            }
            var draftDays by remember(remindSchedule) { mutableStateOf((remindSchedule ?: emptyList()).toSet()) }
            ModalBottomSheet(onDismissRequest = { activePicker = null }, containerColor = sp.card) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("订阅提醒设置", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                    SegmentedControl(
                        options = listOf(
                            "global" to "跟随全局",
                            "custom" to "多节点",
                            "off" to "不提醒",
                        ),
                        selected = draftMode,
                        onSelect = { draftMode = it },
                    )
                    if (draftMode == "single" && remindDays != null) {
                        Text(
                            text = "当前为单次提前提醒（${if (remindDays == 0) "到期当天" else "提前 $remindDays 天"}）；选择「跟随全局」或勾选下方节点即可覆盖。",
                            style = MaterialTheme.typography.bodySmall,
                            color = sp.label2,
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            "30/7/3/0" to setOf(30, 7, 3, 0),
                            "14/7/3/0" to setOf(14, 7, 3, 0),
                            "7/3/1/0" to setOf(7, 3, 1, 0),
                        ).forEach { (label, preset) ->
                            OutlinedButton(
                                onClick = {
                                    draftMode = "custom"
                                    draftDays = preset
                                },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text(label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    allNodes.forEach { d ->
                        val checked = draftMode == "custom" && d in draftDays
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    draftMode = "custom"
                                    draftDays = if (checked) draftDays - d else draftDays + d
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { c ->
                                    draftMode = "custom"
                                    draftDays = if (c) draftDays + d else draftDays - d
                                },
                            )
                            Text(if (d == 0) "到期当天" else "提前 $d 天", style = MaterialTheme.typography.bodyMedium, color = sp.label)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { activePicker = null }) { Text("取消") }
                        TextButton(
                            onClick = {
                                when (draftMode) {
                                    "global" -> {
                                        remindDays = null
                                        remindSchedule = null
                                    }
                                    "off" -> {
                                        remindDays = null
                                        remindSchedule = emptyList()
                                    }
                                    "custom" -> {
                                        remindDays = null
                                        val sorted = draftDays.sortedDescending()
                                        remindSchedule = sorted.ifEmpty { null }
                                    }
                                }
                                activePicker = null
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

    // ---- Native Material3 DatePickerDialog ----
    datePickerField?.let { field ->
        val currentRaw = when (field) {
            "start" -> startDate
            "nextDue" -> nextDueText
            "introUntil" -> introUntilText
            "trialEnd" -> trialEndText
            "pausedAt" -> pausedAtText
            "end" -> endDateText
            else -> ""
        }
        val initialMillis = (BillingEngine.parseDate(currentRaw) ?: LocalDate.now())
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { datePickerField = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { ms ->
                            val picked = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                            val formatted = BillingEngine.formatDate(picked)
                            when (field) {
                                "start" -> startDate = formatted
                                "nextDue" -> nextDueText = formatted
                                "introUntil" -> introUntilText = formatted
                                "trialEnd" -> trialEndText = formatted
                                "pausedAt" -> pausedAtText = formatted
                                "end" -> endDateText = formatted
                            }
                        }
                        datePickerField = null
                    },
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                Row {
                    if (field != "start") {
                        TextButton(
                            onClick = {
                                when (field) {
                                    "nextDue" -> nextDueText = ""
                                    "introUntil" -> introUntilText = ""
                                    "trialEnd" -> trialEndText = ""
                                    "pausedAt" -> pausedAtText = ""
                                    "end" -> endDateText = ""
                                }
                                datePickerField = null
                            },
                        ) {
                            Text("清空")
                        }
                    }
                    TextButton(onClick = { datePickerField = null }) { Text("取消") }
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun DatePickerPill(
    text: String,
    onClick: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = sp.card2,
        border = BorderStroke(0.7.dp, sp.border),
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = sp.label3, modifier = Modifier.size(13.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = sp.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Rounded.Edit, contentDescription = null, tint = sp.label3, modifier = Modifier.size(12.dp))
        }
    }
}
