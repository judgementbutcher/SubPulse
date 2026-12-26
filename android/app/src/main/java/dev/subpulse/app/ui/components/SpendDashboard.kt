package dev.subpulse.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MultilineChart
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.subpulse.app.data.model.*
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.domain.BoardMetric
import dev.subpulse.app.domain.BoardPeriod
import dev.subpulse.app.domain.SpendBoard
import java.time.LocalDate

@Composable
internal fun SpendDashboard(
    subs: List<SubscriptionDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    history: FxHistoryMap,
    today: LocalDate,
    masked: Boolean,
    initialPeriod: BoardPeriod,
    initialMetric: BoardMetric?,
    onOpenDetail: (SubscriptionDto) -> Unit,
    statement: @Composable () -> Unit,
) {
    var period by rememberSaveable { mutableStateOf(initialPeriod) }
    var expanded by rememberSaveable { mutableStateOf(initialMetric) }
    var showStatement by rememberSaveable { mutableStateOf(false) }
    val board = remember(subs, settings, fx, history, today, period) {
        SpendBoard.load(period, today, subs, settings, fx, history)
    }
    BackHandler(expanded != null || showStatement) {
        expanded = null
        showStatement = false
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(BoardBlack).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.AutoMirrored.Rounded.MultilineChart, null, Modifier.padding(start = 5.dp).size(22.dp), BoardMetric.TOTAL.tint)
            if (showStatement) {
                Text("当月概览", Modifier.weight(1f), color = Color.White, fontSize = 14.sp)
            } else {
                Row(Modifier.weight(1f).clip(CircleShape).background(BoardTile).padding(3.dp)) {
                    BoardPeriod.entries.forEach { option ->
                        val selected = period == option
                        Box(Modifier.weight(1f).heightIn(min = 34.dp).clip(CircleShape)
                            .background(if (selected) Color.White else Color.Transparent)
                            .selectable(selected, role = Role.Tab) { period = option }, contentAlignment = Alignment.Center) {
                            Text(option.label, color = if (selected) BoardBlack else BoardMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            Icon(if (showStatement) Icons.Rounded.GridView else Icons.Rounded.BubbleChart,
                if (showStatement) "返回订阅看板" else "查看月度订阅星图",
                Modifier.size(40.dp).clip(CircleShape).background(BoardTile).clickable {
                    expanded = null
                    showStatement = !showStatement
                }.padding(9.dp), Color.White)
        }
        if (showStatement) {
            statement()
        } else {
            AnimatedContent(targetState = expanded, label = "展开订阅指标") { metric ->
                val progress = remember(period, metric) { Animatable(0f) }
                LaunchedEffect(progress) { progress.animateTo(1f, tween(if (metric == null) 440 else 900)) }
                if (metric == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BoardMetric.entries.chunked(2).forEachIndexed { index, pair ->
                            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { tile ->
                                    val weight = if (index == 0 && tile == BoardMetric.TOTAL) 1.35f else 1f
                                    BoardCard(board, tile, settings, masked, Modifier.weight(weight).fillMaxHeight(), { progress.value }) {
                                        expanded = tile
                                    }
                                }
                            }
                        }
                    }
                } else {
                    BoardDetails(board, metric, settings, masked, { progress.value }, onOpenDetail) { expanded = null }
                }
            }
        }
    }
}

private fun SpendBoard.value(metric: BoardMetric, settings: SyncedSettingsDto, masked: Boolean, compact: Boolean): String {
    if (metric == BoardMetric.ACTIVITY) return "${entries.size} 笔"
    val amount = rows(metric).sumOf { it.amount }
    return if (compact) BillingEngine.formatSignedCompactExpense(amount, settings.baseCurrency, settings.signedAmounts, masked)
    else BillingEngine.formatSignedExpense(amount, settings.baseCurrency, settings.signedAmounts, masked)
}

@Composable
private fun BoardHeader(metric: BoardMetric, expanded: Boolean) {
    val icon = when (metric) {
        BoardMetric.TOTAL -> Icons.Rounded.Bolt
        BoardMetric.ACTIVITY -> Icons.Rounded.CalendarMonth
        BoardMetric.PAID -> Icons.Rounded.Done
        BoardMetric.PENDING -> Icons.Rounded.Schedule
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, null, Modifier.size(22.dp).background(metric.tint.copy(alpha = .12f), CircleShape).padding(4.dp), metric.tint)
        Text(metric.label, Modifier.weight(1f), color = BoardMuted, fontSize = 12.sp, lineHeight = 16.sp)
        Icon(if (expanded) Icons.Rounded.Close else Icons.Rounded.NorthEast,
            if (expanded) "收起明细" else null, Modifier.size(if (expanded) 20.dp else 14.dp), BoardMuted)
    }
}

@Composable
private fun BoardCard(
    board: SpendBoard, metric: BoardMetric, settings: SyncedSettingsDto, masked: Boolean,
    modifier: Modifier, progress: () -> Float, onClick: () -> Unit,
) {
    Column(modifier.clip(RoundedCornerShape(17.dp)).background(BoardTile).clickable(onClick = onClick).padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoardHeader(metric, false)
        val value = board.value(metric, settings, masked, true)
        Text(value, color = Color.White, fontSize = if (value.length > 8) 18.sp else 23.sp, fontWeight = FontWeight.Light, lineHeight = 26.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.weight(1f).height(42.dp)) { drawBoardChart(board, metric, masked, progress()) }
            if (metric == BoardMetric.PAID) {
                Text("${board.paid.size}/${board.entries.size} 笔", color = metric.tint, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun BoardDetails(
    board: SpendBoard, metric: BoardMetric, settings: SyncedSettingsDto, masked: Boolean,
    progress: () -> Float, onOpenDetail: (SubscriptionDto) -> Unit, close: () -> Unit,
) {
    val rows = board.rows(metric)
    var limit by rememberSaveable(board.period, metric) { mutableIntStateOf(5) }
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(BoardTile).border(1.dp, metric.tint.copy(alpha = .25f), shape).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.clickable(onClick = close).padding(vertical = 5.dp)) { BoardHeader(metric, true) }
        Text(board.value(metric, settings, masked, false), color = Color.White, fontSize = 29.sp, lineHeight = 34.sp, fontWeight = FontWeight.Light)
        val counts = masked || metric == BoardMetric.ACTIVITY
        val range = if (board.days == 1) "${board.start} · 逐笔" else "${board.start} 至 ${board.end}"
        Text("$range · 累计" + if (counts) "笔数" else settings.baseCurrency, color = BoardMuted, fontSize = 11.sp)
        if (rows.isEmpty()) {
            Text("该时段暂无记录", Modifier.padding(vertical = 32.dp), color = BoardMuted)
        } else {
            val values = remember(board, metric, counts) { board.series(metric, counts) }
            Canvas(Modifier.fillMaxWidth().height(98.dp)) { drawCumulative(values, metric.tint, progress()) }
            rows.take(limit).forEach { row ->
                val event = row.event
                Row(Modifier.fillMaxWidth().clickable { onOpenDetail(event.sub) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(event.date.toString().takeLast(5), color = BoardMuted, fontSize = 11.sp)
                    Text(event.sub.name, Modifier.weight(1f), color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(BillingEngine.formatSignedExpense(row.amount, settings.baseCurrency, settings.signedAmounts, masked), color = metric.tint, fontSize = 13.sp)
                }
            }
            if (rows.size > limit) Text("更多记录 ↓", Modifier.clickable { limit += 10 }.padding(8.dp), color = metric.tint)
        }
    }
}
