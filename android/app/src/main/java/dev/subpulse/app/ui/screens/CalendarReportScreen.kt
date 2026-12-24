package dev.subpulse.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.domain.BillingEngine
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * Offline Calendar & Report screen:
 * - Upcoming 12-month renewal agenda grouped by month
 * - Annualized spend breakdown by category & billing cycle
 */
@Composable
fun CalendarReportScreen(
    subs: List<SubscriptionDto>,
    settings: SyncedSettingsDto,
    fx: FxTableDto,
    hideAmounts: Boolean,
    onOpenDetail: (SubscriptionDto) -> Unit,
) {
    val today = LocalDate.now()
    val base = settings.baseCurrency
    val active = subs.filter { !BillingEngine.isStopped(it) && it.status != "paused" }
    val monthFmt = DateTimeFormatter.ofPattern("yyyy 年 MM 月")

    val grouped = active.mapNotNull { sub ->
        val due = BillingEngine.nextDueDate(sub, today) ?: return@mapNotNull null
        Pair(sub, due)
    }
        .filter { (_, due) -> !due.isAfter(today.plusMonths(12)) }
        .groupBy { (_, due) -> YearMonth.from(due) }
        .toSortedMap()

    val cycleTotals = active.groupBy { sub ->
        when {
            sub.cycle.unit == "day" -> "按天保活"
            sub.cycle.unit == "year" && sub.cycle.every >= 2 -> "多年付"
            sub.cycle.unit == "year" -> "年付"
            sub.cycle.unit == "month" && sub.cycle.every >= 3 -> "季付 / 半年付"
            sub.cycle.unit == "lifetime" -> "买断"
            else -> "月付 / 周付"
        }
    }.mapValues { (_, list) -> list.sumOf { BillingEngine.monthlyCost(it, base, fx, today) } }
        .entries
        .sortedByDescending { it.value }
    val maxCycle = cycleTotals.maxOfOrNull { it.value }?.coerceAtLeast(0.01) ?: 1.0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("周期支出分布（月均）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (cycleTotals.isEmpty()) {
                        Text("暂无在用订阅", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    } else {
                        cycleTotals.forEach { (label, valMonthly) ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(label, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${BillingEngine.formatMoney(valMonthly, base, hideAmounts)}/月",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (valMonthly / maxCycle).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("未来 12 个月续费日历", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }

        if (grouped.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "未来 12 个月内暂无预计到期项。",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            grouped.forEach { (ym, entries) ->
                val monthSum = entries.sumOf { (sub, due) ->
                    BillingEngine.convert(BillingEngine.priceAt(sub, due), sub.currency, base, fx)
                }
                item(key = "head-$ym") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(ym.format(monthFmt), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            BillingEngine.formatMoney(monthSum, base, hideAmounts),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                items(entries.sortedBy { it.second }, key = { "${it.first.id}-${it.second}" }) { (sub, due) ->
                    val price = BillingEngine.priceAt(sub, due)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDetail(sub) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    (if (sub.planToDrop == true) "[放生] " else "") + sub.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    "${due.dayOfMonth} 日 · ${BillingEngine.cycleShortLabel(sub.cycle, true)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                BillingEngine.formatMoney(price, sub.currency, hideAmounts),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
