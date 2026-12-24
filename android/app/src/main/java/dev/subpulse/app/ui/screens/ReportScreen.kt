package dev.subpulse.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.domain.LayoutEngines
import dev.subpulse.app.ui.components.CircleActionButton
import dev.subpulse.app.ui.components.EmptyStateCard
import dev.subpulse.app.ui.components.MetricTile
import dev.subpulse.app.ui.components.SegmentedControl
import dev.subpulse.app.ui.components.SubAvatar
import dev.subpulse.app.ui.components.SubPulseCard
import dev.subpulse.app.ui.components.SubPulseTopBar
import dev.subpulse.app.ui.theme.CategoryPalette
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.ui.theme.categoryColor
import java.time.LocalDate
import kotlin.math.abs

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
    hideAmounts: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val today = LocalDate.now()
    val base = settings.baseCurrency
    val curYear = today.year
    var selectedYear by remember { mutableIntStateOf(curYear) }
    var compTab by remember { mutableStateOf("category") } // "category" | "method" | "currency" | "cycle"
    var pickedMonth by remember { mutableIntStateOf(today.monthValue) }

    val methodMap = remember(methods) { methods.associateBy { it.id } }

    val yearCharges = remember(subs, selectedYear) {
        BillingEngine.chargesBetween(subs, LocalDate.of(selectedYear, 1, 1), LocalDate.of(selectedYear, 12, 31), today)
    }
    val prevYearCharges = remember(subs, selectedYear) {
        BillingEngine.chargesBetween(subs, LocalDate.of(selectedYear - 1, 1, 1), LocalDate.of(selectedYear - 1, 12, 31), today)
    }

    val yearTotal = remember(yearCharges, base, fx) { yearCharges.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) } }
    val yearPaid = remember(yearCharges, base, fx) { yearCharges.filter { !it.projected }.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) } }
    val yearProjected = remember(yearCharges, base, fx) { yearCharges.filter { it.projected }.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) } }
    val prevTotal = remember(prevYearCharges, base, fx) { prevYearCharges.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) } }
    val yoyDelta = yearTotal - prevTotal

    val monthlyBars = remember(yearCharges, base, fx) {
        (1..12).map { m ->
            val list = yearCharges.filter { it.date.monthValue == m }
            val paid = list.filter { !it.projected }.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) }
            val proj = list.filter { it.projected }.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) }
            Triple(m, paid, proj)
        }
    }
    val maxBar = (monthlyBars.maxOfOrNull { it.second + it.third } ?: 1.0).coerceAtLeast(1.0)
    val peakMonth = monthlyBars.maxByOrNull { it.second + it.third }

    // Two-level Treemap groups matching Screenshot 3 ("钱花在哪")
    val treemapGroups = remember(yearCharges, compTab, base, fx, methodMap) {
        yearCharges.groupBy { ev ->
            when (compTab) {
                "method" -> ev.sub.methodId?.let { methodMap[it]?.name } ?: "未指定方式"
                "currency" -> ev.currency.uppercase()
                "cycle" -> when {
                    ev.sub.cycle.unit == "day" -> "按天保活"
                    ev.sub.cycle.unit == "year" && ev.sub.cycle.every >= 2 -> "多年付"
                    ev.sub.cycle.unit == "year" -> "年付"
                    ev.sub.cycle.unit == "month" && ev.sub.cycle.every >= 3 -> "季 / 半年付"
                    ev.sub.cycle.unit == "lifetime" -> "买断"
                    else -> "月 / 周付"
                }
                else -> ev.sub.category
            }
        }.entries.mapIndexed { idx, (groupName, events) ->
            val mergedSubs = events.groupBy { it.sub.id }
                .values
                .map { subEvents ->
                    val s = subEvents.first().sub
                    val v = subEvents.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) }
                    s to v
                }
                .filter { it.second > 0.005 }
                .sortedByDescending { it.second }
            val total = mergedSubs.sumOf { it.second }
            val col = if (compTab == "category") categoryColor(groupName) else CategoryPalette[idx % CategoryPalette.size]
            TreemapGroup(groupName, total, col, mergedSubs)
        }.filter { it.total > 0.005 }
            .sortedByDescending { it.total }
    }
    val compTotal = treemapGroups.sumOf { it.total }.coerceAtLeast(0.01)

    val topSubs = remember(subs, base, fx) {
        subs.filter { BillingEngine.isActive(it) }
            .map { it to BillingEngine.monthlyCost(it, base, fx, today) }
            .sortedByDescending { it.second }
            .take(5)
    }
    val stoppedSubs = remember(subs) { subs.filter { BillingEngine.isStopped(it) } }
    val dropSubs = remember(subs) { subs.filter { BillingEngine.isActive(it) && it.planToDrop == true } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sp.bg),
    ) {
        SubPulseTopBar(
            title = "报告",
            subtitle = "${selectedYear} 年度账目分析",
            onOpenDrawer = onOpenDrawer,
            actions = {
                CircleActionButton(onClick = { selectedYear-- }) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一年", tint = sp.label, modifier = Modifier.size(20.dp))
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = sp.card2,
                ) {
                    Text(
                        "$selectedYear",
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        color = sp.label,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    )
                }
                CircleActionButton(onClick = { if (selectedYear <= curYear) selectedYear++ }) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "下一年", tint = sp.label, modifier = Modifier.size(20.dp))
                }
            },
        )

        if (subs.isEmpty()) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateCard(
                    icon = Icons.Rounded.BarChart,
                    title = "暂无可分析的数据",
                    body = "添加或同步订阅后，这里将展示年度支出走势、「钱花在哪」方块图与账本体检。",
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Annual Hero Overview
                item {
                    SubPulseCard {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${selectedYear} 年总支出", style = MaterialTheme.typography.labelLarge, color = sp.label2)
                                if (!hideAmounts && prevTotal > 0.01) {
                                    val up = yoyDelta > 0.5
                                    Text(
                                        (if (up) "↑ " else "↓ ") + BillingEngine.formatCompactMoney(abs(yoyDelta), base) + " 同比",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (up) sp.loss else sp.gain,
                                    )
                                }
                            }
                            Text(
                                BillingEngine.formatSignedExpense(yearTotal, base, settings.signedAmounts, hideAmounts),
                                style = MaterialTheme.typography.headlineLarge,
                                color = sp.label,
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MetricTile("已支付", BillingEngine.formatCompactMoney(yearPaid, base, hideAmounts), modifier = Modifier.weight(1f))
                                MetricTile("预计待付", BillingEngine.formatCompactMoney(yearProjected, base, hideAmounts), modifier = Modifier.weight(1f))
                                MetricTile(
                                    "峰值月",
                                    peakMonth?.let { "${it.first}月" } ?: "—",
                                    peakMonth?.let { BillingEngine.formatCompactMoney(it.second + it.third, base, hideAmounts) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // 2. Screenshot 3 "钱花在哪" Squarified Treemap Card!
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

                // 3. 12-Month Cash Flow Bar Chart
                item {
                    val selBar = monthlyBars.getOrNull(pickedMonth - 1)
                    SubPulseCard {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("逐月现金流", style = MaterialTheme.typography.titleMedium, color = sp.label)
                                selBar?.let { (m, paid, proj) ->
                                    Text(
                                        "${m}月 · ${BillingEngine.formatMoney(paid + proj, base, hideAmounts)}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = sp.accent,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(116.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                monthlyBars.forEach { (m, paid, proj) ->
                                    val total = paid + proj
                                    val isSel = m == pickedMonth
                                    val totalRatio = (total / maxBar).toFloat().coerceIn(0f, 1f)
                                    val paidRatio = (paid / maxBar).toFloat().coerceIn(0f, 1f)
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { pickedMonth = m },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .height(92.dp)
                                                .fillMaxWidth(),
                                            contentAlignment = Alignment.BottomCenter,
                                        ) {
                                            Canvas(modifier = Modifier.width(14.dp).height(88.dp)) {
                                                val totalH = (size.height * totalRatio).coerceAtLeast(if (total > 0) 3.dp.toPx() else 0f)
                                                val paidH = (size.height * paidRatio)
                                                if (totalH > 0f) {
                                                    if (proj > 0.01) {
                                                        drawRoundRect(
                                                            color = sp.card2,
                                                            topLeft = Offset(0f, size.height - totalH),
                                                            size = Size(size.width, totalH),
                                                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                                        )
                                                        drawRoundRect(
                                                            color = if (isSel) sp.accent else sp.border,
                                                            topLeft = Offset(0f, size.height - totalH),
                                                            size = Size(size.width, totalH),
                                                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                                            style = Stroke(width = 1.dp.toPx()),
                                                        )
                                                    }
                                                    if (paidH > 0f) {
                                                        drawRoundRect(
                                                            color = if (isSel) sp.accentSolid else sp.chartInk.copy(alpha = 0.80f),
                                                            topLeft = Offset(0f, size.height - paidH),
                                                            size = Size(size.width, paidH),
                                                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "$m",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSel) sp.accent else sp.label3,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Top Subscriptions Ranking
                if (topSubs.isNotEmpty()) {
                    item {
                        SubPulseCard {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("月均开销排行", style = MaterialTheme.typography.titleMedium, color = sp.label)
                                topSubs.forEach { (sub, monthly) ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onOpenDetail(sub) }
                                            .padding(vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        SubAvatar(sub = sub, size = 32.dp)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(sub.name, style = MaterialTheme.typography.bodyMedium, color = sp.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(sub.category, style = MaterialTheme.typography.labelSmall, color = sp.label3)
                                        }
                                        Text(
                                            "${BillingEngine.formatMoney(monthly, base, hideAmounts)}/月",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                            fontWeight = FontWeight.SemiBold,
                                            color = sp.label,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Checkup
                if (dropSubs.isNotEmpty() || stoppedSubs.isNotEmpty()) {
                    item {
                        val dropYearSave = dropSubs.sumOf { BillingEngine.monthlyCost(it, base, fx, today) * 12.0 }
                        SubPulseCard {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("账本体检与停用", style = MaterialTheme.typography.titleMedium, color = sp.label)
                                if (dropSubs.isNotEmpty()) {
                                    Text(
                                        "计划放生 ${dropSubs.size} 项：取消后预计每年节省 ${BillingEngine.formatMoney(dropYearSave, base, hideAmounts)}。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = sp.orange,
                                    )
                                }
                                if (stoppedSubs.isNotEmpty()) {
                                    Text(
                                        "已退订 / 终止共 ${stoppedSubs.size} 项（${stoppedSubs.take(3).joinToString("、") { it.name }}）。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = sp.label2,
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

/**
 * Pixel-faithful replica of Web Report "钱花在哪" Squarified Treemap (Screenshot 3):
 * - Header: "钱花在哪" + pill tabs (分类 | 支付 | 币种 | 周期)
 * - Two-level squarified treemap with group header bar (% + amount) and nested subscription tiles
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("钱花在哪", style = MaterialTheme.typography.titleMedium, color = sp.label)
            }
            SegmentedControl(
                options = listOf(
                    "category" to "分类",
                    "method" to "支付",
                    "currency" to "币种",
                    "cycle" to "周期",
                ),
                selected = compTab,
                onSelect = onSelectTab,
            )

            if (groups.isEmpty()) {
                Text("该年度暂无支出数据。", style = MaterialTheme.typography.bodySmall, color = sp.label3)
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
                        val pct = ((group.total / total) * 100.0).toInt().coerceIn(1, 100)
                        val showHeader = gr.h >= 46f && gr.w >= 72f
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
                                        if (gr.w >= 115f) {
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
                                        val showName = sr.w >= 68f && sr.h >= 66f
                                        val showAmt = sr.w >= 64f && sr.h >= 84f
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
                                                if (minSide >= 24f) {
                                                    SubAvatar(sub = sub, size = iconSize, whiteTile = true)
                                                }
                                                if (showName) {
                                                    Spacer(Modifier.height(4.dp))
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
