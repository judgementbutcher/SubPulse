package dev.subpulse.app.domain

import dev.subpulse.app.data.model.FxHistoryMap
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class BoardPeriod(val label: String) {
    DAY("今日"), WEEK("本周"), MONTH("本月");

    fun bounds(today: LocalDate, weekStart: Int): Pair<LocalDate, LocalDate> = when (this) {
        DAY -> today to today
        WEEK -> {
            val start = today.minusDays(((today.dayOfWeek.value - weekStart + 7) % 7).toLong())
            start to start.plusDays(6)
        }
        MONTH -> today.withDayOfMonth(1) to today.withDayOfMonth(today.lengthOfMonth())
    }
}

enum class BoardMetric(val label: String) {
    TOTAL("订阅支出"), ACTIVITY("账目笔数"), PAID("已扣款"), PENDING("待扣款")
}

data class BoardEntry(val event: ChargeEvent, val amount: Double)

data class SpendBoard(
    val period: BoardPeriod,
    val start: LocalDate,
    val end: LocalDate,
    val entries: List<BoardEntry>,
) {
    val paid = entries.filterNot { it.event.projected }
    val pending = entries.filter { it.event.projected }
    val days = ChronoUnit.DAYS.between(start, end).toInt() + 1
    val paidFraction = paid.size.toFloat() / entries.size.coerceAtLeast(1)

    fun rows(metric: BoardMetric) = when (metric) {
        BoardMetric.PAID -> paid
        BoardMetric.PENDING -> pending
        else -> entries
    }

    // The ledger has no time of day. For a single day use one point per entry.
    fun series(metric: BoardMetric, counts: Boolean = false): List<Double> {
        val data = rows(metric)
        val points = DoubleArray(if (days == 1) data.size.coerceAtLeast(1) else days)
        data.forEachIndexed { index, row ->
            val i = if (days == 1) index else ChronoUnit.DAYS.between(start, row.event.date).toInt()
            points[i] += if (counts || metric == BoardMetric.ACTIVITY) 1.0 else row.amount
        }
        return points.toList()
    }

    companion object {
        fun load(
            period: BoardPeriod,
            today: LocalDate,
            subs: List<SubscriptionDto>,
            settings: SyncedSettingsDto,
            fx: FxTableDto,
            history: FxHistoryMap,
        ): SpendBoard {
            val (from, to) = period.bounds(today, settings.weekStart)
            val entries = BillingEngine.chargesBetween(subs, from, to, today).map {
                BoardEntry(it, BillingEngine.chargeBase(it, settings.baseCurrency, fx, history))
            }
            return SpendBoard(period, from, to, entries)
        }
    }
}
