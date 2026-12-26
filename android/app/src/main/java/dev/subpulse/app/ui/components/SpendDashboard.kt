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
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import java.time.LocalDate

@Composable
internal fun SpendDashboard(
    subs: List<SubscriptionDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    history: FxHistoryMap,
    today: LocalDate,
    masked: Boolean,
    initialPeriod: BoardPeriod = BoardPeriod.MONTH,
    initialMetric: BoardMetric? = null,
    onOpenDetail: (SubscriptionDto) -> Unit,
    periodState: MutableState<BoardPeriod>? = null,
    expandedState: MutableState<BoardMetric?>? = null,
) {
    val sp = LocalSubPulseColors.current
    val palette = remember(sp) { BoardPalette.from(sp) }
    val localPeriod = rememberSaveable { mutableStateOf(initialPeriod) }
    val localExpanded = rememberSaveable { mutableStateOf(initialMetric) }
    var period by periodState ?: localPeriod
    var expanded by expandedState ?: localExpanded
    val board = remember(subs, settings, fx, history, today, period) {
        SpendBoard.load(period, today, subs, settings, fx, history)
    }
    BackHandler(expanded != null) { expanded = null }
    SubPulseCard(cornerRadius = 20.dp) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(sp.card2)
                    .border(0.6.dp, sp.border, CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                BoardPeriod.entries.forEach { option ->
                    val selected = period == option
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 34.dp)
                            .clip(CircleShape)
                            .background(if (selected) sp.card else Color.Transparent)
                            .then(if (selected) Modifier.border(0.6.dp, sp.border, CircleShape) else Modifier)
                            .selectable(selected, role = Role.Tab) { period = option },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            option.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) sp.label else sp.label2,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
            AnimatedContent(targetState = expanded, label = "展开订阅指标") { metric ->
                val progress = remember(period, metric) { Animatable(0f) }
                LaunchedEffect(progress) { progress.animateTo(1f, tween(if (metric == null) 440 else 900)) }
                if (metric == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BoardMetric.entries.chunked(2).forEachIndexed { index, pair ->
                            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { tile ->
                                    val weight = if (index == 0 && tile == BoardMetric.TOTAL) 1.35f else 1f
                                    BoardCard(board, tile, settings, masked, palette, Modifier.weight(weight).fillMaxHeight(), { progress.value }) {
                                        expanded = tile
                                    }
                                }
                            }
                        }
                    }
                } else {
                    BoardDetails(board, metric, settings, masked, palette, { progress.value }, onOpenDetail) { expanded = null }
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
private fun BoardHeader(metric: BoardMetric, expanded: Boolean, palette: BoardPalette) {
    val icon = when (metric) {
        BoardMetric.TOTAL -> Icons.Rounded.Bolt
        BoardMetric.ACTIVITY -> Icons.Rounded.CalendarMonth
        BoardMetric.PAID -> Icons.Rounded.Done
        BoardMetric.PENDING -> Icons.Rounded.Schedule
    }
    val tint = palette.tint(metric)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(22.dp).background(tint.copy(alpha = .12f), CircleShape).padding(4.dp), tint)
        Text(metric.label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = palette.muted)
        Icon(
            if (expanded) Icons.Rounded.Close else Icons.Rounded.NorthEast,
            if (expanded) "收起明细" else null,
            Modifier.size(if (expanded) 20.dp else 14.dp),
            palette.muted,
        )
    }
}

@Composable
private fun BoardCard(
    board: SpendBoard,
    metric: BoardMetric,
    settings: SyncedSettingsDto,
    masked: Boolean,
    palette: BoardPalette,
    modifier: Modifier,
    progress: () -> Float,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(palette.tile)
            .border(0.6.dp, palette.border, shape)
            .clickable(onClick = onClick)
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BoardHeader(metric, false, palette)
        val value = board.value(metric, settings, masked, true)
        Text(
            value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = if (value.length > 8) 17.sp else 21.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.weight(1f).height(42.dp)) { drawBoardChart(board, metric, masked, progress(), palette) }
            if (metric == BoardMetric.PAID) {
                Text(
                    "${board.paid.size}/${board.entries.size} 笔",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = palette.tint(metric),
                )
            }
        }
    }
}

@Composable
private fun BoardDetails(
    board: SpendBoard,
    metric: BoardMetric,
    settings: SyncedSettingsDto,
    masked: Boolean,
    palette: BoardPalette,
    progress: () -> Float,
    onOpenDetail: (SubscriptionDto) -> Unit,
    close: () -> Unit,
) {
    val rows = board.rows(metric)
    var limit by rememberSaveable(board.period, metric) { mutableIntStateOf(5) }
    val shape = RoundedCornerShape(14.dp)
    val tint = palette.tint(metric)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.tile)
            .border(0.8.dp, palette.border, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.clickable(onClick = close).padding(vertical = 4.dp)) { BoardHeader(metric, true, palette) }
        Text(
            board.value(metric, settings, masked, false),
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            color = palette.text,
        )
        val counts = masked || metric == BoardMetric.ACTIVITY
        val range = if (board.days == 1) "${board.start} · 逐笔" else "${board.start} 至 ${board.end}"
        Text("$range · 累计" + if (counts) "笔数" else settings.baseCurrency, style = MaterialTheme.typography.labelSmall, color = palette.muted)
        if (rows.isEmpty()) {
            Text("该时段暂无记录", Modifier.padding(vertical = 28.dp), style = MaterialTheme.typography.bodySmall, color = palette.muted)
        } else {
            val values = remember(board, metric, counts) { board.series(metric, counts) }
            Canvas(Modifier.fillMaxWidth().height(98.dp)) { drawCumulative(values, tint, palette, progress()) }
            rows.take(limit).forEach { row ->
                val event = row.event
                Row(
                    Modifier.fillMaxWidth().clickable { onOpenDetail(event.sub) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(event.date.toString().takeLast(5), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = palette.muted)
                    Text(event.sub.name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        BillingEngine.formatSignedExpense(row.amount, settings.baseCurrency, settings.signedAmounts, masked),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                        color = palette.text,
                    )
                }
            }
            if (rows.size > limit) {
                Text("更多记录 ↓", Modifier.clickable { limit += 10 }.padding(8.dp), style = MaterialTheme.typography.labelMedium, color = tint)
            }
        }
    }
}
