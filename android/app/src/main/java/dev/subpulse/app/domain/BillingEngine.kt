package dev.subpulse.app.domain

import dev.subpulse.app.data.model.CycleDto
import dev.subpulse.app.data.model.FundingPartDto
import dev.subpulse.app.data.model.FxHistoryMap
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.PaymentDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.SettledDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

data class ChargeEvent(
    val sub: SubscriptionDto,
    val date: LocalDate,
    val amount: Double,
    val currency: String,
    val projected: Boolean,
    val kind: String? = null, // null | "refund" | "adjust" | "failed"
    val settled: SettledDto? = null,
    val note: String? = null,
    val serviceDate: LocalDate? = null,
    val methodId: String? = null,
    val funding: List<FundingPartDto>? = null,
    val paidOn: LocalDate? = null,
    val unpaid: String? = null, // null | "due" | "overdue"
) {
    fun effectiveMethodId(): String? =
        if (!funding.isNullOrEmpty()) funding.maxByOrNull { abs(it.amount) }?.methodId
        else methodId ?: sub.methodId

    fun sources(): List<Pair<String?, Double>> {
        if (funding.isNullOrEmpty()) return listOf(effectiveMethodId() to 1.0)
        val total = funding.sumOf { it.amount }
        return funding.map { it.methodId to if (abs(total) > 1e-9) it.amount / total else 1.0 / funding.size }
    }
}

data class MonthSpendSummary(
    val total: Double,
    val paid: Double,
    val projected: Double,
    val count: Int,
    val deltaVsLastMonth: Double,
    val dailyCumulative: List<Double>,
    val todayIndex: Int,
)

data class MonthCash(
    val month: String, // YYYY-MM
    val total: Double,
    val paid: Double,
    val pending: Double,
)

data class CompositionEntry(
    val key: String,
    val amount: Double,
    val share: Double,
    val isOther: Boolean = false,
)

data class NetChargeRow(
    val sub: SubscriptionDto,
    val date: LocalDate,
    val amountBase: Double,
    val original: ChargeEvent,
    val owed: Boolean = false,
    val prepaid: Boolean = false,
)

data class MovementItem(
    val sub: SubscriptionDto,
    val kind: String, // "added" | "expansion" | "contraction" | "churned"
    val delta: Double,
    val fromMrr: Double,
    val toMrr: Double,
)

data class MrrMovement(
    val from: Double,
    val fx: Double,
    val to: Double,
    val added: Double,
    val expansion: Double,
    val contraction: Double,
    val churned: Double,
    val items: List<MovementItem>,
)

data class StopLossItem(
    val sub: SubscriptionDto,
    val kind: String, // "cancel" | "terminate"
    val date: LocalDate,
    val paidThrough: LocalDate,
    val reason: String?,
    val currency: String,
    val paid: Double,
    val paidBase: Double,
    val refunded: Double,
    val refundedBase: Double,
    val loss: Double,
    val lossBase: Double,
    val wastedDays: Int,
)

data class MonthReportData(
    val month: String,
    val total: Double,
    val paid: Double,
    val pending: Double,
    val count: Int,
    val prevDelta: Double,
    val prevPct: Double?,
    val yoyDelta: Double?,
    val yoyPct: Double?,
    val months6: List<MonthCash>,
    val nextMonth: MonthCash,
    val movement: MrrMovement?,
    val categories: List<CompositionEntry>,
    val methods: List<CompositionEntry>,
    val topCharges: List<NetChargeRow>,
    val upcoming: List<NetChargeRow>,
    val stops: List<StopLossItem>,
)

data class YearDriver(
    val sub: SubscriptionDto,
    val kind: String, // "added" | "stopped" | "up" | "down"
    val current: Double,
    val previous: Double,
    val delta: Double,
)

data class CumulativeTrend(
    val values: List<Double>,
    val nowAt: Float?,
    val nowValue: Double?,
)

data class YearOutlookData(
    val year: Int,
    val total: Double,
    val paid: Double,
    val pending: Double,
    val months: List<MonthCash>,
    val trend: CumulativeTrend,
    val samePeriodAmount: Double,
    val samePeriodPrev: Double,
    val samePeriodDelta: Double?,
    val samePeriodPct: Double?,
    val drivers: List<YearDriver>,
    val nextMonth: MonthCash,
    val nextMonthDelta: Double?,
    val nextMonthPct: Double?,
    val nextYearTotal: Double,
    val nextYearDelta: Double?,
    val nextYearPct: Double?,
)

data class SpendPiece(
    val sub: SubscriptionDto,
    val methodId: String,
    val currency: String,
    val region: String,
    val amount: Double,
)

data class AllOutlookData(
    val since: LocalDate,
    val total: Double,
    val months: List<MonthCash>,
    val years: List<Pair<String, Double>>,
    val bySub: List<Pair<SubscriptionDto, Double>>,
    val pieces: List<SpendPiece>,
)

data class DayCash(
    val date: LocalDate,
    val total: Double,
    val paid: Double,
    val pending: Double,
    val subs: List<SubscriptionDto>,
)

data class CashAccrualRow(
    val month: String,
    val cash: Double,
    val accrual: Double,
    val projected: Boolean,
)

data class PrepaidItem(
    val sub: SubscriptionDto,
    val value: Double,
    val until: LocalDate,
)

data class PrepaidValueSummary(
    val total: Double,
    val unusedTotal: Double,
    val items: List<PrepaidItem>,
)

data class TopUpItem(
    val method: PaymentMethodDto,
    val current: Double,
    val need: Double,
    val deadline: LocalDate?,
    val minNeed: Double,
    val due: Double,
    val cards: List<Int>,
    val monthly: Double,
)

data class LedgerEventItem(
    val date: LocalDate,
    val sub: SubscriptionDto,
    val kind: String, // "start" | "end" | "price" | "intro-end" | "buy" | "pause" | "switch" | "resume" | "terminate"
    val delta: Double,
    val note: String?,
)

data class TenureSummary(
    val avgActiveDays: Int,
    val avgStoppedDays: Int,
    val quickChurnCount: Int,
    val peakCount: Int,
    val longest: List<Pair<SubscriptionDto, Long>>,
    val activeSeries: List<Pair<String, Int>>,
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
    val shortfallSub: SubscriptionDto? = null,
    val shortfallAmount: Double = 0.0,
    val shortfallCurrency: String = method.currency,
    val beforeShortfall: Double = currentBalance,
)

data class InsightItem(
    val id: String,
    val tone: String, // "warn" | "info" | "good"
    val title: String,
    val body: String,
    val sub: SubscriptionDto? = null,
    val subs: List<SubscriptionDto> = emptyList(),
    val methods: List<PaymentMethodDto> = emptyList(),
    val href: String? = null,
)

data class FxCoverageInfo(
    val needed: Int,
    val covered: Int,
    val earliestDate: String,
    val storedDays: Int,
)

data class ManualDueInfo(
    val date: LocalDate,
    val overdueDays: Long,
    val state: String, // "active" | "due" | "overdue"
)

private data class InclusiveSpan(val from: LocalDate, val to: LocalDate?)
private data class HalfOpenSpan(val from: LocalDate, val to: LocalDate?)
private data class CycleSpan(val from: LocalDate, val to: LocalDate?, val cycle: CycleDto)

private data class ParentAvail(
    val spans: List<InclusiveSpan>,
    val pauses: List<HalfOpenSpan>,
    val undatedStop: String?, // "cancel" | "terminate"
    val trialFrom: LocalDate?,
    val trialUntil: LocalDate?,
    val cycles: List<CycleSpan>,
)

/**
 * Complete Kotlin port of SubPulse shared/billing.ts, shared/fx.ts, shared/bundle.ts,
 * shared/metrics.ts, shared/scope-report.ts, and shared/reminders.ts so Android matches
 * Web calculations to the exact cent offline and online.
 */
object BillingEngine {
    const val DAYS_PER_MONTH = 30.4375
    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    val BALANCE_KINDS = setOf("appstore", "googleplay", "giftcard", "prepaid", "phone", "paypal", "alipay", "wechat", "crypto", "balance", "carrier")

    private val FALLBACK_RATES: Map<String, Double> = mapOf(
        "USD" to 1.0,
        "CNY" to 7.12,
        "HKD" to 7.78,
        "TWD" to 32.1,
        "JPY" to 151.5,
        "EUR" to 0.92,
        "GBP" to 0.77,
        "TRY" to 41.9,
        "NGN" to 1530.0,
        "PHP" to 58.4,
        "INR" to 88.6,
        "KRW" to 1390.0,
        "SGD" to 1.30,
        "MYR" to 4.25,
        "THB" to 34.2,
        "VND" to 26300.0,
        "IDR" to 16400.0,
        "AUD" to 1.52,
        "CAD" to 1.39,
        "BRL" to 5.4,
        "ARS" to 1400.0,
        "EGP" to 48.5,
        "PKR" to 281.0,
        "RUB" to 81.0,
        "UAH" to 41.5,
        "KZT" to 535.0,
        "CHF" to 0.80,
    )

    private val TOPUP_DENOMS: Map<String, List<Int>> = mapOf(
        "TRY" to listOf(100, 250, 500, 1000),
        "NGN" to listOf(5000, 10000, 25000, 50000),
        "PHP" to listOf(100, 300, 500, 1000),
        "USD" to listOf(10, 25, 50, 100),
        "CNY" to listOf(50, 100, 200, 500),
        "INR" to listOf(500, 1000, 2000),
        "PKR" to listOf(1000, 2500, 5000),
        "EGP" to listOf(100, 250, 500),
    )

    // ---------- Dates & Timezone ----------

    fun todayIn(timezone: String?, now: java.time.Instant = java.time.Instant.now()): LocalDate {
        val zone = runCatching { ZoneId.of(timezone) }.getOrDefault(ZoneId.systemDefault())
        return now.atZone(zone).toLocalDate()
    }

    fun parseDate(raw: String?): LocalDate? {
        if (raw.isNullOrBlank() || raw.length < 10) return null
        return runCatching { LocalDate.parse(raw.take(10), DATE_FMT) }.getOrNull()
    }

    fun formatDate(date: LocalDate): String = date.format(DATE_FMT)

