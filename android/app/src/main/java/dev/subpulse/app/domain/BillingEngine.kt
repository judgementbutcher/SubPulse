package dev.subpulse.app.domain

import dev.subpulse.app.data.model.CycleDto
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs

data class ChargeEvent(
    val sub: SubscriptionDto,
    val date: LocalDate,
    val amount: Double,
    val currency: String,
    val projected: Boolean,
)

data class MonthSpendSummary(
    val total: Double,
    val paid: Double,
    val projected: Double,
    val count: Int,
    val deltaVsLastMonth: Double,
    val dailyCumulative: List<Double>,
    val todayIndex: Int,
)

data class WalletRunway(
    val method: PaymentMethodDto,
    val currentBalance: Double,
    val monthlyDrain: Double,
    val coveredCharges: Int,
    val runsOutOn: LocalDate?,
    val daysLeft: Long?,
    val topUp12m: Double,
    val linkedSubs: List<SubscriptionDto>,
)

data class InsightItem(
    val id: String,
    val tone: String, // "warn" | "info" | "good"
    val title: String,
    val body: String,
    val sub: SubscriptionDto? = null,
)

/**
 * Pure Kotlin port of SubPulse shared/billing.ts, shared/metrics.ts & shared/reminders.ts
 * core logic so Android can compute offline renewals, multi-year / keep-alive schedules,
 * statement timelines, wallet runway, reports, and multi-stage AlarmManager trigger dates
 * without network access.
 */
object BillingEngine {
    const val DAYS_PER_MONTH = 30.4375
    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    val BALANCE_KINDS = setOf("balance", "giftcard", "carrier", "prepaid")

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

    fun isActive(sub: SubscriptionDto): Boolean =
        !isStopped(sub) && sub.status != "paused" && sub.proxy == null

    fun statusLabelZh(sub: SubscriptionDto): String = when {
        sub.cycle.unit == "lifetime" && !isStopped(sub) -> "买断"
        sub.status == "trial" -> "试用"
        sub.status == "paused" -> "已暂停"
        sub.status == "cancelled" -> "已取消"
        sub.status == "terminated" -> "已终止"
        else -> "在用"
    }

    fun methodKindLabelZh(kind: String): String = when (kind.lowercase()) {
        "credit" -> "信用卡"
        "debit" -> "借记卡"
        "balance" -> "余额账户"
        "giftcard" -> "礼品卡"
        "carrier" -> "话费 / SIM"
        "prepaid" -> "预付卡"
        else -> "其他"
    }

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

