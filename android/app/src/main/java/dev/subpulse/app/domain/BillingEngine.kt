package dev.subpulse.app.domain

import dev.subpulse.app.data.model.CycleDto
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Pure Kotlin port of SubPulse shared/billing.ts & shared/reminders.ts core logic
 * so Android can compute offline renewals, multi-year / keep-alive schedules,
 * MRR / ARR totals, and multi-stage AlarmManager trigger dates without network access.
 */
object BillingEngine {
    const val DAYS_PER_MONTH = 30.4375
    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun parseDate(raw: String?): LocalDate? {
        if (raw.isNullOrBlank()) return null
        return runCatching { LocalDate.parse(raw.take(10), DATE_FMT) }.getOrNull()
    }

    fun formatDate(date: LocalDate): String = date.format(DATE_FMT)

    fun nthCharge(start: LocalDate, cycle: CycleDto, k: Int): LocalDate {
        val n = cycle.every.coerceAtLeast(1) * k
        return when (cycle.unit) {
            "day" -> start.plusDays(n.toLong())
            "week" -> start.plusWeeks(n.toLong())
            "month" -> start.plusMonths(n.toLong())
            "year" -> start.plusYears(n.toLong())
            else -> start
        }
    }

    fun cycleDays(cycle: CycleDto): Double = when (cycle.unit) {
        "day" -> cycle.every.coerceAtLeast(1).toDouble()
        "week" -> cycle.every.coerceAtLeast(1) * 7.0
        "month" -> cycle.every.coerceAtLeast(1) * DAYS_PER_MONTH
        "year" -> cycle.every.coerceAtLeast(1) * 365.25
        else -> Double.POSITIVE_INFINITY
    }

    fun cycleShortLabel(cycle: CycleDto, zh: Boolean): String = when (cycle.unit) {
        "lifetime" -> if (zh) "买断" else "Lifetime"
        "day" -> if (zh) "每 ${cycle.every} 天" else if (cycle.every == 1) "Daily" else "Every ${cycle.every}d"
        "week" -> if (zh) "每 ${cycle.every} 周" else if (cycle.every == 1) "Weekly" else "Every ${cycle.every}w"
        "month" -> when (cycle.every) {
            1 -> if (zh) "每月" else "Monthly"
            3 -> if (zh) "每季" else "Quarterly"
            6 -> if (zh) "每半年" else "6 months"
            else -> if (zh) "每 ${cycle.every} 月" else "Every ${cycle.every}mo"
        }
        "year" -> when (cycle.every) {
            1 -> if (zh) "每年" else "Yearly"
            else -> if (zh) "每 ${cycle.every} 年" else "Every ${cycle.every}y"
        }
        else -> "${cycle.every}${cycle.unit}"
    }

    fun isStopped(sub: SubscriptionDto): Boolean =
        sub.status == "cancelled" || sub.status == "terminated"

    /** Next renewal or manual due date >= today (or overdue manual due date if unpaid). */
    fun nextDueDate(sub: SubscriptionDto, today: LocalDate = LocalDate.now()): LocalDate? {
        if (isStopped(sub) || sub.status == "paused" || sub.cycle.unit == "lifetime") return null
        val explicitNext = parseDate(sub.nextDue)
        val endDate = parseDate(sub.end)
        if (sub.renewal == "manual" && explicitNext != null) {
            return if (endDate != null && explicitNext.isAfter(endDate)) null else explicitNext
        }
        if (sub.status == "trial") {
            val trialEnd = parseDate(sub.trialEnd)
            if (trialEnd != null && !trialEnd.isBefore(today)) return trialEnd
        }
        val anchor = explicitNext ?: parseDate(sub.start) ?: return null
        var candidate = anchor
        var guard = 0
        while (candidate.isBefore(today) && guard < 10_000) {
            guard++
            candidate = nthCharge(anchor, sub.cycle, guard)
        }
        if (endDate != null && candidate.isAfter(endDate)) return null
        return candidate
    }

