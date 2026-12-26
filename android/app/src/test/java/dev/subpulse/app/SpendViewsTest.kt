package dev.subpulse.app

import dev.subpulse.app.data.model.*
import dev.subpulse.app.domain.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class SpendViewsTest {
    private val today = LocalDate.of(2024, 2, 18)
    private val fx = FxTableDto(rates = mapOf("CNY" to 7.0))
    private val settings = SyncedSettingsDto()
    private val sub = SubscriptionDto("a", "Music", start = "2024-02-10", price = 10.0)
    private val upcoming = sub.copy(id = "b", name = "Backup", start = "2024-02-26", price = 13.0)

    @Test fun boundariesFollowWeekPreferenceAndLeapYear() {
        val day = LocalDate.of(2023, 1, 1)
        assertEquals(day.minusDays(6) to day, BoardPeriod.WEEK.bounds(day, 1))
        assertEquals(day to day.plusDays(6), BoardPeriod.WEEK.bounds(day, 0))
        assertEquals(day to day, BoardPeriod.DAY.bounds(day, 1))
        assertEquals(LocalDate.of(2024, 2, 29), BoardPeriod.MONTH.bounds(today, 1).second)
        assertEquals(BoardPeriod.MONTH.bounds(today, 0), ReceiptPeriod.MONTH.bounds(today))
        assertEquals(LocalDate.of(2024, 12, 31), ReceiptPeriod.YEAR.bounds(today).second)
    }

    @Test fun boardUsesOverviewAmountsAndSeparatesPaidFromProjected() {
        val ledger = listOf(sub.copy(price = 60.0, currency = "CNY"), upcoming)
        val history = mapOf("2024-02-10" to mapOf("CNY" to 6.0))
        val board = SpendBoard.load(BoardPeriod.MONTH, today, ledger, settings, fx, history)
        val statement = BillingEngine.monthSpendSummary(ledger, "USD", fx, YearMonth.from(today), today, history)
        assertEquals(29, board.days)
        assertEquals(10.0, board.series(BoardMetric.PAID)[9], .001)
        assertEquals(13.0, board.series(BoardMetric.PENDING)[25], .001)
        assertEquals(statement.total, board.series(BoardMetric.TOTAL).sum(), .001)
        assertEquals(statement.paid, board.paid.sumOf { it.amount }, .001)
        assertEquals(statement.projected, board.pending.sumOf { it.amount }, .001)
        assertEquals(.5f, board.paidFraction, .001f)
        assertEquals(board.series(BoardMetric.ACTIVITY), board.series(BoardMetric.TOTAL, counts = true))
    }

    @Test fun dailySeriesKeepsEachEntryAndEmptyDaysAreSafe() {
        val ledger = listOf(sub, upcoming.copy(start = sub.start))
        val board = SpendBoard.load(BoardPeriod.DAY, LocalDate.parse(sub.start), ledger, settings, fx, emptyMap())
        assertEquals(listOf(10.0, 13.0), board.series(BoardMetric.TOTAL))
        assertEquals(listOf(1.0, 1.0), board.series(BoardMetric.TOTAL, counts = true))
        val empty = SpendBoard.load(BoardPeriod.DAY, today, ledger, settings, fx, emptyMap())
        assertEquals(listOf(0.0), empty.series(BoardMetric.TOTAL))
        assertEquals(0f, empty.paidFraction, .001f)
    }

    @Test fun receiptKeepsCreditsAndMatchesReportAfterSharing() {
        val shared = sub.copy(share = ShareDto(members = listOf(ShareMemberDto(share = 3.0))))
        val credit = upcoming.copy(category = "Cloud", transfers = listOf(TransferDto("sell", "2024-02-14", 40.0, "USD")))
        val ledger = listOf(shared, credit)
        val (from, to) = ReceiptPeriod.MONTH.bounds(today)
        val bill = BillingEngine.receipt(ledger, from, to, "USD", fx, today)
        assertEquals(3, bill.count)
        assertEquals(2, bill.subscriptions)
        assertEquals(-20.0, bill.total, .001)
        assertEquals(-33.0, bill.paid, .001)
        assertEquals(13.0, bill.pending, .001)
        assertEquals(bill.total, bill.groups.sumOf { it.amount }, .001)
        assertTrue(bill.groups.flatMap { it.lines }.any { it.amount == -27.0 })
        val (jan, dec) = ReceiptPeriod.YEAR.bounds(today)
        val yearBill = BillingEngine.receipt(ledger, jan, dec, "USD", fx, today)
        assertEquals(BillingEngine.yearOutlook(ledger, "USD", fx, today.year, today).total, yearBill.total, .001)
    }

    @Test fun refundRemainsVisibleEvenWhenItOffsetsFullCharge() {
        val ledger = listOf(sub.copy(payments = listOf(PaymentDto(date = sub.start, amount = 10.0),
            PaymentDto(date = "2024-02-12", amount = -10.0, kind = "refund"))))
        val bill = BillingEngine.receipt(ledger, today.withDayOfMonth(1), today, "USD", fx, today)
        assertEquals(0.0, bill.total, .001)
        assertEquals(2, bill.groups.single().lines.single().count)
        val board = SpendBoard.load(BoardPeriod.MONTH, today, ledger, settings, fx, emptyMap())
        assertEquals(-10.0, board.series(BoardMetric.TOTAL)[11], .001)
    }

    @Test fun receiptAmountsHonorPrivacyAndExpenseSigns() {
        assertEquals("****", receiptAmount(-19.3, "USD", true, true))
        assertEquals("+$19.30", receiptAmount(-19.3, "USD", true, false))
        assertEquals("−$19.30", receiptAmount(19.3, "USD", true, false))
        assertEquals("$19.30", receiptAmount(19.3, "USD", false, false))
    }

    @Test fun historyIncludesPaymentsAndTransfersBeforeService() {
        val early = sub.copy(
            cycle = CycleDto(unit = "lifetime"),
            payments = listOf(PaymentDto(date = "2023-12-30", amount = 10.0)),
        )
        assertEquals(LocalDate.of(2023, 12, 30), BillingEngine.earliestLedgerDate(listOf(early), today))
        val ledger = listOf(early.copy(transfers = listOf(TransferDto("buy", "2023-12-29", 3.0, "USD"))))
        val start = BillingEngine.earliestLedgerDate(ledger, today)
        val bill = BillingEngine.receipt(ledger, start, today, "USD", fx, today, allHistory = true)
        assertEquals(LocalDate.of(2023, 12, 29), bill.from)
        assertEquals(2, bill.count)
        assertEquals(13.0, bill.total, .001)
        assertEquals(bill.total, BillingEngine.allOutlook(ledger, "USD", fx, today).total, .001)
    }

    @Test fun receiptAllHistoryUsesEarliestCashRowAndSortsTiedCategoriesDeterministically() {
        val alpha = sub.copy(id = "a", category = " Alpha ", payments = listOf(PaymentDto(date = sub.start, amount = 10.0), PaymentDto(date = "2024-02-12", amount = -10.0, kind = "refund")))
        val zulu = sub.copy(id = "z", category = "Zulu", payments = listOf(PaymentDto(date = sub.start, amount = 10.0), PaymentDto(date = "2024-02-12", amount = -10.0, kind = "refund")))
        val blank = sub.copy(id = "u", category = "   ", start = "2024-02-14", price = 5.0)
        val bill = BillingEngine.receipt(listOf(zulu, alpha, blank), LocalDate.of(2020, 1, 1), today, "USD", fx, today, allHistory = true)
        assertEquals(LocalDate.parse(sub.start), bill.from)
        assertEquals(listOf("", "Alpha", "Zulu"), bill.groups.map { it.category })
    }
}
