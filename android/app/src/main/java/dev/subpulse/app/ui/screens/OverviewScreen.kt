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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.domain.InsightItem
import dev.subpulse.app.domain.LayoutEngines
import dev.subpulse.app.domain.MonthSpendSummary
import dev.subpulse.app.ui.components.CircleActionButton
import dev.subpulse.app.ui.components.EmptyStateCard
import dev.subpulse.app.ui.components.PrimaryPillButton
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubAvatar
import dev.subpulse.app.ui.components.SubPulseCard
import dev.subpulse.app.ui.components.SubPulseTopBar
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.ui.theme.categoryColor
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@Composable
fun OverviewScreen(
    subs: List<SubscriptionDto>,
    methods: List<PaymentMethodDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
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
) {
    val sp = LocalSubPulseColors.current
    val today = LocalDate.now()
    val ym = YearMonth.from(today)
    val base = settings.baseCurrency
    val activeSubs = remember(subs) { subs.filter { BillingEngine.isActive(it) } }
    val stmt = remember(subs, base, fx) { BillingEngine.monthSpendSummary(subs, base, fx, ym, today) }
    val insights = remember(subs, methods, settings, fx) { BillingEngine.computeInsights(subs, methods, settings, fx, today) }

    val bubbleEntries = remember(activeSubs, base, fx) {
        activeSubs.map { s -> s to BillingEngine.monthlyCost(s, base, fx, today) }
            .filter { it.second > 0.005 }
            .sortedByDescending { it.second }
            .take(10)
    }

    val timelineGroups = remember(subs) {
        BillingEngine.chargesBetween(subs, today.minusDays(14), today.plusDays(30), today)
            .groupBy { it.date }
            .entries
            .sortedBy { it.key }
    }

    val dueSoon = remember(subs) {
        BillingEngine.chargesBetween(subs, today, today.plusDays(30), today)
            .filter { it.amount > 0 }
    }
    val thisWeek = remember(dueSoon) { dueSoon.filter { BillingEngine.daysUntil(it.date, today) <= 6 } }
    val laterSoon = remember(dueSoon) { dueSoon.filter { BillingEngine.daysUntil(it.date, today) > 6 }.take(8) }
    val dueSoonTotal = remember(dueSoon, base, fx) {
        dueSoon.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) }
    }

    val walletRunways = remember(methods, subs, fx) {
        methods.mapNotNull { BillingEngine.runwayFor(it, subs, fx, today) }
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
                    // 1. Screenshot 2 Web Statement Card + Packed Bubble Star Map
                    item {
                        StatementHeroCard(
                            stmt = stmt,
                            activeCount = activeSubs.size,
                            bubbles = bubbleEntries,
                            base = base,
                            signedAmounts = settings.signedAmounts,
                            hideAmounts = hideAmounts,
                            ym = ym,
                            onOpenDetail = onOpenDetail,
                        )
                    }

                    // 2. Horizontal Charge Timeline
                    if (timelineGroups.isNotEmpty()) {
                        item {
                            ChargeTimelineCard(
                                groups = timelineGroups,
                                today = today,
                                base = base,
                                fx = fx,
                                hideAmounts = hideAmounts,
                                onOpenDetail = onOpenDetail,
                            )
                        }
                    }

                    // 3. Monthly Stacked Spending Bar Chart
                    item {
                        MonthlySpendingCard(
                            subs = subs,
                            base = base,
                            fx = fx,
                            today = today,
                            hideAmounts = hideAmounts,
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

                    // 6. Insights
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
 * Pixel-faithful replica of Web Overview Statement Card (Screenshot 2):
 * - Top: "当月订阅支出", big split-decimal total, red/green MoM delta pill, cumulative step-area sparkline, 2x2 KPI grid
 * - Bottom: Packed Bubble Constellation ("订阅星图") with translucent dark circles, crisp white icon tiles & amounts
 */
@Composable
private fun StatementHeroCard(
    stmt: MonthSpendSummary,
    activeCount: Int,
    bubbles: List<Pair<SubscriptionDto, Double>>,
    base: String,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    ym: YearMonth,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val perDay = stmt.total / ym.lengthOfMonth().coerceAtLeast(1)
    val deltaUp = stmt.deltaVsLastMonth > 0.5
    val deltaDown = stmt.deltaVsLastMonth < -0.5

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
            Text(
                text = "当月订阅支出",
                style = MaterialTheme.typography.bodySmall,
                color = sp.statementMuted,
            )

            // Large bold integer + slightly smaller decimal matching Screenshot 2 (-¥98.58)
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
                        color = if (deltaUp) Color(0xFFFF7B7F) else Color(0xFF4ADE80),
                        containerColor = if (deltaUp) Color(0xFF3A1A1D) else Color(0xFF142E22),
                    )
                    Text("较上月", style = MaterialTheme.typography.labelMedium, color = sp.statementMuted)
                }
            }

            // Cumulative Monochrome Sparkline (matching Screenshot 2)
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

            // 2x2 Clean Metric Grid matching Screenshot 2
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

            // Packed Bubble Constellation ("订阅星图" matching Screenshot 2 right panel!)
            if (bubbles.isNotEmpty()) {
                val packed = remember(bubbles) {
                    LayoutEngines.packCircles(bubbles.map { it.second }, aspect = 1.45)
                }
                val aspectH = packed.firstOrNull()?.aspectHeight ?: 0.65f
                Spacer(Modifier.height(2.dp))
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val boxW = maxWidth
                    val boxH = (boxW * aspectH).coerceIn(150.dp, 240.dp)
                    val scaleW = minOf(boxW, boxH / aspectH.coerceAtLeast(0.3f))
                    val offsetX = (boxW - scaleW) / 2f

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(boxH),
                    ) {
                        packed.forEach { b ->
                            val (sub, monthlyVal) = bubbles[b.index]
                            val diameter = (scaleW * b.r * 2f).coerceAtLeast(40.dp)
                            val left = offsetX + scaleW * (b.x - b.r)
                            val top = scaleW * (b.y - b.r)
                            val iconSize = (diameter * 0.44f).coerceIn(18.dp, 46.dp)
                            val showAmt = diameter >= 64.dp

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
                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    SubAvatar(sub = sub, size = iconSize, whiteTile = true)
                                    if (showAmt) {
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            text = BillingEngine.formatSignedExpense(monthlyVal, base, signedAmounts, hideAmounts),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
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

@Composable
private fun ChargeTimelineCard(
    groups: List<Map.Entry<LocalDate, List<dev.subpulse.app.domain.ChargeEvent>>>,
    today: LocalDate,
    base: String,
    fx: FxTableDto,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val fmt = DateTimeFormatter.ofPattern("MM/dd")
    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("扣款时间线", style = MaterialTheme.typography.titleMedium, color = sp.label)
                Text("近 14 天 → 未来 30 天", style = MaterialTheme.typography.labelSmall, color = sp.label3)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(groups, key = { it.key.toString() }) { (date, events) ->
                    val isToday = date == today
                    val isFuture = date.isAfter(today)
                    val dayTotal = events.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) }
                    Column(
                        modifier = Modifier
                            .width(128.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isToday) sp.accentSoft else sp.card2)
                            .border(
                                width = if (isToday) 1.dp else 0.6.dp,
                                color = if (isToday) sp.accent.copy(alpha = 0.5f) else sp.sep,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { events.firstOrNull()?.let { onOpenDetail(it.sub) } }
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (isToday) "今天" else date.format(fmt),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                                color = if (isToday) sp.accent else sp.label2,
                            )
                            Text(
                                text = if (isFuture) "预计" else "已扣",
                                style = MaterialTheme.typography.labelSmall,
                                color = sp.label3,
                            )
                        }
                        events.take(2).forEach { ev ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SubAvatar(sub = ev.sub, size = 18.dp)
                                Text(
                                    ev.sub.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = sp.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (events.size > 2) {
                            Text("+${events.size - 2} 项", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                        }
                        Text(
                            text = BillingEngine.formatCompactMoney(dayTotal, base, hideAmounts),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = sp.label,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlySpendingCard(
    subs: List<SubscriptionDto>,
    base: String,
    fx: FxTableDto,
    today: LocalDate,
    hideAmounts: Boolean,
) {
    val sp = LocalSubPulseColors.current
    val curYm = YearMonth.from(today)
    val months = remember(curYm) { (-5..2).map { curYm.plusMonths(it.toLong()) } }
    var selectedIdx by remember { mutableIntStateOf(5) }
    var filterCat by remember { mutableStateOf<String?>(null) }

    val buckets = remember(subs, base, fx, filterCat) {
        months.map { ym ->
            val charges = BillingEngine.chargesBetween(subs, ym.atDay(1), ym.atEndOfMonth(), today)
                .filter { filterCat == null || it.sub.category == filterCat }
            val byCat = charges.groupBy { it.sub.category }
                .mapValues { (_, list) -> list.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) } }
                .entries.sortedByDescending { it.value }
            val total = byCat.sumOf { it.value }
            Triple(ym, byCat, total)
        }
    }

    val allCats = remember(subs, base, fx) {
        months.flatMap { ym -> BillingEngine.chargesBetween(subs, ym.atDay(1), ym.atEndOfMonth(), today) }
            .groupBy { it.sub.category }
            .mapValues { (_, list) -> list.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) } }
            .entries.sortedByDescending { it.value }
            .take(6)
    }

    val maxTotal = (buckets.maxOfOrNull { it.third } ?: 1.0).coerceAtLeast(1.0)
    val sel = buckets.getOrNull(selectedIdx)

    SubPulseCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("月度支出趋势", style = MaterialTheme.typography.titleMedium, color = sp.label)
                    sel?.let { (ym, _, total) ->
                        Text(
                            "${ym.year}年${ym.monthValue}月 · ${BillingEngine.formatMoney(total, base, hideAmounts)}" +
                                if (ym.isAfter(curYm)) "（预计）" else "",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = sp.label2,
                        )
                    }
                }
                if (filterCat != null) {
                    TextButton(onClick = { filterCat = null }) {
                        Text("清除筛选", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                buckets.forEachIndexed { idx, (ym, parts, total) ->
                    val isSel = idx == selectedIdx
                    val isFuture = ym.isAfter(curYm)
                    val ratio = (total / maxTotal).toFloat().coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedIdx = idx }
                            .padding(horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .height(98.dp)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .width(20.dp)
                                    .height(94.dp),
                            ) {
                                val barH = (size.height * ratio).coerceAtLeast(if (total > 0) 4.dp.toPx() else 0f)
                                if (barH > 0f) {
                                    if (isFuture) {
                                        drawRoundRect(
                                            color = sp.card2,
                                            topLeft = Offset(0f, size.height - barH),
                                            size = Size(size.width, barH),
                                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                        )
                                        drawRoundRect(
                                            color = if (isSel) sp.accent else sp.border,
                                            topLeft = Offset(0f, size.height - barH),
                                            size = Size(size.width, barH),
                                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                            style = Stroke(width = 1.2.dp.toPx()),
                                        )
                                    } else {
                                        var curBottom = size.height
                                        parts.forEachIndexed { pIdx, (cat, v) ->
                                            val segH = ((v / total).toFloat() * barH).coerceAtLeast(1f)
                                            val top = (curBottom - segH).coerceAtLeast(size.height - barH)
                                            val col = categoryColor(cat).copy(alpha = if (isSel) 1f else 0.78f)
                                            drawRoundRect(
                                                color = col,
                                                topLeft = Offset(0f, top),
                                                size = Size(size.width, (curBottom - top).coerceAtLeast(1f)),
                                                cornerRadius = if (pIdx == parts.lastIndex) CornerRadius(5.dp.toPx(), 5.dp.toPx()) else CornerRadius.Zero,
                                            )
                                            curBottom = top
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${ym.monthValue}月",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSel || ym == curYm) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSel) sp.accent else sp.label3,
                        )
                    }
                }
            }

            if (allCats.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    allCats.forEach { (cat, _) ->
                        val picked = filterCat == cat
                        val col = categoryColor(cat)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (picked) col.copy(alpha = 0.22f) else sp.card2)
                                .border(0.6.dp, if (picked) col else sp.sep, RoundedCornerShape(999.dp))
                                .clickable { filterCat = if (picked) null else cat }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(col))
                            Text(
                                cat,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (picked) sp.label else sp.label2,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DueSoonCard(
    thisWeek: List<dev.subpulse.app.domain.ChargeEvent>,
    later: List<dev.subpulse.app.domain.ChargeEvent>,
    totalCount: Int,
    totalBase: Double,
    methods: List<PaymentMethodDto>,
    base: String,
    fx: FxTableDto,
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
                Text("即将扣款", style = MaterialTheme.typography.titleMedium, color = sp.label)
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
                        DueEventRow(ev, methodMap, base, fx, today, showOriginalCurrency, signedAmounts, hideAmounts) {
                            onOpenDetail(ev.sub)
                        }
                    }
                }
                if (later.isNotEmpty()) {
                    Text("稍后", style = MaterialTheme.typography.labelSmall, color = sp.label3, modifier = Modifier.padding(top = 4.dp))
                    later.forEach { ev ->
                        DueEventRow(ev, methodMap, base, fx, today, showOriginalCurrency, signedAmounts, hideAmounts) {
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
    ev: dev.subpulse.app.domain.ChargeEvent,
    methodMap: Map<String, PaymentMethodDto>,
    base: String,
    fx: FxTableDto,
    today: LocalDate,
    showOriginalCurrency: Boolean,
    signedAmounts: Boolean,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val days = BillingEngine.daysUntil(ev.date, today)
    val urgent = days <= 3 || ev.sub.planToDrop == true
    val methodName = ev.sub.methodId?.let { methodMap[it]?.name }
    val showOrig = showOriginalCurrency || ev.currency.equals(base, ignoreCase = true)
    val mainAmount = if (showOrig) {
        BillingEngine.formatSignedExpense(ev.amount, ev.currency, signedAmounts, hideAmounts)
    } else {
        BillingEngine.formatSignedExpense(BillingEngine.convert(ev.amount, ev.currency, base, fx), base, signedAmounts, hideAmounts)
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
                Text("钱包余额", style = MaterialTheme.typography.titleMedium, color = sp.label)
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

@Composable
private fun InsightsStrip(
    insights: List<InsightItem>,
    onOpenDetail: (SubscriptionDto) -> Unit,
    onOpenWallet: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        insights.forEach { item ->
            val (tint, bg, icon) = when (item.tone) {
                "warn" -> Triple(sp.orange, sp.orangeSoft, Icons.Rounded.Warning)
                "good" -> Triple(sp.gain, sp.gainSoft, Icons.Rounded.CheckCircle)
                else -> Triple(sp.accent, sp.accentSoft, Icons.Rounded.Info)
            }
            SubPulseCard(
                onClick = {
                    when {
                        item.sub != null -> onOpenDetail(item.sub)
                        item.id == "wallet" -> onOpenWallet()
                    }
                },
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, color = sp.label)
                        Text(item.body, style = MaterialTheme.typography.bodySmall, color = sp.label2, lineHeight = 18.sp)
                    }
                }
            }
        }
    }
}
