package dev.subpulse.app.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.domain.ChargeEvent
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

@Composable
fun CalendarScreen(
    subs: List<SubscriptionDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    hideAmounts: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val today = LocalDate.now()
    val base = settings.baseCurrency
    val startSunday = settings.weekStart == 0

    var mode by remember { mutableStateOf("month") } // "month" | "year"
    var currentMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(today) }

    val year = currentMonth.year
    val yearCharges = remember(subs, year) {
        BillingEngine.chargesBetween(subs, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), today)
    }
    val monthCharges = remember(yearCharges, currentMonth) {
        yearCharges.filter { YearMonth.from(it.date) == currentMonth }
    }
    val byDay = remember(monthCharges) { monthCharges.groupBy { it.date } }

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
            contentPadding = PaddingValues(16.dp),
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
                val monthTotal = monthCharges.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) }
                val paidTotal = monthCharges.filter { !it.projected }.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) }
                val projTotal = monthCharges.filter { it.projected }.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("本月合计", BillingEngine.formatCompactMoney(monthTotal, base, hideAmounts), "${monthCharges.size} 笔", modifier = Modifier.weight(1f))
                        MetricTile("已扣", BillingEngine.formatCompactMoney(paidTotal, base, hideAmounts), modifier = Modifier.weight(1f))
                        MetricTile("待扣", BillingEngine.formatCompactMoney(projTotal, base, hideAmounts), modifier = Modifier.weight(1f))
                    }
                }

                item {
                    MonthGridCard(
                        ym = currentMonth,
                        today = today,
                        startSunday = startSunday,
                        selectedDate = selectedDate,
                        byDay = byDay,
                        onSelectDate = { d -> selectedDate = if (selectedDate == d) null else d },
                    )
                }

                val shownList = if (selectedDate != null) byDay[selectedDate].orEmpty() else monthCharges
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = selectedDate?.let { "${it.monthValue}月${it.dayOfMonth}日扣款 (${shownList.size})" }
                                ?: "本月全部扣款 (${shownList.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = sp.label,
                        )
                        if (selectedDate != null) {
                            TextButton(onClick = { selectedDate = null }) {
                                Text("看整月", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                if (shownList.isEmpty()) {
                    item {
                        SubPulseCard {
                            Text(
                                text = if (selectedDate != null) "当天无扣款记录。" else "本月无预计或已扣账单。",
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = sp.label3,
                            )
                        }
                    }
                } else {
                    items(shownList, key = { "${it.sub.id}-${it.date}-${it.amount}" }) { ev ->
                        CalendarChargeRow(ev, base, fx, hideAmounts) { onOpenDetail(ev.sub) }
                    }
                }
            } else {
                // Year View: 12-month grid (3 columns x 4 rows) matching Web Calendar Year mode
                val yearTotal = yearCharges.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) }
                val byMonth = (1..12).map { m ->
                    val ym = YearMonth.of(year, m)
                    val list = yearCharges.filter { it.date.monthValue == m }
                    val sum = list.sumOf { BillingEngine.convert(it.amount, it.currency, base, fx) }
                    Triple(ym, list.size, sum)
                }
                val maxMonth = (byMonth.maxOfOrNull { it.third } ?: 1.0).coerceAtLeast(1.0)

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("${year} 年合计", BillingEngine.formatMoney(yearTotal, base, hideAmounts), modifier = Modifier.weight(1f))
                        MetricTile("总笔数", "${yearCharges.size} 笔", "月均 ${BillingEngine.formatCompactMoney(yearTotal / 12.0, base, hideAmounts)}", modifier = Modifier.weight(1f))
                    }
                }

                val rows = byMonth.chunked(3)
                items(rows) { trio ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        trio.forEach { (ym, count, sum) ->
                            val isCurrent = ym == YearMonth.from(today)
                            SubPulseCard(
                                modifier = Modifier.weight(1f),
                                borderColor = if (isCurrent) sp.accent else sp.border,
                                onClick = {
                                    currentMonth = ym
                                    selectedDate = null
                                    mode = "month"
                                },
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            "${ym.monthValue}月",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isCurrent) sp.accent else sp.label,
                                        )
                                        Text("${count}笔", style = MaterialTheme.typography.labelSmall, color = sp.label3)
                                    }
                                    Text(
                                        BillingEngine.formatCompactMoney(sum, base, hideAmounts),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold,
                                        color = sp.label,
                                        maxLines = 1,
                                    )
                                    LinearProgressIndicator(
                                        progress = { (sum / maxMonth).toFloat().coerceIn(0f, 1f) },
                                        color = if (ym.isAfter(YearMonth.from(today))) sp.label3 else sp.accentSolid,
                                        trackColor = sp.card2,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun MonthGridCard(
    ym: YearMonth,
    today: LocalDate,
    startSunday: Boolean,
    selectedDate: LocalDate?,
    byDay: Map<LocalDate, List<ChargeEvent>>,
    onSelectDate: (LocalDate) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val headers = if (startSunday) listOf("日", "一", "二", "三", "四", "五", "六") else listOf("一", "二", "三", "四", "五", "六", "日")
    val firstDay = ym.atDay(1)
    val offset = if (startSunday) {
        if (firstDay.dayOfWeek == DayOfWeek.SUNDAY) 0 else firstDay.dayOfWeek.value
    } else {
        firstDay.dayOfWeek.value - 1
    }
    val totalDays = ym.lengthOfMonth()
    val cells = buildList<LocalDate?> {
        repeat(offset) { add(null) }
        for (d in 1..totalDays) add(ym.atDay(d))
        while (size % 7 != 0) add(null)
    }

    SubPulseCard {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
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
            cells.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    week.forEach { date ->
                        if (date == null) {
                            Spacer(modifier = Modifier.weight(1f).height(46.dp))
                        } else {
                            val events = byDay[date].orEmpty()
                            val isToday = date == today
                            val isSelected = date == selectedDate
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        when {
                                            isSelected -> sp.accentSoft
                                            events.isNotEmpty() -> sp.card2
                                            else -> Color.Transparent
                                        },
                                    )
                                    .then(
                                        if (isToday || isSelected) Modifier.border(
                                            width = 1.dp,
                                            color = if (isSelected) sp.accent else sp.border,
                                            shape = RoundedCornerShape(9.dp),
                                        ) else Modifier,
                                    )
                                    .clickable { onSelectDate(date) }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${date.dayOfMonth}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isToday || isSelected) sp.accent else sp.label,
                                )
                                if (events.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        events.take(3).forEach { ev ->
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(categoryColor(ev.sub.category)),
                                            )
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.height(5.dp))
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
private fun CalendarChargeRow(
    ev: ChargeEvent,
    base: String,
    fx: FxTableDto,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val baseVal = BillingEngine.convert(ev.amount, ev.currency, base, fx)
    SubPulseCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SubAvatar(sub = ev.sub, size = 34.dp)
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
                    if (ev.sub.planToDrop == true) StatusPill("放生", sp.loss, sp.lossSoft)
                }
                Text(
                    "${ev.date.monthValue}月${ev.date.dayOfMonth}日 · ${BillingEngine.cycleShortLabel(ev.sub.cycle, true)}" +
                        if (ev.projected) " · 预计" else " · 已扣",
                    style = MaterialTheme.typography.labelSmall,
                    color = sp.label3,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    BillingEngine.formatMoney(ev.amount, ev.currency, hideAmounts),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = sp.label,
                )
                if (!ev.currency.equals(base, ignoreCase = true) && !hideAmounts) {
                    Text(
                        "≈ ${BillingEngine.formatCompactMoney(baseVal, base)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = sp.label3,
                    )
                }
            }
        }
    }
}
