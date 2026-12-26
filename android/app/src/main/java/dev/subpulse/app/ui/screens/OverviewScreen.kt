package dev.subpulse.app.ui.screens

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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.subpulse.app.data.model.FxHistoryMap
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import androidx.compose.runtime.saveable.rememberSaveable
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.domain.BoardMetric
import dev.subpulse.app.domain.BoardPeriod
import dev.subpulse.app.ui.components.SegmentedControl
import dev.subpulse.app.ui.components.SpendDashboard
import dev.subpulse.app.widget.BoardLink
import dev.subpulse.app.domain.ChargeEvent
import dev.subpulse.app.domain.InsightItem
import dev.subpulse.app.domain.LayoutEngines
import dev.subpulse.app.domain.MonthSpendSummary
import dev.subpulse.app.ui.components.CircleActionButton
import dev.subpulse.app.ui.components.CompactSegmentedToggle
import dev.subpulse.app.ui.components.EmptyStateCard
import dev.subpulse.app.ui.components.OptionPickerSheet
import dev.subpulse.app.ui.components.PickerOption
import dev.subpulse.app.ui.components.PickerPill
import dev.subpulse.app.ui.components.PrimaryPillButton
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubAvatar
import dev.subpulse.app.ui.components.SubPulseCard
import dev.subpulse.app.ui.components.SubPulseTopBar
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.ui.theme.categoryColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

@Composable
internal fun OverviewScreen(
    subs: List<SubscriptionDto>,
    methods: List<PaymentMethodDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    fxHistory: FxHistoryMap = emptyMap(),
    hideAmounts: Boolean,
    showOriginalCurrency: Boolean,
    syncing: Boolean,
    isPaired: Boolean,
    pendingOutboxCount: Int,
    onOpenDrawer: () -> Unit,
    onOpenSearch: () -> Unit,
    onAddSubscription: () -> Unit,
    onSync: () -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
    onOpenWallet: () -> Unit,
    onOpenSettings: () -> Unit,
    boardTarget: BoardLink? = null,
    onConsumeBoardTarget: () -> Unit = {},
) {
    val sp = LocalSubPulseColors.current
    val today = remember(settings.timezone) { BillingEngine.todayIn(settings.timezone) }
    val ym = remember(today) { YearMonth.from(today) }
    val base = settings.baseCurrency
    var showDashboard by rememberSaveable { mutableStateOf(false) }
    val dashboardPeriod = rememberSaveable { mutableStateOf(BoardPeriod.MONTH) }
    val dashboardMetric = rememberSaveable { mutableStateOf<BoardMetric?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(boardTarget) {
        if (boardTarget != null) {
            showDashboard = true
            dashboardPeriod.value = boardTarget.period
            dashboardMetric.value = boardTarget.metric
            // A widget tap can arrive while the existing overview is scrolled past the board.
            listState.scrollToItem(0)
            onConsumeBoardTarget()
        }
    }

    val billingSubs = remember(subs, today) { subs.filter { BillingEngine.isBilling(it, today, subs) } }
    val stmt = remember(subs, base, fx, fxHistory, ym, today) {
        BillingEngine.monthSpendSummary(subs, base, fx, ym, today, fxHistory)
    }
    val insights = remember(subs, methods, settings, fx, fxHistory, today) {
        BillingEngine.computeInsights(subs, methods, settings, fx, today, fxHistory)
    }

    val bubbleEntries = remember(billingSubs, subs, base, fx, today) {
        billingSubs.map { s -> s to BillingEngine.monthlyCostFull(s, base, fx, today, subs) }
            .filter { it.second > 0.005 }
            .sortedByDescending { it.second }
            .take(24)
    }

    val dueSoon = remember(subs, today) {
        BillingEngine.chargesBetween(subs, today, today.plusDays(30), today)
            .filter { it.amount > 0 && it.kind != "refund" && (it.projected || it.date.isAfter(today)) }
    }
    val thisWeek = remember(dueSoon, today) { dueSoon.filter { BillingEngine.daysUntil(it.date, today) <= 6 } }
    val laterSoon = remember(dueSoon, today) { dueSoon.filter { BillingEngine.daysUntil(it.date, today) > 6 }.take(10) }
    val dueSoonTotal = remember(dueSoon, base, fx, fxHistory) {
        dueSoon.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) }
    }

    val walletRunways = remember(fxHistory, methods, subs, fx, today) {
        methods.mapNotNull { BillingEngine.runwayFor(it, subs, fx, today, fxHistory) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(sp.bg),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SubPulseTopBar(
                title = "概览",
                subtitle = if (pendingOutboxCount > 0) "待同步 $pendingOutboxCount 条离线更改" else null,
                onOpenDrawer = onOpenDrawer,
                actions = {
                    CircleActionButton(onClick = onOpenSearch) {
                        Icon(Icons.Rounded.Search, contentDescription = "搜索", tint = sp.label, modifier = Modifier.size(20.dp))
                    }
                    if (isPaired) {
                        CircleActionButton(onClick = onSync, enabled = !syncing) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "同步",
                                tint = if (syncing) sp.accent else sp.label,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                },
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (subs.isEmpty() && methods.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "开始管理你的订阅",
                            body = "点击右下角「+ 新建订阅」录入服务、VPS、域名或保活手机卡，或前往「设置」扫码同步 Web 账本。",
                            actionLabel = if (isPaired) "新建第一条订阅" else "去连接服务器",
                            onAction = if (isPaired) onAddSubscription else onOpenSettings,
                        )
                    }
                } else {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SegmentedControl(
                                options = listOf(false to "月度概览", true to "订阅看板"),
                                selected = showDashboard,
                                onSelect = { showDashboard = it },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (showDashboard) {
                                SpendDashboard(
                                    subs = subs,
                                    settings = settings,
                                    fx = fx,
                                    history = fxHistory,
                                    today = today,
                                    masked = hideAmounts,
                                    onOpenDetail = onOpenDetail,
                                    periodState = dashboardPeriod,
                                    expandedState = dashboardMetric,
                                )
                            } else {
                                StatementHeroCard(
                                    stmt = stmt,
                                    activeCount = billingSubs.size,
                                    bubbles = bubbleEntries,
                                    base = base,
                                    signedAmounts = settings.signedAmounts,
                                    gainColor = settings.gainColor,
                                    hideAmounts = hideAmounts,
                                    ym = ym,
                                    onOpenDetail = onOpenDetail,
                                )
                            }
                        }
                    }

                    // 2. Web-aligned Interactive Scrollable Tick-Axis Timeline
                    item {
                        ChargeTimelineCard(
                            subs = subs,
                            today = today,
                            base = base,
                            fx = fx,
                            fxHistory = fxHistory,
                            signedAmounts = settings.signedAmounts,
                            hideAmounts = hideAmounts,
                            onOpenDetail = onOpenDetail,
                        )
                    }

                    // 3. Web-aligned Monthly / Yearly Spending Card (Period picker, Bars/Stream, Category totals, Breakdown)
                    item {
                        MonthlySpendingCard(
                            subs = subs,
                            base = base,
                            fx = fx,
                            fxHistory = fxHistory,
                            today = today,
                            signedAmounts = settings.signedAmounts,
                            hideAmounts = hideAmounts,
                            onOpenDetail = onOpenDetail,
                        )
                    }

                    // 4. Upcoming 30 Days
                    item {
                        DueSoonCard(
                            thisWeek = thisWeek,
                            later = laterSoon,
                            totalCount = dueSoon.size,
                            totalBase = dueSoonTotal,
                            methods = methods,
                            base = base,
                            fx = fx,
                            fxHistory = fxHistory,
                            today = today,
                            showOriginalCurrency = showOriginalCurrency,
                            signedAmounts = settings.signedAmounts,
                            hideAmounts = hideAmounts,
                            onOpenDetail = onOpenDetail,
                        )
                    }

                    // 5. Wallet Brief
                    if (methods.isNotEmpty()) {
                        item {
                            WalletBriefCard(
                                methods = methods,
                                runways = walletRunways,
                                hideAmounts = hideAmounts,
                                onManage = onOpenWallet,
                            )
                        }
                    }

                    // 6. Web-aligned Tips & Facts Strip (提示 / 一个事实 / 警告 + icon shortcuts)
                    if (insights.isNotEmpty()) {
                        item {
                            InsightsStrip(
                                insights = insights,
                                onOpenDetail = onOpenDetail,
                                onOpenWallet = onOpenWallet,
                            )
                        }
                    }
                }
            }
        }

        // Claude-style floating high-contrast pill CTA (+ 新建订阅)
        PrimaryPillButton(
            text = "新建订阅",
            leadingIcon = Icons.Rounded.Add,
            onClick = onAddSubscription,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 18.dp),
        )
    }
}

