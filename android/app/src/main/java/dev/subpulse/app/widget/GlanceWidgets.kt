package dev.subpulse.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.subpulse.app.MainActivity
import dev.subpulse.app.SubPulseApp
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.ui.theme.categoryColor
import java.time.LocalDate
import java.time.YearMonth

object WidgetUpdater {
    suspend fun refreshAll(context: Context) {
        UpcomingRenewalsWidget().updateAll(context)
        SpendSummaryWidget().updateAll(context)
        SpendBoardWidget().updateAll(context)
    }
}

class ToggleWidgetMaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as SubPulseApp
        app.secureStore.widgetHideAmounts = !app.secureStore.widgetHideAmounts
        WidgetUpdater.refreshAll(context)
    }
}

private val WidgetObsidian = Color(0xFF141413)
private val WidgetSurface = Color(0xFF1F1F1D)
private val WidgetText = Color(0xFFF5F5F0)
private val WidgetMuted = Color(0xFF9C9A93)
private val WidgetAccent = Color(0xFF818CF8)
private val WidgetDanger = Color(0xFFFF7B7F)

/**
 * Widget 1 (对应图 2 — 概览账单 + 订阅气泡卡片风格):
 * Dark obsidian statement card showing current month spend, pending/count/daily/active KPIs,
 * and top subscription bubble badges.
 */
class SpendSummaryWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as SubPulseApp
        val subs = app.repository.getAllSubscriptions()
        val settings = app.repository.getSettings()
        val fx = app.repository.getFx()
        val fxHistory = app.repository.getFxHistory()
        val today = BillingEngine.todayIn(settings.timezone)
        val ym = YearMonth.from(today)
        val base = settings.baseCurrency
        val stmt = BillingEngine.monthSpendSummary(subs, base, fx, ym, today, fxHistory)
        val activeSubs = subs.filter { BillingEngine.isBilling(it, today, subs) }
        val topBubbles = activeSubs.map { it to BillingEngine.monthlyCostFull(it, base, fx, today, subs) }
            .filter { it.second > 0.005 }
            .sortedByDescending { it.second }
            .take(4)

        provideContent {
            val masked = app.secureStore.amountMaskFlow.collectAsState().value
            GlanceTheme {
                StatementWidgetContent(
                    totalText = BillingEngine.formatSignedExpense(stmt.total, base, settings.signedAmounts, masked),
                    pendingText = BillingEngine.formatCompactMoney(stmt.projected, base, masked),
                    dailyText = BillingEngine.formatCompactMoney(stmt.total / ym.lengthOfMonth().coerceAtLeast(1), base, masked),
                    count = stmt.count,
                    activeCount = activeSubs.size,
                    topBubbles = topBubbles,
                    base = base,
                    signed = settings.signedAmounts,
                    masked = masked,
                )
            }
        }
    }
}

