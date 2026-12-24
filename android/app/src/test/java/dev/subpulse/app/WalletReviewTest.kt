package dev.subpulse.app

import dev.subpulse.app.data.model.*
import dev.subpulse.app.domain.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class WalletReviewTest {
    private val today = LocalDate.parse("2026-03-05")
    private val wallet = PaymentMethodDto("a", "Wallet", currency = "CNY", balance = 100.0, balanceAsOf = "2026-02-01")

    @Test fun editorKeepsPrecisionAndRejectsBadAmountsAndUnsafeLinks() {
        assertEquals("12.34567", walletNumber(12.34567))
        assertNull(walletInputError("-2.3", "0"))
        for (s in listOf("1.2.3", "NaN", "Infinity", "1e999")) assertNotNull(walletInputError(s, ""))
        assertNotNull(walletInputError("", "-1"))
        assertNull(walletWebsite("intent://fake"))
        assertNull(walletWebsite("https://good.example@other.example"))
        assertEquals("https://example.org/", walletWebsite("https://example.org"))
        assertEquals("2026-02-01", calibrationDate(wallet, 100.0, null, today.toString()))
        assertEquals("2026-03-05", calibrationDate(wallet, 50.0, null, today.toString()))
        assertEquals("2026-02-01", calibrationDate(wallet, 50.0, "2026-02-01", today.toString()))
    }

    @Test fun recordedSplitsAndRefundsAfterCalibrationUseHistoricalRates() {
        val sub = SubscriptionDto("s", "Test", start = "2026-02-01", currency = "USD", methodId = "b",
            cycle = CycleDto("lifetime", 1), payments = listOf(
                PaymentDto(date = "2026-02-01", amount = 20.0, methodId = "a"),
                PaymentDto(date = "2026-02-02", amount = 10.0, funding = listOf(FundingPartDto("a", 4.0), FundingPartDto("b", 6.0))),
                PaymentDto(date = "2026-02-03", amount = 1.0, kind = "refund", methodId = "a"),
            ))
        val history = mapOf("2026-02-02" to mapOf("CNY" to 7.0), "2026-02-03" to mapOf("CNY" to 6.0))
        val r = BillingEngine.runwayFor(wallet, listOf(sub), FxTableDto(), today, history)!!
        assertEquals(78.0, r.currentBalance, 0.001)
    }

    @Test fun expiryAndFuturePhaseMatchTopUpForecast() {
        val sub = SubscriptionDto("s", "Test", start = "2026-02-01", methodId = "a", phases = listOf(
            PhaseDto("2026-02-01", methodId = "b", price = 20.0, currency = "CNY"),
            PhaseDto("2026-04-01", methodId = "a", price = 10.0, currency = "CNY", cycle = CycleDto("month", 1)),
        ))
        val m = wallet.copy(balanceExpires = "2026-03-31")
        val r = BillingEngine.runwayFor(m, listOf(sub), FxTableDto(), today)!!
        assertEquals(0.0, r.monthlyDrain, 0.001)
        assertEquals(LocalDate.parse("2026-04-01"), r.runsOutOn)
        assertEquals(0, r.coveredCharges)
        val plan = BillingEngine.topUpPlan(listOf(m), listOf(sub), FxTableDto(), today, 12).single()
        assertEquals(r.topUp12m, plan.need, 0.001)
        assertEquals(10.0, plan.minNeed, 0.001)
    }
}