/**
 * Pixel-faithful replica of Web Overview Statement Card:
 * - Top: "当月订阅支出" + info hint toggle, big split-decimal total, MoM delta pill, cumulative sparkline, 2x2 KPIs
 * - Bottom: Packed Bubble Star Map showing all active paid subscriptions with amounts on >=44dp bubbles
 */
@Composable
private fun StatementHeroCard(
    stmt: MonthSpendSummary,
    activeCount: Int,
    bubbles: List<Pair<SubscriptionDto, Double>>,
    base: String,
    signedAmounts: Boolean,
    gainColor: String,
    hideAmounts: Boolean,
    ym: YearMonth,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    var showHint by remember { mutableStateOf(false) }
    val perDay = stmt.total / ym.lengthOfMonth().coerceAtLeast(1)
    val deltaUp = stmt.deltaVsLastMonth > 0.05
    val deltaDown = stmt.deltaVsLastMonth < -0.05

    // Spending increase is loss; spending decrease is gain
    val lossColor = if (gainColor == "red") Color(0xFF4ADE80) else Color(0xFFFF7B7F)
    val lossBg = if (gainColor == "red") Color(0xFF142E22) else Color(0xFF3A1A1D)
    val gainCol = if (gainColor == "red") Color(0xFFFF7B7F) else Color(0xFF4ADE80)
    val gainBg = if (gainColor == "red") Color(0xFF3A1A1D) else Color(0xFF142E22)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = sp.statementBg,
        border = BorderStroke(0.8.dp, sp.statementBorder),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "当月订阅支出",
                    style = MaterialTheme.typography.bodySmall,
                    color = sp.statementMuted,
                )
                Icon(
                    Icons.Rounded.Info,
                    contentDescription = "口径说明",
                    tint = sp.statementMuted.copy(alpha = 0.7f),
                    modifier = Modifier
                        .size(15.dp)
                        .clip(CircleShape)
                        .clickable { showHint = !showHint },
                )
            }
            if (showHint) {
                Text(
                    text = "本月已扣款与剩余预计扣款合计（已扣款按发生日历史汇率，预计按当前汇率）；下方星图按各订阅折算月成本缩放。",
                    style = MaterialTheme.typography.labelSmall,
                    color = sp.statementMuted,
                    lineHeight = 16.sp,
                )
            }

            // Large bold integer + smaller decimal matching Web (-¥98.58)
            val totalFormatted = BillingEngine.formatSignedExpense(stmt.total, base, signedAmounts, hideAmounts)
            val dotIdx = totalFormatted.lastIndexOf('.')
            val richTotal = buildAnnotatedString {
                if (!hideAmounts && dotIdx > 0) {
                    withStyle(SpanStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, color = sp.statementText)) {
                        append(totalFormatted.substring(0, dotIdx))
                    }
                    withStyle(SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = sp.statementText.copy(alpha = 0.8f))) {
                        append(totalFormatted.substring(dotIdx))
                    }
                } else {
                    withStyle(SpanStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, color = sp.statementText)) {
                        append(totalFormatted)
                    }
                }
            }
            Text(
                text = richTotal,
                style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
            )

            if (!hideAmounts && (deltaUp || deltaDown)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusPill(
                        text = (if (deltaUp) "↑ " else "↓ ") + BillingEngine.formatMoney(abs(stmt.deltaVsLastMonth), base),
                        color = if (deltaUp) lossColor else gainCol,
                        containerColor = if (deltaUp) lossBg else gainBg,
                    )
                    Text("较上月", style = MaterialTheme.typography.labelMedium, color = sp.statementMuted)
                }
            }

            // Cumulative Monochrome Sparkline
            val points = stmt.dailyCumulative
            if (points.size >= 2) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                ) {
                    val maxV = (points.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
                    val w = size.width
                    val h = size.height
                    val stepX = w / (points.size - 1).coerceAtLeast(1)
                    fun pt(i: Int): Offset {
                        val y = h - 4f - ((points[i] / maxV).toFloat() * (h - 10f))
                        return Offset(i * stepX, y)
                    }

                    val ti = stmt.todayIndex.coerceIn(0, points.lastIndex)
                    val pastPath = Path().apply {
                        val p0 = pt(0)
                        moveTo(p0.x, p0.y)
                        for (i in 1..ti) {
                            val p = pt(i)
                            lineTo(p.x, p.y)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(pastPath)
                        lineTo(pt(ti).x, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                        ),
                    )
                    drawPath(
                        path = pastPath,
                        color = Color(0xFFE5E5E0),
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                    )
                    if (ti < points.lastIndex) {
                        val aheadPath = Path().apply {
                            val pStart = pt(ti)
                            moveTo(pStart.x, pStart.y)
                            for (i in (ti + 1)..points.lastIndex) {
                                val p = pt(i)
                                lineTo(p.x, p.y)
                            }
                        }
                        drawPath(
                            path = aheadPath,
                            color = Color(0xFF9C9A93),
                            style = Stroke(
                                width = 1.6.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
                            ),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("${ym.monthValue}月1日", style = MaterialTheme.typography.labelSmall, color = sp.statementMuted)
                    Text("${ym.monthValue}月${ym.lengthOfMonth()}日", style = MaterialTheme.typography.labelSmall, color = sp.statementMuted)
                }
            }

            // 2x2 Clean Metric Grid
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatementKpi(
                    label = "待扣款",
                    value = BillingEngine.formatSignedExpense(stmt.projected, base, signedAmounts, hideAmounts),
                    textColor = sp.statementText,
                    mutedColor = sp.statementMuted,
                    modifier = Modifier.weight(1f),
                )
                StatementKpi(
                    label = "扣款笔数",
                    value = "${stmt.count}",
                    textColor = sp.statementText,
                    mutedColor = sp.statementMuted,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatementKpi(
                    label = "每天",
                    value = BillingEngine.formatSignedExpense(perDay, base, signedAmounts, hideAmounts),
                    textColor = sp.statementText,
                    mutedColor = sp.statementMuted,
                    modifier = Modifier.weight(1f),
                )
                StatementKpi(
                    label = "计费中",
                    value = "$activeCount",
                    textColor = sp.statementText,
                    mutedColor = sp.statementMuted,
                    modifier = Modifier.weight(1f),
                )
            }

            // Packed Bubble Constellation ("订阅星图")
            if (bubbles.isNotEmpty()) {
                val packed = remember(bubbles) {
                    LayoutEngines.packCircles(bubbles.map { it.second }, aspect = 1.38)
                }
                val aspectH = packed.firstOrNull()?.aspectHeight ?: 0.72f
                Spacer(Modifier.height(2.dp))
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val boxW = maxWidth
                    val boxH = (boxW * aspectH).coerceIn(170.dp, 260.dp)
                    val scaleW = minOf(boxW, boxH / aspectH.coerceAtLeast(0.3f))
                    val offsetX = (boxW - scaleW) / 2f

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(boxH),
                    ) {
                        packed.forEach { b ->
                            val (sub, monthlyVal) = bubbles[b.index]
                            val diameter = (scaleW * b.r * 2f).coerceAtLeast(44.dp)
                            val left = offsetX + scaleW * (b.x - b.r)
                            val top = scaleW * (b.y - b.r)
                            val showAmt = diameter >= 44.dp
                            val iconSize = (diameter * (if (showAmt) 0.42f else 0.50f)).coerceIn(18.dp, 46.dp)

                            Surface(
                                modifier = Modifier
                                    .offset(x = left, y = top)
                                    .size(diameter)
                                    .clip(CircleShape)
                                    .clickable { onOpenDetail(sub) },
                                shape = CircleShape,
                                color = Color(0xFF20201E).copy(alpha = 0.88f),
                                border = BorderStroke(0.8.dp, Color(0xFF33332F)),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(3.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    SubAvatar(sub = sub, size = iconSize, whiteTile = true)
                                    if (showAmt) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = BillingEngine.formatSignedCompactExpense(monthlyVal, base, signedAmounts, hideAmounts),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = if (diameter >= 64.dp) 10.sp else 8.5.sp,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = sp.statementMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Clip,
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

@Composable
private fun StatementKpi(
    label: String,
    value: String,
    textColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = mutedColor)
        Text(
            value,
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Web-aligned interactive scrollable tick-axis Timeline (matching app/src/components/Timeline.tsx):
 * - Header: "时间线" + "过去 30 天 -¥XXX" + floating "今天" jump button
 * - Horizontal ruler with daily/month ticks, vertical white "今天" marker, stacked subscription icons on stems
 * - Past icons slightly dimmed, future icons crisp & bright; tap any node to inspect charges for that day
 */
@Composable
private fun ChargeTimelineCard(
    subs: List<SubscriptionDto>,
    today: LocalDate,
    base: String,
    fx: FxTableDto,
    fxHistory: FxHistoryMap,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val rangeStart = remember(subs, today) {
        val earliest = BillingEngine.earliestLedgerDate(subs, today).minusDays(15)
        val minBound = today.minusDays(180)
        if (earliest.isAfter(minBound)) earliest else minBound
    }
    val rangeEnd = remember(today) { today.plusDays(180) }
    val totalDays = remember(rangeStart, rangeEnd) {
        ChronoUnit.DAYS.between(rangeStart, rangeEnd).toInt().coerceAtLeast(30)
    }
    val todayDayIdx = remember(rangeStart, today) {
        ChronoUnit.DAYS.between(rangeStart, today).toInt().coerceIn(0, totalDays)
    }

    val allCharges = remember(subs, rangeStart, rangeEnd, today) {
        BillingEngine.chargesBetween(subs, rangeStart, rangeEnd, today)
            .filter { it.kind != "refund" && it.amount > 0 }
    }
    val byDate = remember(allCharges) { allCharges.groupBy { it.date } }

    val past30Total = remember(subs, today, base, fx, fxHistory) {
        BillingEngine.chargesBetween(subs, today.minusDays(29), today, today)
            .sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) }
    }

    var selectedDay by remember { mutableStateOf<LocalDate?>(null) }
    val scrollState = rememberScrollState()
    val pxPerDayDp = 15.dp
    val trackWidthDp = pxPerDayDp * (totalDays + 1) + 40.dp
    val sidePadDp = 20.dp

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("时间线", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                Text(
                    text = "过去 30 天  ${BillingEngine.formatSignedExpense(past30Total, base, signedAmounts, hideAmounts)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = sp.label2,
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val viewportW = maxWidth
                val todayScrollPx = with(density) {
                    val todayCenterPx = (sidePadDp + pxPerDayDp * todayDayIdx).toPx()
                    (todayCenterPx - viewportW.toPx() * 0.45f).toInt().coerceAtLeast(0)
                }

                LaunchedEffect(todayScrollPx) {
                    scrollState.scrollTo(todayScrollPx)
                }

                val axisYDp = 132.dp
                val canvasHeightDp = 172.dp

                Box(modifier = Modifier.fillMaxWidth().height(canvasHeightDp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(scrollState),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(trackWidthDp)
                                .height(canvasHeightDp),
                        ) {
                            // Axis, daily ticks, month boundaries, stems, and today vertical line
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val axisY = axisYDp.toPx()
                                val startX = sidePadDp.toPx()
                                val step = pxPerDayDp.toPx()

                                // Baseline
                                drawLine(
                                    color = sp.border,
                                    start = Offset(0f, axisY),
                                    end = Offset(size.width, axisY),
                                    strokeWidth = 1.dp.toPx(),
                                )

                                // Daily & monthly ticks
                                for (i in 0..totalDays) {
                                    val d = rangeStart.plusDays(i.toLong())
                                    val x = startX + i * step
                                    val isMonthStart = d.dayOfMonth == 1
                                    val isMidMonth = d.dayOfMonth == 15
                                    val tickH = when {
                                        isMonthStart -> 10.dp.toPx()
                                        isMidMonth -> 6.dp.toPx()
                                        else -> 3.5.dp.toPx()
                                    }
                                    drawLine(
                                        color = if (isMonthStart) sp.label2 else sp.border,
                                        start = Offset(x, axisY),
                                        end = Offset(x, axisY + tickH),
                                        strokeWidth = if (isMonthStart) 1.2.dp.toPx() else 0.8.dp.toPx(),
                                    )
                                }

                                // Today vertical guide line
                                val todayX = startX + todayDayIdx * step
                                drawLine(
                                    color = sp.label.copy(alpha = 0.82f),
                                    start = Offset(todayX, 8.dp.toPx()),
                                    end = Offset(todayX, axisY),
                                    strokeWidth = 1.2.dp.toPx(),
                                )

                                // Stems and axis dots for days with charges
                                for ((d, evs) in byDate) {
                                    val idx = ChronoUnit.DAYS.between(rangeStart, d).toInt()
                                    if (idx !in 0..totalDays) continue
                                    val x = startX + idx * step
                                    val isSelected = selectedDay == d
                                    val isPast = d.isBefore(today)
                                    val stemColor = when {
                                        isSelected -> sp.accent
                                        isPast -> sp.label3.copy(alpha = 0.55f)
                                        else -> sp.label2.copy(alpha = 0.8f)
                                    }
                                    drawLine(
                                        color = stemColor,
                                        start = Offset(x, axisY - 18.dp.toPx()),
                                        end = Offset(x, axisY - 4.dp.toPx()),
                                        strokeWidth = 1.dp.toPx(),
                                    )
                                    drawCircle(
                                        color = sp.card,
                                        radius = 4.dp.toPx(),
                                        center = Offset(x, axisY),
                                    )
                                    drawCircle(
                                        color = if (isSelected) sp.accent else stemColor,
                                        radius = 3.5.dp.toPx(),
                                        center = Offset(x, axisY),
                                        style = Stroke(width = 1.3.dp.toPx()),
                                    )
                                }
                            }

                            // Month / Year labels along the bottom axis
                            for (i in 0..totalDays) {
                                val d = rangeStart.plusDays(i.toLong())
                                if (d.dayOfMonth == 1) {
                                    val label = if (d.monthValue == 1) "${d.year}年" else "${d.monthValue}月"
                                    val xDp = sidePadDp + pxPerDayDp * i - 22.dp
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (d.monthValue == 1) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (d.monthValue == 1) sp.label else sp.label2,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .offset(x = xDp, y = axisYDp + 13.dp)
                                            .width(44.dp),
                                        maxLines = 1,
                                    )
                                }
                            }

                            // "今天" pill right on the axis
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = sp.pillBg,
                                modifier = Modifier.offset(
                                    x = sidePadDp + pxPerDayDp * todayDayIdx - 20.dp,
                                    y = axisYDp + 11.dp,
                                ),
                            ) {
                                Text(
                                    text = "今天",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = sp.pillText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }

                            // Stacked subscription icon tiles above axis
                            byDate.entries.forEach { (d, events) ->
                                val idx = ChronoUnit.DAYS.between(rangeStart, d).toInt()
                                if (idx !in 0..totalDays) return@forEach
                                val isPast = d.isBefore(today)
                                val isSel = selectedDay == d
                                val xDp = sidePadDp + pxPerDayDp * idx - 15.dp
                                val visible = events.take(3)
                                val extra = events.size - visible.size

                                Column(
                                    modifier = Modifier
                                        .offset(
                                            x = xDp,
                                            y = (axisYDp - 18.dp - (visible.size * 32).dp - (if (extra > 0) 14.dp else 0.dp))
                                                .coerceAtLeast(4.dp),
                                        )
                                        .width(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { selectedDay = if (selectedDay == d) null else d }
                                        .alpha(if (isPast && !isSel) 0.58f else 1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    if (extra > 0) {
                                        Text(
                                            text = "+$extra",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = sp.label2,
                                        )
                                    }
                                    visible.reversed().forEach { ev ->
                                        Box(
                                            modifier = Modifier
                                                .size(29.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .then(
                                                    if (isSel) Modifier.border(1.4.dp, sp.accent, RoundedCornerShape(8.dp))
                                                    else Modifier,
                                                ),
                                        ) {
                                            SubAvatar(sub = ev.sub, size = 29.dp, whiteTile = true)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Floating "今天" jump pill button on top-right
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = sp.card2.copy(alpha = 0.94f),
                        border = BorderStroke(0.7.dp, sp.border),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                selectedDay = null
                                scope.launch { scrollState.animateScrollTo(todayScrollPx) }
                            },
                    ) {
                        Text(
                            text = "今天",
                            style = MaterialTheme.typography.labelSmall,
                            color = sp.label,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            // Interactive day detail tray when a node is tapped
            selectedDay?.let { day ->
                val dayEvents = byDate[day].orEmpty()
                if (dayEvents.isNotEmpty()) {
                    val dayTotal = dayEvents.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) }
                    HorizontalDivider(thickness = 0.6.dp, color = sp.sep)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${day.year}年${day.monthValue}月${day.dayOfMonth}日 · ${if (day.isAfter(today)) "预计" else "已扣"}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = sp.label,
                            )
                            Text(
                                text = BillingEngine.formatSignedExpense(dayTotal, base, signedAmounts, hideAmounts),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = sp.label,
                            )
                        }
                        dayEvents.forEach { ev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(sp.card2)
                                    .clickable { onOpenDetail(ev.sub) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SubAvatar(sub = ev.sub, size = 26.dp, whiteTile = true)
                                Text(
                                    ev.sub.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = sp.label,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    BillingEngine.formatSignedExpense(ev.amount, ev.currency, signedAmounts, hideAmounts),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = sp.label2,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class SpendingWindow(val id: String, val label: String) {
    EXTENDED("extended", "近 12 月 + 未来 6 月"),
    PAST12("past12", "过去 12 个月"),
    NEXT12("next12", "未来 12 个月"),
    YEAR("year", "今年"),
    LAST_YEAR("lastYear", "去年"),
    NEXT_YEAR("nextYear", "明年"),
}

private data class SpendingBucket(
    val key: String,
    val label: String,
    val yearMark: String?,
    val isCurrent: Boolean,
    val isFuture: Boolean,
    val charges: List<ChargeEvent>,
    val byCategory: List<Pair<String, Double>>,
    val total: Double,
    val paidTotal: Double,
)

/**
 * Web-aligned Monthly/Yearly Spending Card (matching Web Overview.tsx `Spending`):
 * - Period picker, Month/Year scale toggle, Bars / Streamgraph view toggle
 * - Multi-select category chips displaying per-category totals (`AI -¥209.10`, `通信 -¥170`, ...)
 * - Selected period breakdown box with total, sub count, charge count, paid sum, and clickable subscription pills
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlySpendingCard(
    subs: List<SubscriptionDto>,
    base: String,
    fx: FxTableDto,
    fxHistory: FxHistoryMap,
    today: LocalDate,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val curYm = remember(today) { YearMonth.from(today) }

    var scale by remember { mutableStateOf("month") } // "month" | "year"
    var chartMode by remember { mutableStateOf("bars") } // "bars" | "stream"
    var window by remember { mutableStateOf(SpendingWindow.EXTENDED) }
    var showWindowPicker by remember { mutableStateOf(false) }
    var selectedCats by remember { mutableStateOf<Set<String>>(emptySet()) }

    val periods = remember(scale, window, subs, today) {
        if (scale == "year") {
            val firstY = BillingEngine.earliestLedgerDate(subs, today).year.coerceAtMost(today.year - 1)
            val endY = today.year + 1
            (firstY..endY).map { y ->
                Triple(
                    y.toString(),
                    LocalDate.of(y, 1, 1) to LocalDate.of(y, 12, 31),
                    (y == today.year) to (y > today.year),
                )
            }
        } else {
            val yms = when (window) {
                SpendingWindow.EXTENDED -> (-11..6).map { curYm.plusMonths(it.toLong()) }
                SpendingWindow.PAST12 -> (-11..0).map { curYm.plusMonths(it.toLong()) }
                SpendingWindow.NEXT12 -> (0..11).map { curYm.plusMonths(it.toLong()) }
                SpendingWindow.YEAR -> (1..12).map { YearMonth.of(today.year, it) }
                SpendingWindow.LAST_YEAR -> (1..12).map { YearMonth.of(today.year - 1, it) }
                SpendingWindow.NEXT_YEAR -> (1..12).map { YearMonth.of(today.year + 1, it) }
            }
            yms.map { ym ->
                Triple(
                    ym.toString(),
                    ym.atDay(1) to ym.atEndOfMonth(),
                    (ym == curYm) to ym.isAfter(curYm),
                )
            }
        }
    }

    val rawChargesByPeriod = remember(subs, periods, today) {
        periods.map { (key, range, flags) ->
            val list = BillingEngine.chargesBetween(subs, range.first, range.second, today)
            Triple(key, list, flags)
        }
    }

    val allCatTotals = remember(rawChargesByPeriod, base, fx, fxHistory) {
        rawChargesByPeriod.flatMap { it.second }
            .groupBy { it.sub.category }
            .mapValues { (_, list) -> list.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) } }
            .entries
            .filter { it.value > 0.005 }
            .sortedByDescending { it.value }
    }
    val allWindowTotal = remember(allCatTotals) { allCatTotals.sumOf { it.value } }

    val buckets = remember(rawChargesByPeriod, selectedCats, base, fx, fxHistory, scale) {
        var prevYear = ""
        rawChargesByPeriod.map { (key, list, flags) ->
            val filtered = if (selectedCats.isEmpty()) list else list.filter { it.sub.category in selectedCats }
            val byCat = filtered.groupBy { it.sub.category }
                .mapValues { (_, cs) -> cs.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) } }
                .entries
                .filter { it.value > 0.005 }
                .sortedByDescending { it.value }
                .map { it.key to it.value }
            val total = filtered.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) }
            val paid = filtered.filter { !it.projected }.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) }
            val yr = key.take(4)
            val yrMark = if (scale == "month" && yr != prevYear) yr else null
            prevYear = yr
            val shortLbl = if (scale == "year") "${key}年" else "${key.substring(5, 7).toInt()}月"
            SpendingBucket(
                key = key,
                label = shortLbl,
                yearMark = yrMark,
                isCurrent = flags.first,
                isFuture = flags.second,
                charges = filtered,
                byCategory = byCat,
                total = total,
                paidTotal = paid,
            )
        }
    }

    val defaultFocusIdx = remember(buckets) {
        val cur = buckets.indexOfFirst { it.isCurrent }
        if (cur >= 0) cur else (buckets.lastIndex).coerceAtLeast(0)
    }
    var selectedIdx by remember(scale, window, buckets.size) { mutableIntStateOf(defaultFocusIdx) }
    val safeIdx = selectedIdx.coerceIn(0, (buckets.lastIndex).coerceAtLeast(0))
    val selBucket = buckets.getOrNull(safeIdx)
    val maxTotal = (buckets.maxOfOrNull { it.total } ?: 1.0).coerceAtLeast(1.0)

    val rangeText = remember(periods, scale) {
        val first = periods.firstOrNull()?.first.orEmpty()
        val last = periods.lastOrNull()?.first.orEmpty()
        if (first.isEmpty()) ""
        else if (scale == "year") "${first}年 – ${last}年"
        else "${first.take(4)}年${first.substring(5, 7).toInt()}月 – ${last.take(4)}年${last.substring(5, 7).toInt()}月"
    }

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Title + range
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (scale == "month") "每月花了多少" else "每年花了多少",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = sp.label,
                )
                if (rangeText.isNotBlank()) {
                    Text(rangeText, style = MaterialTheme.typography.labelSmall, color = sp.label3)
                }
            }

            // Controls bar: Period picker + Month/Year + Bars/Stream
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (scale == "month") {
                    PickerPill(text = window.label, onClick = { showWindowPicker = true })
                }
                CompactSegmentedToggle(
                    options = listOf("month" to "按月", "year" to "按年"),
                    selected = scale,
                    onSelect = { scale = it },
                )
                CompactSegmentedToggle(
                    options = listOf("bars" to "柱状", "stream" to "河流"),
                    selected = chartMode,
                    onSelect = { chartMode = it },
                )
            }

            // Chart area: Stacked Bars OR Smooth Streamgraph
            if (chartMode == "bars") {
                val barScroll = rememberScrollState()
                val needScroll = buckets.size > 10
                val barWidthDp = if (needScroll) 30.dp else 0.dp

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (needScroll) Modifier.horizontalScroll(barScroll) else Modifier)
                        .height(144.dp),
                    horizontalArrangement = if (needScroll) Arrangement.spacedBy(4.dp) else Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    buckets.forEachIndexed { idx, bucket ->
                        val isSel = idx == safeIdx
                        val ratio = (bucket.total / maxTotal).toFloat().coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier
                                .then(if (needScroll) Modifier.width(barWidthDp) else Modifier.weight(1f))
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedIdx = idx }
                                .padding(horizontal = 1.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(104.dp)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .width(if (needScroll) 18.dp else 16.dp)
                                        .height(100.dp),
                                ) {
                                    val barH = (size.height * ratio).coerceAtLeast(if (bucket.total > 0.01) 4.dp.toPx() else 0f)
                                    if (barH > 0f) {
                                        if (bucket.isFuture) {
                                            drawRoundRect(
                                                color = sp.card2,
                                                topLeft = Offset(0f, size.height - barH),
                                                size = Size(size.width, barH),
                                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                            )
                                            // Subtle diagonal hatch inside future bars
                                            val step = 5.dp.toPx()
                                            var y = size.height - barH
                                            while (y < size.height) {
                                                drawLine(
                                                    color = sp.border.copy(alpha = 0.7f),
                                                    start = Offset(1f, y),
                                                    end = Offset(size.width - 1f, (y + 5.dp.toPx()).coerceAtMost(size.height)),
                                                    strokeWidth = 0.8.dp.toPx(),
                                                )
                                                y += step
                                            }
                                            drawRoundRect(
                                                color = if (isSel) sp.accent else sp.border,
                                                topLeft = Offset(0f, size.height - barH),
                                                size = Size(size.width, barH),
                                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                                style = Stroke(width = if (isSel) 1.5.dp.toPx() else 1.dp.toPx()),
                                            )
                                        } else {
                                            var curBottom = size.height
                                            val parts = bucket.byCategory
                                            parts.forEachIndexed { pIdx, (cat, v) ->
                                                val segH = ((v / bucket.total.coerceAtLeast(0.01)).toFloat() * barH).coerceAtLeast(1f)
                                                val top = (curBottom - segH).coerceAtLeast(size.height - barH)
                                                val col = categoryColor(cat).copy(alpha = if (isSel) 1f else 0.78f)
                                                drawRoundRect(
                                                    color = col,
                                                    topLeft = Offset(0f, top),
                                                    size = Size(size.width, (curBottom - top).coerceAtLeast(1f)),
                                                    cornerRadius = if (pIdx == parts.lastIndex) CornerRadius(4.dp.toPx(), 4.dp.toPx()) else CornerRadius.Zero,
                                                )
                                                curBottom = top
                                            }
                                            if (isSel) {
                                                drawRoundRect(
                                                    color = sp.label,
                                                    topLeft = Offset(0f, size.height - barH),
                                                    size = Size(size.width, barH),
                                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                                    style = Stroke(width = 1.4.dp.toPx()),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = bucket.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = if (isSel || bucket.isCurrent) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSel) sp.accent else if (bucket.isCurrent) sp.label else sp.label3,
                                maxLines = 1,
                            )
                            Text(
                                text = bucket.yearMark.orEmpty(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = sp.label3,
                                maxLines = 1,
                            )
                        }
                    }
                }
            } else {
                // Smooth stacked Streamgraph Canvas
                val cats = remember(allCatTotals, selectedCats) {
                    val baseCats = allCatTotals.map { it.key }
                    if (selectedCats.isEmpty()) baseCats else baseCats.filter { it in selectedCats }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.fillMaxWidth().height(126.dp)) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val n = buckets.size
                            if (n < 2 || cats.isEmpty()) return@Canvas
                            val w = size.width
                            val h = size.height - 8.dp.toPx()
                            val stepX = w / (n - 1).coerceAtLeast(1)

                            val lows = FloatArray(n) { 0f }
                            for (cat in cats) {
                                val highs = FloatArray(n) { i ->
                                    val v = buckets[i].byCategory.firstOrNull { it.first == cat }?.second ?: 0.0
                                    lows[i] + (v / maxTotal).toFloat() * h
                                }
                                val path = Path().apply {
                                    moveTo(0f, h - highs[0])
                                    for (i in 1 until n) {
                                        val x0 = (i - 1) * stepX
                                        val x1 = i * stepX
                                        val cx = (x0 + x1) / 2f
                                        cubicTo(cx, h - highs[i - 1], cx, h - highs[i], x1, h - highs[i])
                                    }
                                    lineTo((n - 1) * stepX, h - lows[n - 1])
                                    for (i in n - 2 downTo 0) {
                                        val x1 = (i + 1) * stepX
                                        val x0 = i * stepX
                                        val cx = (x0 + x1) / 2f
                                        cubicTo(cx, h - lows[i + 1], cx, h - lows[i], x0, h - lows[i])
                                    }
                                    close()
                                }
                                drawPath(path, color = categoryColor(cat).copy(alpha = 0.78f))
                                for (i in 0 until n) lows[i] = highs[i]
                            }

                            // Selected period cursor
                            val selX = safeIdx * stepX
                            drawLine(
                                color = sp.label.copy(alpha = 0.85f),
                                start = Offset(selX, 0f),
                                end = Offset(selX, h),
                                strokeWidth = 1.4.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                            )
                        }
                        // Invisible touch columns to select any period on the streamgraph
                        Row(modifier = Modifier.fillMaxSize()) {
                            buckets.forEachIndexed { idx, _ ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .clickable { selectedIdx = idx },
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(buckets.firstOrNull()?.key.orEmpty(), style = MaterialTheme.typography.labelSmall, color = sp.label3)
                        selBucket?.let { Text(it.key, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = sp.accent) }
                        Text(buckets.lastOrNull()?.key.orEmpty(), style = MaterialTheme.typography.labelSmall, color = sp.label3)
                    }
                }
            }

            // Multi-select Category Filter Chips WITH Totals (matching Web Image 7 bottom!)
            if (allCatTotals.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val allPicked = selectedCats.isEmpty()
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (allPicked) sp.accentSoft else sp.card2)
                            .border(0.7.dp, if (allPicked) sp.accent else sp.sep, RoundedCornerShape(999.dp))
                            .clickable { selectedCats = emptySet() }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            "全部 ${BillingEngine.formatSignedCompactExpense(allWindowTotal, base, signedAmounts, hideAmounts)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = if (allPicked) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (allPicked) sp.accent else sp.label2,
                        )
                    }

                    allCatTotals.forEach { (cat, sum) ->
                        val picked = cat in selectedCats
                        val col = categoryColor(cat)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (picked) col.copy(alpha = 0.22f) else sp.card2)
                                .border(0.7.dp, if (picked) col else sp.sep, RoundedCornerShape(999.dp))
                                .clickable {
                                    selectedCats = if (picked) selectedCats - cat else selectedCats + cat
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(col))
                            Text(
                                text = "$cat ${BillingEngine.formatSignedCompactExpense(sum, base, signedAmounts, hideAmounts)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (picked) sp.label else sp.label2,
                            )
                        }
                    }
                }
            }

            // Selected Period Breakdown Box (matching Web Overview Spending breakdown)
            selBucket?.let { b ->
                val bySub = remember(b.charges, base, fx, fxHistory) {
                    b.charges.groupBy { it.sub }
                        .map { (sub, list) -> sub to list.sumOf { BillingEngine.chargeBase(it, base, fx, fxHistory) } }
                        .filter { it.second > 0.005 }
                        .sortedByDescending { it.second }
                }
                val titleText = if (scale == "year") {
                    "${b.key}年"
                } else {
                    "${b.key.take(4)}年${b.key.substring(5, 7).toInt()}月"
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = sp.card2,
                    border = BorderStroke(0.6.dp, sp.sep),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(titleText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = sp.label)
                                if (b.isFuture) StatusPill("预计", sp.label2, sp.card)
                            }
                            Text(
                                BillingEngine.formatSignedExpense(b.total, base, signedAmounts, hideAmounts),
                                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold,
                                color = sp.label,
                            )
                        }
                        Text(
                            text = "${bySub.size} 项订阅 · ${b.charges.size} 笔" +
                                if (!b.isFuture && b.paidTotal > 0.005 && abs(b.paidTotal - b.total) > 0.05) {
                                    " · 已扣 ${BillingEngine.formatSignedExpense(b.paidTotal, base, signedAmounts, hideAmounts)}"
                                } else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = sp.label3,
                        )
                        if (bySub.isEmpty()) {
                            Text("该周期无账单。", style = MaterialTheme.typography.bodySmall, color = sp.label3)
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                bySub.take(8).forEach { (sub, amt) ->
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(sp.card)
                                            .border(0.6.dp, sp.border, RoundedCornerShape(999.dp))
                                            .clickable { onOpenDetail(sub) }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        SubAvatar(sub = sub, size = 16.dp, whiteTile = true)
                                        Text(
                                            sub.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = sp.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            BillingEngine.formatSignedCompactExpense(amt, base, signedAmounts, hideAmounts),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = sp.label2,
                                        )
                                    }
                                }
                                if (bySub.size > 8) {
                                    Text(
                                        "+${bySub.size - 8} 项",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sp.label3,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWindowPicker) {
        OptionPickerSheet(
            title = "选择统计范围",
            options = SpendingWindow.entries.map { PickerOption(it, it.label) },
            selected = window,
            onSelect = { window = it },
            onDismiss = { showWindowPicker = false },
        )
    }
}

@Composable
private fun DueSoonCard(
    thisWeek: List<ChargeEvent>,
    later: List<ChargeEvent>,
    totalCount: Int,
    totalBase: Double,
    methods: List<PaymentMethodDto>,
    base: String,
    fx: FxTableDto,
    fxHistory: FxHistoryMap,
    today: LocalDate,
    showOriginalCurrency: Boolean,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val methodMap = remember(methods) { methods.associateBy { it.id } }

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("即将扣款", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                Text(
                    "$totalCount 笔 · ${BillingEngine.formatSignedExpense(totalBase, base, signedAmounts, hideAmounts)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = sp.label2,
                )
            }
            if (totalCount == 0) {
                Text("未来 30 天内暂无预计扣款。", style = MaterialTheme.typography.bodySmall, color = sp.label3)
            } else {
                if (thisWeek.isNotEmpty()) {
                    Text("本周", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                    thisWeek.forEach { ev ->
                        DueEventRow(ev, methodMap, base, fx, fxHistory, today, showOriginalCurrency, signedAmounts, hideAmounts) {
                            onOpenDetail(ev.sub)
                        }
                    }
                }
                if (later.isNotEmpty()) {
                    Text("稍后", style = MaterialTheme.typography.labelSmall, color = sp.label3, modifier = Modifier.padding(top = 4.dp))
                    later.forEach { ev ->
                        DueEventRow(ev, methodMap, base, fx, fxHistory, today, showOriginalCurrency, signedAmounts, hideAmounts) {
                            onOpenDetail(ev.sub)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DueEventRow(
    ev: ChargeEvent,
    methodMap: Map<String, PaymentMethodDto>,
    base: String,
    fx: FxTableDto,
    fxHistory: FxHistoryMap,
    today: LocalDate,
    showOriginalCurrency: Boolean,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val days = BillingEngine.daysUntil(ev.date, today)
    val urgent = days <= 3 || ev.sub.planToDrop == true
    val methodName = ev.effectiveMethodId()?.let { methodMap[it]?.name }
    val showOrig = showOriginalCurrency || ev.currency.equals(base, ignoreCase = true)
    val mainAmount = if (showOrig) {
        BillingEngine.formatSignedExpense(ev.amount, ev.currency, signedAmounts, hideAmounts)
    } else {
        BillingEngine.formatSignedExpense(BillingEngine.chargeBase(ev, base, fx, fxHistory), base, signedAmounts, hideAmounts)
    }
    val subAmount = if (!showOrig && !hideAmounts) BillingEngine.formatMoney(ev.amount, ev.currency) else null

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SubAvatar(sub = ev.sub, size = 36.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    ev.sub.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = sp.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (ev.sub.planToDrop == true) {
                    StatusPill("放生", sp.loss, sp.lossSoft)
                }
            }
            Text(
                listOfNotNull(methodName, BillingEngine.cycleShortLabel(ev.sub.cycle, true)).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = sp.label3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                mainAmount,
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = sp.label,
            )
            if (subAmount != null) {
                Text(subAmount, style = MaterialTheme.typography.labelSmall, color = sp.label3)
            }
        }
        StatusPill(
            text = BillingEngine.relativeDueLabel(days),
            color = if (urgent) sp.loss else sp.label2,
            containerColor = if (urgent) sp.lossSoft else sp.card2,
        )
    }
}

@Composable
private fun WalletBriefCard(
    methods: List<PaymentMethodDto>,
    runways: List<dev.subpulse.app.domain.WalletRunway>,
    hideAmounts: Boolean,
    onManage: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val otherMethods = methods.filter { it.balance == null }

    SubPulseCard(onClick = onManage) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("钱包余额", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = sp.label)
                Text("管理 →", style = MaterialTheme.typography.labelMedium, color = sp.accent)
            }
            if (runways.isEmpty()) {
                Text(
                    "已关联 ${methods.size} 张支付方式：${methods.take(4).joinToString("、") { it.name }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = sp.label2,
                )
            } else {
                runways.forEach { rw ->
                    val pct = when {
                        rw.monthlyDrain <= 0 && rw.runsOutOn == null -> 1f
                        rw.daysLeft == null -> 1f
                        else -> (rw.daysLeft.coerceIn(0, 365) / 365f).coerceAtLeast(0.04f)
                    }
                    val barColor = when {
                        rw.daysLeft != null && rw.daysLeft <= 7 -> sp.loss
                        rw.daysLeft != null && rw.daysLeft <= 30 -> sp.orange
                        else -> sp.gain
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(rw.method.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = sp.label)
                            Text(
                                BillingEngine.formatMoney(rw.currentBalance, rw.method.currency, hideAmounts),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = sp.label,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { pct },
                            color = barColor,
                            trackColor = sp.card2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                        )
                        Text(
                            text = if (rw.runsOutOn != null) {
                                "可扣 ${rw.coveredCharges} 期 · 预计 ${BillingEngine.formatDate(rw.runsOutOn)} 不足"
                            } else {
                                "未来 12 个月余额充足"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = sp.label3,
                        )
                    }
                }
                if (otherMethods.isNotEmpty()) {
                    Text(
                        "其他方式：${otherMethods.joinToString("、") { it.name }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = sp.label3,
                    )
                }
            }
        }
    }
}

/**
 * Web-aligned Bottom Tips & Facts Strip (matching Web Image 9):
 * Colored dot + kicker ("警告" / "提示" / "一个事实"), bold title, body, and bottom clickable icon shortcuts.
 */
@Composable
private fun InsightsStrip(
    insights: List<InsightItem>,
    onOpenDetail: (SubscriptionDto) -> Unit,
    onOpenWallet: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        insights.forEach { item ->
            val (dotColor, kicker) = when (item.tone) {
                "warn" -> sp.orange to "警告"
                "good" -> sp.gain to "一个事实"
                else -> sp.accent to "提示"
            }
            SubPulseCard(
                onClick = {
                    when {
                        item.href == "WALLET" -> onOpenWallet()
                        item.subs.size == 1 -> onOpenDetail(item.subs.first())
                        item.sub != null -> onOpenDetail(item.sub)
                    }
                },
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Text(
                            text = kicker,
                            style = MaterialTheme.typography.labelSmall,
                            color = sp.label2,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = sp.label,
                    )
                    Text(
                        text = item.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = sp.label2,
                        lineHeight = 19.sp,
                    )
                    if (item.subs.isNotEmpty() || item.methods.isNotEmpty()) {
                        Row(
                            modifier = Modifier.padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            item.methods.take(3).forEach { _ ->
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(sp.card2)
                                        .clickable { onOpenWallet() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.AccountBalanceWallet,
                                        contentDescription = "钱包",
                                        tint = sp.accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            item.subs.take(6).forEach { s ->
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onOpenDetail(s) },
                                ) {
                                    SubAvatar(sub = s, size = 28.dp, whiteTile = true)
                                }
                            }
                            if (item.subs.size > 6) {
                                Text("+${item.subs.size - 6}", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                            }
                        }
                    }
                }
            }
        }
    }
}