@Composable
private fun StatementWidgetContent(
    totalText: String,
    pendingText: String,
    dailyText: String,
    count: Int,
    activeCount: Int,
    topBubbles: List<Pair<SubscriptionDto, Double>>,
    base: String,
    signed: Boolean,
    masked: Boolean,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetObsidian)
            .cornerRadius(22.dp)
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "当月订阅支出",
                style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 11.sp, fontWeight = FontWeight.Medium),
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(
                text = if (masked) "显示" else "打码",
                style = TextStyle(color = ColorProvider(WidgetAccent), fontSize = 11.sp),
                modifier = GlanceModifier
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .clickable(actionRunCallback<ToggleWidgetMaskAction>()),
            )
        }
        Spacer(GlanceModifier.height(4.dp))
        Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            // Left: Statement figure + 2x2 KPIs
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = totalText,
                    style = TextStyle(color = ColorProvider(WidgetText), fontSize = 23.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height(8.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text("待扣款", style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 10.sp))
                        Text(pendingText, style = TextStyle(color = ColorProvider(WidgetText), fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    }
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text("笔数", style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 10.sp))
                        Text("$count", style = TextStyle(color = ColorProvider(WidgetText), fontSize = 12.sp, fontWeight = FontWeight.Bold))
                    }
                }
                Spacer(GlanceModifier.height(4.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text("每天", style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 10.sp))
                        Text(dailyText, style = TextStyle(color = ColorProvider(WidgetText), fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    }
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text("计费中", style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 10.sp))
                        Text("$activeCount", style = TextStyle(color = ColorProvider(WidgetText), fontSize = 12.sp, fontWeight = FontWeight.Bold))
                    }
                }
            }

            if (topBubbles.isNotEmpty()) {
                Spacer(GlanceModifier.width(10.dp))
                // Right: Bubble-style top subscriptions cluster
                Column(verticalAlignment = Alignment.CenterVertically) {
                    topBubbles.chunked(2).forEach { pair ->
                        Row {
                            pair.forEach { (sub, amt) ->
                                val tint = categoryColor(sub.category)
                                Column(
                                    modifier = GlanceModifier
                                        .padding(3.dp)
                                        .size(48.dp)
                                        .background(WidgetSurface)
                                        .cornerRadius(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = GlanceModifier
                                            .size(20.dp)
                                            .background(tint)
                                            .cornerRadius(6.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = sub.name.take(1).uppercase(),
                                            style = TextStyle(color = ColorProvider(Color.White), fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                        )
                                    }
                                    Text(
                                        text = BillingEngine.formatCompactMoney(amt, base, masked),
                                        style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 8.sp),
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

/**
 * Widget 2 (对应图 3 — 报告「钱花在哪」色块矩阵 + 近期续费):
 * Dark obsidian card featuring color-blocked category treemap tiles (% + spend)
 * and upcoming renewals countdown.
 */
class UpcomingRenewalsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as SubPulseApp
        val subs = app.repository.getAllSubscriptions()
        val settings = app.repository.getSettings()
        val fx = app.repository.getFx()
        val today = BillingEngine.todayIn(settings.timezone)
        val base = settings.baseCurrency

        val active = subs.filter { BillingEngine.isBilling(it, today, subs) }
        val catBlocks = active.groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { BillingEngine.monthlyCost(it, base, fx, today, subs) } }
            .entries.filter { it.value > 0.005 }
            .sortedByDescending { it.value }
            .take(4)
        val totalMrr = catBlocks.sumOf { it.value }.coerceAtLeast(0.01)

        val upcoming = active.mapNotNull { sub ->
            val due = BillingEngine.nextDueDate(sub, today, subs) ?: return@mapNotNull null
            Triple(sub, due, BillingEngine.daysUntil(due, today))
        }.sortedBy { it.second }.take(2)

        provideContent {
            val masked = app.secureStore.amountMaskFlow.collectAsState().value
            GlanceTheme {
                TreemapWidgetContent(
                    catBlocks = catBlocks.map { it.key to it.value },
                    totalMrr = totalMrr,
                    upcoming = upcoming,
                    base = base,
                    signed = settings.signedAmounts,
                    masked = masked,
                )
            }
        }
    }
}

@Composable
private fun TreemapWidgetContent(
    catBlocks: List<Pair<String, Double>>,
    totalMrr: Double,
    upcoming: List<Triple<SubscriptionDto, LocalDate, Long>>,
    base: String,
    signed: Boolean,
    masked: Boolean,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetObsidian)
            .cornerRadius(22.dp)
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "钱花在哪 · 近期续费",
                style = TextStyle(color = ColorProvider(WidgetText), fontSize = 12.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(
                text = if (masked) "显示" else "打码",
                style = TextStyle(color = ColorProvider(WidgetAccent), fontSize = 11.sp),
                modifier = GlanceModifier
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .clickable(actionRunCallback<ToggleWidgetMaskAction>()),
            )
        }

        Spacer(GlanceModifier.height(8.dp))

        if (catBlocks.isEmpty()) {
            Text(
                text = "暂无在用订阅，点击进入 SubPulse 添加或同步",
                style = TextStyle(color = ColorProvider(WidgetMuted), fontSize = 12.sp),
            )
        } else {
            // Color-blocked category grid inspired by Screenshot 3 Treemap
            Row(modifier = GlanceModifier.fillMaxWidth().height(56.dp)) {
                catBlocks.take(2).forEachIndexed { idx, (cat, v) ->
                    val pct = ((v / totalMrr) * 100.0).toInt().coerceIn(1, 100)
                    if (idx > 0) Spacer(GlanceModifier.width(5.dp))
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .fillMaxHeight()
                            .background(categoryColor(cat))
                            .cornerRadius(10.dp)
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(modifier = GlanceModifier.fillMaxWidth()) {
                            Text(
                                text = cat,
                                style = TextStyle(color = ColorProvider(Color.White), fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                modifier = GlanceModifier.defaultWeight(),
                                maxLines = 1,
                            )
                            Text(
                                text = "$pct%",
                                style = TextStyle(color = ColorProvider(Color.White.copy(alpha = 0.85f)), fontSize = 10.sp),
                            )
                        }
                        Spacer(GlanceModifier.height(2.dp))
                        Text(
                            text = BillingEngine.formatSignedExpense(v, base, signed, masked) + "/月",
                            style = TextStyle(color = ColorProvider(Color.White.copy(alpha = 0.92f)), fontSize = 11.sp),
                            maxLines = 1,
                        )
                    }
                }
            }

            if (catBlocks.size > 2) {
                Spacer(GlanceModifier.height(5.dp))
                Row(modifier = GlanceModifier.fillMaxWidth().height(30.dp)) {
                    catBlocks.drop(2).take(2).forEachIndexed { idx, (cat, v) ->
                        val pct = ((v / totalMrr) * 100.0).toInt().coerceIn(1, 100)
                        if (idx > 0) Spacer(GlanceModifier.width(5.dp))
                        Row(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .fillMaxHeight()
                                .background(categoryColor(cat))
                                .cornerRadius(8.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$cat $pct%",
                                style = TextStyle(color = ColorProvider(Color.White), fontSize = 10.sp, fontWeight = FontWeight.Medium),
                                modifier = GlanceModifier.defaultWeight(),
                                maxLines = 1,
                            )
                            Text(
                                text = BillingEngine.formatCompactMoney(v, base, masked),
                                style = TextStyle(color = ColorProvider(Color.White.copy(alpha = 0.9f)), fontSize = 10.sp),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (upcoming.isNotEmpty()) {
                Spacer(GlanceModifier.height(8.dp))
                upcoming.forEach { (sub, due, days) ->
                    val price = BillingEngine.formatMoney(BillingEngine.priceAt(sub, due), sub.currency, masked)
                    val countdown = BillingEngine.relativeDueLabel(days)
                    Row(
                        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = (if (sub.planToDrop == true) "[放生] " else "") + sub.name,
                            style = TextStyle(color = ColorProvider(WidgetText), fontSize = 11.sp, fontWeight = FontWeight.Medium),
                            modifier = GlanceModifier.defaultWeight(),
                            maxLines = 1,
                        )
                        Text(
                            text = "$countdown · $price",
                            style = TextStyle(
                                color = ColorProvider(if (sub.planToDrop == true || days <= 3) WidgetDanger else WidgetMuted),
                                fontSize = 10.sp,
                            ),
                        )
                    }
                }
            }
        }
    }
}

class UpcomingRenewalsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UpcomingRenewalsWidget()
}

class SpendSummaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SpendSummaryWidget()
}
