package dev.subpulse.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.subpulse.app.data.model.FxHistoryMap
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.domain.ChargeEvent
import dev.subpulse.app.domain.MonthReportData
import dev.subpulse.app.ui.components.CircleActionButton
import dev.subpulse.app.ui.components.MetricTile
import dev.subpulse.app.ui.components.SegmentedControl
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubAvatar
import dev.subpulse.app.ui.components.SubPulseCard
import dev.subpulse.app.ui.components.SubPulseTopBar
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.ui.theme.categoryColor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CalendarScreen(
    subs: List<SubscriptionDto>,
    methods: List<PaymentMethodDto> = emptyList(),
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    fxHistory: FxHistoryMap = emptyMap(),
    hideAmounts: Boolean,
    initialMonth: YearMonth? = null,
    onOpenDrawer: () -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val today = remember(settings.timezone) { BillingEngine.todayIn(settings.timezone) }
    val base = settings.baseCurrency
    val startSunday = settings.weekStart == 0
    val methodMap = remember(methods) { methods.associateBy { it.id } }

    var mode by remember { mutableStateOf("month") } // "month" | "year"
    var currentMonth by remember { mutableStateOf(initialMonth ?: YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(if (initialMonth == null || initialMonth == YearMonth.from(today)) today else null) }
    var reportExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(initialMonth) {
        if (initialMonth != null) {
            currentMonth = initialMonth
            mode = "month"
            selectedDate = if (initialMonth == YearMonth.from(today)) today else null
        }
    }

    // Build exact leading + current + trailing grid dates (matching Web shared/calendar.ts monthGrid)
    val gridDates = remember(currentMonth, startSunday) {
        val firstDay = currentMonth.atDay(1)
        val offset = if (startSunday) {
            if (firstDay.dayOfWeek == DayOfWeek.SUNDAY) 0 else firstDay.dayOfWeek.value
        } else {
            firstDay.dayOfWeek.value - 1
        }
        val gridStart = firstDay.minusDays(offset.toLong())
        val totalCells = (((offset + currentMonth.lengthOfMonth()) + 6) / 7) * 7
        (0 until totalCells).map { gridStart.plusDays(it.toLong()) }
    }

    val gridCharges = remember(subs, gridDates, today) {
        if (gridDates.isEmpty()) emptyList()
        else BillingEngine.chargesBetween(subs, gridDates.first(), gridDates.last(), today)
    }
    val byDayAll = remember(gridCharges) { gridCharges.groupBy { it.date } }
    val monthCharges = remember(gridCharges, currentMonth) {
        gridCharges.filter { YearMonth.from(it.date) == currentMonth }
    }

    val monthReport = remember(subs, base, fx, fxHistory, currentMonth, today) {
        BillingEngine.monthReport(subs, base, fx, currentMonth, today, fxHistory)
    }

    val year = currentMonth.year
    val yearCharges = remember(subs, year, mode, today) {
        if (mode == "year") {
            BillingEngine.chargesBetween(subs, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), today)
        } else emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sp.bg),
    ) {
        SubPulseTopBar(
            title = if (mode == "month") "${currentMonth.year}年${currentMonth.monthValue}月" else "${year}年日历",
            onOpenDrawer = onOpenDrawer,
            actions = {
                CircleActionButton(
                    onClick = {
                        currentMonth = if (mode == "year") currentMonth.minusYears(1) else currentMonth.minusMonths(1)
                        selectedDate = null
                    },
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一页", tint = sp.label, modifier = Modifier.size(20.dp))
                }
                CircleActionButton(
                    onClick = {
                        currentMonth = YearMonth.from(today)
                        selectedDate = today
                    },
                ) {
                    Icon(Icons.Rounded.Today, contentDescription = "今天", tint = sp.accent, modifier = Modifier.size(19.dp))
                }
                CircleActionButton(
                    onClick = {
                        currentMonth = if (mode == "year") currentMonth.plusYears(1) else currentMonth.plusMonths(1)
                        selectedDate = null
                    },
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "下一页", tint = sp.label, modifier = Modifier.size(20.dp))
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SegmentedControl(
                    options = listOf("month" to "月视图", "year" to "年视图"),
                    selected = mode,
                    onSelect = { mode = it },
                )
            }

            if (mode == "month") {
                // 1. Web-style Month Calendar Grid with adjacent days, per-day totals, and real subscription icons
                item {
                    MonthGridCard(
                        ym = currentMonth,
                        gridDates = gridDates,
                        today = today,
                        startSunday = startSunday,
                        selectedDate = selectedDate,
                        byDay = byDayAll,
                        base = base,
                        fx = fx,
                        fxHistory = fxHistory,
                        signedAmounts = settings.signedAmounts,
                        hideAmounts = hideAmounts,
                        onSelectDate = { d ->
                            val tappedYm = YearMonth.from(d)
                            if (tappedYm != currentMonth) {
                                currentMonth = tappedYm
                                selectedDate = d
                            } else {
                                selectedDate = if (selectedDate == d) null else d
                            }
                        },
                    )
                }

                // 2. Selected Day Rich Cards (when a day is picked and has charges)
                selectedDate?.let { sel ->
                    val selCharges = byDayAll[sel].orEmpty()
                    if (selCharges.isNotEmpty()) {
                        item {
                            SelectedDaySection(
                                date = sel,
                                events = selCharges,
                                methodMap = methodMap,
                                base = base,
                                fx = fx,
                                fxHistory = fxHistory,
                                signedAmounts = settings.signedAmounts,
                                hideAmounts = hideAmounts,
                                onOpenDetail = onOpenDetail,
                            )
                        }
                    }
                }

                // 3. Web-style Mini / Expandable Month Report Card (matching Image 10 top-right!)
                item {
                    MonthMiniReportCard(
                        ym = currentMonth,
                        report = monthReport,
                        methodMap = methodMap,
                        base = base,
                        signedAmounts = settings.signedAmounts,
                        gainColor = settings.gainColor,
                        hideAmounts = hideAmounts,
                        expanded = reportExpanded,
                        onToggleExpand = { reportExpanded = !reportExpanded },
                        onSelectMonth = { targetYm ->
                            currentMonth = targetYm
                            selectedDate = null
                        },
                        onOpenDetail = onOpenDetail,
                    )
                }

                // 4. Always-visible "X月全部扣款" grouped list (matching Image 10 bottom-right!)
                item {
                    MonthlyAllChargesCard(
                        ym = currentMonth,
                        charges = monthCharges,
                        signedAmounts = settings.signedAmounts,
                        hideAmounts = hideAmounts,
                        onOpenDetail = onOpenDetail,
                    )
                }
            } else {
                // Year View: 2-column 12-month mini-calendar cards with actual day heat dots
                val yearTotal = yearCharges.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) }
                val yearByDay = yearCharges.groupBy { it.date }
                val maxDayAmt = (yearByDay.values.maxOfOrNull { list ->
                    list.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) }
                } ?: 1.0).coerceAtLeast(1.0)

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile(
                            "${year}年合计",
                            BillingEngine.formatSignedExpense(yearTotal, base, settings.signedAmounts, hideAmounts),
                            modifier = Modifier.weight(1f),
                        )
                        MetricTile(
                            "总笔数",
                            "${yearCharges.size} 笔",
                            "月均 ${BillingEngine.formatSignedCompactExpense(yearTotal / 12.0, base, settings.signedAmounts, hideAmounts)}",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                val months = (1..12).map { YearMonth.of(year, it) }
                items(months.chunked(2)) { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { ym ->
                            val mCharges = yearCharges.filter { it.date.monthValue == ym.monthValue }
                            val mSum = mCharges.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) }
                            val isCurrent = ym == YearMonth.from(today)
                            MiniYearMonthCard(
                                ym = ym,
                                today = today,
                                startSunday = startSunday,
                                count = mCharges.size,
                                sum = mSum,
                                dayMap = yearByDay,
                                maxDayAmt = maxDayAmt,
                                base = base,
                                fx = fx,
                                fxHistory = fxHistory,
                                signedAmounts = settings.signedAmounts,
                                hideAmounts = hideAmounts,
                                isCurrent = isCurrent,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    currentMonth = ym
                                    selectedDate = null
                                    mode = "month"
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthGridCard(
    ym: YearMonth,
    gridDates: List<LocalDate>,
    today: LocalDate,
    startSunday: Boolean,
    selectedDate: LocalDate?,
    byDay: Map<LocalDate, List<ChargeEvent>>,
    base: String,
    fx: FxTableDto,
    fxHistory: FxHistoryMap,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onSelectDate: (LocalDate) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val headers = if (startSunday) listOf("日", "一", "二", "三", "四", "五", "六") else listOf("一", "二", "三", "四", "五", "六", "日")

    SubPulseCard(cornerRadius = 18.dp) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                headers.forEach { h ->
                    Text(
                        text = h,
                        style = MaterialTheme.typography.labelSmall,
                        color = sp.label3,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            gridDates.chunked(7).forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    week.forEach { date ->
                        val inMonth = YearMonth.from(date) == ym
                        val events = byDay[date].orEmpty()
                        val isToday = date == today
                        val isSelected = date == selectedDate
                        val dayTotal = if (events.isNotEmpty()) {
                            events.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) }
                        } else 0.0

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(70.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    when {
                                        isSelected -> sp.accentSoft
                                        isToday -> sp.accentSoft.copy(alpha = 0.45f)
                                        else -> Color.Transparent
                                    },
                                )
                                .border(
                                    width = if (isSelected) 1.dp else 0.5.dp,
                                    color = if (isSelected) sp.accent.copy(alpha = 0.7f) else sp.sep.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(10.dp),
                                )
                                .clickable { onSelectDate(date) }
                                .padding(horizontal = 2.dp, vertical = 4.dp)
                                .alpha(if (inMonth) 1f else 0.36f),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                if (isToday) {
                                    Box(
                                        modifier = Modifier
                                            .size(19.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFEF4444)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "${date.dayOfMonth}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "${date.dayOfMonth}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        fontWeight = if (events.isNotEmpty() || isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) sp.accent else sp.label,
                                        modifier = Modifier.padding(start = 1.dp),
                                    )
                                }

                                if (events.isNotEmpty() && abs(dayTotal) > 0.005) {
                                    AutoFitCalendarAmount(
                                        text = BillingEngine.formatSignedCompactExpense(dayTotal, base, signedAmounts, hideAmounts),
                                        color = sp.label2,
                                    )
                                }
                            }

                            // Actual subscription icon tiles right inside the calendar cell!
                            if (events.isNotEmpty()) {
                                val uniqueSubs = events.map { it.sub }.distinctBy { it.id }
                                val shown = uniqueSubs.take(2)
                                val extra = uniqueSubs.size - shown.size
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Box(modifier = Modifier.height(18.dp).width((18 + (shown.size - 1) * 11).dp)) {
                                        shown.forEachIndexed { idx, sub ->
                                            SubAvatar(
                                                sub = sub,
                                                size = 18.dp,
                                                whiteTile = true,
                                                modifier = Modifier.offset(x = (idx * 11).dp),
                                            )
                                        }
                                    }
                                    if (extra > 0) {
                                        Text(
                                            text = "+$extra",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                            color = sp.label3,
                                            modifier = Modifier.padding(start = 2.dp),
                                        )
                                    }
                                }
                            } else {
                                Spacer(Modifier.height(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoFitCalendarAmount(
    text: String,
    color: Color,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        var fontSizeSp by remember(text, constraints.maxWidth, density.density, density.fontScale) { mutableStateOf(8.8f) }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp + 2f).sp,
                letterSpacing = (-0.3).sp,
                fontFeatureSettings = "tnum",
            ),
            color = color,
            softWrap = false,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if ((result.hasVisualOverflow || result.isLineEllipsized(0)) && fontSizeSp > 6.0f) {
                    fontSizeSp = (fontSizeSp - 0.5f).coerceAtLeast(6.0f)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SelectedDaySection(
    date: LocalDate,
    events: List<ChargeEvent>,
    methodMap: Map<String, PaymentMethodDto>,
    base: String,
    fx: FxTableDto,
    fxHistory: FxHistoryMap,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val dayTotal = events.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${date.monthValue}月${date.dayOfMonth}日扣款 (${events.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = sp.label,
            )
            Text(
                text = BillingEngine.formatSignedExpense(dayTotal, base, signedAmounts, hideAmounts),
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = sp.label,
            )
        }
        events.forEach { ev ->
            val methodName = ev.effectiveMethodId()?.let { methodMap[it]?.name }
            val baseVal = BillingEngine.chargeBase(ev, base, fx, fxHistory)
            val period = BillingEngine.chargeServicePeriod(ev.sub, ev.date, ev.serviceDate)
            val periodLabel = if (ev.sub.cycle.unit != "lifetime") {
                "${period.first.monthValue}/${period.first.dayOfMonth} – ${period.second.monthValue}/${period.second.dayOfMonth}"
            } else "买断"

            SubPulseCard(onClick = { onOpenDetail(ev.sub) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SubAvatar(sub = ev.sub, size = 40.dp, whiteTile = true)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                ev.sub.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = sp.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            StatusPill(
                                text = when {
                                    ev.kind == "refund" -> "退款"
                                    ev.projected -> "预计"
                                    else -> "已扣"
                                },
                                color = if (ev.kind == "refund") sp.gain else if (ev.projected) sp.accent else sp.label2,
                                containerColor = if (ev.kind == "refund") sp.gainSoft else if (ev.projected) sp.accentSoft else sp.card2,
                            )
                            if (ev.sub.planToDrop == true) StatusPill("放生", sp.loss, sp.lossSoft)
                        }
                        Text(
                            listOfNotNull(
                                methodName,
                                ev.sub.region?.takeIf { it.isNotBlank() }?.let { BillingEngine.regionNameZh(it) },
                                BillingEngine.cycleShortLabel(ev.sub.cycle, true),
                                periodLabel,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = sp.label3,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            BillingEngine.formatSignedExpense(ev.amount, ev.currency, signedAmounts, hideAmounts),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = if (ev.kind == "refund") sp.gain else sp.label,
                        )
                        if (!ev.currency.equals(base, ignoreCase = true) && !hideAmounts) {
                            Text(
                                "≈ ${BillingEngine.formatSignedCompactExpense(baseVal, base, signedAmounts)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = sp.label3,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Web-aligned Mini / Expandable Month Report Card (matching Image 10 top-right):
 * - "本月净支出", "待扣款", previous month vs next month ("预计"), 6-month mini bar chart
 * - Expandable to inspect YoY, MRR movement, category & method share, and top charges
 */
@Composable
private fun MonthMiniReportCard(
    ym: YearMonth,
    report: MonthReportData,
    methodMap: Map<String, PaymentMethodDto>,
    base: String,
    signedAmounts: Boolean,
    gainColor: String,
    hideAmounts: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelectMonth: (YearMonth) -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    var showHint by remember { mutableStateOf(false) }
    val prevYm = ym.minusMonths(1)
    val prevMonthTotal = report.months6.getOrNull(report.months6.lastIndex - 1)?.total ?: (report.total - report.prevDelta)
    val maxBar = (report.months6.maxOfOrNull { abs(it.total) } ?: 1.0).coerceAtLeast(1.0)

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("本月净支出", style = MaterialTheme.typography.labelMedium, color = sp.label2)
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = "口径",
                        tint = sp.label3,
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .clickable { showHint = !showHint },
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(sp.card2)
                        .clickable(onClick = onToggleExpand)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(if (expanded) "收起月报" else "展开月报", style = MaterialTheme.typography.labelSmall, color = sp.label2)
                    Icon(
                        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = sp.label2,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            if (showHint) {
                Text(
                    "按个人实际分摊口径统计本月扣款、退款、转让与转卖回血净额（不含代付）。",
                    style = MaterialTheme.typography.labelSmall,
                    color = sp.label3,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = BillingEngine.formatSignedExpense(report.total, base, signedAmounts, hideAmounts),
                    style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum", fontSize = 28.sp),
                    fontWeight = FontWeight.Bold,
                    color = sp.label,
                )
                if (report.pending > 0.005) {
                    Text(
                        text = "待扣款 ${BillingEngine.formatSignedExpense(report.pending, base, signedAmounts, hideAmounts)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = sp.label2,
                    )
                }
            }

            // Prev Month vs Next Month comparison row (matching Image 10)
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${prevYm.monthValue}月", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                    Text(
                        BillingEngine.formatSignedExpense(prevMonthTotal, base, signedAmounts, hideAmounts),
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = sp.label,
                    )
                    if (!hideAmounts && abs(report.prevDelta) > 0.05) {
                        val up = report.prevDelta > 0
                        val deltaColor = when {
                            up && gainColor == "red" -> sp.gain
                            up -> sp.loss
                            gainColor == "red" -> sp.loss
                            else -> sp.gain
                        }
                        Text(
                            text = (if (up) "↑ " else "↓ ") + BillingEngine.formatCompactMoney(abs(report.prevDelta), base) +
                                (report.prevPct?.let { " (${(abs(it) * 100).roundToInt()}%)" } ?: ""),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = deltaColor,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .width(0.7.dp)
                        .height(48.dp)
                        .background(sp.sep),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val nextYm = ym.plusMonths(1)
                    Text("${nextYm.monthValue}月", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                    Text(
                        BillingEngine.formatSignedExpense(report.nextMonth.total, base, signedAmounts, hideAmounts),
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = sp.label,
                    )
                    Text("预计", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                }
            }

            // 6-Month Mini Bar Chart (solid paid + hatched pending, matching Image 10!)
            Row(
                modifier = Modifier.fillMaxWidth().height(76.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                report.months6.forEach { m ->
                    val barYm = runCatching { YearMonth.parse(m.month) }.getOrNull()
                    val isCur = m.month == report.month
                    val totalRatio = (abs(m.total) / maxBar).toFloat().coerceIn(0f, 1f)
                    val paidRatio = if (m.total > 0.005) (m.paid.coerceAtLeast(0.0) / m.total).toFloat().coerceIn(0f, 1f) else 1f

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { barYm?.let(onSelectMonth) }
                            .padding(horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Canvas(modifier = Modifier.width(16.dp).height(52.dp)) {
                            val totalH = (size.height * totalRatio).coerceAtLeast(if (m.total > 0.01) 4.dp.toPx() else 0f)
                            if (totalH > 0f) {
                                val paidH = totalH * paidRatio
                                val pendingH = totalH - paidH
                                val barColor = if (isCur) sp.accent else sp.label3.copy(alpha = 0.55f)
                                if (paidH > 0.5f) {
                                    drawRoundRect(
                                        color = barColor,
                                        topLeft = Offset(0f, size.height - paidH),
                                        size = Size(size.width, paidH),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                    )
                                }
                                if (pendingH > 0.5f) {
                                    val topY = size.height - totalH
                                    drawRoundRect(
                                        color = barColor.copy(alpha = 0.25f),
                                        topLeft = Offset(0f, topY),
                                        size = Size(size.width, pendingH),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                    )
                                    var yy = topY
                                    while (yy < topY + pendingH) {
                                        drawLine(
                                            color = barColor.copy(alpha = 0.7f),
                                            start = Offset(1f, yy),
                                            end = Offset(size.width - 1f, (yy + 4.dp.toPx()).coerceAtMost(topY + pendingH)),
                                            strokeWidth = 0.9.dp.toPx(),
                                        )
                                        yy += 4.dp.toPx()
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${m.month.substring(5, 7).toInt()}月",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCur) sp.label else sp.label3,
                        )
                    }
                }
            }

            // Expanded Month Report Detail
            if (expanded) {
                HorizontalDivider(thickness = 0.6.dp, color = sp.sep)

                if (report.yoyDelta != null && !hideAmounts) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("较去年同期", style = MaterialTheme.typography.labelSmall, color = sp.label2)
                        Text(
                            (if (report.yoyDelta >= 0) "+" else "−") + BillingEngine.formatMoney(abs(report.yoyDelta), base) +
                                (report.yoyPct?.let { " (${(it * 100).roundToInt()}%)" } ?: ""),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = sp.label,
                        )
                    }
                }

                report.movement?.let { mv ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("月度 MRR 变动", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = sp.label)
                        Text(
                            "月初 ${BillingEngine.formatCompactMoney(mv.from, base, hideAmounts)} → 期末 ${BillingEngine.formatCompactMoney(mv.to, base, hideAmounts)}" +
                                (if (mv.added > 0.01) " · 新增 +${BillingEngine.formatCompactMoney(mv.added, base, hideAmounts)}" else "") +
                                (if (mv.churned > 0.01) " · 退订 −${BillingEngine.formatCompactMoney(mv.churned, base, hideAmounts)}" else ""),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = sp.label2,
                        )
                    }
                }

                if (report.categories.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("分类构成", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = sp.label)
                        report.categories.forEach { entry ->
                            val label = if (entry.isOther) "其他" else entry.key
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(if (entry.isOther) sp.label3 else categoryColor(label)))
                                Text(label, style = MaterialTheme.typography.labelSmall, color = sp.label, modifier = Modifier.width(56.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                LinearProgressIndicator(
                                    progress = { entry.share.toFloat().coerceIn(0f, 1f) },
                                    color = if (entry.isOther) sp.label3 else categoryColor(label),
                                    trackColor = sp.card2,
                                    modifier = Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(999.dp)),
                                )
                                Text(
                                    "${(entry.share * 100).roundToInt()}%  ${BillingEngine.formatSignedCompactExpense(entry.amount, base, signedAmounts, hideAmounts)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = sp.label2,
                                )
                            }
                        }
                    }
                }

                if (report.methods.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("支付方式", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = sp.label)
                        report.methods.forEach { entry ->
                            val label = when {
                                entry.isOther -> "其他"
                                entry.key.isBlank() -> "未指定"
                                else -> methodMap[entry.key]?.name ?: entry.key
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = sp.label2)
                                Text(
                                    "${(entry.share * 100).roundToInt()}% · ${BillingEngine.formatSignedCompactExpense(entry.amount, base, signedAmounts, hideAmounts)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = sp.label,
                                )
                            }
                        }
                    }
                }

                if (report.topCharges.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("本月大额扣款", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = sp.label)
                        report.topCharges.forEach { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenDetail(row.sub) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SubAvatar(sub = row.sub, size = 24.dp, whiteTile = true)
                                Text(row.sub.name, style = MaterialTheme.typography.bodySmall, color = sp.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${row.date.monthValue}/${row.date.dayOfMonth}", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                                Text(
                                    BillingEngine.formatSignedExpense(row.amountBase, base, signedAmounts, hideAmounts),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = sp.label,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Always-visible "X月全部扣款" Card grouped by day badge + dashed divider (matching Image 10 bottom-right!).
 */
@Composable
private fun MonthlyAllChargesCard(
    ym: YearMonth,
    charges: List<ChargeEvent>,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val grouped = remember(charges) { charges.groupBy { it.date.dayOfMonth }.toSortedMap() }

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${ym.monthValue}月全部扣款", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = sp.label)
                Text("${charges.size} 笔", style = MaterialTheme.typography.labelSmall, color = sp.label3)
            }

            if (grouped.isEmpty()) {
                Text("本月暂无扣款记录。", style = MaterialTheme.typography.bodySmall, color = sp.label3)
            } else {
                grouped.forEach { (dayNum, dayEvents) ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(sp.card2)
                                    .border(0.6.dp, sp.border, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "$dayNum",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = sp.label2,
                                )
                            }
                            Canvas(modifier = Modifier.weight(1f).height(1.dp)) {
                                drawLine(
                                    color = sp.sep,
                                    start = Offset(0f, 0f),
                                    end = Offset(size.width, 0f),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                                )
                            }
                        }

                        dayEvents.forEach { ev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenDetail(ev.sub) }
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SubAvatar(sub = ev.sub, size = 28.dp, whiteTile = true)
                                Text(
                                    text = ev.sub.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = sp.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                val exactAmt = if (hideAmounts) {
                                    "****"
                                } else {
                                    val raw = BillingEngine.formatMoneyExact2(abs(ev.amount), ev.currency)
                                    when {
                                        ev.kind == "refund" || ev.amount < -0.005 -> "+$raw"
                                        signedAmounts && ev.amount > 0.005 -> "−$raw"
                                        else -> raw
                                    }
                                }
                                Text(
                                    text = exactAmt,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = if (ev.kind == "refund") sp.gain else sp.label2,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniYearMonthCard(
    ym: YearMonth,
    today: LocalDate,
    startSunday: Boolean,
    count: Int,
    sum: Double,
    dayMap: Map<LocalDate, List<ChargeEvent>>,
    maxDayAmt: Double,
    base: String,
    fx: FxTableDto,
    fxHistory: FxHistoryMap,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    isCurrent: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val firstDay = ym.atDay(1)
    val offset = if (startSunday) {
        if (firstDay.dayOfWeek == DayOfWeek.SUNDAY) 0 else firstDay.dayOfWeek.value
    } else {
        firstDay.dayOfWeek.value - 1
    }
    val totalCells = (((offset + ym.lengthOfMonth()) + 6) / 7) * 7

    SubPulseCard(
        modifier = modifier,
        borderColor = if (isCurrent) sp.accent else sp.border,
        onClick = onClick,
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${ym.monthValue}月",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isCurrent) sp.accent else sp.label,
                )
                Text("${count}笔", style = MaterialTheme.typography.labelSmall, color = sp.label3)
            }
            Text(
                BillingEngine.formatSignedCompactExpense(sum, base, signedAmounts, hideAmounts),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = sp.label,
                maxLines = 1,
            )

            // 7-column mini calendar heat grid
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                (0 until totalCells).chunked(7).forEach { weekIndices ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        weekIndices.forEach { idx ->
                            val dayNum = idx - offset + 1
                            if (dayNum !in 1..ym.lengthOfMonth()) {
                                Spacer(Modifier.weight(1f).height(8.dp))
                            } else {
                                val d = ym.atDay(dayNum)
                                val evs = dayMap[d].orEmpty()
                                val dayAmt = evs.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) }
                                val heat = BillingEngine.heatLevel(dayAmt, maxDayAmt)
                                val cellColor = when {
                                    d == today -> Color(0xFFEF4444)
                                    heat >= 4 -> sp.accent
                                    heat == 3 -> sp.accent.copy(alpha = 0.72f)
                                    heat == 2 -> sp.accent.copy(alpha = 0.45f)
                                    heat == 1 -> sp.accent.copy(alpha = 0.25f)
                                    else -> sp.card2
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(cellColor),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