    fun nthCharge(start: LocalDate, cycle: CycleDto, k: Int): LocalDate {
        val n = cycle.every.coerceAtLeast(1).toLong() * k.toLong()
        return when (cycle.unit) {
            "day" -> start.plusDays(n)
            "week" -> start.plusWeeks(n)
            "month" -> start.plusMonths(n)
            "year" -> start.plusYears(n)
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

    fun daysUntil(date: LocalDate, today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, date)

    private fun diffDays(a: LocalDate, b: LocalDate): Long =
        ChronoUnit.DAYS.between(a, b)

    private fun cents(v: Double): Double = (v * 100.0).roundToLong() / 100.0

    fun cycleShortLabel(cycle: CycleDto, zh: Boolean): String = when (cycle.unit) {
        "lifetime" -> if (zh) "买断" else "Lifetime"
        "day" -> if (zh) (if (cycle.every == 1) "每天" else "每 ${cycle.every} 天") else if (cycle.every == 1) "Daily" else "Every ${cycle.every}d"
        "week" -> if (zh) (if (cycle.every == 1) "每周" else "每 ${cycle.every} 周") else if (cycle.every == 1) "Weekly" else "Every ${cycle.every}w"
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

    fun relativeDueLabel(days: Long): String = when {
        days < 0 -> "逾期 ${-days} 天"
        days == 0L -> "今天"
        days == 1L -> "明天"
        days == 2L -> "后天"
        days <= 30L -> "${days} 天后"
        days <= 365L -> "${days / 30} 个月后"
        else -> "${days / 365} 年后"
    }

    fun methodKindLabelZh(kind: String): String = when (kind.lowercase()) {
        "debit" -> "银行卡"
        "credit" -> "信用卡"
        "alipay" -> "支付宝"
        "wechat" -> "微信支付"
        "paypal" -> "PayPal"
        "appstore" -> "App Store 余额"
        "googleplay" -> "Google Play 余额"
        "giftcard" -> "礼品卡"
        "prepaid", "balance" -> "商家余额"
        "phone", "carrier" -> "手机话费"
        "crypto" -> "加密卡"
        else -> "其他"
    }

    /** Exact FX historical coverage calculation matching Web `worker/fx.ts` `neededDates` / `fxStatus`. */
    fun fxCoverage(
        subs: List<SubscriptionDto>,
        methods: List<PaymentMethodDto>,
        fxHistory: FxHistoryMap,
        today: LocalDate,
    ): FxCoverageInfo {
        val needed = sortedSetOf<String>()
        var first = today
        val todayStr = formatDate(today)
        for (s in subs) {
            val startDate = parseDate(s.start)
            if (startDate != null && startDate.isBefore(first)) first = startDate
            for (p in phaseSubs(s)) {
                val ps = parseDate(p.start) ?: continue
                if (ps.isBefore(first)) first = ps
                for (c in chargesBetween(listOf(p), ps, today, today)) {
                    if (!c.projected) needed.add(formatDate(c.paidOn ?: c.date))
                }
            }
        }
        for (m in methods) {
            val asOf = parseDate(m.balanceAsOf)
            if (asOf != null && !asOf.isAfter(today)) needed.add(formatDate(asOf))
        }
        var monthStart = first.withDayOfMonth(1)
        val curMonthStart = today.withDayOfMonth(1)
        while (!monthStart.isAfter(curMonthStart)) {
            val end = monthStart.plusMonths(1).minusDays(1)
            needed.add(formatDate(if (end.isBefore(today)) end else today))
            monthStart = monthStart.plusMonths(1)
        }
        val covered = needed.count { !fxHistory[it].isNullOrEmpty() }
        val earliest = needed.firstOrNull() ?: todayStr
        return FxCoverageInfo(
            needed = needed.size,
            covered = covered,
            earliestDate = earliest,
            storedDays = fxHistory.size,
        )
    }

    fun currencyNameZh(code: String): String = when (code.uppercase()) {
        "CNY" -> "人民币"
        "USD" -> "美元"
        "EUR" -> "欧元"
        "GBP" -> "英镑"
        "HKD" -> "港币"
        "TWD" -> "新台币"
        "JPY" -> "日元"
        "KRW" -> "韩元"
        "SGD" -> "新加坡元"
        "TRY" -> "土耳其里拉"
        "NGN" -> "奈拉"
        "PHP" -> "菲律宾比索"
        "INR" -> "印度卢比"
        "CAD" -> "加元"
        "AUD" -> "澳元"
        "CHF" -> "瑞士法郎"
        "RUB" -> "卢布"
        "BRL" -> "雷亚尔"
        else -> code.uppercase()
    }

    fun countryFlag(code: String): String {
        val cc = code.trim().uppercase()
        if (cc.length != 2 || cc.any { it !in 'A'..'Z' }) return "🌐"
        val first = Character.toChars(0x1F1E6 + (cc[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (cc[1] - 'A'))
        return String(first) + String(second)
    }

    fun trimZero(v: Double): String {
        val rounded = (v * 100.0).roundToLong() / 100.0
        return if (abs(rounded - rounded.toLong()) < 1e-6) rounded.toLong().toString()
        else String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
    }

    fun formatMoneyFixed2(amount: Double, currency: String, hide: Boolean = false, signedExpense: Boolean = false): String {
        if (hide) return "${currencySymbol(currency)}***"
        val sym = currencySymbol(currency)
        val absVal = abs(amount)
        val sign = when {
            amount < -0.004 -> "-"
            signedExpense && absVal >= 0.005 -> "-"
            else -> ""
        }
        val num = if (currency.uppercase() in setOf("JPY", "KRW", "VND", "IDR")) {
            String.format(Locale.US, "%,.0f", absVal)
        } else {
            String.format(Locale.US, "%,.2f", absVal)
        }
        return "$sign$sym$num"
    }

    fun currencyFlag(code: String): String = when (code.uppercase()) {
        "CNY" -> "🇨🇳"
        "USD" -> "🇺🇸"
        "EUR" -> "🇪🇺"
        "GBP" -> "🇬🇧"
        "HKD" -> "🇭🇰"
        "TWD" -> "🇹🇼"
        "JPY" -> "🇯🇵"
        "KRW" -> "🇰🇷"
        "SGD" -> "🇸🇬"
        "TRY" -> "🇹🇷"
        "NGN" -> "🇳🇬"
        "PHP" -> "🇵🇭"
        "INR" -> "🇮🇳"
        "CAD" -> "🇨🇦"
        "AUD" -> "🇦🇺"
        "CHF" -> "🇨🇭"
        "MYR" -> "🇲🇾"
        "THB" -> "🇹🇭"
        else -> "🌐"
    }

    fun regionNameZh(code: String?): String = when (code?.uppercase()) {
        null, "" -> "不区分"
        "CN" -> "中国大陆"
        "HK" -> "中国香港"
        "TW" -> "中国台湾"
        "US" -> "美国"
        "JP" -> "日本"
        "SG" -> "新加坡"
        "GB", "UK" -> "英国"
        "DE" -> "德国"
        "FR" -> "法国"
        "NL" -> "荷兰"
        "KR" -> "韩国"
        "TR" -> "土耳其"
        "NG" -> "尼日利亚"
        "IN" -> "印度"
        "PH" -> "菲律宾"
        "AR" -> "阿根廷"
        "EG" -> "埃及"
        "PK" -> "巴基斯坦"
        "CA" -> "加拿大"
        "AU" -> "澳大利亚"
        "MY" -> "马来西亚"
        "TH" -> "泰国"
        "ID" -> "印度尼西亚"
        else -> code.uppercase()
    }

    fun regionFlag(code: String?): String {
        val c = code?.trim()?.uppercase() ?: return ""
        if (c.length != 2 || !c.all { it in 'A'..'Z' }) return ""
        val first = Character.toChars(0x1F1E6 + (c[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (c[1] - 'A'))
        return String(first) + String(second)
    }

    // ---------- FX & Currency Conversion (matching shared/fx.ts) ----------

    fun rateOn(fxHistory: FxHistoryMap, ccy: String, dateStr: String): Double? {
        val code = ccy.uppercase()
        if (code == "USD") return 1.0
        if (fxHistory.isEmpty()) return null
        val sortedDates = fxHistory.keys.sorted()
        var bestBefore: Double? = null
        var firstAfter: Double? = null
        for (d in sortedDates) {
            val r = fxHistory[d]?.get(code)
            if (r == null || r <= 0.0) continue
            if (d <= dateStr) {
                bestBefore = r
            } else if (firstAfter == null) {
                firstAfter = r
            }
        }
        return bestBefore ?: firstAfter
    }

    fun convert(amount: Double, from: String, to: String, fx: FxTableDto): Double {
        if (from.equals(to, ignoreCase = true)) return amount
        val f = from.uppercase()
        val t = to.uppercase()
        val fromRate = if (f.equals(fx.base, true)) 1.0 else fx.rates[f] ?: FALLBACK_RATES[f] ?: return 0.0
        val toRate = if (t.equals(fx.base, true)) 1.0 else fx.rates[t] ?: FALLBACK_RATES[t] ?: return 0.0
        if (!fromRate.isFinite() || !toRate.isFinite() || fromRate <= 0.0 || toRate <= 0.0) return 0.0
        return amount / fromRate * toRate
    }

    /** Missing currencies are excluded from cross-currency sums and reported to the user. */
    fun missingCurrencies(subs: List<SubscriptionDto>, base: String, fx: FxTableDto): List<String> {
        val currencies = mutableSetOf<String>()
        for (sub in subs) {
            phaseSubs(sub).forEach { phase ->
                currencies.add(phase.currency.uppercase())
                phase.payments.orEmpty().forEach { it.settled?.let { paid -> currencies.add(paid.currency.uppercase()) } }
            }
            sub.transfers.orEmpty().forEach { currencies.add(it.currency.uppercase()) }
            sub.resales.orEmpty().forEach { currencies.add(it.currency.uppercase()) }
        }
        if (currencies.none { it != base.uppercase() }) return emptyList()
        currencies.add(base.uppercase())
        return currencies.filter { c ->
            c != fx.base.uppercase() && (fx.rates[c] ?: FALLBACK_RATES[c])?.let { it.isFinite() && it > 0 } != true
        }.sorted()
    }

    fun convertOn(
        amount: Double,
        from: String,
        to: String,
        date: LocalDate?,
        fxHistory: FxHistoryMap,
        fx: FxTableDto,
    ): Double {
        if (from.equals(to, ignoreCase = true)) return amount
        if (date == null || fxHistory.isEmpty()) return convert(amount, from, to, fx)
        val dateStr = formatDate(date)
        val f = from.uppercase()
        val t = to.uppercase()
        val fromRate = rateOn(fxHistory, f, dateStr) ?: (if (f == "USD") 1.0 else fx.rates[f] ?: FALLBACK_RATES[f])
        val toRate = rateOn(fxHistory, t, dateStr) ?: (if (t == "USD") 1.0 else fx.rates[t] ?: FALLBACK_RATES[t])
        if (fromRate == null || toRate == null || fromRate <= 0.0 || toRate <= 0.0) return convert(amount, from, to, fx)
        return amount / fromRate * toRate
    }

    fun chargeBase(
        c: ChargeEvent,
        baseCurrency: String,
        fx: FxTableDto,
        fxHistory: FxHistoryMap = emptyMap(),
    ): Double {
        val day = c.paidOn ?: c.date
        if (c.settled != null && !c.projected) {
            return convertOn(c.settled.amount, c.settled.currency, baseCurrency, day, fxHistory, fx)
        }
        return convertOn(c.amount, c.currency, baseCurrency, if (c.projected) null else day, fxHistory, fx)
    }

    // ---------- Phases, Bundles, Rules & Status (matching shared/billing.ts & shared/bundle.ts) ----------

    private fun migrateLegacyRefundsList(payments: List<PaymentDto>?): List<PaymentDto>? {
        if (payments.isNullOrEmpty()) return payments
        if (payments.none { it.kind == null && it.amount < 0.0 }) return payments
        return payments.map { p -> if (p.kind == null && p.amount < 0.0) p.copy(kind = "refund") else p }
    }

    private fun undatedStop(s: SubscriptionDto): Boolean =
        (s.status == "cancelled" || s.status == "terminated") && s.end.isNullOrBlank() && s.stop == null

    private fun pausedFromOf(s: SubscriptionDto): LocalDate? {
        s.stop?.pausedAt?.let { parseDate(it)?.let { d -> return d } }
        if (s.status == "paused") return parseDate(s.pausedAt)
        return null
    }

    fun isFreeBundlePhase(s: SubscriptionDto): Boolean {
        if (s.bundle?.parentId.isNullOrBlank() && s.included != true) return false
        if (s.price > 0.0) return false
        if (s.intro != null && s.intro.price > 0.0) return false
        if (s.priceHistory.orEmpty().any { it.amount > 0.0 }) return false
        return true
    }

    fun isPostpaid(s: SubscriptionDto): Boolean =
        s.billing == "postpaid" && s.cycle.unit != "lifetime"

    fun isSeparate(s: SubscriptionDto): Boolean =
        s.settlement == "separate" && s.cycle.unit != "lifetime"

    fun isManual(s: SubscriptionDto): Boolean =
        s.renewal == "manual" && s.cycle.unit != "lifetime" && s.billing != "postpaid" && s.settlement != "separate"

    /** Expand multi-phase subscription into per-phase SubscriptionDto views (matching shared/billing.ts phaseSubs). */
    fun phaseSubs(sub: SubscriptionDto): List<SubscriptionDto> {
        val phases = sub.phases
        if (phases.isNullOrEmpty()) {
            val mp = migrateLegacyRefundsList(sub.payments)
            return listOf(if (mp === sub.payments) sub else sub.copy(payments = mp))
        }
        val sorted = phases.sortedBy { it.start }
        val lastStart = sorted.last().start
        return sorted.mapIndexed { i, p ->
            val last = i == sorted.lastIndex
            val nextStart = sorted.getOrNull(i + 1)?.start
            val naturalEnd = p.end ?: nextStart?.let { parseDate(it)?.minusDays(1)?.let(::formatDate) }
            val effectiveEnd = when {
                sub.end != null && (naturalEnd == null || naturalEnd > sub.end) -> sub.end
                else -> naturalEnd
            }
            val paused = !last && sub.status == "paused" && sub.pausedAt != null && naturalEnd != null && naturalEnd > lastStart
            val cancelled = !last && undatedStop(sub) && naturalEnd != null && naturalEnd > lastStart
            sub.copy(
                phases = null,
                expires = null,
                stop = p.stop ?: if (last) sub.stop else null,
                start = p.start,
                billingStart = p.billingStart,
                renewal = p.renewal,
                chargeLeadDays = p.chargeLeadDays,
                cancelLeadDays = p.cancelLeadDays,
                renewalHistory = p.renewalHistory,
                renewalOffsetDays = p.renewalOffsetDays,
                contract = p.contract,
                end = effectiveEnd,
                price = p.price,
                currency = p.currency,
                cycle = p.cycle,
                billing = p.billing,
                methodId = p.methodId,
                region = p.region,
                priceHistory = p.priceHistory,
                intro = p.intro,
                bonus = p.bonus,
                payments = migrateLegacyRefundsList(p.payments),
                nextDue = p.nextDue,
                planned = p.planned,
                bundle = p.bundle,
                included = p.included,
                trialEnd = if (i == 0) sub.trialEnd else null,
                status = when {
                    last -> sub.status
                    paused -> "paused"
                    cancelled -> "cancelled"
                    else -> "active"
                },
                pausedAt = if (last) sub.pausedAt else if (paused) sub.pausedAt else null,
            )
        }
    }

    fun activePhases(sub: SubscriptionDto, day: LocalDate): List<SubscriptionDto> {
        if (sub.phases.isNullOrEmpty()) return phaseSubs(sub)
        val dayStr = formatDate(day)
        return phaseSubs(sub).filter { v -> v.start <= dayStr && (v.end == null || v.end >= dayStr) }
    }

    fun phaseAt(sub: SubscriptionDto, day: LocalDate): SubscriptionDto? =
        activePhases(sub, day).lastOrNull()

    fun currentPhase(sub: SubscriptionDto, day: LocalDate = LocalDate.now()): SubscriptionDto {
        val vs = phaseSubs(sub)
        val dayStr = formatDate(day)
        return phaseAt(sub, day) ?: vs.filter { it.start <= dayStr }.lastOrNull() ?: vs.first()
    }

    fun upcomingPhase(sub: SubscriptionDto, today: LocalDate): SubscriptionDto? {
        val todayStr = formatDate(today)
        if (sub.phases.isNullOrEmpty()) return if (sub.start > todayStr) sub else null
        return phaseSubs(sub).firstOrNull { it.start > todayStr }
    }

    private fun buildParentAvailMap(allSubs: List<SubscriptionDto>): Map<String, ParentAvail> {
        if (allSubs.isEmpty()) return emptyMap()
        val hasBundles = allSubs.any { s ->
            s.bundle?.parentId != null || s.phases.orEmpty().any { it.bundle?.parentId != null }
        }
        if (!hasBundles) return emptyMap()
        val byId = allSubs.associateBy { it.id }
        val result = mutableMapOf<String, ParentAvail>()
        for (s in allSubs) {
            val pid = s.bundle?.parentId ?: s.phases.orEmpty().firstOrNull { it.bundle?.parentId != null }?.bundle?.parentId ?: continue
            if (pid in result || pid == s.id) continue
            val parent = byId[pid] ?: continue
            if (parent.proxy != null || parent.bundle?.parentId != null) continue
            result[pid] = computeParentAvail(parent)
        }
        return result
    }

    private fun computeParentAvail(parent: SubscriptionDto): ParentAvail {
        val vs = phaseSubs(parent)
        val rawSpans = mutableListOf<InclusiveSpan>()
        for (v in vs) {
            val s = parseDate(v.start) ?: continue
            val stopD = parseDate(v.stop?.date)
            val to = when {
                stopD != null -> stopD.minusDays(1)
                else -> parseDate(v.end)
            }
            if (to == null || !s.isAfter(to)) rawSpans.add(InclusiveSpan(s, to))
        }
        val merged = mergeInclusive(rawSpans)
        val pauses = mutableListOf<HalfOpenSpan>()
        for (p in parent.pauses.orEmpty()) {
            val a = parseDate(p.from) ?: continue
            val b = parseDate(p.to) ?: continue
            if (a.isBefore(b)) pauses.add(HalfOpenSpan(a, b))
        }
        if (parent.status == "paused") {
            pauses.add(HalfOpenSpan(parseDate(parent.pausedAt) ?: LocalDate.of(1970, 1, 1), null))
        }
        val undated = if (undatedStop(parent)) (if (parent.status == "terminated") "terminate" else "cancel") else null
        val trialFrom = if (parent.status == "trial" && !parent.trialEnd.isNullOrBlank()) parseDate(parent.start) else null
        val trialUntil = if (parent.status == "trial") parseDate(parent.trialEnd) else null
        val cycles = vs.mapNotNull { v ->
            val a = parseDate(v.start) ?: return@mapNotNull null
            CycleSpan(a, parseDate(v.end), v.cycle)
        }
        return ParentAvail(merged, pauses, undated, trialFrom, trialUntil, cycles)
    }

    private fun mergeInclusive(spans: List<InclusiveSpan>): List<InclusiveSpan> {
        val sorted = spans.filter { it.to == null || !it.from.isAfter(it.to) }.sortedBy { it.from }
        val out = mutableListOf<InclusiveSpan>()
        for (sp in sorted) {
            val last = out.lastOrNull()
            if (last == null) {
                out.add(sp)
            } else if (last.to == null) {
                continue
            } else if (!sp.from.isAfter(last.to.plusDays(1))) {
                val nextTo = if (sp.to == null) null else if (sp.to.isAfter(last.to)) sp.to else last.to
                out[out.lastIndex] = InclusiveSpan(last.from, nextTo)
            } else {
                out.add(sp)
            }
        }
        return out
    }

    private fun availCoversDay(avail: ParentAvail, day: LocalDate): Boolean {
        val inSpan = avail.spans.any { !day.isBefore(it.from) && (it.to == null || !day.isAfter(it.to)) }
        if (!inSpan) return false
        val paused = avail.pauses.any { !day.isBefore(it.from) && (it.to == null || day.isBefore(it.to)) }
        return !paused
    }

    private fun availForPhase(phase: SubscriptionDto, availMap: Map<String, ParentAvail>): ParentAvail? {
        val b = phase.bundle ?: return null
        if (b.follow == false) return null
        return availMap[b.parentId]
    }

    fun effectiveStatus(sub: SubscriptionDto, today: LocalDate = LocalDate.now(), allSubs: List<SubscriptionDto> = emptyList()): String =
        effectiveStatusInternal(sub, today, buildParentAvailMap(allSubs))

    private fun effectiveStatusInternal(s: SubscriptionDto, today: LocalDate, availMap: Map<String, ParentAvail>): String {
        if (!s.phases.isNullOrEmpty()) {
            val vs = phaseSubs(s)
            val v = phaseAt(s, today)
            if (v != null) {
                val st = effectiveStatusInternal(v, today, availMap)
                val idx = vs.indexOfFirst { it.start == v.start }
                val next = vs.getOrNull(idx + 1)
                return if (st == "ending" && next != null) "active" else st
            }
            val todayStr = formatDate(today)
            if (vs.any { it.start > todayStr }) return if (vs.first().start > todayStr) "upcoming" else "paused"
            return effectiveStatusInternal(vs.last(), today, availMap)
        }
        val avail = availForPhase(s, availMap)
        val start = parseDate(s.start) ?: today
        val end = parseDate(s.end)
        val stopDate = parseDate(s.stop?.date)
        val pausedAt = parseDate(s.pausedAt)
        val trialEnd = parseDate(s.trialEnd)
        if (avail != null) {
            if (stopDate != null && !stopDate.isAfter(today)) return if (s.stop?.kind == "terminate") "terminated" else "ended"
            if (undatedStop(s)) return if (s.status == "terminated") "terminated" else "ended"
            if (avail.undatedStop != null) return "ended"
            if (end != null && end.isBefore(today)) return "ended"
            if (today.isBefore(start)) return "upcoming"
            if (s.status == "paused" && (pausedAt == null || !pausedAt.isAfter(today))) return "paused"
            if (!availCoversDay(avail, today)) {
                val open = avail.spans.any { it.to == null }
                val lastTo = avail.spans.lastOrNull()?.to
                return if (!open && lastTo != null && today.isAfter(lastTo)) "ended" else "paused"
            }
            if (isFreeBundlePhase(s) && avail.trialFrom != null && avail.trialUntil != null && !today.isBefore(avail.trialFrom) && today.isBefore(avail.trialUntil)) return "trial"
            if (s.status == "trial" && trialEnd != null && trialEnd.isAfter(today)) return "trial"
            if (s.cycle.unit == "lifetime") return "lifetime"
            val open = avail.spans.any { it.to == null }
            return if (end != null || !open) "ending" else "active"
        }
        if (start.isAfter(today)) return "upcoming"
        if (stopDate != null && !stopDate.isAfter(today)) return if (s.stop?.kind == "terminate") "terminated" else "ended"
        if (s.status == "terminated" && s.stop == null) return "terminated"
        if (s.cycle.unit == "lifetime") return "lifetime"
        if (s.status == "paused" && (pausedAt == null || !pausedAt.isAfter(today))) return "paused"
        if (undatedStop(s) || (end != null && end.isBefore(today))) return "ended"
        if (s.status == "trial" && trialEnd != null && trialEnd.isAfter(today)) return "trial"
        if (end != null) return "ending"
        return "active"
    }

    fun isStoppedStatus(status: String): Boolean = status == "ended" || status == "terminated"

    fun isStopped(sub: SubscriptionDto, today: LocalDate = LocalDate.now()): Boolean =
        isStoppedStatus(effectiveStatus(sub, today))

    /** Active for general display/lists (excludes stopped, paused, proxy). */
    fun isActive(sub: SubscriptionDto, today: LocalDate = LocalDate.now()): Boolean {
        if (sub.proxy != null) return false
        val st = effectiveStatus(sub, today)
        return !isStoppedStatus(st) && st != "paused"
    }

    /** Actively billing count matching Web Overview `计费中` (`totals().activeCount`: active or ending, excludes trial/lifetime/paused/stopped/upcoming/proxy). */
    fun isBilling(sub: SubscriptionDto, today: LocalDate = LocalDate.now(), allSubs: List<SubscriptionDto> = emptyList()): Boolean {
        if (sub.proxy != null) return false
        val st = effectiveStatus(sub, today, allSubs)
        return st == "active" || st == "ending"
    }

    fun statusLabelZh(sub: SubscriptionDto, today: LocalDate = LocalDate.now()): String = when (effectiveStatus(sub, today)) {
        "lifetime" -> "买断"
        "trial" -> "试用"
        "paused" -> "已暂停"
        "ending" -> "即将结束"
        "ended" -> "已取消"
        "terminated" -> "已终止"
        "upcoming" -> "待开始"
        else -> "在用"
    }

    // ---------- Pricing & Share Factor ----------

    fun priceAt(sub: SubscriptionDto, date: LocalDate): Double {
        if (!sub.phases.isNullOrEmpty()) return priceAt(currentPhase(sub, date), date)
        val dateStr = formatDate(date)
        val intro = sub.intro
        if (intro != null && dateStr < intro.until) return intro.price
        val hist = sub.priceHistory
        if (hist.isNullOrEmpty()) return sub.price
        val sorted = hist.sortedBy { it.from }
        var p = sorted.first().amount
        for (h in sorted) {
            if (h.from <= dateStr) p = h.amount
        }
        return p
    }

    fun currentPrice(sub: SubscriptionDto, today: LocalDate = LocalDate.now()): Double {
        val cur = currentPhase(sub, today)
        val st = effectiveStatus(sub, today)
        if (st == "upcoming") return priceAt(cur, parseDate(cur.start) ?: today)
        if (isStoppedStatus(st)) {
            val stopDay = parseDate(cur.stop?.date) ?: parseDate(cur.end)
            return priceAt(cur, if (stopDay != null && stopDay.isBefore(today)) stopDay else today)
        }
        return priceAt(cur, today)
    }

    fun myShareFactor(sub: SubscriptionDto, day: LocalDate): Double {
        if (sub.proxy != null) return 0.0
        val sh = sub.share ?: return 1.0
        if (sh.role != "owner" || sub.price <= 0.0) return 1.0
        val dayStr = formatDate(day)
        var others = 0.0
        for (m in sh.members) {
            if (m.exempt == true) continue
            val joined = m.effectiveJoined
            val left = m.effectiveLeft
            val aboard = (joined == null || joined <= dayStr) && (left == null || left > dayStr)
            if (!aboard) continue
            val ptShare = m.feeHistory
                ?.sortedBy { it.from }
                ?.lastOrNull { it.from <= dayStr }
                ?.share
            others += (ptShare ?: m.share).coerceAtLeast(0.0)
        }
        return ((sub.price - others) / sub.price).coerceAtLeast(0.0)
    }

    // ---------- Core Charge Engine (exact port of shared/billing.ts) ----------

    private fun billingAnchor(s: SubscriptionDto): LocalDate {
        if (s.status == "trial") {
            parseDate(s.trialEnd)?.let { return it }
        }
        return parseDate(s.billingStart) ?: parseDate(s.start) ?: LocalDate.now()
    }

    private fun maxChargeLead(s: SubscriptionDto): Int {
        val base = s.chargeLeadDays ?: 0
        val histMax = s.renewalHistory.orEmpty().maxOfOrNull { it.chargeLeadDays } ?: 0
        return max(base, histMax)
    }

    private fun renewalRuleAt(s: SubscriptionDto, day: LocalDate): Pair<Int, Int> {
        val dayStr = formatDate(day)
        val hit = s.renewalHistory?.lastOrNull { it.from <= dayStr }
        return if (hit != null) hit.chargeLeadDays to hit.cancelLeadDays
        else (s.chargeLeadDays ?: 0) to (s.cancelLeadDays ?: 0)
    }

    private fun renewalDate(s: SubscriptionDto, boundary: LocalDate, initial: Boolean = false): LocalDate {
        if (initial) return boundary
        val offset = s.renewalOffsetDays ?: 0
        val service = if (offset != 0) boundary.plusDays(offset.toLong()) else boundary
        val hist = s.renewalHistory
        if (hist.isNullOrEmpty()) {
            val lead = s.chargeLeadDays ?: 0
            return if (lead != 0) service.minusDays(lead.toLong()) else service
        }
        var date = service.minusDays(hist.first().chargeLeadDays.toLong())
        for (rule in hist.drop(1)) {
            val ruleFrom = parseDate(rule.from) ?: continue
            if (date.isBefore(ruleFrom)) break
            val proposed = service.minusDays(rule.chargeLeadDays.toLong())
            date = if (proposed.isBefore(ruleFrom)) ruleFrom else proposed
        }
        return date
    }

    private fun firstCycle(s: SubscriptionDto, anchor: LocalDate): Int {
        val start = parseDate(s.start) ?: return 0
        val bStart = parseDate(s.billingStart)
        if (bStart != null && anchor == bStart && start.isBefore(anchor)) {
            val cd = cycleDays(s.cycle)
            if (cd.isFinite() && cd > 0) return floor(diffDays(anchor, start) / cd).toInt() - 2
        }
        return 0
    }

    private fun renewalAnchor(s: SubscriptionDto, anchor: LocalDate): LocalDate {
        val original = billingAnchor(s)
        val cd = cycleDays(s.cycle)
        if (!cd.isFinite() || cd <= 0) return anchor
        val first = firstCycle(s, original)
        val guess = max(first, (diffDays(original, anchor) / cd).roundToInt())
        val leadCycles = ceil(maxChargeLead(s) / cd).toInt() + 2
        for (k in max(first, guess - 2)..(guess + leadCycles)) {
            val boundary = nthCharge(original, s.cycle, k)
            if (renewalDate(s, boundary, k == 0 && !isPostpaid(s)) == anchor) return original
        }
        val lead = renewalRuleAt(s, anchor).first
        val offset = s.renewalOffsetDays ?: 0
        return anchor.plusDays((lead - offset).toLong())
    }

    private fun extendBonus(s: SubscriptionDto, d: LocalDate): LocalDate {
        val b = s.bonus ?: return d
        val from = parseDate(b.from) ?: return d
        val until = parseDate(b.until) ?: return d
        return if (!d.isBefore(from) && d.isBefore(until)) until else d
    }

    private fun pausedOn(s: SubscriptionDto, d: LocalDate): Boolean =
        s.pauses.orEmpty().any { p ->
            val a = parseDate(p.from) ?: return@any false
            val b = parseDate(p.to) ?: return@any false
            !d.isBefore(a) && d.isBefore(b)
        }

    private fun paysFirstPeriod(s: SubscriptionDto, date: LocalDate): Boolean {
        if (!s.billingStart.isNullOrBlank() || s.cycle.unit == "lifetime") return false
        val start = parseDate(s.start) ?: return false
        if (!date.isBefore(start)) return false
        val lower = nthCharge(start, s.cycle, -1).minusDays(maxChargeLead(s).toLong())
        return date.isAfter(lower)
    }

    private fun paidService(s: SubscriptionDto, p: PaymentDto): LocalDate {
        parseDate(p.serviceDate)?.let { return it }
        val pDate = parseDate(p.date) ?: return parseDate(s.start) ?: LocalDate.now()
        return if (paysFirstPeriod(s, pDate)) (parseDate(s.start) ?: pDate) else pDate
    }

    fun chargeServicePeriod(s: SubscriptionDto, cashDate: LocalDate, serviceDate: LocalDate? = null): Pair<LocalDate, LocalDate> {
        val offset = s.renewalOffsetDays ?: 0
        val anchor = renewalAnchor(s, cashDate)
        val cd = cycleDays(s.cycle)
        if (!cd.isFinite() || cd <= 0) return cashDate to cashDate.plusDays(1)
        val first = firstCycle(s, anchor)
        val guess = max(first, (diffDays(anchor, cashDate) / cd).roundToInt())
        val maxLead = maxChargeLead(s)
        val original = billingAnchor(s)
        val span = ceil(maxLead / cd).toInt() + 2

        if (isPostpaid(s)) {
            for (k in max(first, guess - 2)..(guess + span)) {
                val boundary = nthCharge(anchor, s.cycle, k)
                if (renewalDate(s, boundary) != cashDate) continue
                val prev = nthCharge(anchor, s.cycle, k - 1)
                val from = serviceDate ?: if (prev == original) prev else prev.plusDays(offset.toLong())
                return from to boundary.plusDays(offset.toLong())
            }
            val until = cashDate.plusDays(renewalRuleAt(s, cashDate).first.toLong())
            val from = serviceDate ?: nthCharge(until.minusDays(offset.toLong()), s.cycle, -1).plusDays(offset.toLong())
            return from to until
        }

        for (k in max(first, guess - 2)..(guess + span)) {
            val boundary = nthCharge(anchor, s.cycle, k)
            if (renewalDate(s, boundary, boundary == original) == cashDate) {
                val from = serviceDate ?: if (boundary == original) boundary else boundary.plusDays(offset.toLong())
                val until = extendBonus(s, nthCharge(anchor, s.cycle, k + 1).plusDays(offset.toLong()))
                return from to until
            }
        }
        val from = serviceDate ?: cashDate.plusDays(renewalRuleAt(s, cashDate).first.toLong())
        val until = extendBonus(s, nthCharge(from.minusDays(offset.toLong()), s.cycle, 1).plusDays(offset.toLong()))
        return from to until
    }

    /** Exact port of shared/billing.ts `manualDueOf(s)`. */
    fun manualDueOf(s: SubscriptionDto): LocalDate? {
        if (!isManual(s)) return null
        parseDate(s.nextDue)?.let { return extendBonus(s, it) }
        val last = s.payments.orEmpty()
            .filter { it.kind == null }
            .sortedBy { it.date }
            .lastOrNull()
        val trialEnd = parseDate(s.trialEnd)
        if (s.status == "trial" && trialEnd != null && (last == null || paidService(s, last).isBefore(trialEnd))) {
            return extendBonus(s, trialEnd)
        }
        if (last != null) {
            val ld = parseDate(last.date) ?: return null
            return extendBonus(s, chargeServicePeriod(s, ld, parseDate(last.serviceDate)).second)
        }
        return extendBonus(s, nthCharge(billingAnchor(s), s.cycle, 1))
    }

    fun manualDue(s: SubscriptionDto, today: LocalDate, allSubs: List<SubscriptionDto> = emptyList()): ManualDueInfo? {
        if (effectiveStatus(s, today, allSubs) != "active") return null
        val cur = currentPhase(s, today)
        if (!isManual(cur) || !cur.end.isNullOrBlank() || isFreeBundlePhase(cur)) return null
        val due = manualDueOf(cur) ?: return null
        val up = upcomingPhase(s, today)
        val upStart = parseDate(up?.start)
        if (upStart != null && !upStart.isAfter(due)) return null
        val d = diffDays(today, due)
        val state = when {
            d > 0 -> "active"
            d == 0L -> "due"
            else -> "overdue"
        }
        return ManualDueInfo(date = due, overdueDays = if (d < 0) -d else 0L, state = state)
    }

    private fun schedule(
        s: SubscriptionDto,
        anchorIn: LocalDate,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate,
        after: LocalDate? = null,
        cashAnchor: Boolean = false,
        avail: ParentAvail? = null,
    ): List<ChargeEvent> {
        val cd = cycleDays(s.cycle)
        if (!cd.isFinite() || cd <= 0.0 || to.isBefore(from)) return emptyList()
        val out = mutableListOf<ChargeEvent>()
        val begin = anchorIn
        val original = billingAnchor(s)
        val anchor = if (cashAnchor) renewalAnchor(s, anchorIn) else anchorIn
        val start = parseDate(s.start) ?: return emptyList()
        val end = parseDate(s.end)
        val stopDate = parseDate(s.stop?.date)
        val trialEnd = parseDate(s.trialEnd)
        val pausedFrom = pausedFromOf(s) ?: if (s.status == "paused") today else null
        val postpaid = isPostpaid(s)
        val offset = s.renewalOffsetDays ?: 0
        val maxLead = maxChargeLead(s)
        val boundaryLimit = to.plusDays(maxLead.toLong())
        val first = firstCycle(s, anchor)
        var k = max(first, floor(diffDays(anchor, from.minusDays(offset.toLong())) / cd).toInt() - 2)
        val undated = undatedStop(s)

        for (guard in 0 until 10_000) {
            val boundary = nthCharge(anchor, s.cycle, k)
            k++
            if (boundary.year > 9000 || boundary.isAfter(boundaryLimit)) break

            if (postpaid) {
                val prev = nthCharge(anchor, s.cycle, k - 2)
                val d = renewalDate(s, boundary)
                val serviceDate = if (prev == original || offset == 0) prev else prev.plusDays(offset.toLong())
                if (d.isAfter(to)) continue
                if (stopDate != null && serviceDate.isAfter(stopDate)) break
                if (end != null && serviceDate.isAfter(end)) break
                if (undated && serviceDate.isAfter(original)) break
                if (pausedFrom != null && !serviceDate.isBefore(pausedFrom)) break
                if (avail != null) {
                    val open = avail.spans.any { it.to == null }
                    val lastDay = if (open) null else avail.spans.lastOrNull()?.to
                    if (!open && (lastDay == null || serviceDate.isAfter(lastDay))) break
                }
                if (serviceDate.isBefore(start) || d.isBefore(from)) continue
                if (after != null && !d.isAfter(after)) continue
                if (cashAnchor && d.isBefore(begin)) continue
                if (s.status == "trial" && trialEnd != null && serviceDate.isBefore(trialEnd)) continue

                val full = priceAt(s, serviceDate)
                val cut = if (end != null && end.isBefore(boundary.minusDays(1))) end.plusDays(1) else null
                val resumed = s.pauses.orEmpty().firstOrNull { p ->
                    val pf = parseDate(p.from)
                    val pt = parseDate(p.to)
                    pf != null && pt != null && !serviceDate.isBefore(pf) && serviceDate.isBefore(pt)
                }?.let { parseDate(it.to) }
                val effectiveUntil = cut ?: boundary
                if (resumed != null && !effectiveUntil.isAfter(resumed)) continue
                val totalPeriodDays = max(1L, diffDays(serviceDate, boundary))
                val amount = if (cut != null || resumed != null) {
                    val activeDays = max(0L, diffDays(resumed ?: serviceDate, effectiveUntil))
                    cents(full * activeDays / totalPeriodDays.toDouble())
                } else full
                out.add(
                    ChargeEvent(
                        sub = s,
                        date = d,
                        amount = amount,
                        currency = s.currency,
                        projected = d.isAfter(today),
                        serviceDate = serviceDate,
                    ),
                )
                continue
            }

            val initial = boundary == original
            val d = renewalDate(s, boundary, initial)
            val serviceDate = if (initial || offset == 0) boundary else boundary.plusDays(offset.toLong())
            if (d.isAfter(to)) continue
            if (stopDate != null && d.isAfter(stopDate)) break
            if (end != null && serviceDate.isAfter(end)) break
            if (undated && boundary.isAfter(original)) break
            if (avail != null) {
                val open = avail.spans.any { it.to == null }
                val lastDay = if (open) null else avail.spans.lastOrNull()?.to
                if (!open && (lastDay == null || serviceDate.isAfter(lastDay))) break
                if (!availCoversDay(avail, serviceDate)) continue
            }
            if (serviceDate.isBefore(start) || d.isBefore(start) || d.isBefore(from)) continue
            if (after != null && !d.isAfter(after)) continue
            if (cashAnchor && d.isBefore(begin)) continue
            if (s.status == "trial" && trialEnd != null && d.isBefore(trialEnd)) continue
            if (pausedFrom != null && !d.isBefore(pausedFrom)) break
            if (pausedOn(s, d)) continue
            out.add(
                ChargeEvent(
                    sub = s,
                    date = d,
                    amount = priceAt(s, d),
                    currency = s.currency,
                    projected = d.isAfter(today),
                    serviceDate = serviceDate,
                ),
            )
        }
        return out
    }

    private fun recordedOnlyCharges(s: SubscriptionDto, from: LocalDate, to: LocalDate, today: LocalDate): List<ChargeEvent> {
        val pays = s.payments.orEmpty().sortedBy { it.date }
        if (pays.isEmpty()) return emptyList()
        val stopDate = parseDate(s.stop?.date)
        return pays.mapNotNull { p ->
            val d = parseDate(p.date) ?: return@mapNotNull null
            if (d.isBefore(from) || d.isAfter(to)) return@mapNotNull null
            if (stopDate != null && d.isAfter(stopDate) && p.kind != "refund") {
                val postpaidOk = isPostpaid(s) && !chargeServicePeriod(s, d).first.isAfter(stopDate)
                if (!postpaidOk) return@mapNotNull null
            }
            val amt = when (p.kind) {
                "failed" -> 0.0
                "refund" -> -abs(p.amount)
                else -> p.amount
            }
            ChargeEvent(
                sub = s,
                date = d,
                amount = amt,
                currency = p.currency ?: s.currency,
                projected = d.isAfter(today),
                kind = p.kind,
                settled = if (p.kind == "failed") null else p.settled,
                note = p.note,
                serviceDate = parseDate(p.serviceDate),
                methodId = p.methodId,
                funding = p.funding,
            )
        }
    }

    private fun rawChargesSingle(
        s: SubscriptionDto,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate,
        avail: ParentAvail?,
    ): List<ChargeEvent> {
        val pays = s.payments.orEmpty().sortedBy { it.date }
        val renewals = pays.filter { it.kind == null }
        val manualStop = if (isManual(s)) manualDueOf(s) else null
        val stopDate = parseDate(s.stop?.date)

        if (pays.isNotEmpty()) {
            val out = recordedOnlyCharges(s, from, to, today).toMutableList()
            if (s.cycle.unit == "lifetime") return out
            val latest = renewals.lastOrNull()?.let { parseDate(it.date) }
            val start = parseDate(s.start) ?: return out
            val bStart = parseDate(s.billingStart)
            val last = when {
                latest == null -> bStart ?: start
                paysFirstPeriod(s, latest) -> start
                else -> latest
            }
            // Manual renewal NEVER fabricates future projected charges beyond recorded payments
            val nextDue = parseDate(s.nextDue)
            val future = if (manualStop != null) emptyList() else schedule(s, nextDue ?: last, from, to, today, after = last, cashAnchor = true, avail = avail)
            val earlier = if (bStart != null && start.isBefore(bStart)) {
                val capCandidates = listOfNotNull(to, bStart.minusDays(1), manualStop?.minusDays(1))
                val cap = capCandidates.minOrNull() ?: to
                if (!cap.isBefore(from)) {
                    val covered = (pays.mapNotNull { parseDate(it.date) } + future.map { it.date }).toSet()
                    schedule(s, bStart, from, cap, today, avail = avail).filter { (it.serviceDate ?: it.date).isBefore(bStart) && it.date !in covered }
                } else emptyList()
            } else emptyList()
            return (earlier + out + future).sortedBy { it.date }
        }

        val start = parseDate(s.start) ?: return emptyList()
        if (s.cycle.unit == "lifetime") {
            if (avail != null && !availCoversDay(avail, start)) return emptyList()
            return if (!start.isBefore(from) && !start.isAfter(to)) {
                listOf(ChargeEvent(s, start, priceAt(s, start), s.currency, projected = start.isAfter(today)))
            } else emptyList()
        }

        val anchor = billingAnchor(s)
        if (manualStop != null) {
            val trialEnd = parseDate(s.trialEnd)
            if (s.status == "trial" && trialEnd != null && !manualStop.isAfter(trialEnd)) return emptyList()
            val cap = if (to.isBefore(manualStop)) to else manualStop.minusDays(1)
            if (cap.isBefore(from)) return emptyList()
            val half = cycleDays(s.cycle) / 2.0
            return schedule(s, anchor, from, cap, today, avail = avail).filter { c ->
                (c.date == anchor && c.date.isBefore(manualStop)) || diffDays(c.date, manualStop) > half
            }
        }

        val nextDue = parseDate(s.nextDue)
        if (nextDue != null) {
            val beforeCap = if (to.isBefore(nextDue)) to else nextDue.minusDays(1)
            val half = cycleDays(s.cycle) / 2.0
            val before = if (!beforeCap.isBefore(from)) {
                schedule(s, anchor, from, beforeCap, today, avail = avail).filter { c ->
                    diffDays(c.date, nextDue) > half
                }
            } else emptyList()
            val after = schedule(s, nextDue, from, to, today, cashAnchor = true, avail = avail)
            return (before + after).sortedBy { it.date }
        }

        if (stopDate != null && stopDate.isBefore(from) && !isPostpaid(s)) return emptyList()
        return schedule(s, anchor, from, to, today, avail = avail)
    }

    private fun chargesSingle(
        s: SubscriptionDto,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate,
        avail: ParentAvail?,
    ): List<ChargeEvent> {
        if (isFreeBundlePhase(s)) return recordedOnlyCharges(s, from, to, today)
        val estFrom = parseDate(s.estimateFrom)
        val recordedDates = s.payments.orEmpty().mapNotNull { parseDate(it.date) }.toSet()
        fun known(c: ChargeEvent): Boolean = estFrom == null || !c.date.isBefore(estFrom) || c.date in recordedDates

        val raw = rawChargesSingle(s, from, to, today, avail).filter(::known)
        val bonus = s.bonus
        val bFrom = parseDate(bonus?.from)
        val bUntil = parseDate(bonus?.until)
        if (bFrom == null || bUntil == null || s.cycle.unit == "lifetime") return raw

        val manualStop = if (isManual(s)) manualDueOf(s) else null
        val settledServices = s.payments.orEmpty().mapNotNull { parseDate(it.serviceDate) }.toSet()
        val lastPaid = s.payments.orEmpty().filter { it.kind == null }.mapNotNull { parseDate(it.date) }.maxOrNull()
        val keep = raw.filter { it.date in recordedDates || (it.serviceDate ?: it.date).isBefore(bFrom) }
        val afterTo = if (manualStop != null && manualStop.minusDays(1).isBefore(to)) manualStop.minusDays(1) else to
        val after = if (manualStop != null && (!s.payments.isNullOrEmpty() || !bUntil.isBefore(manualStop))) {
            emptyList()
        } else {
            val renUntil = renewalDate(s, bUntil)
            val afterCut = if (lastPaid != null && lastPaid.isAfter(renUntil)) lastPaid else renUntil.minusDays(1)
            schedule(s, bUntil, from, afterTo, today, after = afterCut, avail = avail)
        }
        val postpaid = isPostpaid(s)
        val half = cycleDays(s.cycle) / 2.0
        val filteredAfter = after.filter { c ->
            c.date !in recordedDates &&
                (c.serviceDate ?: c.date) !in settledServices &&
                known(c) &&
                (!postpaid || !(c.serviceDate ?: c.date).isBefore(bUntil)) &&
                (manualStop == null ||
                    ((c.serviceDate ?: c.date).isBefore(manualStop) &&
                        ((c.date == bUntil && c.date.isBefore(manualStop)) || diffDays(c.date, manualStop) > half)))
        }
        return (keep + filteredAfter).sortedBy { it.date }
    }

    /**
     * Exact charges for a single subscription in `[from, to]` inclusive.
     */
    fun chargesForSub(
        sub: SubscriptionDto,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate = LocalDate.now(),
        allSubs: List<SubscriptionDto> = emptyList(),
    ): List<ChargeEvent> {
        if (to.isBefore(from) || sub.proxy != null) return emptyList()
        val availMap = buildParentAvailMap(allSubs)
        return phaseSubs(sub)
            .flatMap { v -> chargesSingle(v, from, to, today, availForPhase(v, availMap)) }
            .sortedBy { it.date }
    }

    /**
     * Computes all charge events (excluding failed payments & proxy subscriptions)
     * across `subs` within `[from, to]` inclusive.
     */
    fun chargesBetween(
        subs: List<SubscriptionDto>,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate = LocalDate.now(),
    ): List<ChargeEvent> {
        if (to.isBefore(from)) return emptyList()
        val availMap = buildParentAvailMap(subs)
        val out = mutableListOf<ChargeEvent>()
        for (sub in subs) {
            if (sub.proxy != null) continue
            for (v in phaseSubs(sub)) {
                out.addAll(chargesSingle(v, from, to, today, availForPhase(v, availMap)).filter { it.kind != "failed" })
            }
        }
        return out.sortedWith(compareBy<ChargeEvent> { it.date }.thenBy { it.sub.id })
    }

    /** Next charge or manual due date >= today (or overdue manual due date if requested). */
    fun nextDueDate(sub: SubscriptionDto, today: LocalDate = LocalDate.now(), allSubs: List<SubscriptionDto> = emptyList()): LocalDate? {
        if (sub.proxy != null) return null
        val availMap = buildParentAvailMap(allSubs)
        val st = effectiveStatusInternal(sub, today, availMap)
        if (isStoppedStatus(st) && !isPostpaid(currentPhase(sub, today))) return null
        if (st == "paused") return null

        val cur = currentPhase(sub, today)
        if (sub.phases.isNullOrEmpty() && cur.cycle.unit == "lifetime") {
            if (isFreeBundlePhase(cur)) return null
            val sDate = parseDate(cur.start) ?: return null
            return if (sDate.isAfter(today)) sDate else null
        }

        // Check manual due first (including overdue manual subscriptions so user sees overdue warnings)
        val md = manualDue(sub, today, allSubs)
        if (md != null) return md.date

        val maxCycleDays = phaseSubs(sub).maxOfOrNull { if (it.cycle.unit == "lifetime") 0.0 else cycleDays(it.cycle) } ?: 365.0
        val bonusExtra = phaseSubs(sub).maxOfOrNull { p ->
            val u = parseDate(p.bonus?.until)
            if (u != null && u.isAfter(today)) diffDays(today, u) else 0L
        } ?: 0L
        val horizonDays = max(396L, ceil(maxCycleDays * 2.0).toLong() + maxChargeLead(cur) + bonusExtra + 32L)
        val found = phaseSubs(sub)
            .flatMap { v -> chargesSingle(v, today, today.plusDays(horizonDays), today, availForPhase(v, availMap)) }
            .sortedBy { it.date }
            .firstOrNull { c ->
                c.kind == null && c.paidOn == null && !(c.date == today && c.unpaid == null && c.sub.payments.orEmpty().any { it.kind == null && parseDate(it.date) == today })
            }
        return found?.date
    }

    // ---------- Monthly Cost / MRR (matching shared/billing.ts & shared/metrics.ts) ----------

    fun monthlyGross(s: SubscriptionDto, day: LocalDate = LocalDate.now(), fx: FxTableDto = FxTableDto()): Double {
        if (!s.phases.isNullOrEmpty()) {
            val cur = currentPhase(s, day)
            val others = activePhases(s, day).filter { it.start != cur.start }
            return others.sumOf { convert(monthlyGross(it, day, fx), it.currency, cur.currency, fx) } + monthlyGross(cur, day, fx)
        }
        if (s.cycle.unit == "lifetime" || isFreeBundlePhase(s)) return 0.0
        if (isManual(s)) {
            val due = manualDueOf(s)
            if (due != null && !day.isBefore(due)) return 0.0
        }
        val p = priceAt(s, day)
        val bonusDays = s.bonus?.let { b ->
            val f = parseDate(b.from)
            val u = parseDate(b.until)
            if (f != null && u != null && day.isBefore(u)) max(0L, diffDays(f, u)).toDouble() else 0.0
        } ?: 0.0
        val days = cycleDays(s.cycle) + bonusDays
        if (!days.isFinite() || days <= 0.0) return 0.0
        return p * DAYS_PER_MONTH / days
    }

    /** Monthly contribution in base currency (my share unless full = true), matching Web contributionOn(). */
    fun contributionOn(
        sub: SubscriptionDto,
        baseCurrency: String,
        fx: FxTableDto,
        day: LocalDate = LocalDate.now(),
        fxDate: LocalDate? = null,
        full: Boolean = false,
        fxHistory: FxHistoryMap = emptyMap(),
        allSubs: List<SubscriptionDto> = emptyList(),
    ): Double = contributionOnInternal(sub, baseCurrency, fx, day, fxDate, full, fxHistory, buildParentAvailMap(allSubs))

    private fun contributionOnInternal(
        s: SubscriptionDto,
        baseCurrency: String,
        fx: FxTableDto,
        day: LocalDate,
        fxDate: LocalDate?,
        full: Boolean,
        fxHistory: FxHistoryMap,
        availMap: Map<String, ParentAvail>,
    ): Double {
        if (s.proxy != null) return 0.0
        if (!s.phases.isNullOrEmpty()) {
            return activePhases(s, day).sumOf { v ->
                contributionOnInternal(v, baseCurrency, fx, day, fxDate, full, fxHistory, availMap)
            }
        }
        if (s.cycle.unit == "lifetime" || isFreeBundlePhase(s)) return 0.0
        val start = parseDate(s.start) ?: return 0.0
        if (start.isAfter(day)) return 0.0
        val stopD = parseDate(s.stop?.date)
        if (stopD != null && !stopD.isAfter(day)) return 0.0
        val endD = parseDate(s.end)
        if (endD != null && endD.isBefore(day)) return 0.0
        if (undatedStop(s)) return 0.0
        val pausedAt = parseDate(s.pausedAt)
        if (s.status == "paused" && (pausedAt == null || !pausedAt.isAfter(day))) return 0.0
        val stopPaused = parseDate(s.stop?.pausedAt)
        if (stopPaused != null && !stopPaused.isAfter(day)) return 0.0
        val avail = availForPhase(s, availMap)
        if (avail != null && !availCoversDay(avail, day)) return 0.0
        val trialEnd = parseDate(s.trialEnd)
        if (s.status == "trial" && trialEnd != null && trialEnd.isAfter(day)) return 0.0
        val gross = monthlyGross(s, day, fx)
        val inBase = convertOn(gross, s.currency, baseCurrency, fxDate, fxHistory, fx)
        return inBase * if (full) 1.0 else myShareFactor(s, day)
    }

    /** Amortized monthly cost in base currency (my share). */
    fun monthlyCost(
        sub: SubscriptionDto,
        baseCurrency: String,
        fx: FxTableDto,
        today: LocalDate = LocalDate.now(),
        allSubs: List<SubscriptionDto> = emptyList(),
    ): Double = contributionOn(sub, baseCurrency, fx, today, fxDate = null, full = false, allSubs = allSubs)

    /** Full-share amortized monthly cost in base currency (used by Overview Bubble map to match Web). */
    fun monthlyCostFull(
        sub: SubscriptionDto,
        baseCurrency: String,
        fx: FxTableDto,
        today: LocalDate = LocalDate.now(),
        allSubs: List<SubscriptionDto> = emptyList(),
    ): Double = contributionOn(sub, baseCurrency, fx, today, fxDate = null, full = true, allSubs = allSubs)

    fun totalMonthly(
        subs: List<SubscriptionDto>,
        baseCurrency: String,
        fx: FxTableDto,
        today: LocalDate = LocalDate.now(),
    ): Double {
        val availMap = buildParentAvailMap(subs)
        return subs.sumOf { contributionOnInternal(it, baseCurrency, fx, today, null, false, emptyMap(), availMap) }
    }

    // ---------- Transfers & Resales Cash Flows ----------

    private data class CashFlowRow(
        val sub: SubscriptionDto,
        val date: LocalDate,
        val amountBase: Double,
        val owed: Boolean = false,
        val prepaid: Boolean = false,
        val original: ChargeEvent? = null,
    )

    private fun netCashRows(
        subs: List<SubscriptionDto>,
        from: LocalDate,
        to: LocalDate,
        today: LocalDate,
        baseCurrency: String,
        fx: FxTableDto,
        fxHistory: FxHistoryMap,
    ): List<CashFlowRow> {
        val out = mutableListOf<CashFlowRow>()
        val charges = chargesBetween(subs, from, to, today)
        for (c in charges) {
            val baseAmt = chargeBase(c, baseCurrency, fx, fxHistory) * myShareFactor(c.sub, c.date)
            out.add(
                CashFlowRow(
                    sub = c.sub,
                    date = c.date,
                    amountBase = baseAmt,
                    owed = c.unpaid != null && !c.date.isAfter(today),
                    prepaid = c.paidOn != null && c.date.isAfter(today),
                    original = c,
                ),
            )
        }
        for (sub in subs) {
            if (sub.proxy != null) continue
            for (tr in sub.transfers.orEmpty()) {
                val d = parseDate(tr.date) ?: continue
                if (d.isBefore(from) || d.isAfter(to)) continue
                val signed = if (tr.kind == "buy") tr.amount else -tr.amount
                val v = convertOn(signed, tr.currency, baseCurrency, if (d.isAfter(today)) null else d, fxHistory, fx)
                out.add(CashFlowRow(sub = sub, date = d, amountBase = v))
            }
            for (re in sub.resales.orEmpty()) {
                val d = parseDate(re.date) ?: continue
                if (d.isBefore(from) || d.isAfter(to)) continue
                val v = -convertOn(re.amount, re.currency, baseCurrency, if (d.isAfter(today)) null else d, fxHistory, fx)
                out.add(CashFlowRow(sub = sub, date = d, amountBase = v))
            }
        }
        return out.sortedWith(compareBy<CashFlowRow> { it.date }.thenBy { it.sub.id })
    }

    private fun summarizeCash(rows: List<CashFlowRow>, today: LocalDate): Triple<Double, Double, Double> {
        var total = 0.0
        var paid = 0.0
        var pending = 0.0
        for (r in rows) {
            total += r.amountBase
            val done = !r.owed && (!r.date.isAfter(today) || r.prepaid)
            if (done) paid += r.amountBase else pending += r.amountBase
        }
        return Triple(total, paid, pending)
    }

    // Keep credits and zero-net subscriptions, which the spending treemap omits.
    fun receipt(
        subs: List<SubscriptionDto>,
        from: LocalDate,
        to: LocalDate,
        baseCurrency: String,
        fx: FxTableDto,
        today: LocalDate,
        fxHistory: FxHistoryMap = emptyMap(),
        allHistory: Boolean = false,
    ): SpendReceipt {
        val rows = netCashRows(subs, from, to, today, baseCurrency, fx, fxHistory)
        val (total, paid, pending) = summarizeCash(rows, today)
        val effectiveFrom = if (allHistory) rows.minOfOrNull { it.date } ?: today else from
        val groups = rows.groupBy { it.sub.category.trim() }.map { (name, group) ->
            val items = group.groupBy { it.sub.id }.values.map { entries ->
                ReceiptLine(entries.first().sub, entries.sumOf { it.amountBase }, entries.size)
            }.sortedWith(compareByDescending<ReceiptLine> { it.amount }.thenBy { it.sub.id })
            ReceiptGroup(name, group.sumOf { it.amountBase }, items)
        }.sortedWith(compareByDescending<ReceiptGroup> { it.amount }.thenBy { it.category })
        return SpendReceipt(effectiveFrom, to, total, paid, pending, rows.size, rows.distinctBy { it.sub.id }.size, groups)
    }

    // ---------- Overview Statement (full charge basis matching Web Overview.tsx) ----------

    fun monthSpendSummary(
        subs: List<SubscriptionDto>,
        baseCurrency: String,
        fx: FxTableDto,
        ym: YearMonth = YearMonth.now(),
        today: LocalDate = LocalDate.now(),
        fxHistory: FxHistoryMap = emptyMap(),
    ): MonthSpendSummary {
        val from = ym.atDay(1)
        val to = ym.atEndOfMonth()
        val prevYm = ym.minusMonths(1)
        val curCharges = chargesBetween(subs, from, to, today)
        val prevCharges = chargesBetween(subs, prevYm.atDay(1), prevYm.atEndOfMonth(), today)

        val total = curCharges.sumOf { chargeBase(it, baseCurrency, fx, fxHistory) }
        val paid = curCharges.filter { !it.projected }.sumOf { chargeBase(it, baseCurrency, fx, fxHistory) }
        val projected = curCharges.filter { it.projected }.sumOf { chargeBase(it, baseCurrency, fx, fxHistory) }
        val prevTotal = prevCharges.sumOf { chargeBase(it, baseCurrency, fx, fxHistory) }

        val daysInMonth = ym.lengthOfMonth()
        val byDay = DoubleArray(daysInMonth)
        for (c in curCharges) {
            val idx = (c.date.dayOfMonth - 1).coerceIn(0, daysInMonth - 1)
            byDay[idx] += chargeBase(c, baseCurrency, fx, fxHistory)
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
            count = curCharges.count { it.kind != "refund" },
            deltaVsLastMonth = total - prevTotal,
            dailyCumulative = cumulative,
            todayIndex = todayIdx,
        )
    }

    // ---------- Calendar Month Report (matching Web shared/scope-report.ts monthReport) ----------

    fun monthReport(
        subs: List<SubscriptionDto>,
        baseCurrency: String,
        fx: FxTableDto,
        ym: YearMonth,
        today: LocalDate,
        fxHistory: FxHistoryMap = emptyMap(),
    ): MonthReportData {
        val from = ym.atDay(1)
        val to = ym.atEndOfMonth()
        val curRows = netCashRows(subs, from, to, today, baseCurrency, fx, fxHistory)
        val (total, paid, pending) = summarizeCash(curRows, today)

        val prevYm = ym.minusMonths(1)
        val prevTotal = summarizeCash(netCashRows(subs, prevYm.atDay(1), prevYm.atEndOfMonth(), today, baseCurrency, fx, fxHistory), today).first
        val prevDelta = total - prevTotal
        val prevPct = if (prevTotal > 0.005) prevDelta / prevTotal else null

        val yoyYm = ym.minusYears(1)
        val yoyRows = netCashRows(subs, yoyYm.atDay(1), yoyYm.atEndOfMonth(), today, baseCurrency, fx, fxHistory)
        val hasYoy = yoyRows.any { it.original?.kind != "refund" }
        val yoyTotal = summarizeCash(yoyRows, today).first
        val yoyDelta = if (hasYoy) total - yoyTotal else null
        val yoyPct = if (hasYoy && yoyTotal > 0.005) (total - yoyTotal) / yoyTotal else null

        val months6 = (5 downTo 0).map { offset ->
            val m = ym.minusMonths(offset.toLong())
            val r = if (m == ym) curRows else netCashRows(subs, m.atDay(1), m.atEndOfMonth(), today, baseCurrency, fx, fxHistory)
            val (mt, mp, mpend) = summarizeCash(r, today)
            MonthCash(m.toString(), mt, mp, mpend)
        }
        val nextYm = ym.plusMonths(1)
        val nextRows = netCashRows(subs, nextYm.atDay(1), nextYm.atEndOfMonth(), today, baseCurrency, fx, fxHistory)
        val (nt, np, npend) = summarizeCash(nextRows, today)
        val nextMonth = MonthCash(nextYm.toString(), nt, np, npend)

        val debits = curRows.mapNotNull { r ->
            val orig = r.original ?: return@mapNotNull null
            if (r.owed || orig.kind == "refund" || r.amountBase <= 0.0) return@mapNotNull null
            NetChargeRow(r.sub, r.date, r.amountBase, orig, r.owed, r.prepaid)
        }
        val debitSum = debits.sumOf { it.amountBase }.coerceAtLeast(1e-9)
        val catComp = compactComposition(
            debits.groupBy { it.sub.category }
                .map { (k, list) ->
                    val v = list.sumOf { it.amountBase }
                    CompositionEntry(k, v, v / debitSum)
                }
                .sortedByDescending { it.amount },
        )
        val methodTotals = mutableMapOf<String, Double>()
        for (d in debits) {
            for ((mid, share) in d.original.sources()) {
                val key = mid.orEmpty()
                methodTotals[key] = (methodTotals[key] ?: 0.0) + d.amountBase * share
            }
        }
        val methodComp = compactComposition(
            methodTotals.entries
                .filter { it.value > 0.005 }
                .map { (k, v) -> CompositionEntry(k, v, v / debitSum) }
                .sortedByDescending { it.amount },
        )

        val mv = if (!from.isAfter(today)) {
            val end = if (to.isBefore(today)) to else today
            val m = movement(subs, from.minusDays(1), end, if (end == today) null else end, baseCurrency, fx, fxHistory)
            if (m.items.isNotEmpty() || abs(m.fx) >= 0.005) m else null
        } else null

        val stops = stopHistory(subs, baseCurrency, fx, today, fxHistory, from, to)

        return MonthReportData(
            month = ym.toString(),
            total = total,
            paid = paid,
            pending = pending,
            count = curRows.count { it.original != null && !it.owed && it.original.kind != "refund" },
            prevDelta = prevDelta,
            prevPct = prevPct,
            yoyDelta = yoyDelta,
            yoyPct = yoyPct,
            months6 = months6,
            nextMonth = nextMonth,
            movement = mv,
            categories = catComp,
            methods = methodComp,
            topCharges = debits.sortedByDescending { it.amountBase }.take(5),
            upcoming = debits.filter { it.date.isAfter(today) },
            stops = stops,
        )
    }

    private fun compactComposition(rows: List<CompositionEntry>): List<CompositionEntry> {
        if (rows.size <= 6) return rows
        val rest = rows.drop(5)
        return rows.take(5) + CompositionEntry(
            key = "",
            amount = rest.sumOf { it.amount },
            share = rest.sumOf { it.share },
            isOther = true,
        )
    }

    // ---------- MRR Movement / Waterfall (matching shared/metrics.ts movement) ----------

    fun movement(
        subs: List<SubscriptionDto>,
        start: LocalDate,
        end: LocalDate,
        endFx: LocalDate?,
        baseCurrency: String,
        fx: FxTableDto,
        fxHistory: FxHistoryMap = emptyMap(),
    ): MrrMovement {
        val availMap = buildParentAvailMap(subs)
        var from = 0.0
        var fxImpact = 0.0
        var to = 0.0
        var added = 0.0
        var expansion = 0.0
        var contraction = 0.0
        var churned = 0.0
        val items = mutableListOf<MovementItem>()

        for (s in subs) {
            val a0 = contributionOnInternal(s, baseCurrency, fx, start, start, false, fxHistory, availMap)
            val a = contributionOnInternal(s, baseCurrency, fx, start, endFx, false, fxHistory, availMap)
            val b = contributionOnInternal(s, baseCurrency, fx, end, endFx, false, fxHistory, availMap)
            from += a0
            fxImpact += (a - a0)
            to += b
            val d = b - a
            if (!d.isFinite() || abs(d) < 0.005) continue
            val kind = when {
                a < 0.005 -> "added"
                b < 0.005 -> "churned"
                d > 0 -> "expansion"
                else -> "contraction"
            }
            when (kind) {
                "added" -> added += abs(d)
                "churned" -> churned += abs(d)
                "expansion" -> expansion += abs(d)
                "contraction" -> contraction += abs(d)
            }
            items.add(MovementItem(sub = s, kind = kind, delta = d, fromMrr = a, toMrr = b))
        }
        return MrrMovement(
            from = from,
            fx = fxImpact,
            to = to,
            added = added,
            expansion = expansion,
            contraction = contraction,
            churned = churned,
            items = items.sortedByDescending { abs(it.delta) },
        )
    }

    fun monthMovement(
        subs: List<SubscriptionDto>,
        endDate: LocalDate,
        historical: Boolean,
        baseCurrency: String,
        fx: FxTableDto,
        fxHistory: FxHistoryMap = emptyMap(),
    ): MrrMovement {
        val start = endDate.withDayOfMonth(1).minusDays(1)
        return movement(subs, start, endDate, if (historical) endDate else null, baseCurrency, fx, fxHistory)
    }

    // ---------- Annual & All-Time Outlooks (matching shared/scope-report.ts) ----------

    fun cumulativeTrend(months: List<MonthCash>, today: LocalDate): CumulativeTrend {
        val values = mutableListOf<Double>()
        var acc = 0.0
        for (m in months) {
            acc += if (m.total.isFinite()) m.total else 0.0
            values.add(acc)
        }
        val todayYm = YearMonth.from(today).toString()
        val k = months.indexOfFirst { it.month == todayYm }
        if (k < 0) {
            val firstMonth = months.firstOrNull()?.month
            return if (firstMonth != null && firstMonth > todayYm) {
                CumulativeTrend(values, nowAt = -1f, nowValue = 0.0)
            } else {
                CumulativeTrend(values, nowAt = null, nowValue = null)
            }
        }
        val days = today.lengthOfMonth().coerceAtLeast(1)
        val at = max(0f, k - 1 + today.dayOfMonth.toFloat() / days.toFloat())
        val prevVal = if (k > 0) values[k - 1] else 0.0
        val nowVal = prevVal + if (months[k].paid.isFinite()) months[k].paid else 0.0
        return CumulativeTrend(values, nowAt = at, nowValue = nowVal)
    }

    fun yearOutlook(
        subs: List<SubscriptionDto>,
        baseCurrency: String,
        fx: FxTableDto,
        year: Int,
        today: LocalDate,
        fxHistory: FxHistoryMap = emptyMap(),
    ): YearOutlookData {
        val yFrom = LocalDate.of(year, 1, 1)
        val yTo = LocalDate.of(year, 12, 31)
        val yearRows = netCashRows(subs, yFrom, yTo, today, baseCurrency, fx, fxHistory)
        val (curTotal, curPaid, curPending) = summarizeCash(yearRows, today)

        val months = (1..12).map { m ->
            val ym = YearMonth.of(year, m)
            val prefix = ym.toString()
            val mRows = yearRows.filter { YearMonth.from(it.date).toString() == prefix }
            val (t, p, pend) = summarizeCash(mRows, today)
            MonthCash(prefix, t, p, pend)
        }

        val through = if (year == today.year) today else yTo
        val lastFrom = LocalDate.of(year - 1, 1, 1)
        val lastThrough = if (through.monthValue == 2 && through.dayOfMonth == 29) {
            LocalDate.of(year - 1, 2, 28)
        } else {
            LocalDate.of(year - 1, through.monthValue, through.dayOfMonth)
        }
        val ytd = netCashRows(subs, yFrom, through, today, baseCurrency, fx, fxHistory)
        val last = netCashRows(subs, lastFrom, lastThrough, today, baseCurrency, fx, fxHistory)
        val ytdAmt = ytd.sumOf { it.amountBase }
        val lastAmt = last.sumOf { it.amountBase }
        val sameDelta = if (last.isNotEmpty()) ytdAmt - lastAmt else null
        val samePct = if (last.isNotEmpty() && lastAmt > 0.005) (ytdAmt - lastAmt) / lastAmt else null

        val bySub = mutableMapOf<String, Triple<SubscriptionDto, Double, Double>>()
        for (r in ytd) {
            val e = bySub[r.sub.id]
            bySub[r.sub.id] = Triple(r.sub, (e?.second ?: 0.0) + r.amountBase, e?.third ?: 0.0)
        }
        for (r in last) {
            val e = bySub[r.sub.id]
            bySub[r.sub.id] = Triple(r.sub, e?.second ?: 0.0, (e?.third ?: 0.0) + r.amountBase)
        }
        val lastThroughStr = formatDate(lastThrough)
        val drivers = if (last.isEmpty()) emptyList() else bySub.values.mapNotNull { (s, curV, prevV) ->
            val d = curV - prevV
            if (abs(d) < 0.005) return@mapNotNull null
            val kind = when {
                abs(prevV) < 0.005 && s.start > lastThroughStr -> "added"
                abs(curV) < 0.005 && isStopped(s, today) -> "stopped"
                d > 0 -> "up"
                else -> "down"
            }
            YearDriver(s, kind, curV, prevV, d)
        }.sortedByDescending { abs(it.delta) }

        val nextYm = YearMonth.from(today).plusMonths(1)
        val nextMRows = netCashRows(subs, nextYm.atDay(1), nextYm.atEndOfMonth(), today, baseCurrency, fx, fxHistory)
        val (nmt, nmp, nmpend) = summarizeCash(nextMRows, today)
        val monthAgoYm = nextYm.minusYears(1)
        val monthAgoRows = netCashRows(subs, monthAgoYm.atDay(1), monthAgoYm.atEndOfMonth(), today, baseCurrency, fx, fxHistory)
        val monthAgoAmt = monthAgoRows.sumOf { it.amountBase }
        val nextMonthDelta = if (monthAgoRows.isNotEmpty()) nmt - monthAgoAmt else null
        val nextMonthPct = if (monthAgoRows.isNotEmpty() && monthAgoAmt > 0.005) (nmt - monthAgoAmt) / monthAgoAmt else null

        val nextYearRows = netCashRows(subs, LocalDate.of(year + 1, 1, 1), LocalDate.of(year + 1, 12, 31), today, baseCurrency, fx, fxHistory)
        val nextYearTotal = nextYearRows.sumOf { it.amountBase }
        val nextYearDelta = if (yearRows.isNotEmpty()) nextYearTotal - curTotal else null
        val nextYearPct = if (yearRows.isNotEmpty() && curTotal > 0.005) (nextYearTotal - curTotal) / curTotal else null

        return YearOutlookData(
            year = year,
            total = curTotal,
            paid = curPaid,
            pending = curPending,
            months = months,
            trend = cumulativeTrend(months, today),
            samePeriodAmount = ytdAmt,
            samePeriodPrev = lastAmt,
            samePeriodDelta = sameDelta,
            samePeriodPct = samePct,
            drivers = drivers,
            nextMonth = MonthCash(nextYm.toString(), nmt, nmp, nmpend),
            nextMonthDelta = nextMonthDelta,
            nextMonthPct = nextMonthPct,
            nextYearTotal = nextYearTotal,
            nextYearDelta = nextYearDelta,
            nextYearPct = nextYearPct,
        )
    }

    fun earliestLedgerDate(subs: List<SubscriptionDto>, today: LocalDate): LocalDate {
        var best = today
        for (s in subs) {
            if (s.proxy != null) continue
            // An early purchase or transfer may be in a previous calendar year.
            for (phase in phaseSubs(s)) {
                parseDate(phase.start)?.let { if (it.isBefore(best)) best = it }
                for (payment in phase.payments.orEmpty()) {
                    if (payment.kind != "failed") parseDate(payment.date)?.let { if (it.isBefore(best)) best = it }
                }
            }
            for (transfer in s.transfers.orEmpty()) {
                parseDate(transfer.date)?.let { if (it.isBefore(best)) best = it }
            }
            for (re in s.resales.orEmpty()) {
                parseDate(re.date)?.let { if (it.isBefore(best)) best = it }
            }
        }
        return best
    }

    fun spendPiecesBetween(
        subs: List<SubscriptionDto>,
        from: LocalDate,
        to: LocalDate,
        baseCurrency: String,
        fx: FxTableDto,
        today: LocalDate,
        fxHistory: FxHistoryMap = emptyMap(),
    ): List<SpendPiece> {
        val rows = netCashRows(subs, from, to, today, baseCurrency, fx, fxHistory)
        return buildSpendPieces(rows)
    }

    private fun buildSpendPieces(rows: List<CashFlowRow>): List<SpendPiece> {
        val buckets = linkedMapOf<String, SpendPiece>()
        val subTotals = mutableMapOf<String, Double>()
        for (r in rows) {
            val orig = r.original
            if (orig != null) {
                val region = orig.sub.region.orEmpty()
                for ((mid, share) in orig.sources()) {
                    val mKey = mid.orEmpty()
                    val amt = r.amountBase * share
                    val key = "${r.sub.id}|$mKey|${orig.currency}|$region"
                    val prev = buckets[key]
                    buckets[key] = SpendPiece(
                        sub = r.sub,
                        methodId = mKey,
                        currency = orig.currency,
                        region = region,
                        amount = (prev?.amount ?: 0.0) + amt,
                    )
                }
            } else {
                val cur = r.sub
                val key = "${cur.id}||${cur.currency}|${cur.region.orEmpty()}"
                val prev = buckets[key]
                buckets[key] = SpendPiece(cur, "", cur.currency, cur.region.orEmpty(), (prev?.amount ?: 0.0) + r.amountBase)
            }
            subTotals[r.sub.id] = (subTotals[r.sub.id] ?: 0.0) + r.amountBase
        }
        return buckets.values
            .filter { it.amount > 0.005 && (subTotals[it.sub.id] ?: 0.0) > 0.005 }
            .sortedByDescending { it.amount }
    }

    fun allOutlook(
        subs: List<SubscriptionDto>,
        baseCurrency: String,
        fx: FxTableDto,
        today: LocalDate,
        fxHistory: FxHistoryMap = emptyMap(),
    ): AllOutlookData {
        val first = earliestLedgerDate(subs, today)
        val rows = netCashRows(subs, first, today, today, baseCurrency, fx, fxHistory)
        val since = rows.minOfOrNull { it.date } ?: today
        val total = rows.sumOf { it.amountBase }

        val months = mutableListOf<MonthCash>()
        var cursor = YearMonth.from(since)
        val endYm = YearMonth.from(today)
        while (!cursor.isAfter(endYm)) {
            val ymStr = cursor.toString()
            val mRows = rows.filter { YearMonth.from(it.date).toString() == ymStr }
            val (t, p, pend) = summarizeCash(mRows, today)
            months.add(MonthCash(ymStr, t, p, pend))
            cursor = cursor.plusMonths(1)
        }
        val years = months.groupBy { it.month.take(4) }
            .map { (y, list) -> y to list.sumOf { it.total } }
            .sortedBy { it.first }
        val bySubMap = mutableMapOf<String, Pair<SubscriptionDto, Double>>()
        for (r in rows) {
            val prev = bySubMap[r.sub.id]
            bySubMap[r.sub.id] = r.sub to ((prev?.second ?: 0.0) + r.amountBase)
        }
        val bySub = bySubMap.values.filter { it.second > 0.005 }.sortedByDescending { it.second }
        return AllOutlookData(
            since = since,
            total = total,
            months = months,
            years = years,
            bySub = bySub,
            pieces = buildSpendPieces(rows),
        )
    }

    fun yearDays(
        subs: List<SubscriptionDto>,
        baseCurrency: String,
        fx: FxTableDto,
        year: Int,
        today: LocalDate,
        fxHistory: FxHistoryMap = emptyMap(),
    ): List<DayCash> {
        val from = LocalDate.of(year, 1, 1)
        val to = LocalDate.of(year, 12, 31)
        val byDay = netCashRows(subs, from, to, today, baseCurrency, fx, fxHistory).groupBy { it.date }
        val out = mutableListOf<DayCash>()
        var d = from
        while (!d.isAfter(to)) {
            val rows = byDay[d].orEmpty()
            val (t, p, pend) = summarizeCash(rows, today)
            val daySubs = rows.groupBy { it.sub }
                .entries
                .sortedByDescending { (_, list) -> list.sumOf { abs(it.amountBase) } }
                .map { it.key }
            out.add(DayCash(d, t, p, pend, daySubs))
            d = d.plusDays(1)
        }
        return out
    }

    // ---------- Cash vs Accrual & Prepaid Value ----------

    private fun coverage(c: ChargeEvent): Pair<LocalDate, LocalDate> {
        val s = c.sub
        if (s.cycle.unit == "lifetime") return c.date to c.date.plusDays(1)
        val period = chargeServicePeriod(s, c.date, c.serviceDate)
        val sEnd = parseDate(s.end)?.plusDays(1)
        val end = if (sEnd != null && sEnd.isBefore(period.second)) sEnd else period.second
        return period.first to if (end.isAfter(period.first)) end else period.first.plusDays(1)
    }

    fun cashVsAccrual(
        subs: List<SubscriptionDto>,
        baseCurrency: String,
        fx: FxTableDto,
        today: LocalDate,
        back: Int,
        fwd: Int,
        fxHistory: FxHistoryMap = emptyMap(),
    ): List<CashAccrualRow> {
        val curYm = YearMonth.from(today)
        val firstYm = curYm.minusMonths(back.toLong())
        val lastYm = curYm.plusMonths(fwd.toLong())
        val first = firstYm.atDay(1)
        val last = lastYm.atEndOfMonth()

        val cashMap = linkedMapOf<String, Double>()
        val accrualMap = linkedMapOf<String, Double>()
        var m = firstYm
        while (!m.isAfter(lastYm)) {
            val k = m.toString()
            cashMap[k] = 0.0
            accrualMap[k] = 0.0
            m = m.plusMonths(1)
        }

        for (c in chargesBetween(subs, first, last, today)) {
            val k = YearMonth.from(c.date).toString()
            if (k in cashMap) {
                cashMap[k] = (cashMap[k] ?: 0.0) + chargeBase(c, baseCurrency, fx, fxHistory) * myShareFactor(c.sub, c.date)
            }
        }
        for (c in chargesBetween(subs, first.minusMonths(24), last, today)) {
            if (c.sub.cycle.unit == "lifetime") continue
            val v = chargeBase(c, baseCurrency, fx, fxHistory) * myShareFactor(c.sub, c.date)
            val (a, b) = coverage(c)
            val totalDays = max(1L, diffDays(a, b)).toDouble()
            val perDay = v / totalDays
            var cur = a
            while (cur.isBefore(b)) {
                val mEndExcl = YearMonth.from(cur).plusMonths(1).atDay(1)
                val segEnd = if (mEndExcl.isBefore(b)) mEndExcl else b
                val k = YearMonth.from(cur).toString()
                if (k in accrualMap) {
                    accrualMap[k] = (accrualMap[k] ?: 0.0) + perDay * diffDays(cur, segEnd)
                }
                cur = segEnd
            }
        }
        for (sub in subs) {
            if (sub.proxy != null) continue
            for (re in sub.resales.orEmpty()) {
                val d = parseDate(re.date) ?: continue
                if (d.isBefore(first) || d.isAfter(last)) continue
                val v = -convertOn(re.amount, re.currency, baseCurrency, if (d.isAfter(today)) null else d, fxHistory, fx)
                val k = YearMonth.from(d).toString()
                if (k in cashMap) {
                    cashMap[k] = (cashMap[k] ?: 0.0) + v
                    accrualMap[k] = (accrualMap[k] ?: 0.0) + v
                }
            }
        }
        val todayYmStr = curYm.toString()
        return cashMap.keys.map { k ->
            CashAccrualRow(
                month = k,
                cash = cashMap[k] ?: 0.0,
                accrual = accrualMap[k] ?: 0.0,
                projected = k > todayYmStr,
            )
        }
    }

    fun prepaidValue(
        subs: List<SubscriptionDto>,
        baseCurrency: String,
        fx: FxTableDto,
        today: LocalDate,
        fxHistory: FxHistoryMap = emptyMap(),
    ): PrepaidValueSummary {
        val availMap = buildParentAvailMap(subs)
        val items = mutableListOf<PrepaidItem>()
        for (s in subs) {
            if (s.proxy != null) continue
            var value = 0.0
            var until: LocalDate? = null
            for (p in phaseSubs(s)) {
                val stopD = parseDate(p.stop?.date)
                if (stopD != null && !stopD.isAfter(today)) continue
                val startD = parseDate(p.start) ?: continue
                if (p.cycle.unit == "lifetime" || startD.isAfter(today)) continue
                val lookbackMonths = 12L * max(1, if (p.cycle.unit == "year") p.cycle.every else 1) + 1L
                val past = chargesSingle(p, today.minusMonths(lookbackMonths), today, today, availForPhase(p, availMap))
                    .filter { it.kind == null && it.unpaid == null }
                val last = past.lastOrNull() ?: continue
                val (a, b) = coverage(last)
                val pEndExcl = parseDate(p.end)?.plusDays(1)
                val end = if (pEndExcl != null && pEndExcl.isBefore(b)) pEndExcl else b
                if (!end.isAfter(today)) continue
                val ratio = diffDays(today, end).toDouble() / max(1L, diffDays(a, b)).toDouble()
                value += chargeBase(last, baseCurrency, fx, fxHistory) * myShareFactor(p, today) * ratio
                if (until == null || end.isAfter(until)) until = end
            }
            if (value > 0.01 && until != null) {
                items.add(PrepaidItem(s, value, until))
            }
        }
        val losses = stopLosses(subs, baseCurrency, fx, today, fxHistory)
        return PrepaidValueSummary(
            total = items.sumOf { it.value },
            unusedTotal = losses.sumOf { it.lossBase },
            items = items.sortedByDescending { it.value },
        )
    }

    // ---------- Stops, Tenure, TopUps & Ledger Events ----------

    fun stopHistory(
        subs: List<SubscriptionDto>,
        baseCurrency: String,
        fx: FxTableDto,
        today: LocalDate,
        fxHistory: FxHistoryMap = emptyMap(),
        from: LocalDate? = null,
        to: LocalDate? = null,
    ): List<StopLossItem> {
        val availMap = buildParentAvailMap(subs)
        val out = mutableListOf<StopLossItem>()
        for (sub in subs) {
            if (sub.proxy != null) continue
            for (phase in phaseSubs(sub)) {
                val st = phase.stop ?: continue
                // Selling transfers the unused service to its buyer, rather than wasting it.
                if (phase.transfers.orEmpty().any { it.kind == "sell" && it.date == st.date }) continue
                val stopDate = parseDate(st.date) ?: continue
                val paidThrough = parseDate(st.paidThrough) ?: stopDate
                if (stopDate.isAfter(today)) continue
                if (from != null && stopDate.isBefore(from)) continue
                if (to != null && stopDate.isAfter(to)) continue

                val factor = myShareFactor(phase, stopDate)
                val lookback = stopDate.minusYears(maxOf(3L, phase.cycle.every.toLong() + 1L)).let { if (it.isBefore(parseDate(phase.start) ?: it)) parseDate(phase.start) ?: it else it }
                val lastCharge = chargesSingle(phase.copy(stop = null, end = null, status = "active"), lookback, stopDate, stopDate, availForPhase(phase, availMap))
                    .filter { it.kind == null && it.amount > 0 }
                    .lastOrNull()
                val (pFrom, pUntil) = if (lastCharge != null) coverage(lastCharge) else stopDate to paidThrough.plusDays(1)
                val periodDays = max(1L, diffDays(pFrom, pUntil))
                val unusedDays = min(periodDays, max(0L, diffDays(stopDate, paidThrough)))
                val paid = (lastCharge?.amount ?: 0.0) * factor
                val prorated = paid * unusedDays.toDouble() / periodDays.toDouble()
                val refunded = phase.payments.orEmpty()
                    .filter { it.kind == "refund" && (parseDate(it.date)?.let { d -> !d.isBefore(stopDate) && !d.isAfter(today) } == true) }
                    .sumOf { abs(it.amount) } * factor
                val loss = if (refunded + 0.005 >= prorated) 0.0 else max(0.0, prorated - refunded)
                val wastedDays = if (prorated > 0.0) (unusedDays * loss / prorated).roundToInt() else 0
                out.add(
                    StopLossItem(
                        sub = sub,
                        kind = st.kind ?: "cancel",
                        date = stopDate,
                        paidThrough = paidThrough,
                        reason = if (st.kind == "terminate") st.reason else null,
                        currency = phase.currency,
                        paid = paid,
                        paidBase = convertOn(paid, phase.currency, baseCurrency, stopDate, fxHistory, fx),
                        refunded = refunded,
                        refundedBase = convertOn(refunded, phase.currency, baseCurrency, stopDate, fxHistory, fx),
                        loss = loss,
                        lossBase = convertOn(loss, phase.currency, baseCurrency, stopDate, fxHistory, fx),
                        wastedDays = wastedDays,
                    ),
                )
            }
        }
        return out.sortedWith(compareByDescending<StopLossItem> { it.date }.thenByDescending { it.lossBase })
    }

    fun stopLosses(
        subs: List<SubscriptionDto>,
        baseCurrency: String,
        fx: FxTableDto,
        today: LocalDate,
        fxHistory: FxHistoryMap = emptyMap(),
        from: LocalDate? = null,
        to: LocalDate? = null,
    ): List<StopLossItem> =
        stopHistory(subs, baseCurrency, fx, today, fxHistory, from, to).filter { it.lossBase > 0.005 }

    fun subscriptionTenure(subs: List<SubscriptionDto>, today: LocalDate): TenureSummary {
        val own = subs.filter { it.proxy == null }
        val activeDays = mutableListOf<Long>()
        val stoppedDays = mutableListOf<Long>()
        var quickChurn = 0
        val longest = mutableListOf<Pair<SubscriptionDto, Long>>()

        for (s in own) {
            val start = parseDate(s.start) ?: continue
            if (start.isAfter(today)) continue
            val st = effectiveStatus(s, today, subs)
            val end = parseDate(s.stop?.date) ?: parseDate(s.end)
            val days = if (isStoppedStatus(st)) {
                val e = if (end != null && !end.isAfter(today)) end else today
                max(0L, diffDays(start, e))
            } else {
                max(0L, diffDays(start, today))
            }
            if (isStoppedStatus(st)) {
                stoppedDays.add(days)
                if (days <= 90) quickChurn++
            } else {
                activeDays.add(days)
                if (s.cycle.unit != "lifetime") longest.add(s to days)
            }
        }

        val first = earliestLedgerDate(own, today)
        val series = mutableListOf<Pair<String, Int>>()
        var ym = YearMonth.from(first)
        val endYm = YearMonth.from(today)
        var peak = 0
        while (!ym.isAfter(endYm)) {
            val d = if (ym == endYm) today else ym.atEndOfMonth()
            val cnt = own.count { s ->
                val st = effectiveStatus(s, d, subs)
                st == "active" || st == "ending" || st == "trial"
            }
            if (cnt > peak) peak = cnt
            series.add(ym.toString() to cnt)
            ym = ym.plusMonths(1)
        }
        return TenureSummary(
            avgActiveDays = if (activeDays.isEmpty()) 0 else activeDays.average().roundToInt(),
            avgStoppedDays = if (stoppedDays.isEmpty()) 0 else stoppedDays.average().roundToInt(),
            quickChurnCount = quickChurn,
            peakCount = peak,
            longest = longest.sortedByDescending { it.second }.take(6),
            activeSeries = series,
        )
    }

    fun topUpPlan(
        methods: List<PaymentMethodDto>,
        subs: List<SubscriptionDto>,
        fx: FxTableDto,
        today: LocalDate,
        months: Int = 6,
        fxHistory: FxHistoryMap = emptyMap(),
    ): List<TopUpItem> {
        val out = mutableListOf<TopUpItem>()
        for (m in methods) {
            val forecast = walletForecast(m, subs, fx, today, fxHistory, months) ?: continue
            val runway = forecast.runway
            val bal = runway.currentBalance
            if (!forecast.hasUpcoming && bal >= 0.0) continue
            val need = forecast.need
            val deadline = if (bal < 0.0) today else runway.runsOutOn
            val minNeed = if (bal < 0.0) -bal else forecast.firstDeficit
            val byCard = m.kind.lowercase() in setOf("appstore", "googleplay", "giftcard", "phone", "carrier")
            val cards = if (byCard && need > 0.0) {
                val denoms = TOPUP_DENOMS[m.currency.uppercase()] ?: listOf(10.0.pow(max(1, log10(max(10.0, need)).roundToInt())).toInt())
                pickCards(need, denoms)
            } else emptyList()
            out.add(TopUpItem(m, bal, need, deadline, minNeed, forecast.due, cards, runway.monthlyDrain))
        }
        return out.sortedBy { it.deadline ?: LocalDate.of(9999, 12, 31) }
    }

    private fun pickCards(need: Double, denoms: List<Int>): List<Int> {
        val ds = denoms.sortedDescending()
        val cards = mutableListOf<Int>()
        var left = need
        for (d in ds) {
            while (left >= d && cards.size < 20) {
                cards.add(d)
                left -= d
            }
        }
        if (left > 0.005) {
            cards.add(ds.reversed().firstOrNull { it >= left } ?: ds.last())
        }
        return cards
    }

    fun ledgerEvents(
        subs: List<SubscriptionDto>,
        baseCurrency: String,
        fx: FxTableDto,
        today: LocalDate,
        fxHistory: FxHistoryMap = emptyMap(),
    ): List<LedgerEventItem> {
        val availMap = buildParentAvailMap(subs)
        val out = mutableListOf<LedgerEventItem>()
        for (sub in subs) {
            if (sub.proxy != null) continue
            val vs = phaseSubs(sub)
            vs.forEachIndexed { i, v ->
                val startD = parseDate(v.start) ?: return@forEachIndexed
                if (v.cycle.unit == "lifetime") {
                    if (!startD.isAfter(today)) {
                        out.add(LedgerEventItem(startD, sub, "buy", convertOn(v.price, v.currency, baseCurrency, startD, fxHistory, fx), null))
                    }
                    return@forEachIndexed
                }
                if (!startD.isAfter(today)) {
                    val mrr = contributionOnInternal(v, baseCurrency, fx, startD, null, false, fxHistory, availMap).let {
                        if (it > 0.005) it else convert(monthlyGross(v, startD, fx), v.currency, baseCurrency, fx) * myShareFactor(v, startD)
                    }
                    if (i == 0) {
                        out.add(LedgerEventItem(startD, sub, "start", mrr, null))
                    } else {
                        val prev = vs[i - 1]
                        val prevEnd = parseDate(prev.end)
                        val isContig = prevEnd != null && !prevEnd.isAfter(startD) && diffDays(prevEnd, startD) <= 4
                        if (isContig) {
                            val before = contributionOnInternal(prev, baseCurrency, fx, startD.minusDays(1), null, false, fxHistory, availMap)
                            out.add(LedgerEventItem(startD, sub, "switch", mrr - before, "${formatMoney(prev.price, prev.currency)} → ${formatMoney(v.price, v.currency)}"))
                        } else {
                            out.add(LedgerEventItem(startD, sub, "resume", mrr, formatMoney(v.price, v.currency)))
                        }
                    }
                }
                val hist = v.priceHistory.orEmpty().sortedBy { it.from }
                for (j in 1 until hist.size) {
                    val d = parseDate(hist[j].from) ?: continue
                    if (d.isAfter(today)) continue
                    val prevP = hist[j - 1].amount
                    val curP = hist[j].amount
                    if (abs(curP - prevP) < 1e-6) continue
                    val deltaMrr = convert((curP - prevP) * DAYS_PER_MONTH / cycleDays(v.cycle), v.currency, baseCurrency, fx) * myShareFactor(v, d)
                    out.add(LedgerEventItem(d, sub, "price", deltaMrr, "${formatMoney(prevP, v.currency)} → ${formatMoney(curP, v.currency)}"))
                }
                val introUntil = parseDate(v.intro?.until)
                if (introUntil != null && !introUntil.isAfter(today) && introUntil.isAfter(startD)) {
                    val deltaMrr = convert((v.price - v.intro!!.price) * DAYS_PER_MONTH / cycleDays(v.cycle), v.currency, baseCurrency, fx) * myShareFactor(v, introUntil)
                    out.add(LedgerEventItem(introUntil, sub, "intro-end", deltaMrr, null))
                }
                val stopD = parseDate(v.stop?.date)
                val endD = parseDate(v.end)
                val next = vs.getOrNull(i + 1)
                val mergedIntoSwitch = next != null && endD != null && parseDate(next.start)?.let { !endD.isAfter(it) && diffDays(endD, it) <= 4 } == true
                if (stopD != null && !stopD.isAfter(today)) {
                    val before = contributionOnInternal(v.copy(stop = null, status = "active"), baseCurrency, fx, stopD, null, false, fxHistory, availMap)
                    out.add(LedgerEventItem(stopD, sub, if (v.stop?.kind == "terminate") "terminate" else "end", -before, v.stop?.reason))
                } else if (endD != null && endD.isBefore(today) && !mergedIntoSwitch) {
                    val before = contributionOnInternal(v, baseCurrency, fx, endD, null, false, fxHistory, availMap)
                    out.add(LedgerEventItem(endD.plusDays(1), sub, "end", -before, null))
                }
                val pausedD = pausedFromOf(v)
                if (pausedD != null && !pausedD.isAfter(today)) {
                    val before = contributionOnInternal(v.copy(status = "active", pausedAt = null), baseCurrency, fx, pausedD, null, false, fxHistory, availMap)
                    out.add(LedgerEventItem(pausedD, sub, "pause", -before, null))
                }
            }
        }
        return out.sortedByDescending { it.date }
    }

    // ---------- Wallet Runway ----------

    fun runwayFor(
        method: PaymentMethodDto,
        subs: List<SubscriptionDto>,
        fx: FxTableDto,
        today: LocalDate = LocalDate.now(),
        fxHistory: FxHistoryMap = emptyMap(),
    ): WalletRunway? = walletForecast(method, subs, fx, today, fxHistory, 12)?.runway

    private data class WalletForecast(
        val runway: WalletRunway,
        val need: Double,
        val due: Double,
        val firstDeficit: Double,
        val hasUpcoming: Boolean,
    )

    private fun walletForecast(
        method: PaymentMethodDto,
        subs: List<SubscriptionDto>,
        fx: FxTableDto,
        today: LocalDate,
        fxHistory: FxHistoryMap,
        months: Int,
    ): WalletForecast? {
        val horizon = today.plusMonths(months.toLong())
        val yearEnd = today.plusYears(1)
        val calibrated = method.balance ?: return null
        val asOf = parseDate(method.balanceAsOf)?.coerceAtMost(today) ?: today
        val expiry = parseDate(method.balanceExpires)?.takeUnless { it < asOf }
        val linked = subs.filter { it.proxy == null && isActive(it, today) && currentPhase(it, today).methodId == method.id }
        val drain = linked.sumOf { monthlyCostFull(it, method.currency, fx, today, subs) }
        // Include previous/future phases and individual payment overrides, even on inactive subscriptions.
        val charges = chargesBetween(subs, asOf.plusDays(1), maxOf(yearEnd, horizon), today).mapNotNull { c ->
            val share = c.sources().filter { it.first == method.id }.sumOf { it.second }
            if (share <= 0.0) return@mapNotNull null
            val amount = chargeBase(c, method.currency, fx, fxHistory) * share
            if (amount == 0.0) null else c to amount
        }
        var bal = calibrated
        var expired = false
        fun afterExpiry(value: Double, day: LocalDate): Double {
            if (!expired && expiry != null && day > expiry) {
                expired = true
                return minOf(value, 0.0)
            }
            return value
        }
        for ((c, amount) in charges) {
            if (c.date > today) break
            bal = afterExpiry(bal, c.date) - amount
        }
        bal = afterExpiry(bal, today)
        var remaining = bal
        var covered = 0
        var runsOutOn: LocalDate? = null
        var shortfallSub: SubscriptionDto? = null
        var shortfallAmount = 0.0
        var shortfallCurrency = method.currency
        var beforeShortfall = bal
        var topUp = max(0.0, -bal)
        var need = topUp
        var due = 0.0
        var firstDeficit = 0.0
        for ((c, amount) in charges) {
            if (c.date <= today) continue
            remaining = afterExpiry(remaining, c.date)
            if (runsOutOn == null && amount > 0) {
                if (remaining >= amount - 0.005) {
                    covered++
                } else {
                    runsOutOn = c.date
                    shortfallSub = c.sub
                    shortfallAmount = c.amount * c.sources().filter { it.first == method.id }.sumOf { it.second }
                    shortfallCurrency = c.currency
                    beforeShortfall = remaining
                    firstDeficit = amount - remaining
                }
            }
            remaining -= amount
            if (c.date <= yearEnd) topUp = max(topUp, -remaining)
            if (c.date <= horizon) {
                need = max(need, -remaining)
                due += amount
            }
        }
        val daysLeft = runsOutOn?.let { daysUntil(it, today) }
        val runway = WalletRunway(
            method = method,
            currentBalance = bal,
            monthlyDrain = drain,
            coveredCharges = covered,
            runsOutOn = runsOutOn,
            daysLeft = daysLeft,
            topUp12m = topUp,
            linkedSubs = linked,
            shortfallSub = shortfallSub,
            shortfallAmount = shortfallAmount,
            shortfallCurrency = shortfallCurrency,
            beforeShortfall = beforeShortfall,
        )
        return WalletForecast(runway, need, due, firstDeficit, charges.any { it.first.date > today })
    }

    // ---------- Full Insights / Checkup (matching all 8 Web rules in shared/metrics.ts) ----------

    private fun baseName(name: String): String = name
        .lowercase()
        .replace(Regex("[（(].*?[）)]"), "")
        .replace(Regex("\\b(mac|ios|ipad|pro|plus|premium|main|主号|小号)\\b"), "")
        .replace(Regex("主号|小号|\\d+(\\.\\d+)?"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun computeInsights(
        subs: List<SubscriptionDto>,
        methods: List<PaymentMethodDto>,
        settings: SyncedSettingsDto,
        fx: FxTableDto,
        today: LocalDate = LocalDate.now(),
        fxHistory: FxHistoryMap = emptyMap(),
    ): List<InsightItem> {
        val out = mutableListOf<InsightItem>()
        val base = settings.baseCurrency
        val live = subs.filter { s ->
            s.proxy == null && effectiveStatus(s, today, subs) in setOf("active", "ending", "trial")
        }

        // 0. Unrefunded stop loss
        val losses = stopLosses(subs, base, fx, today, fxHistory)
        if (losses.isNotEmpty()) {
            val lossSubs = losses.map { it.sub }.distinctBy { it.id }
            out.add(
                InsightItem(
                    id = "unused",
                    tone = "warn",
                    title = "停用造成的已付未用损失",
                    body = "累计 ${formatMoney(losses.sumOf { it.lossBase }, base)}，共 ${losses.size} 项。",
                    sub = lossSubs.firstOrNull(),
                    subs = lossSubs,
                ),
            )
        }

        // Overdue manual renewals
        val overdue = live.filter { s -> manualDue(s, today, subs)?.state == "overdue" }
        if (overdue.isNotEmpty()) {
            out.add(
                InsightItem(
                    id = "overdue",
                    tone = "warn",
                    title = "${overdue.size} 项手动续费已逾期",
                    body = overdue.take(3).joinToString("、") { it.name } + "，请确认是否已续费或停用。",
                    sub = overdue.first(),
                    subs = overdue,
                ),
            )
        }

        // Plan to drop expiring within 30 days
        val dropsSoon = live.filter { s ->
            s.planToDrop == true && (nextDueDate(s, today, subs)?.let { d -> daysUntil(d, today) in 0..30 } == true)
        }
        if (dropsSoon.isNotEmpty()) {
            val savedMonthly = dropsSoon.sumOf { monthlyCost(it, base, fx, today, subs) }
            out.add(
                InsightItem(
                    id = "drops",
                    tone = "warn",
                    title = "${dropsSoon.size} 项计划放生即将到期",
                    body = "到期取消预计每月省下 ${formatMoney(savedMonthly, base)}（${dropsSoon.take(2).joinToString("、") { it.name }}）。",
                    sub = dropsSoon.first(),
                    subs = dropsSoon,
                ),
            )
        }

        // 1. Long-cycle renewals within 60 days
        val yearly = live.mapNotNull { s ->
            val cur = currentPhase(s, today)
            if (cycleDays(cur.cycle) < 180.0 || effectiveStatus(s, today, subs) != "active") return@mapNotNull null
            val n = nextDueDate(s, today, subs) ?: return@mapNotNull null
            if (daysUntil(n, today) in 0..60) s to n else null
        }.sortedBy { it.second }
        if (yearly.isNotEmpty()) {
            val sum = yearly.sumOf { (s, d) -> convert(priceAt(s, d), currentPhase(s, d).currency, base, fx) }
            out.add(
                InsightItem(
                    id = "yearly-window",
                    tone = "warn",
                    title = "${yearly.size} 项长周期订阅将在 60 天内续费",
                    body = "合计约 ${formatCompactMoney(sum, base)}，不想续记得提前取消。",
                    sub = yearly.first().first,
                    subs = yearly.map { it.first },
                ),
            )
        }

        // 2. Suspected duplicates
        val dupGroups = mutableMapOf<String, MutableList<SubscriptionDto>>()
        for (s in live) {
            if (s.share != null) continue
            val bn = baseName(s.name)
            if (bn.length < 2) continue
            val cur = currentPhase(s, today)
            val bucket = "${bn}|${cur.currency}|${(ln(max(1.0, cur.price)) * 4.0).roundToInt()}|${s.account.orEmpty().trim().lowercase()}"
            dupGroups.getOrPut(bucket) { mutableListOf() }.add(s)
        }
        for ((_, g) in dupGroups) {
            if (g.size < 2) continue
            val sum = g.sumOf { monthlyCost(it, base, fx, today, subs) }
            out.add(
                InsightItem(
                    id = "dup-${g.first().id}",
                    tone = "info",
                    title = "疑似重复订阅：${g.first().name}",
                    body = "共有 ${g.size} 项相近订阅，月支出合计 ${formatCompactMoney(sum, base)}。",
                    sub = g.first(),
                    subs = g,
                ),
            )
        }

        // 3. Price hikes in past 12 months
        val yearAgoStr = formatDate(today.minusMonths(12))
        val todayStr = formatDate(today)
        val hikes = live.filter { s ->
            val cur = currentPhase(s, today)
            val hist = cur.priceHistory.orEmpty()
            val recent = hist.filter { it.from > yearAgoStr && it.from <= todayStr }.sortedBy { it.from }
            if (recent.isEmpty() || hist.size <= 1) return@filter false
            val firstFrom = parseDate(recent.first().from) ?: return@filter false
            priceAt(cur, today) > priceAt(cur, firstFrom.minusDays(1))
        }
        if (hikes.isNotEmpty()) {
            out.add(
                InsightItem(
                    id = "hikes",
                    tone = "warn",
                    title = "过去一年有 ${hikes.size} 项订阅涨过价",
                    body = hikes.joinToString("、") { it.name },
                    sub = hikes.first(),
                    subs = hikes,
                ),
            )
        }

        // 4. Intro offer ending within 30 days
        for (s in live) {
            val cur = currentPhase(s, today)
            val intro = cur.intro ?: continue
            val until = parseDate(intro.until) ?: continue
            val days = daysUntil(until, today)
            if (days in 1..30) {
                out.add(
                    InsightItem(
                        id = "intro-${s.id}",
                        tone = "warn",
                        title = "${s.name} 首期优惠还有 $days 天到期",
                        body = "将从 ${formatMoney(intro.price, cur.currency)} 恢复为 ${formatMoney(cur.price, cur.currency)}。",
                        sub = s,
                        subs = listOf(s),
                    ),
                )
            }
        }

        // 5. Low wallet balance within lowRunwayDays (default 30d)
        for (m in methods) {
            val r = runwayFor(m, subs, fx, today, fxHistory) ?: continue
            val days = r.daysLeft ?: continue
            if (days <= (m.lowRunwayDays ?: 30)) {
                out.add(
                    InsightItem(
                        id = "bal-${m.id}",
                        tone = "warn",
                        title = "${m.name} 余额将在 ${r.runsOutOn?.let { "${it.monthValue}月${it.dayOfMonth}日" } ?: "${days}天后"} 不足",
                        body = if (r.shortfallSub != null) {
                            "${r.shortfallSub.name} 需扣 ${formatMoney(r.shortfallAmount, r.shortfallCurrency)}，届时余额 ${formatCompactMoney(r.beforeShortfall, m.currency)}。"
                        } else {
                            "预计 ${days} 天后不足，建议充值 ${formatMoney(r.topUp12m, m.currency)}。"
                        },
                        sub = r.shortfallSub,
                        subs = listOfNotNull(r.shortfallSub),
                        methods = listOf(m),
                        href = "WALLET",
                    ),
                )
            }
        }

        // 6. FX exposure (matching Web Image 9: `47% 的支出以外币计价`)
        val byCcy = mutableMapOf<String, Double>()
        var totalMrr = 0.0
        for (s in live) {
            val cur = currentPhase(s, today)
            val v = contributionOn(s, base, fx, today, fxDate = null, full = false, fxHistory = fxHistory, allSubs = subs)
            totalMrr += v
            byCcy[cur.currency.uppercase()] = (byCcy[cur.currency.uppercase()] ?: 0.0) + v
        }
        val foreign = byCcy.entries.filter { !it.key.equals(base, true) && it.value > 0.005 }.sortedByDescending { it.value }
        if (totalMrr > 0.005 && foreign.isNotEmpty()) {
            val foreignShare = foreign.sumOf { it.value } / totalMrr
            val topCcy = foreign.first()
            val topCcyName = currencyNameZh(topCcy.key)
            val topSharePct = ((topCcy.value / totalMrr) * 100.0).roundToInt()
            out.add(
                InsightItem(
                    id = "fx",
                    tone = "info",
                    title = "${(foreignShare * 100.0).roundToInt()}% 的支出以外币计价",
                    body = "最大的是${topCcyName}（${topSharePct}%）。${topCcyName}贬值时这部分会变便宜，反之变贵。",
                ),
            )
        }

        // 7. Missing payment method
        val noMethod = live.filter { s ->
            val cur = currentPhase(s, today)
            cur.methodId.isNullOrBlank() && !isFreeBundlePhase(cur)
        }
        if (noMethod.isNotEmpty()) {
            out.add(
                InsightItem(
                    id = "nomethod",
                    tone = "info",
                    title = "${noMethod.size} 项订阅未指定支付方式",
                    body = "补全支付方式后，钱包余额预测和资金流向会更准确。",
                    sub = noMethod.first(),
                    subs = noMethod,
                ),
            )
        }

        // 8. Most expensive subscription fact (matching Web Image 9: `Gemini 是最贵的订阅`)
        val topSub = live.map { s ->
            s to (contributionOn(s, base, fx, today, fxDate = null, full = false, fxHistory = fxHistory, allSubs = subs) / DAYS_PER_MONTH)
        }.maxByOrNull { it.second }
        if (topSub != null && topSub.second > 0.0005 && totalMrr > 0.005) {
            val pct = ((topSub.second * DAYS_PER_MONTH / totalMrr) * 100.0).roundToInt()
            out.add(
                InsightItem(
                    id = "top",
                    tone = "good",
                    title = "${topSub.first.name} 是最贵的订阅",
                    body = "每天约 ${formatMoney(topSub.second, base)}，占月支出 ${pct}%。",
                    sub = topSub.first,
                    subs = listOf(topSub.first),
                ),
            )
        }

        return out
    }

    // ---------- Reminders & Formatting ----------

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
        "CNY" -> "¥"
        "JPY" -> "JP¥"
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
        val sign = if (amount < -0.0005) "-" else ""
        return "$sign$sym$clean"
    }

    fun formatMoneyExact2(amount: Double, currency: String, masked: Boolean = false): String {
        if (masked) return "****"
        val sym = currencySymbol(currency)
        val rounded = if (currency.uppercase() in setOf("JPY", "KRW", "VND", "IDR")) {
            String.format(java.util.Locale.US, "%.0f", abs(amount))
        } else {
            String.format(java.util.Locale.US, "%.2f", abs(amount))
        }
        val sign = if (amount < -0.0005) "-" else ""
        return "$sign$sym$rounded"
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
        val sign = if (amount < -0.0005) "-" else ""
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
        return when {
            amount < -0.005 -> "+$raw"
            signedAmounts && amount > 0.005 -> "−$raw"
            else -> raw
        }
    }

    fun formatSignedCompactExpense(
        amount: Double,
        currency: String,
        signedAmounts: Boolean,
        masked: Boolean = false,
    ): String {
        if (masked) return "****"
        val raw = formatCompactMoney(abs(amount), currency, false)
        return when {
            amount < -0.005 -> "+$raw"
            signedAmounts && amount > 0.005 -> "−$raw"
            else -> raw
        }
    }

    /** Heat level 1..4 matching shared/calendar.ts heatLevel(). */
    fun heatLevel(value: Double, maxVal: Double): Int {
        if (value <= 0.0 || maxVal <= 0.0) return 0
        return ceil(sqrt(value / maxVal) * 4.0).toInt().coerceIn(1, 4)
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
