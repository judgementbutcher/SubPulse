package dev.subpulse.app.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
import dev.subpulse.app.domain.AllOutlookData
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.domain.CashAccrualRow
import dev.subpulse.app.domain.CumulativeTrend
import dev.subpulse.app.domain.DayCash
import dev.subpulse.app.domain.InsightItem
import dev.subpulse.app.domain.LayoutEngines
import dev.subpulse.app.domain.LedgerEventItem
import dev.subpulse.app.domain.MrrMovement
import dev.subpulse.app.domain.PrepaidValueSummary
import dev.subpulse.app.domain.SpendPiece
import dev.subpulse.app.domain.StopLossItem
import dev.subpulse.app.domain.TenureSummary
import dev.subpulse.app.domain.TopUpItem
import dev.subpulse.app.domain.YearOutlookData
import dev.subpulse.app.ui.components.CircleActionButton
import dev.subpulse.app.ui.components.CompactSegmentedToggle
import dev.subpulse.app.ui.components.EmptyStateCard
import dev.subpulse.app.ui.components.MethodMarkIcon
import dev.subpulse.app.ui.components.MetricTile
import dev.subpulse.app.ui.components.OptionPickerSheet
import dev.subpulse.app.ui.components.PickerOption
import dev.subpulse.app.ui.components.PickerPill
import dev.subpulse.app.ui.components.SegmentedControl
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubAvatar
import dev.subpulse.app.ui.components.SubPulseCard
import dev.subpulse.app.ui.components.SubPulseTopBar
import dev.subpulse.app.ui.components.SegmentedControl
import dev.subpulse.app.ui.theme.CategoryPalette
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.ui.theme.categoryColor
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private data class TreemapGroup(
    val name: String,
    val total: Double,
    val color: Color,
    val items: List<Pair<SubscriptionDto, Double>>,
)

