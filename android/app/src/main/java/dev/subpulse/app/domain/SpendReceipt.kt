package dev.subpulse.app.domain

import dev.subpulse.app.data.model.SubscriptionDto
import java.time.LocalDate

data class ReceiptLine(val sub: SubscriptionDto, val amount: Double, val count: Int)
data class ReceiptGroup(val category: String, val amount: Double, val lines: List<ReceiptLine>)
data class SpendReceipt(
    val from: LocalDate,
    val to: LocalDate,
    val total: Double,
    val paid: Double,
    val pending: Double,
    val count: Int,
    val subscriptions: Int,
    val groups: List<ReceiptGroup>,
)

internal enum class ReceiptPeriod(val label: String) {
    DAY("每日"), MONTH("月度"), YEAR("年度");

    fun bounds(date: LocalDate) = when (this) {
        DAY -> date to date
        MONTH -> date.withDayOfMonth(1) to date.withDayOfMonth(date.lengthOfMonth())
        YEAR -> date.withDayOfYear(1) to date.withDayOfYear(date.lengthOfYear())
    }
}

internal fun receiptAmount(amount: Double, currency: String, signed: Boolean, masked: Boolean): String {
    if (masked) return "****"
    val sign = when {
        amount <= -.005 -> "+"
        signed && amount >= .005 -> "−"
        else -> ""
    }
    return sign + BillingEngine.formatMoneyFixed2(kotlin.math.abs(amount), currency)
}