    /** Price applicable on a specific date, respecting M2 two-stage intro offer (`intro.price` before `intro.until`). */
    fun priceAt(sub: SubscriptionDto, date: LocalDate): Double {
        val intro = sub.intro ?: return sub.price
        val until = parseDate(intro.until) ?: return sub.price
        return if (date.isBefore(until)) intro.price else sub.price
    }

    fun convert(amount: Double, from: String, to: String, fx: FxTableDto): Double {
        if (from.equals(to, ignoreCase = true)) return amount
        val rates = fx.rates
        val fromRate = if (from.equals(fx.base, true)) 1.0 else rates[from.uppercase()] ?: return amount
        val toRate = if (to.equals(fx.base, true)) 1.0 else rates[to.uppercase()] ?: return amount
        if (fromRate <= 0.0 || toRate <= 0.0) return amount
        return amount / fromRate * toRate
    }

    /** Amortized monthly cost in base currency (excludes stopped/paused/lifetime). */
    fun monthlyCost(sub: SubscriptionDto, baseCurrency: String, fx: FxTableDto, today: LocalDate = LocalDate.now()): Double {
        if (isStopped(sub) || sub.status == "paused" || sub.cycle.unit == "lifetime") return 0.0
        val days = cycleDays(sub.cycle)
        if (!days.isFinite() || days <= 0.0) return 0.0
        val currentPrice = priceAt(sub, today)
        val monthlyOrig = currentPrice / days * DAYS_PER_MONTH
        return convert(monthlyOrig, sub.currency, baseCurrency, fx)
    }

    fun totalMonthly(subs: List<SubscriptionDto>, baseCurrency: String, fx: FxTableDto, today: LocalDate = LocalDate.now()): Double =
        subs.sumOf { monthlyCost(it, baseCurrency, fx, today) }

    fun daysUntil(date: LocalDate, today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, date)

    /** Effective multi-node reminder lead days (descending), matching shared/reminders.ts precedence. */
    fun effectiveRemindDays(sub: SubscriptionDto, settings: SyncedSettingsDto): List<Int> {
        sub.remindSchedule?.let { return it.filter { d -> d in 0..365 }.distinct().sortedDescending().take(8) }
        sub.remindDays?.let { lead ->
            if (lead < 0) return emptyList()
            return if (lead > 1) listOf(lead, 1, 0) else listOf(lead, 0).distinct()
        }
        settings.remindSchedule?.let { return it.filter { d -> d in 0..365 }.distinct().sortedDescending().take(8) }
        if (settings.remindDays < 0) return emptyList()
        return if (settings.remindDays > 1) listOf(settings.remindDays, 1, 0) else listOf(settings.remindDays, 0).distinct()
    }

    fun currencySymbol(code: String): String = when (code.uppercase()) {
        "USD" -> "$"
        "CNY", "JPY" -> "¥"
        "EUR" -> "€"
        "GBP" -> "£"
        "HKD" -> "HK$"
        "TWD" -> "NT$"
        "SGD" -> "S$"
        "TRY" -> "₺"
        "CAD" -> "CA$"
        "AUD" -> "A$"
        else -> "${code.uppercase()} "
    }

    fun formatMoney(amount: Double, currency: String, masked: Boolean = false): String {
        if (masked) return "****"
        val sym = currencySymbol(currency)
        val rounded = String.format(java.util.Locale.US, "%.2f", abs(amount))
        val clean = if (rounded.endsWith(".00")) rounded.dropLast(3) else rounded
        val sign = if (amount < 0) "-" else ""
        return "$sign$sym$clean"
    }

    enum class Template(val id: String, val categoryZh: String, val categoryEn: String, val cycle: CycleDto, val manual: Boolean, val remindSchedule: List<Int>?) {
        REGULAR("regular", "工具", "Tools", CycleDto("month", 1), false, null),
        VPS("vps", "服务器", "Cloud & Servers", CycleDto("year", 1), true, listOf(30, 7, 3, 0)),
        DOMAIN("domain", "域名", "Domains", CycleDto("year", 1), true, listOf(30, 7, 3, 0)),
        SIM("sim", "通信", "Phone & Mobile", CycleDto("day", 90), true, listOf(14, 7, 3, 0)),
    }
}