    /** Amortized monthly cost in base currency (excludes stopped/paused/lifetime/proxy). */
    fun monthlyCost(sub: SubscriptionDto, baseCurrency: String, fx: FxTableDto, today: LocalDate = LocalDate.now()): Double {
        if (!isActive(sub) || sub.cycle.unit == "lifetime") return 0.0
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

    fun relativeDueLabel(days: Long): String = when {
        days < 0 -> "逾期 ${-days} 天"
        days == 0L -> "今天"
        days == 1L -> "明天"
        days == 2L -> "后天"
        days <= 30L -> "${days} 天后"
        days <= 365L -> "${days / 30} 个月后"
        else -> "${days / 365} 年后"
    }

    /**
     * Computes all charge events (recorded payments + scheduled / projected renewals)
     * falling within `[from, to]` inclusive, excluding proxy subscriptions.
     */
    fun chargesBetween(
        subs: List<SubscriptionDto>,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate = LocalDate.now(),
    ): List<ChargeEvent> {
        if (to.isBefore(from)) return emptyList()
        val out = mutableListOf<ChargeEvent>()
        for (sub in subs) {
            if (sub.proxy != null) continue
            val recordedDates = mutableSetOf<LocalDate>()
            for (p in sub.payments.orEmpty()) {
                if (p.kind == "failed") continue
                val d = parseDate(p.date) ?: continue
                recordedDates.add(d)
                if (!d.isBefore(from) && !d.isAfter(to)) {
                    val amt = if (p.kind == "refund") -abs(p.amount) else p.amount
                    out.add(ChargeEvent(sub = sub, date = d, amount = amt, currency = sub.currency, projected = d.isAfter(today)))
                }
            }

            if (sub.cycle.unit == "lifetime") {
                val start = parseDate(sub.start) ?: continue
                if (!start.isBefore(from) && !start.isAfter(to) && start !in recordedDates) {
                    out.add(ChargeEvent(sub, start, sub.price, sub.currency, projected = start.isAfter(today)))
                }
                continue
            }

            val start = parseDate(sub.start) ?: continue
            val stopDate = parseDate(sub.end) ?: parseDate(sub.stop?.date) ?: parseDate(sub.pausedAt)
            val effectiveEnd = when {
                isStopped(sub) || sub.status == "paused" -> stopDate ?: today
                stopDate != null -> stopDate
                else -> null
            }

            if (sub.renewal == "manual") {
                val due = nextDueDate(sub, today)
                if (due != null && !due.isBefore(from) && !due.isAfter(to) && due !in recordedDates) {
                    out.add(ChargeEvent(sub, due, priceAt(sub, due), sub.currency, projected = !due.isBefore(today)))
                }
                continue
            }

            // Walk regular billing schedule from start
            var k = 0
            var candidate = start
            while (candidate.isBefore(from) && k < 5000) {
                k++
                candidate = nthCharge(start, sub.cycle, k)
            }
            var guard = 0
            while (!candidate.isAfter(to) && guard < 2000) {
                guard++
                if (effectiveEnd != null && candidate.isAfter(effectiveEnd)) break
                if (candidate !in recordedDates) {
                    out.add(
                        ChargeEvent(
                            sub = sub,
                            date = candidate,
                            amount = priceAt(sub, candidate),
                            currency = sub.currency,
                            projected = candidate.isAfter(today),
                        ),
                    )
                }
                k++
                candidate = nthCharge(start, sub.cycle, k)
            }
        }
        return out.sortedBy { it.date }
    }

    /** Statement summary for a calendar month (matching Web Overview Statement). */
    fun monthSpendSummary(
        subs: List<SubscriptionDto>,
        baseCurrency: String,
        fx: FxTableDto,
        ym: YearMonth = YearMonth.now(),
        today: LocalDate = LocalDate.now(),
    ): MonthSpendSummary {
        val from = ym.atDay(1)
        val to = ym.atEndOfMonth()
        val prevYm = ym.minusMonths(1)
        val curCharges = chargesBetween(subs, from, to, today)
        val prevCharges = chargesBetween(subs, prevYm.atDay(1), prevYm.atEndOfMonth(), today)

        val total = curCharges.sumOf { convert(it.amount, it.currency, baseCurrency, fx) }
        val paid = curCharges.filter { !it.projected }.sumOf { convert(it.amount, it.currency, baseCurrency, fx) }
        val projected = curCharges.filter { it.projected }.sumOf { convert(it.amount, it.currency, baseCurrency, fx) }
        val prevTotal = prevCharges.sumOf { convert(it.amount, it.currency, baseCurrency, fx) }

        val daysInMonth = ym.lengthOfMonth()
        val byDay = DoubleArray(daysInMonth)
        for (c in curCharges) {
            val idx = (c.date.dayOfMonth - 1).coerceIn(0, daysInMonth - 1)
            byDay[idx] += convert(c.amount, c.currency, baseCurrency, fx)
        }
        val cumulative = mutableListOf<Double>()
        var running = 0.0
        for (v in byDay) {
            running += v
            cumulative.add(running)
        }
        val todayIdx = when {
            today.isBefore(from) -> 0
            today.isAfter(to) -> daysInMonth - 1
            else -> (today.dayOfMonth - 1).coerceIn(0, daysInMonth - 1)
        }
        return MonthSpendSummary(
            total = total,
            paid = paid,
            projected = projected,
            count = curCharges.size,
            deltaVsLastMonth = total - prevTotal,
            dailyCumulative = cumulative,
            todayIndex = todayIdx,
        )
    }

    /** Wallet balance runway calculation for prepaid/balance/carrier accounts. */
    fun runwayFor(
        method: PaymentMethodDto,
        subs: List<SubscriptionDto>,
        fx: FxTableDto,
        today: LocalDate = LocalDate.now(),
    ): WalletRunway? {
        val bal = method.balance ?: return null
        val linked = subs.filter { it.methodId == method.id && isActive(it) }
        val drain = linked.sumOf { monthlyCost(it, method.currency, fx, today) }
        val upcoming = chargesBetween(linked, today.plusDays(1), today.plusYears(1), today)
            .filter { it.amount > 0 }
        var remaining = bal
        var covered = 0
        var runsOutOn: LocalDate? = null
        var totalYearNeed = 0.0
        for (c in upcoming) {
            val amtInMethod = convert(c.amount, c.currency, method.currency, fx)
            totalYearNeed += amtInMethod
            if (runsOutOn == null) {
                if (remaining >= amtInMethod - 0.005) {
                    remaining -= amtInMethod
                    covered++
                } else {
                    runsOutOn = c.date
                }
            }
        }
        val expDate = parseDate(method.balanceExpires)
        if (expDate != null && (runsOutOn == null || expDate.isBefore(runsOutOn)) && upcoming.any { it.date.isAfter(expDate) }) {
            runsOutOn = expDate
        }
        val daysLeft = runsOutOn?.let { daysUntil(it, today) }
        val topUp = (totalYearNeed - bal).coerceAtLeast(0.0)
        return WalletRunway(
            method = method,
            currentBalance = bal,
            monthlyDrain = drain,
            coveredCharges = covered,
            runsOutOn = runsOutOn,
            daysLeft = daysLeft,
            topUp12m = topUp,
            linkedSubs = linked,
        )
    }

    /** Offline actionable insights matching Web Overview Tips. */
    fun computeInsights(
        subs: List<SubscriptionDto>,
        methods: List<PaymentMethodDto>,
        settings: SyncedSettingsDto,
        fx: FxTableDto,
        today: LocalDate = LocalDate.now(),
    ): List<InsightItem> {
        val out = mutableListOf<InsightItem>()
        val active = subs.filter { isActive(it) }

        val overdue = active.filter {
            val d = nextDueDate(it, today)
            d != null && daysUntil(d, today) < 0
        }
        if (overdue.isNotEmpty()) {
            out.add(
                InsightItem(
                    id = "overdue",
                    tone = "warn",
                    title = "${overdue.size} 项手动续费已逾期",
                    body = overdue.take(3).joinToString("、") { it.name } + "，请确认是否已续费或停用。",
                    sub = overdue.first(),
                ),
            )
        }

        val dropsSoon = active.filter {
            it.planToDrop == true && (nextDueDate(it, today)?.let { d -> daysUntil(d, today) in 0..30 } == true)
        }
        if (dropsSoon.isNotEmpty()) {
            val savedMonthly = dropsSoon.sumOf { monthlyCost(it, settings.baseCurrency, fx, today) }
            out.add(
                InsightItem(
                    id = "drops",
                    tone = "warn",
                    title = "${dropsSoon.size} 项计划放生即将到期",
                    body = "到期取消预计每月省下 ${formatMoney(savedMonthly, settings.baseCurrency)}（${dropsSoon.take(2).joinToString("、") { it.name }}）。",
                    sub = dropsSoon.first(),
                ),
            )
        }

        val lowWallets = methods.mapNotNull { runwayFor(it, subs, fx, today) }
            .filter { it.daysLeft != null && it.daysLeft <= (it.method.lowRunwayDays ?: 30) }
        if (lowWallets.isNotEmpty()) {
            val w = lowWallets.minBy { it.daysLeft ?: Long.MAX_VALUE }
            out.add(
                InsightItem(
                    id = "wallet",
                    tone = "warn",
                    title = "${w.method.name} 余额即将不足",
                    body = "预计 ${w.daysLeft} 天后断供，建议充值 ${formatMoney(w.topUp12m, w.method.currency)}。",
                ),
            )
        }

        val introEnding = active.filter { sub ->
            val until = parseDate(sub.intro?.until)
            until != null && daysUntil(until, today) in 0..45 && sub.price > (sub.intro?.price ?: 0.0)
        }
        if (introEnding.isNotEmpty()) {
            val first = introEnding.first()
            out.add(
                InsightItem(
                    id = "intro",
                    tone = "info",
                    title = "${first.name} 首期优惠即将结束",
                    body = "将在 ${first.intro?.until} 起恢复原价 ${formatMoney(first.price, first.currency)}。",
                    sub = first,
                ),
            )
        }

        if (out.isEmpty() && active.isNotEmpty()) {
            val mrr = totalMonthly(active, settings.baseCurrency, fx, today)
            out.add(
                InsightItem(
                    id = "healthy",
                    tone = "good",
                    title = "账本状态良好",
                    body = "当前 ${active.size} 项在用订阅，日均约 ${formatMoney(mrr / DAYS_PER_MONTH, settings.baseCurrency)}，近期无异常逾期。",
                ),
            )
        }
        return out.take(3)
    }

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
        "KRW" -> "₩"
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

    fun formatCompactMoney(amount: Double, currency: String, masked: Boolean = false): String {
        if (masked) return "****"
        val sym = currencySymbol(currency)
        val absVal = abs(amount)
        val formatted = when {
            absVal >= 10000.0 -> String.format(java.util.Locale.US, "%.1fk", absVal / 1000.0)
            absVal >= 100.0 -> String.format(java.util.Locale.US, "%.0f", absVal)
            else -> {
                val r = String.format(java.util.Locale.US, "%.2f", absVal)
                if (r.endsWith(".00")) r.dropLast(3) else r
            }
        }
        val sign = if (amount < 0) "-" else ""
        return "$sign$sym$formatted"
    }

    fun formatSignedExpense(
        amount: Double,
        currency: String,
        signedAmounts: Boolean,
        masked: Boolean = false,
    ): String {
        if (masked) return "****"
        val raw = formatMoney(abs(amount), currency, false)
        return if (signedAmounts && amount > 0.005) "−$raw" else raw
    }

    enum class Template(
        val id: String,
        val categoryZh: String,
        val categoryEn: String,
        val cycle: CycleDto,
        val manual: Boolean,
        val remindSchedule: List<Int>?,
    ) {
        REGULAR("regular", "工具", "Tools", CycleDto("month", 1), false, null),
        VPS("vps", "服务器", "Cloud & Servers", CycleDto("year", 1), true, listOf(30, 7, 3, 0)),
        DOMAIN("domain", "域名", "Domains", CycleDto("year", 1), true, listOf(30, 7, 3, 0)),
        SIM("sim", "通信", "Phone & Mobile", CycleDto("day", 90), true, listOf(14, 7, 3, 0)),
    }
}