@Composable
fun ReportScreen(
    subs: List<SubscriptionDto>,
    methods: List<PaymentMethodDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    fxHistory: FxHistoryMap = emptyMap(),
    hideAmounts: Boolean,
    onToggleHideAmounts: () -> Unit = {},
    onOpenDrawer: () -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
    onOpenWallet: () -> Unit = {},
    onJumpToCalendar: (YearMonth) -> Unit = {},
) {
    val sp = LocalSubPulseColors.current
    val today = remember(settings.timezone) { BillingEngine.todayIn(settings.timezone) }
    val base = settings.baseCurrency
    val curYear = today.year
    val firstYear = remember(subs, today) { BillingEngine.earliestLedgerDate(subs, today).year.coerceAtMost(curYear) }
    val availableScopes = remember(firstYear, curYear) {
        listOf("all") + ((curYear + 1) downTo firstYear).map { it.toString() }
    }

    var scope by rememberSaveable { mutableStateOf(curYear.toString()) } // "all" | "YYYY"
    var showReceipt by rememberSaveable { mutableStateOf(false) }
    var showScopePicker by remember { mutableStateOf(false) }
    var compTab by remember { mutableStateOf("category") } // "category" | "method" | "currency" | "cycle"
    var waterfallYm by remember(today) { mutableStateOf(YearMonth.from(today)) }
    var topUpMonths by remember { mutableIntStateOf(6) }

    val isAll = scope == "all"
    val selectedYear = scope.toIntOrNull() ?: curYear
    val methodMap = remember(methods) { methods.associateBy { it.id } }

    val yearOutlook = remember(subs, base, fx, fxHistory, selectedYear, today, isAll) {
        if (!isAll) BillingEngine.yearOutlook(subs, base, fx, selectedYear, today, fxHistory) else null
    }
    val allOutlook = remember(subs, base, fx, fxHistory, today, isAll) {
        if (isAll) BillingEngine.allOutlook(subs, base, fx, today, fxHistory) else null
    }
    val pieces = remember(subs, base, fx, fxHistory, selectedYear, today, isAll, allOutlook) {
        if (isAll) allOutlook?.pieces.orEmpty()
        else BillingEngine.spendPiecesBetween(
            subs,
            LocalDate.of(selectedYear, 1, 1),
            LocalDate.of(selectedYear, 12, 31),
            base,
            fx,
            today,
            fxHistory,
        )
    }
    val prevPieces = remember(subs, base, fx, fxHistory, selectedYear, today, isAll) {
        if (isAll) emptyList()
        else BillingEngine.spendPiecesBetween(
            subs,
            LocalDate.of(selectedYear - 1, 1, 1),
            LocalDate.of(selectedYear - 1, 12, 31),
            base,
            fx,
            today,
            fxHistory,
        )
    }

    val treemapGroups = remember(pieces, compTab, methodMap) {
        buildTreemapGroups(pieces, compTab, methodMap)
    }
    val compTotal = treemapGroups.sumOf { it.total }.coerceAtLeast(0.01)

    val cashAccrual = remember(subs, base, fx, fxHistory, today) {
        BillingEngine.cashVsAccrual(subs, base, fx, today, back = 8, fwd = 3, fxHistory = fxHistory)
    }
    val prepaid = remember(subs, base, fx, fxHistory, today) {
        BillingEngine.prepaidValue(subs, base, fx, today, fxHistory)
    }
    val next90Total = remember(subs, base, fx, fxHistory, today) {
        BillingEngine.chargesBetween(subs, today.plusDays(1), today.plusDays(90), today)
            .filter { it.kind != "refund" && it.amount > 0 }
            .sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) * BillingEngine.myShareFactor(it.sub, it.date) }
    }

    val dailyData = remember(subs, base, fx, fxHistory, selectedYear, today, isAll) {
        if (!isAll) BillingEngine.yearDays(subs, base, fx, selectedYear, today, fxHistory) else emptyList()
    }

    val waterfallEnd = remember(waterfallYm, today) {
        if (waterfallYm == YearMonth.from(today)) today else waterfallYm.atEndOfMonth()
    }
    val movement = remember(subs, base, fx, fxHistory, waterfallEnd, today) {
        BillingEngine.monthMovement(subs, waterfallEnd, historical = waterfallEnd.isBefore(today), baseCurrency = base, fx = fx, fxHistory = fxHistory)
    }

    val insights = remember(subs, methods, settings, fx, fxHistory, today) {
        BillingEngine.computeInsights(subs, methods, settings, fx, today, fxHistory)
    }
    val tenure = remember(subs, today, isAll) {
        if (isAll) BillingEngine.subscriptionTenure(subs, today) else null
    }
    val stops = remember(subs, base, fx, fxHistory, selectedYear, today, isAll) {
        if (isAll) BillingEngine.stopHistory(subs, base, fx, today, fxHistory)
        else BillingEngine.stopHistory(subs, base, fx, today, fxHistory, LocalDate.of(selectedYear, 1, 1), LocalDate.of(selectedYear, 12, 31))
    }
    val topUps = remember(methods, subs, fx, today, topUpMonths, fxHistory) {
        BillingEngine.topUpPlan(methods, subs, fx, today, topUpMonths, fxHistory)
    }
    val changelog = remember(subs, base, fx, fxHistory, today, selectedYear, isAll) {
        val all = BillingEngine.ledgerEvents(subs, base, fx, today, fxHistory)
        if (isAll) all else all.filter { it.date.year == selectedYear }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sp.bg),
    ) {
        SubPulseTopBar(
            title = "报告",
            subtitle = when {
                showReceipt -> "个人订阅账单"
                isAll -> "全部历史账目分析"
                else -> "${selectedYear} 年度账目分析"
            },
            onOpenDrawer = onOpenDrawer,
            actions = {
                if (!isAll) {
                    CircleActionButton(
                        enabled = selectedYear > firstYear,
                        onClick = { scope = (selectedYear - 1).toString() },
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一年", tint = if (selectedYear > firstYear) sp.label else sp.label3, modifier = Modifier.size(20.dp))
                    }
                }
                PickerPill(
                    text = if (isAll) "全部" else "${selectedYear}年",
                    onClick = { showScopePicker = true },
                )
                if (!isAll) {
                    CircleActionButton(
                        enabled = selectedYear <= curYear,
                        onClick = { scope = (selectedYear + 1).toString() },
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "下一年", tint = if (selectedYear <= curYear) sp.label else sp.label3, modifier = Modifier.size(20.dp))
                    }
                }
                if (showReceipt) {
                    CircleActionButton(onClick = onToggleHideAmounts) {
                        Icon(
                            if (hideAmounts) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (hideAmounts) "显示金额" else "隐藏金额",
                            tint = sp.label,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            },
        )

        if (subs.isNotEmpty()) {
            SegmentedControl(
                options = listOf(false to "图表", true to "账单"),
                selected = showReceipt,
                onSelect = { showReceipt = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        if (subs.isEmpty()) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateCard(
                    icon = Icons.Rounded.BarChart,
                    title = "暂无可分析的数据",
                    body = "添加或同步订阅后，这里将展示年度/全部趋势、「钱花在哪」、现金权责、每日热力、资金流向与账本体检。",
                )
            }
        } else if (showReceipt) {
            ReceiptView(subs, settings, fx, fxHistory, today, scope, hideAmounts, onToggleMask = onToggleHideAmounts, onOpenDetail = onOpenDetail)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Hero Card with Cumulative Area Trend Chart
                item {
                    if (isAll && allOutlook != null) {
                        AllHeroCard(
                            outlook = allOutlook,
                            today = today,
                            base = base,
                            signedAmounts = settings.signedAmounts,
                            hideAmounts = hideAmounts,
                            onSelectYear = { y -> scope = y },
                        )
                    } else if (yearOutlook != null) {
                        YearHeroCard(
                            outlook = yearOutlook,
                            today = today,
                            base = base,
                            signedAmounts = settings.signedAmounts,
                            gainColor = settings.gainColor,
                            hideAmounts = hideAmounts,
                        )
                    }
                }

                // 2. Year Drivers (Change Attribution vs Last Year)
                if (!isAll && yearOutlook != null && yearOutlook.drivers.isNotEmpty()) {
                    item {
                        YearDriversCard(
                            outlook = yearOutlook,
                            base = base,
                            signedAmounts = settings.signedAmounts,
                            gainColor = settings.gainColor,
                            hideAmounts = hideAmounts,
                            onOpenDetail = onOpenDetail,
                        )
                    }
                }

                // 3. "钱花在哪" 2-Level Squarified Treemap (exact Web parity!)
                item {
                    WhereMoneyWentTreemapCard(
                        groups = treemapGroups,
                        total = compTotal,
                        compTab = compTab,
                        onSelectTab = { compTab = it },
                        base = base,
                        signedAmounts = settings.signedAmounts,
                        hideAmounts = hideAmounts,
                        onOpenDetail = onOpenDetail,
                    )
                }

                // 4. Cash vs Accrual + Prepaid Value & Next 90d
                item {
                    CashVsAccrualCard(
                        rows = cashAccrual,
                        prepaid = prepaid,
                        next90Total = next90Total,
                        base = base,
                        signedAmounts = settings.signedAmounts,
                        hideAmounts = hideAmounts,
                        onJumpToCalendar = onJumpToCalendar,
                        onOpenDetail = onOpenDetail,
                    )
                }

                // 5. Daily Spend Heatmap (Year mode)
                if (!isAll && dailyData.isNotEmpty()) {
                    item {
                        DailyHeatmapCard(
                            year = selectedYear,
                            days = dailyData,
                            base = base,
                            signedAmounts = settings.signedAmounts,
                            hideAmounts = hideAmounts,
                            onOpenDetail = onOpenDetail,
                        )
                    }
                }

                // 6. 3-Layer Sankey Flow Diagram (Method → Category → Subscription)
                if (pieces.isNotEmpty()) {
                    item {
                        SankeyFlowCard(
                            pieces = pieces,
                            methodMap = methodMap,
                            base = base,
                            signedAmounts = settings.signedAmounts,
                            hideAmounts = hideAmounts,
                            onOpenDetail = onOpenDetail,
                        )
                    }
                }

                // 7. Spend Structure Radar Chart (Current vs Previous)
                if (pieces.map { it.sub.category }.distinct().size >= 3) {
                    item {
                        RadarProfileCard(
                            currentPieces = pieces,
                            prevPieces = prevPieces,
                            scopeLabel = if (isAll) "全部" else "${selectedYear}年",
                            prevLabel = "${selectedYear - 1}年",
                            base = base,
                            signedAmounts = settings.signedAmounts,
                            hideAmounts = hideAmounts,
                        )
                    }
                }

                // 8. Region Distribution (when >= 2 regions recorded)
                val regionRows = pieces.groupBy { it.region.ifBlank { "" } }
                    .mapValues { (_, list) -> list.sumOf { it.amount } }
                    .entries
                    .filter { it.value > 0.005 }
                    .sortedByDescending { it.value }
                if (regionRows.count { it.key.isNotBlank() } >= 2) {
                    item {
                        RegionDistributionCard(
                            regions = regionRows.map { it.key to it.value },
                            base = base,
                            signedAmounts = settings.signedAmounts,
                            hideAmounts = hideAmounts,
                        )
                    }
                }

                // 9. Monthly MRR Waterfall
                item {
                    MrrWaterfallCard(
                        ym = waterfallYm,
                        today = today,
                        movement = movement,
                        base = base,
                        signedAmounts = settings.signedAmounts,
                        gainColor = settings.gainColor,
                        hideAmounts = hideAmounts,
                        onPrevMonth = { waterfallYm = waterfallYm.minusMonths(1) },
                        onNextMonth = {
                            if (waterfallYm.isBefore(YearMonth.from(today))) waterfallYm = waterfallYm.plusMonths(1)
                        },
                        onOpenDetail = onOpenDetail,
                    )
                }

                // 10. All-Time Tenure Card
                if (isAll && tenure != null) {
                    item {
                        TenureCard(
                            tenure = tenure,
                            onOpenDetail = onOpenDetail,
                        )
                    }
                }

                // 11. Full Checkup Card ("账本体检")
                if (insights.isNotEmpty()) {
                    item {
                        CheckupCard(
                            insights = insights,
                            onOpenDetail = onOpenDetail,
                            onOpenWallet = onOpenWallet,
                        )
                    }
                }

                // 12. Stops & Unused Value Losses
                if (stops.isNotEmpty()) {
                    item {
                        StopsCard(
                            stops = stops,
                            base = base,
                            signedAmounts = settings.signedAmounts,
                            hideAmounts = hideAmounts,
                            onOpenDetail = onOpenDetail,
                        )
                    }
                }

                // 13. Top-Up Plan (Balance/Giftcard accounts)
                if (topUps.isNotEmpty()) {
                    item {
                        TopUpsCard(
                            items = topUps,
                            months = topUpMonths,
                            hideAmounts = hideAmounts,
                            onSelectMonths = { topUpMonths = it },
                            onOpenWallet = onOpenWallet,
                        )
                    }
                }

                // 14. Ledger Changelog ("变更日志")
                if (changelog.isNotEmpty()) {
                    item {
                        ChangelogCard(
                            events = changelog,
                            base = base,
                            signedAmounts = settings.signedAmounts,
                            hideAmounts = hideAmounts,
                            onOpenDetail = onOpenDetail,
                        )
                    }
                }
            }
        }
    }

    if (showScopePicker) {
        OptionPickerSheet(
            title = "选择报告周期",
            options = availableScopes.map { s ->
                PickerOption(
                    value = s,
                    label = if (s == "all") "全部（历史汇总）" else "${s} 年",
                    subtitle = when (s) {
                        "all" -> "自首笔订阅以来的完整账目与时长"
                        curYear.toString() -> "今年（已支付 + 剩余预计）"
                        (curYear + 1).toString() -> "明年预计"
                        else -> null
                    },
                )
            },
            selected = scope,
            onSelect = { scope = it },
            onDismiss = { showScopePicker = false },
        )
    }
}

private fun buildTreemapGroups(
    pieces: List<SpendPiece>,
    compTab: String,
    methodMap: Map<String, PaymentMethodDto>,
): List<TreemapGroup> {
    return pieces.groupBy { p ->
        when (compTab) {
            "method" -> p.methodId.takeIf { it.isNotBlank() }?.let { methodMap[it]?.name } ?: "未指定方式"
            "currency" -> p.currency.uppercase()
            "cycle" -> when {
                p.sub.cycle.unit == "day" -> "按天保活"
                p.sub.cycle.unit == "year" && p.sub.cycle.every >= 2 -> "多年付"
                p.sub.cycle.unit == "year" -> "年付"
                p.sub.cycle.unit == "month" && p.sub.cycle.every >= 3 -> "季 / 半年付"
                p.sub.cycle.unit == "lifetime" -> "买断"
                else -> "月 / 周付"
            }
            else -> p.sub.category
        }
    }.entries.mapIndexed { idx, (groupName, list) ->
        val mergedSubs = list.groupBy { it.sub.id }
            .values
            .map { subPieces -> subPieces.first().sub to subPieces.sumOf { it.amount } }
            .filter { it.second > 0.005 }
            .sortedByDescending { it.second }
        val total = mergedSubs.sumOf { it.second }
        val col = if (compTab == "category") categoryColor(groupName) else CategoryPalette[idx % CategoryPalette.size]
        TreemapGroup(groupName, total, col, mergedSubs)
    }.filter { it.total > 0.005 }
        .sortedByDescending { it.total }
}

@Composable
private fun YearHeroCard(
    outlook: YearOutlookData,
    today: LocalDate,
    base: String,
    signedAmounts: Boolean,
    gainColor: String,
    hideAmounts: Boolean,
) {
    val sp = LocalSubPulseColors.current
    val daysInYear = if (LocalDate.of(outlook.year, 1, 1).isLeapYear) 366 else 365
    val perDay = outlook.total / daysInYear.toDouble()
    val peakMonth = outlook.months.maxByOrNull { it.total }

    SubPulseCard {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${outlook.year} 年净支出", style = MaterialTheme.typography.labelLarge, color = sp.label2)
                if (!hideAmounts && outlook.samePeriodDelta != null && abs(outlook.samePeriodDelta) > 0.05) {
                    val up = outlook.samePeriodDelta > 0
                    val col = if ((up && gainColor == "red") || (!up && gainColor != "red")) sp.gain else sp.loss
                    Text(
                        text = (if (up) "↑ " else "↓ ") + BillingEngine.formatCompactMoney(abs(outlook.samePeriodDelta), base) +
                            (outlook.samePeriodPct?.let { " (${(abs(it) * 100).roundToInt()}%)" } ?: "") + " 同期",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = col,
                    )
                }
            }

            Text(
                text = BillingEngine.formatSignedExpense(outlook.total, base, signedAmounts, hideAmounts),
                style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = sp.label,
            )

            // Cumulative Area Trend Chart (solid to today + dashed forecast)
            CumulativeAreaChart(
                trend = outlook.trend,
                labels = listOf("1月", "4月", "7月", "10月", "12月"),
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("已支付", BillingEngine.formatSignedCompactExpense(outlook.paid, base, signedAmounts, hideAmounts), modifier = Modifier.weight(1f))
                MetricTile("预计待付", BillingEngine.formatSignedCompactExpense(outlook.pending, base, signedAmounts, hideAmounts), modifier = Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("日均", BillingEngine.formatSignedCompactExpense(perDay, base, signedAmounts, hideAmounts), modifier = Modifier.weight(1f))
                MetricTile(
                    "峰值月",
                    peakMonth?.let { "${it.month.substring(5, 7).toInt()}月" } ?: "—",
                    peakMonth?.let { BillingEngine.formatSignedCompactExpense(it.total, base, signedAmounts, hideAmounts) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (outlook.year == today.year && outlook.nextYearTotal > 0.01) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(sp.card2)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${outlook.year + 1} 年按现计划预计", style = MaterialTheme.typography.labelSmall, color = sp.label2)
                    Text(
                        BillingEngine.formatSignedExpense(outlook.nextYearTotal, base, signedAmounts, hideAmounts),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = sp.label,
                    )
                }
            }
        }
    }
}

@Composable
private fun AllHeroCard(
    outlook: AllOutlookData,
    today: LocalDate,
    base: String,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onSelectYear: (String) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val totalDays = java.time.temporal.ChronoUnit.DAYS.between(outlook.since, today).coerceAtLeast(1)
    val perDay = outlook.total / totalDays.toDouble()
    val trend = remember(outlook.months, today) { BillingEngine.cumulativeTrend(outlook.months, today) }
    val peakYear = outlook.years.maxByOrNull { it.second }

    SubPulseCard {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("全部累计净支出", style = MaterialTheme.typography.labelLarge, color = sp.label2)
                Text("自 ${BillingEngine.formatDate(outlook.since)} 起", style = MaterialTheme.typography.labelSmall, color = sp.label3)
            }
            Text(
                text = BillingEngine.formatSignedExpense(outlook.total, base, signedAmounts, hideAmounts),
                style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = sp.label,
            )

            CumulativeAreaChart(
                trend = trend,
                labels = listOf(outlook.months.firstOrNull()?.month.orEmpty(), outlook.months.lastOrNull()?.month.orEmpty()),
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("日均", BillingEngine.formatSignedCompactExpense(perDay, base, signedAmounts, hideAmounts), "${totalDays} 天", modifier = Modifier.weight(1f))
                MetricTile(
                    "峰值年",
                    peakYear?.first?.let { "${it}年" } ?: "—",
                    peakYear?.let { BillingEngine.formatSignedCompactExpense(it.second, base, signedAmounts, hideAmounts) },
                    modifier = Modifier.weight(1f),
                )
                MetricTile("涉及订阅", "${outlook.bySub.size} 项", modifier = Modifier.weight(1f))
            }

            if (outlook.years.size >= 2) {
                val maxY = (outlook.years.maxOfOrNull { it.second } ?: 1.0).coerceAtLeast(1.0)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("历年支出（点击进入该年）", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                    outlook.years.forEach { (y, sum) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectYear(y) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("${y}年", style = MaterialTheme.typography.labelMedium, color = sp.label, modifier = Modifier.width(44.dp))
                            LinearProgressIndicator(
                                progress = { (sum / maxY).toFloat().coerceIn(0f, 1f) },
                                color = sp.accent,
                                trackColor = sp.card2,
                                modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(999.dp)),
                            )
                            Text(
                                BillingEngine.formatSignedCompactExpense(sum, base, signedAmounts, hideAmounts),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = sp.label2,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CumulativeAreaChart(
    trend: CumulativeTrend,
    labels: List<String>,
) {
    val sp = LocalSubPulseColors.current
    val values = trend.values
    if (values.size < 2) return

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(modifier = Modifier.fillMaxWidth().height(86.dp)) {
            val maxV = (values.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
            val w = size.width
            val h = size.height
            val stepX = w / (values.size - 1).coerceAtLeast(1)
            fun pt(idx: Float, v: Double): Offset =
                Offset(idx * stepX, h - 6f - (v / maxV).toFloat().coerceIn(0f, 1f) * (h - 14f))

            val nowAt = trend.nowAt
            val nowVal = trend.nowValue
            val splitIdx = when {
                nowAt == null -> values.lastIndex.toFloat()
                nowAt < 0f -> -1f
                else -> nowAt.coerceIn(0f, values.lastIndex.toFloat())
            }

            if (splitIdx >= 0f) {
                val solidLast = splitIdx.toInt().coerceIn(0, values.lastIndex)
                val endPt = if (nowAt != null && nowVal != null) pt(splitIdx, nowVal) else pt(solidLast.toFloat(), values[solidLast])
                val solidPath = Path().apply {
                    val p0 = pt(0f, values[0])
                    moveTo(p0.x, p0.y)
                    for (i in 1..solidLast) {
                        val p = pt(i.toFloat(), values[i])
                        lineTo(p.x, p.y)
                    }
                    if (splitIdx > solidLast) lineTo(endPt.x, endPt.y)
                }
                val fillPath = Path().apply {
                    addPath(solidPath)
                    lineTo(endPt.x, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(sp.accent.copy(alpha = 0.28f), Color.Transparent)),
                )
                drawPath(
                    path = solidPath,
                    color = sp.accent,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
                if (nowAt != null && nowVal != null) {
                    drawCircle(color = sp.accent, radius = 4.dp.toPx(), center = endPt)
                    drawCircle(color = sp.card, radius = 2.dp.toPx(), center = endPt)
                }
            }

            // Forecast dashed line after splitIdx
            if (nowAt != null && splitIdx < values.lastIndex) {
                val dashPath = Path().apply {
                    if (splitIdx < 0f) {
                        val p0 = pt(0f, values[0])
                        moveTo(p0.x, p0.y)
                        for (i in 1..values.lastIndex) {
                            val p = pt(i.toFloat(), values[i])
                            lineTo(p.x, p.y)
                        }
                    } else {
                        val startPt = pt(splitIdx, nowVal ?: values[splitIdx.toInt()])
                        moveTo(startPt.x, startPt.y)
                        for (i in (splitIdx.toInt() + 1)..values.lastIndex) {
                            val p = pt(i.toFloat(), values[i])
                            lineTo(p.x, p.y)
                        }
                    }
                }
                drawPath(
                    path = dashPath,
                    color = sp.label3,
                    style = Stroke(width = 1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { lbl ->
                Text(lbl, style = MaterialTheme.typography.labelSmall, color = sp.label3)
            }
        }
    }
}

@Composable
private fun YearDriversCard(
    outlook: YearOutlookData,
    base: String,
    signedAmounts: Boolean,
    gainColor: String,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("同比变动归因", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                Text("vs ${outlook.year - 1} 同期", style = MaterialTheme.typography.labelSmall, color = sp.label3)
            }
            outlook.drivers.take(6).forEach { d ->
                val (tag, col, bg) = when (d.kind) {
                    "added" -> Triple("新增", sp.accent, sp.accentSoft)
                    "stopped" -> Triple("已停", sp.gain, sp.gainSoft)
                    "up" -> Triple("增加", if (gainColor == "red") sp.gain else sp.loss, if (gainColor == "red") sp.gainSoft else sp.lossSoft)
                    else -> Triple("减少", if (gainColor == "red") sp.loss else sp.gain, if (gainColor == "red") sp.lossSoft else sp.gainSoft)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenDetail(d.sub) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SubAvatar(sub = d.sub, size = 28.dp, whiteTile = true)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(d.sub.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = sp.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            StatusPill(tag, col, bg)
                        }
                        Text(
                            "${BillingEngine.formatCompactMoney(d.previous, base, hideAmounts)} → ${BillingEngine.formatCompactMoney(d.current, base, hideAmounts)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = sp.label3,
                        )
                    }
                    Text(
                        text = if (hideAmounts) "****" else (if (d.delta >= 0) "+" else "−") + BillingEngine.formatCompactMoney(abs(d.delta), base),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = col,
                    )
                }
            }
        }
    }
}

/**
 * 2-Level Squarified Treemap ("钱花在哪") matching Web Image 4.
 */
@Composable
private fun WhereMoneyWentTreemapCard(
    groups: List<TreemapGroup>,
    total: Double,
    compTab: String,
    onSelectTab: (String) -> Unit,
    base: String,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current

    SubPulseCard(cornerRadius = 20.dp) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("钱花在哪", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
            SegmentedControl(
                options = listOf("category" to "分类", "method" to "支付", "currency" to "币种", "cycle" to "周期"),
                selected = compTab,
                onSelect = onSelectTab,
            )

            if (groups.isEmpty()) {
                Text("该周期暂无支出数据。", style = MaterialTheme.typography.bodySmall, color = sp.label3)
            } else {
                val mapHeight = 320.dp
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(mapHeight)
                        .clip(RoundedCornerShape(14.dp))
                        .background(sp.statementBg),
                ) {
                    val wPx = maxWidth.value
                    val hPx = mapHeight.value
                    val groupRects = remember(groups, wPx, hPx) {
                        LayoutEngines.squarify(groups.map { it.total }, 0f, 0f, wPx, hPx)
                    }

                    groupRects.forEach { gr ->
                        val group = groups[gr.index]
                        val pct = ((group.total / total) * 100.0).roundToInt().coerceIn(1, 100)
                        val showHeader = gr.h >= 44f && gr.w >= 68f
                        val headerH = if (showHeader) 22f else 0f
                        val subAreaH = (gr.h - headerH).coerceAtLeast(1f)
                        val subRects = LayoutEngines.squarify(group.items.map { it.second }, 0f, 0f, gr.w, subAreaH)

                        Box(
                            modifier = Modifier
                                .offset(x = gr.x.dp, y = gr.y.dp)
                                .size(width = gr.w.dp, height = gr.h.dp)
                                .padding(1.5.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(group.color),
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (showHeader) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(headerH.dp)
                                            .background(Color.Black.copy(alpha = 0.22f))
                                            .padding(horizontal = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = group.name,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (gr.w >= 112f) {
                                            Text(
                                                text = "$pct%  ${BillingEngine.formatSignedExpense(group.total, base, signedAmounts, hideAmounts)}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFeatureSettings = "tnum"),
                                                color = Color.White.copy(alpha = 0.88f),
                                                maxLines = 1,
                                            )
                                        } else {
                                            Text(
                                                text = "$pct%",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = Color.White.copy(alpha = 0.85f),
                                            )
                                        }
                                    }
                                }

                                Box(modifier = Modifier.fillMaxSize()) {
                                    subRects.forEach { sr ->
                                        val (sub, subVal) = group.items[sr.index]
                                        val minSide = minOf(sr.w, sr.h)
                                        val showName = sr.w >= 64f && sr.h >= 62f
                                        val showAmt = sr.w >= 58f && sr.h >= 80f
                                        val iconSize = (minSide * if (showName) 0.36f else 0.56f).coerceIn(18f, 44f).dp

                                        Box(
                                            modifier = Modifier
                                                .offset(x = sr.x.dp, y = sr.y.dp)
                                                .size(width = sr.w.dp, height = sr.h.dp)
                                                .border(0.6.dp, Color.Black.copy(alpha = 0.22f))
                                                .clickable { onOpenDetail(sub) }
                                                .padding(4.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                            ) {
                                                if (minSide >= 22f) {
                                                    SubAvatar(sub = sub, size = iconSize, whiteTile = true)
                                                }
                                                if (showName) {
                                                    Spacer(Modifier.height(3.dp))
                                                    Text(
                                                        text = sub.name,
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = Color.White,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textAlign = TextAlign.Center,
                                                    )
                                                }
                                                if (showAmt) {
                                                    Text(
                                                        text = BillingEngine.formatSignedExpense(subVal, base, signedAmounts, hideAmounts),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFeatureSettings = "tnum"),
                                                        color = Color.White.copy(alpha = 0.85f),
                                                        maxLines = 1,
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
            }
        }
    }
}

/**
 * Cash vs Accrual Card ("现金 vs 权责") with bar cash + accrual line overlay + Prepaid Value + Next 90d.
 */
@Composable
private fun CashVsAccrualCard(
    rows: List<CashAccrualRow>,
    prepaid: PrepaidValueSummary,
    next90Total: Double,
    base: String,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onJumpToCalendar: (YearMonth) -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    var showPrepaidList by remember { mutableStateOf(false) }
    val maxVal = (rows.maxOfOrNull { maxOf(it.cash, it.accrual) } ?: 1.0).coerceAtLeast(1.0)

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("现金 vs 权责", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                    Text("柱体为当月现金流，橙线为按服务期平摊的真实月成本", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                }
            }

            if (rows.isNotEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(126.dp)) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(bottom = 20.dp)) {
                        val n = rows.size
                        val slotW = size.width / n.coerceAtLeast(1)
                        val barW = (slotW * 0.52f).coerceIn(8.dp.toPx(), 18.dp.toPx())
                        val h = size.height

                        // Cash bars
                        rows.forEachIndexed { i, r ->
                            val cx = slotW * i + slotW / 2f
                            val barH = (r.cash.coerceAtLeast(0.0) / maxVal).toFloat() * (h - 6f)
                            if (barH > 1f) {
                                val top = h - barH
                                if (r.projected) {
                                    drawRoundRect(
                                        color = sp.card2,
                                        topLeft = Offset(cx - barW / 2f, top),
                                        size = Size(barW, barH),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                    )
                                    drawRoundRect(
                                        color = sp.border,
                                        topLeft = Offset(cx - barW / 2f, top),
                                        size = Size(barW, barH),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                        style = Stroke(width = 1.dp.toPx()),
                                    )
                                } else {
                                    drawRoundRect(
                                        color = sp.accent.copy(alpha = 0.72f),
                                        topLeft = Offset(cx - barW / 2f, top),
                                        size = Size(barW, barH),
                                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                    )
                                }
                            }
                        }

                        // Accrual line overlay
                        val linePath = Path()
                        rows.forEachIndexed { i, r ->
                            val cx = slotW * i + slotW / 2f
                            val y = h - (r.accrual.coerceAtLeast(0.0) / maxVal).toFloat() * (h - 6f)
                            if (i == 0) linePath.moveTo(cx, y) else linePath.lineTo(cx, y)
                        }
                        drawPath(
                            path = linePath,
                            color = sp.orange,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }

                    // Tap columns & month labels
                    Row(modifier = Modifier.fillMaxSize()) {
                        rows.forEach { r ->
                            val ym = runCatching { YearMonth.parse(r.month) }.getOrNull()
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clickable { ym?.let(onJumpToCalendar) },
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Text(
                                    text = "${r.month.substring(5, 7).toInt()}月",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    color = if (r.projected) sp.label3 else sp.label2,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile(
                    label = "预付余值（未用完）",
                    value = BillingEngine.formatMoney(prepaid.total, base, hideAmounts),
                    sub = if (prepaid.items.isNotEmpty()) "${prepaid.items.size} 项 · 点此展开" else null,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = prepaid.items.isNotEmpty()) { showPrepaidList = !showPrepaidList },
                )
                MetricTile(
                    label = "未来 90 天待付",
                    value = BillingEngine.formatSignedCompactExpense(next90Total, base, signedAmounts, hideAmounts),
                    modifier = Modifier.weight(1f),
                )
            }

            if (showPrepaidList && prepaid.items.isNotEmpty()) {
                HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    prepaid.items.take(6).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenDetail(item.sub) }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SubAvatar(sub = item.sub, size = 24.dp, whiteTile = true)
                            Text(item.sub.name, style = MaterialTheme.typography.bodySmall, color = sp.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("至 ${BillingEngine.formatDate(item.until)}", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                            Text(
                                BillingEngine.formatMoney(item.value, base, hideAmounts),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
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

/**
 * GitHub-style 52-week scrollable Daily Spend Heatmap ("每日支出") with flat / bars toggle.
 */
@Composable
private fun DailyHeatmapCard(
    year: Int,
    days: List<DayCash>,
    base: String,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    var viewMode by remember { mutableStateOf("flat") } // "flat" | "bars"
    var selectedDay by remember(days) { mutableStateOf<DayCash?>(null) }

    val maxAmt = remember(days) { (days.maxOfOrNull { it.total } ?: 1.0).coerceAtLeast(1.0) }
    val activeDayCount = remember(days) { days.count { it.total > 0.005 } }
    val firstDow = remember(days) { (days.firstOrNull()?.date?.dayOfWeek?.value ?: 1) - 1 } // Mon=0..Sun=6
    val padded = remember(days, firstDow) { List<DayCash?>(firstDow) { null } + days }
    val weeks = remember(padded) { padded.chunked(7) }

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("每日支出", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                    Text("${year} 年有扣款共 $activeDayCount 天", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                }
                CompactSegmentedToggle(
                    options = listOf("flat" to "平面", "bars" to "柱状"),
                    selected = viewMode,
                    onSelect = { viewMode = it },
                )
            }

            if (viewMode == "flat") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    weeks.forEach { week ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (r in 0 until 7) {
                                val cell = week.getOrNull(r)
                                val heat = if (cell != null) BillingEngine.heatLevel(cell.total, maxAmt) else 0
                                val isSel = cell != null && selectedDay?.date == cell.date
                                val color = when {
                                    cell == null -> Color.Transparent
                                    heat >= 4 -> sp.accent
                                    heat == 3 -> sp.accent.copy(alpha = 0.72f)
                                    heat == 2 -> sp.accent.copy(alpha = 0.45f)
                                    heat == 1 -> sp.accent.copy(alpha = 0.24f)
                                    else -> sp.card2
                                }
                                Box(
                                    modifier = Modifier
                                        .size(11.dp)
                                        .clip(RoundedCornerShape(2.5.dp))
                                        .background(color)
                                        .then(if (isSel) Modifier.border(1.dp, sp.label, RoundedCornerShape(2.5.dp)) else Modifier)
                                        .then(if (cell != null && cell.total > 0.005) Modifier.clickable { selectedDay = cell } else Modifier),
                                )
                            }
                        }
                    }
                }
            } else {
                // Weekly spend bar chart
                val weekSums = remember(weeks) { weeks.map { w -> w.filterNotNull().sumOf { it.total } } }
                val maxW = (weekSums.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
                Canvas(modifier = Modifier.fillMaxWidth().height(74.dp)) {
                    val step = size.width / weekSums.size.coerceAtLeast(1)
                    val bw = (step * 0.7f).coerceAtLeast(2f)
                    weekSums.forEachIndexed { idx, v ->
                        val bh = (v / maxW).toFloat() * (size.height - 4f)
                        if (bh > 1f) {
                            drawRoundRect(
                                color = sp.accent.copy(alpha = 0.85f),
                                topLeft = Offset(idx * step, size.height - bh),
                                size = Size(bw, bh),
                                cornerRadius = CornerRadius(2f, 2f),
                            )
                        }
                    }
                }
            }

            selectedDay?.let { d ->
                Surface(shape = RoundedCornerShape(10.dp), color = sp.card2, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(BillingEngine.formatDate(d.date), style = MaterialTheme.typography.labelMedium, color = sp.label)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                            d.subs.take(4).forEach { s ->
                                Box(modifier = Modifier.clickable { onOpenDetail(s) }) {
                                    SubAvatar(sub = s, size = 20.dp, whiteTile = true)
                                }
                            }
                        }
                        Text(
                            BillingEngine.formatSignedExpense(d.total, base, signedAmounts, hideAmounts),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = sp.label,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Mobile-first Cash Flow Breakdown ("资金流向"): Payment Method → Category → Subscriptions.
 * Replaces tangled narrow-screen Sankey ribbons with a clear proportion bar, method filter chips,
 * and structured flow cards linking each payment method to its categories and subscriptions.
 */
@Composable
private fun SankeyFlowCard(
    pieces: List<SpendPiece>,
    methodMap: Map<String, PaymentMethodDto>,
    base: String,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    var showPct by remember { mutableStateOf(false) }
    var selectedMethodKey by remember(pieces) { mutableStateOf<String?>(null) }

    val total = pieces.sumOf { it.amount }.coerceAtLeast(0.01)

    val methodGroups = remember(pieces, methodMap) {
        pieces
            .groupBy { p -> p.methodId.takeIf { it.isNotBlank() } ?: "" }
            .entries
            .map { (mid, list) ->
                val dto = mid.takeIf { it.isNotEmpty() }?.let { methodMap[it] }
                val label = dto?.name ?: "未指定支付方式"
                val sum = list.sumOf { it.amount }
                val byCat = list
                    .groupBy { it.sub.category }
                    .entries
                    .map { (cat, catPieces) ->
                        val catSum = catPieces.sumOf { it.amount }
                        val bySub = catPieces
                            .groupBy { it.sub }
                            .entries
                            .map { (sub, subPieces) -> sub to subPieces.sumOf { it.amount } }
                            .sortedByDescending { it.second }
                        Triple(cat, catSum, bySub)
                    }
                    .sortedByDescending { it.second }
                Triple(mid to (dto to label), sum, byCat)
            }
            .sortedByDescending { it.second }
    }

    val visibleMethods = remember(methodGroups, selectedMethodKey) {
        if (selectedMethodKey == null) methodGroups
        else methodGroups.filter { it.first.first == selectedMethodKey }
    }

    fun fmtVal(amt: Double, signed: Boolean = signedAmounts): String =
        if (showPct) "${((amt / total) * 100.0).roundToInt()}%"
        else BillingEngine.formatSignedCompactExpense(amt, base, signed, hideAmounts)

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("资金流向", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                    Text("支付方式 → 分类 → 订阅", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                }
                CompactSegmentedToggle(
                    options = listOf(false to "金额", true to "占比"),
                    selected = showPct,
                    onSelect = { showPct = it },
                )
            }

            // Segmented horizontal distribution bar across payment methods
            if (methodGroups.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    methodGroups.forEachIndexed { idx, (keyPair, amt, _) ->
                        val weight = (amt / total).toFloat().coerceAtLeast(0.02f)
                        val active = selectedMethodKey == null || selectedMethodKey == keyPair.first
                        Box(
                            modifier = Modifier
                                .weight(weight)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(4.dp))
                                .background(CategoryPalette[idx % CategoryPalette.size].copy(alpha = if (active) 1f else 0.28f))
                                .clickable {
                                    selectedMethodKey = if (selectedMethodKey == keyPair.first) null else keyPair.first
                                },
                        )
                    }
                }
            }

            // Filter chips for payment methods
            if (methodGroups.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val allSelected = selectedMethodKey == null
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (allSelected) sp.accentSoft else sp.card2,
                        border = BorderStroke(0.7.dp, if (allSelected) sp.accent.copy(alpha = 0.55f) else sp.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { selectedMethodKey = null },
                    ) {
                        Text(
                            text = "全部 (${methodGroups.size})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (allSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (allSelected) sp.accent else sp.label2,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    methodGroups.forEachIndexed { idx, (keyPair, amt, _) ->
                        val picked = selectedMethodKey == keyPair.first
                        val dotColor = CategoryPalette[idx % CategoryPalette.size]
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (picked) sp.accentSoft else sp.card2,
                            border = BorderStroke(0.7.dp, if (picked) sp.accent.copy(alpha = 0.55f) else sp.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { selectedMethodKey = if (picked) null else keyPair.first },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                                Text(
                                    text = keyPair.second.second,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (picked) sp.accent else sp.label,
                                    maxLines = 1,
                                )
                                Text(
                                    text = fmtVal(amt),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = sp.label3,
                                )
                            }
                        }
                    }
                }
            }

            // Structured flow cards: Payment Method -> Category -> Subscriptions
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                visibleMethods.forEach { (keyPair, methodAmt, catGroups) ->
                    val methodIdx = methodGroups.indexOfFirst { it.first.first == keyPair.first }.coerceAtLeast(0)
                    val methodColor = CategoryPalette[methodIdx % CategoryPalette.size]
                    val methodDto = keyPair.second.first
                    val methodName = keyPair.second.second
                    val methodShare = (methodAmt / total).toFloat().coerceIn(0f, 1f)
                    val totalSubsInMethod = catGroups.sumOf { it.third.size }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = sp.card2,
                        border = BorderStroke(0.6.dp, sp.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // Layer 1: Payment Method Header
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (methodDto != null) {
                                        MethodMarkIcon(method = methodDto, size = 24.dp)
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(methodColor.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Box(Modifier.size(8.dp).clip(CircleShape).background(methodColor))
                                        }
                                    }
                                    Text(
                                        text = methodName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = sp.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${totalSubsInMethod} 项",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sp.label3,
                                    )
                                    Text(
                                        text = fmtVal(methodAmt),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = sp.label,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { methodShare },
                                    color = methodColor,
                                    trackColor = sp.card,
                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)),
                                )
                            }

                            // Layer 2 & 3: Categories -> Subscriptions
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                catGroups.forEach { (cat, catAmt, subItems) ->
                                    val catCol = categoryColor(cat)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(sp.card)
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(13.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(catCol),
                                            )
                                            Text(
                                                text = cat,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = sp.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = fmtVal(catAmt),
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                fontWeight = FontWeight.Medium,
                                                color = sp.label2,
                                            )
                                        }

                                        // Subscriptions under this category
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            subItems.forEach { (sub, subAmt) ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable { onOpenDetail(sub) }
                                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                ) {
                                                    SubAvatar(sub = sub, size = 20.dp, whiteTile = true)
                                                    Text(
                                                        text = sub.name,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = sp.label,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Text(
                                                        text = fmtVal(subAmt),
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                        color = sp.label2,
                                                    )
                                                    Icon(
                                                        Icons.Rounded.ChevronRight,
                                                        contentDescription = null,
                                                        tint = sp.label3,
                                                        modifier = Modifier.size(14.dp),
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
            }
        }
    }
}

/**
 * Mobile-friendly Spending Structure ("支出结构"):
 * - Top: Full-width spider/radar chart with explicit vertex labels & percentages (when >= 3 categories)
 * - Bottom: Full-width category breakdown list with zero label truncation and share bars
 */
@Composable
private fun RadarProfileCard(
    currentPieces: List<SpendPiece>,
    prevPieces: List<SpendPiece>,
    scopeLabel: String,
    prevLabel: String,
    base: String,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
) {
    val sp = LocalSubPulseColors.current
    val curByCat = remember(currentPieces) {
        currentPieces.groupBy { it.sub.category }.mapValues { (_, l) -> l.sumOf { it.amount } }
    }
    val prevByCat = remember(prevPieces) {
        prevPieces.groupBy { it.sub.category }.mapValues { (_, l) -> l.sumOf { it.amount } }
    }
    val axes = remember(curByCat) {
        curByCat.entries.sortedByDescending { it.value }.take(6).map { it.key }
    }
    val curTotal = curByCat.values.sum().coerceAtLeast(0.01)
    val prevTotal = prevByCat.values.sum().coerceAtLeast(0.01)
    val hasPrev = prevPieces.isNotEmpty()
    val maxShare = remember(axes, curByCat, prevByCat, curTotal, prevTotal) {
        val m1 = axes.maxOfOrNull { (curByCat[it] ?: 0.0) / curTotal } ?: 0.5
        val m2 = if (hasPrev) (axes.maxOfOrNull { (prevByCat[it] ?: 0.0) / prevTotal } ?: 0.0) else 0.0
        maxOf(m1, m2, 0.25)
    }

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("支出结构", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(sp.accent))
                        Text(scopeLabel, style = MaterialTheme.typography.labelSmall, color = sp.label2)
                    }
                    if (hasPrev) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(sp.label3))
                            Text(prevLabel, style = MaterialTheme.typography.labelSmall, color = sp.label3)
                        }
                    }
                }
            }

            // Full-width labeled radar chart (vertical layout so labels never crowd or clip)
            if (axes.size >= 3) {
                val labelArgb = sp.label.toArgb()
                val subLabelArgb = sp.label2.toArgb()
                val bgArgb = sp.card.toArgb()

                Canvas(modifier = Modifier.fillMaxWidth().height(238.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val rMax = minOf(size.width * 0.27f, size.height * 0.34f)
                    val n = axes.size

                    fun pt(i: Int, frac: Float): Offset {
                        val ang = -PI / 2.0 + 2.0 * PI * i / n
                        return Offset(cx + (rMax * frac * cos(ang)).toFloat(), cy + (rMax * frac * sin(ang)).toFloat())
                    }

                    // Concentric web rings
                    listOf(0.33f, 0.66f, 1.0f).forEach { ring ->
                        val p = Path()
                        for (i in 0 until n) {
                            val o = pt(i, ring)
                            if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y)
                        }
                        p.close()
                        drawPath(p, sp.sep, style = Stroke(width = 0.8.dp.toPx()))
                    }
                    for (i in 0 until n) {
                        drawLine(sp.sep, Offset(cx, cy), pt(i, 1f), strokeWidth = 0.7.dp.toPx())
                    }

                    // Previous period dashed polygon
                    if (hasPrev) {
                        val pPrev = Path()
                        axes.forEachIndexed { i, cat ->
                            val frac = (((prevByCat[cat] ?: 0.0) / prevTotal) / maxShare).toFloat().coerceIn(0.06f, 1f)
                            val o = pt(i, frac)
                            if (i == 0) pPrev.moveTo(o.x, o.y) else pPrev.lineTo(o.x, o.y)
                        }
                        pPrev.close()
                        drawPath(pPrev, sp.label3, style = Stroke(width = 1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)))
                    }

                    // Current period filled & stroked polygon
                    val curPts = axes.mapIndexed { i, cat ->
                        val frac = (((curByCat[cat] ?: 0.0) / curTotal) / maxShare).toFloat().coerceIn(0.06f, 1f)
                        pt(i, frac)
                    }
                    val pCur = Path()
                    curPts.forEachIndexed { i, o ->
                        if (i == 0) pCur.moveTo(o.x, o.y) else pCur.lineTo(o.x, o.y)
                    }
                    pCur.close()
                    drawPath(pCur, sp.accent.copy(alpha = 0.24f))
                    drawPath(pCur, sp.accent, style = Stroke(width = 2.dp.toPx()))

                    // Colored data vertices & outer axis indicator dots
                    curPts.forEachIndexed { i, o ->
                        val col = categoryColor(axes[i])
                        drawCircle(Color(bgArgb), radius = 4.5.dp.toPx(), center = o)
                        drawCircle(col, radius = 3.dp.toPx(), center = o)
                    }
                    axes.forEachIndexed { i, cat ->
                        val outer = pt(i, 1f)
                        drawCircle(categoryColor(cat), radius = 2.6.dp.toPx(), center = outer)
                    }

                    // Explicit outer vertex labels (category name + %)
                    val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = labelArgb
                        textSize = 11.5.sp.toPx()
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = subLabelArgb
                        textSize = 10.sp.toPx()
                    }
                    val labelDist = rMax + 14.dp.toPx()
                    val lineGap = namePaint.descent() - pctPaint.ascent() + 2.dp.toPx()

                    axes.forEachIndexed { i, cat ->
                        val ang = -PI / 2.0 + 2.0 * PI * i / n
                        val cosA = cos(ang)
                        val sinA = sin(ang)
                        val lx = cx + (labelDist * cosA).toFloat()
                        val ly = cy + (labelDist * sinA).toFloat()

                        val align = when {
                            abs(cosA) < 0.22 -> Paint.Align.CENTER
                            cosA > 0 -> Paint.Align.LEFT
                            else -> Paint.Align.RIGHT
                        }
                        namePaint.textAlign = align
                        pctPaint.textAlign = align

                        val pct = (((curByCat[cat] ?: 0.0) / curTotal) * 100.0).roundToInt()
                        val nameY = when {
                            sinA < -0.65 -> ly - 6.dp.toPx()
                            sinA > 0.65 -> ly + 10.dp.toPx()
                            else -> ly
                        }
                        val available = when (align) {
                            Paint.Align.LEFT -> size.width - lx
                            Paint.Align.RIGHT -> lx
                            Paint.Align.CENTER -> 2f * minOf(lx, size.width - lx)
                        }.coerceAtLeast(0f)
                        val shortCat = TextUtils.ellipsize(cat, namePaint, available, TextUtils.TruncateAt.END).toString()
                        val top = -namePaint.ascent()
                        val bottom = size.height - lineGap - pctPaint.descent()
                        val baseline = nameY.coerceIn(top, maxOf(top, bottom))
                        drawContext.canvas.nativeCanvas.drawText(shortCat, lx, baseline, namePaint)
                        if (pctPaint.measureText("$pct%") <= available) {
                            drawContext.canvas.nativeCanvas.drawText("$pct%", lx, baseline + lineGap, pctPaint)
                        }
                    }
                }

                HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
            }

            // Full-width category breakdown list (zero truncation on mobile)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                axes.forEach { cat ->
                    val amt = curByCat[cat] ?: 0.0
                    val share = (amt / curTotal).toFloat().coerceIn(0f, 1f)
                    val pct = (share * 100.0).roundToInt()
                    val catCol = categoryColor(cat)
                    val prevPct = if (hasPrev) (((prevByCat[cat] ?: 0.0) / prevTotal) * 100.0).roundToInt() else null
                    val deltaPct = prevPct?.let { pct - it }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(catCol))
                            Text(
                                text = cat,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = sp.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (deltaPct != null && deltaPct != 0) {
                                Text(
                                    text = if (deltaPct > 0) "+${deltaPct}%" else "${deltaPct}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = sp.label3,
                                )
                            }
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = sp.label2,
                            )
                            Text(
                                text = BillingEngine.formatSignedCompactExpense(amt, base, signedAmounts, hideAmounts),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = sp.label,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { share },
                            color = catCol,
                            trackColor = sp.card2,
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RegionDistributionCard(
    regions: List<Pair<String, Double>>,
    base: String,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
) {
    val sp = LocalSubPulseColors.current
    val total = regions.sumOf { it.second }.coerceAtLeast(0.01)

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("地区分布", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
            regions.take(8).forEachIndexed { idx, (code, amt) ->
                val share = (amt / total).toFloat().coerceIn(0f, 1f)
                val label = if (code.isBlank()) "不区分地区" else "${BillingEngine.regionFlag(code)} ${BillingEngine.regionNameZh(code)}"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = sp.label, modifier = Modifier.width(92.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    LinearProgressIndicator(
                        progress = { share },
                        color = CategoryPalette[idx % CategoryPalette.size],
                        trackColor = sp.card2,
                        modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(999.dp)),
                    )
                    Text(
                        "${(share * 100).roundToInt()}%  ${BillingEngine.formatSignedCompactExpense(amt, base, signedAmounts, hideAmounts)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = sp.label2,
                    )
                }
            }
        }
    }
}

/**
 * Monthly MRR Waterfall ("月度变动") matching Web Report Waterfall.
 */
@Composable
private fun MrrWaterfallCard(
    ym: YearMonth,
    today: LocalDate,
    movement: MrrMovement,
    base: String,
    signedAmounts: Boolean,
    gainColor: String,
    hideAmounts: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val canNext = ym.isBefore(YearMonth.from(today))
    val bars = remember(movement) {
        buildList {
            add(Triple("月初", movement.from, sp.label2))
            if (movement.added > 0.005) add(Triple("新增", movement.added, sp.accent))
            if (movement.expansion > 0.005) add(Triple("涨价", movement.expansion, sp.orange))
            if (movement.contraction > 0.005) add(Triple("降价", -movement.contraction, sp.gain))
            if (movement.churned > 0.005) add(Triple("退订", -movement.churned, sp.gain))
            if (abs(movement.fx) > 0.05) add(Triple("汇率", movement.fx, sp.label3))
            add(Triple("期末", movement.to, sp.label))
        }
    }
    val maxV = (bars.maxOfOrNull { abs(it.second) } ?: 1.0).coerceAtLeast(1.0)

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("月度 MRR 变动", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        Icons.Rounded.ChevronLeft,
                        contentDescription = "上月",
                        tint = sp.label2,
                        modifier = Modifier.size(20.dp).clip(CircleShape).clickable(onClick = onPrevMonth),
                    )
                    Text("${ym.year}年${ym.monthValue}月", style = MaterialTheme.typography.labelMedium, color = sp.label)
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = "下月",
                        tint = if (canNext) sp.label2 else sp.label3.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp).clip(CircleShape).clickable(enabled = canNext, onClick = onNextMonth),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().height(92.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                bars.forEach { (lbl, value, color) ->
                    val frac = (abs(value) / maxV).toFloat().coerceIn(0.06f, 1f)
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (hideAmounts) "****" else {
                                val prefix = if (lbl == "月初" || lbl == "期末") "" else if (value >= 0) "+" else "−"
                                prefix + BillingEngine.formatCompactMoney(abs(value), base)
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFeatureSettings = "tnum"),
                            color = sp.label2,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height((56f * frac).dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(color),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(lbl, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = sp.label3)
                    }
                }
            }

            if (movement.items.isNotEmpty()) {
                HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
                movement.items.take(5).forEach { it ->
                    val kindLabel = when (it.kind) {
                        "added" -> "新增"
                        "expansion" -> "涨价"
                        "contraction" -> "降价"
                        else -> "退订"
                    }
                    val up = it.delta > 0
                    val col = if ((up && gainColor == "red") || (!up && gainColor != "red")) sp.gain else sp.loss
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenDetail(it.sub) }
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SubAvatar(sub = it.sub, size = 24.dp, whiteTile = true)
                        Text(it.sub.name, style = MaterialTheme.typography.bodySmall, color = sp.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        StatusPill(kindLabel, sp.label2, sp.card2)
                        Text(
                            if (hideAmounts) "****" else (if (it.delta >= 0) "+" else "−") + BillingEngine.formatCompactMoney(abs(it.delta), base) + "/月",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = col,
                        )
                    }
                }
            } else {
                Text("本月无固定月成本变动。", style = MaterialTheme.typography.bodySmall, color = sp.label3)
            }
        }
    }
}

@Composable
private fun TenureCard(
    tenure: TenureSummary,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("订阅时长与留存", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("在用均长", "${tenure.avgActiveDays} 天", modifier = Modifier.weight(1f))
                MetricTile("已停均长", "${tenure.avgStoppedDays} 天", modifier = Modifier.weight(1f))
                MetricTile("历史峰值", "${tenure.peakCount} 项", "90天快退 ${tenure.quickChurnCount}", modifier = Modifier.weight(1f))
            }
            if (tenure.longest.isNotEmpty()) {
                Text("陪伴最久的订阅", style = MaterialTheme.typography.labelMedium, color = sp.label2)
                tenure.longest.forEach { (sub, days) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenDetail(sub) }
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SubAvatar(sub = sub, size = 24.dp, whiteTile = true)
                        Text(sub.name, style = MaterialTheme.typography.bodySmall, color = sp.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${days} 天", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = sp.label2)
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckupCard(
    insights: List<InsightItem>,
    onOpenDetail: (SubscriptionDto) -> Unit,
    onOpenWallet: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val warnCount = insights.count { it.tone == "warn" }

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("账本体检", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                if (warnCount > 0) {
                    StatusPill("$warnCount 项提醒", sp.orange, sp.orangeSoft)
                } else {
                    StatusPill("状态健康", sp.gain, sp.gainSoft)
                }
            }

            insights.forEachIndexed { idx, item ->
                if (idx > 0) HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
                val (dotColor, kicker) = when (item.tone) {
                    "warn" -> sp.orange to "警告"
                    "good" -> sp.gain to "一个事实"
                    else -> sp.accent to "提示"
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            when {
                                item.href == "WALLET" -> onOpenWallet()
                                item.sub != null -> onOpenDetail(item.sub)
                            }
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                        Text(kicker, style = MaterialTheme.typography.labelSmall, color = sp.label3)
                    }
                    Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = sp.label)
                    Text(item.body, style = MaterialTheme.typography.bodySmall, color = sp.label2)
                    if (item.subs.isNotEmpty() || item.methods.isNotEmpty()) {
                        Row(modifier = Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item.methods.take(2).forEach {
                                Box(
                                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(sp.card2).clickable { onOpenWallet() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = sp.accent, modifier = Modifier.size(14.dp))
                                }
                            }
                            item.subs.take(6).forEach { s ->
                                Box(modifier = Modifier.clickable { onOpenDetail(s) }) {
                                    SubAvatar(sub = s, size = 24.dp, whiteTile = true)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StopsCard(
    stops: List<StopLossItem>,
    base: String,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val totalLoss = stops.sumOf { it.lossBase }
    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("退订与停用损失", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                if (totalLoss > 0.005) {
                    Text(
                        "未退损失 ${BillingEngine.formatSignedExpense(totalLoss, base, signedAmounts, hideAmounts)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = sp.loss,
                    )
                }
            }
            stops.take(6).forEach { s ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenDetail(s.sub) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SubAvatar(sub = s.sub, size = 26.dp, whiteTile = true)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.sub.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = sp.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${BillingEngine.formatDate(s.date)} ${if (s.kind == "terminate") "被停用" else "退订"}" +
                                (if (s.wastedDays > 0) " · 浪费 ${s.wastedDays} 天" else "") +
                                (s.reason?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = sp.label3,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        if (s.lossBase > 0.005) BillingEngine.formatSignedCompactExpense(s.lossBase, base, signedAmounts, hideAmounts) else "无损失",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (s.lossBase > 0.005) sp.loss else sp.gain,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopUpsCard(
    items: List<TopUpItem>,
    months: Int,
    hideAmounts: Boolean,
    onSelectMonths: (Int) -> Unit,
    onOpenWallet: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("充值计划", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                CompactSegmentedToggle(
                    options = listOf(3 to "3月", 6 to "6月", 12 to "12月"),
                    selected = months,
                    onSelect = onSelectMonths,
                )
            }
            items.forEachIndexed { idx, item ->
                if (idx > 0) HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
                Column(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenWallet),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(item.method.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = sp.label)
                        Text(
                            if (item.need > 0.005) "需充 ${BillingEngine.formatMoney(item.need, item.method.currency, hideAmounts)}" else "余额充足",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = if (item.need > 0.005) sp.orange else sp.gain,
                        )
                    }
                    Text(
                        "当前余额 ${BillingEngine.formatMoney(item.current, item.method.currency, hideAmounts)} · 未来${months}月待扣 ${BillingEngine.formatMoney(item.due, item.method.currency, hideAmounts)}" +
                            (item.deadline?.let { " · 最晚 ${BillingEngine.formatDate(it)}" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = sp.label2,
                    )
                    if (item.cards.isNotEmpty() && !hideAmounts) {
                        Text(
                            "建议面额：${item.cards.joinToString(" + ") { "${BillingEngine.currencySymbol(item.method.currency)}$it" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = sp.accent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChangelogCard(
    events: List<LedgerEventItem>,
    base: String,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    var expanded by remember { mutableStateOf(false) }
    val shown = if (expanded) events.take(30) else events.take(6)

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("变更日志 (${events.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                if (events.size > 6) {
                    Row(
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { expanded = !expanded }.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (expanded) "收起" else "展开全部", style = MaterialTheme.typography.labelSmall, color = sp.accent)
                        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = sp.accent, modifier = Modifier.size(16.dp))
                    }
                }
            }

            shown.forEach { ev ->
                val kindLabel = when (ev.kind) {
                    "start" -> "起订"
                    "buy" -> "买断"
                    "price" -> "调价"
                    "intro-end" -> "优惠结束"
                    "switch" -> "换套餐"
                    "resume" -> "续订"
                    "pause" -> "暂停"
                    "terminate" -> "停用"
                    else -> "结束"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenDetail(ev.sub) }
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        BillingEngine.formatDate(ev.date).substring(5),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = sp.label3,
                        modifier = Modifier.width(38.dp),
                    )
                    SubAvatar(sub = ev.sub, size = 22.dp, whiteTile = true)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ev.sub.name, style = MaterialTheme.typography.bodySmall, color = sp.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!ev.note.isNullOrBlank()) {
                            Text(ev.note, style = MaterialTheme.typography.labelSmall, color = sp.label3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    StatusPill(kindLabel, sp.label2, sp.card2)
                    if (abs(ev.delta) > 0.005) {
                        Text(
                            if (hideAmounts) "****" else (if (ev.delta > 0) "+" else "−") + BillingEngine.formatCompactMoney(abs(ev.delta), base),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = sp.label2,
                        )
                    }
                }
            }
        }
    }
}
