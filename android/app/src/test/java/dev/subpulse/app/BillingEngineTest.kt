package dev.subpulse.app

import dev.subpulse.app.data.model.CycleDto
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.IntroOfferDto
import dev.subpulse.app.data.model.PaymentDto
import dev.subpulse.app.data.model.PaymentMethodDto
import dev.subpulse.app.data.model.PhaseDto
import dev.subpulse.app.data.model.ShareDto
import dev.subpulse.app.data.model.ShareMemberDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.data.sync.SubPulseRepository
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.ui.components.WalletBrandCatalog
import dev.subpulse.app.ui.components.maskServerEndpoint
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

class BillingEngineTest {
    private val fx = FxTableDto(base = "USD", rates = mapOf("USD" to 1.0, "CNY" to 7.2, "GBP" to 0.8, "JPY" to 150.0))

    @Test
    fun keepAliveAndMultiYearCyclesComputeNextDue() {
        val sim = SubscriptionDto(
            id = "sim",
            name = "Giffgaff",
            price = 10.0,
            currency = "GBP",
            cycle = CycleDto("day", 90),
            start = "2026-01-01",
        )
        assertEquals(LocalDate.of(2026, 4, 1), BillingEngine.nextDueDate(sim, LocalDate.of(2026, 1, 10)))

        val vps3y = SubscriptionDto(
            id = "vps3",
            name = "3Y VPS",
            price = 36.0,
            currency = "USD",
            cycle = CycleDto("year", 3),
            start = "2026-01-15",
        )
        assertEquals(LocalDate.of(2029, 1, 15), BillingEngine.nextDueDate(vps3y, LocalDate.of(2026, 6, 1)))
        assertTrue(abs(BillingEngine.monthlyCost(vps3y, "USD", fx, LocalDate.of(2026, 6, 1)) - 1.0) < 0.02)
    }

    @Test
    fun manualRenewalEmitsHistoricalChargesAndNeverFabricatesFutureDueCharge() {
        val today = LocalDate.of(2026, 12, 24)
        val unicom = SubscriptionDto(
            id = "unicom",
            name = "中国联通",
            category = "通信",
            price = 29.0,
            currency = "CNY",
            cycle = CycleDto("month", 1),
            renewal = "manual",
            start = "2026-07-30",
            nextDue = "2026-12-30",
        )
        val telecom = SubscriptionDto(
            id = "telecom",
            name = "中国电信",
            category = "通信",
            price = 5.0,
            currency = "CNY",
            cycle = CycleDto("month", 1),
            renewal = "manual",
            start = "2026-08-01",
            nextDue = "2026-12-31",
        )
        // Dec 2026: Unicom has NO charge (paid Nov 30, expires Dec 30); Telecom has Dec 1 (¥5)
        val decCharges = BillingEngine.chargesBetween(listOf(unicom, telecom), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), today)
        assertEquals(1, decCharges.size)
        assertEquals("telecom", decCharges.first().sub.id)
        assertEquals(LocalDate.of(2026, 12, 1), decCharges.first().date)

        // Full year 2026: Unicom = 5 charges (Jul..Nov = ¥145), Telecom = 5 charges (Aug..Dec = ¥25)
        val yearCharges = BillingEngine.chargesBetween(listOf(unicom, telecom), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), today)
        assertEquals(145.0, yearCharges.filter { it.sub.id == "unicom" }.sumOf { it.amount }, 0.01)
        assertEquals(25.0, yearCharges.filter { it.sub.id == "telecom" }.sumOf { it.amount }, 0.01)
    }

    @Test
    fun multiPhaseAndHistoricalFxAlignWithWeb() {
        val today = LocalDate.of(2026, 12, 24)
        val phased = SubscriptionDto(
            id = "vps",
            name = "Cloud VPS",
            category = "服务器",
            price = 20.0,
            currency = "USD",
            cycle = CycleDto("month", 1),
            start = "2026-01-01",
            phases = listOf(
                PhaseDto(
                    start = "2026-01-01",
                    end = "2026-05-31",
                    price = 10.0,
                    currency = "USD",
                    cycle = CycleDto("month", 1),
                    payments = listOf(
                        PaymentDto(date = "2026-01-01", amount = 10.0),
                        PaymentDto(date = "2026-02-01", amount = 10.0),
                    ),
                ),
                PhaseDto(
                    start = "2026-06-01",
                    price = 20.0,
                    currency = "USD",
                    cycle = CycleDto("month", 1),
                    payments = listOf(
                        PaymentDto(date = "2026-06-01", amount = 20.0),
                    ),
                ),
            ),
        )
        val fxHistory = mapOf(
            "2026-01-01" to mapOf("USD" to 1.0, "CNY" to 7.0),
            "2026-06-01" to mapOf("USD" to 1.0, "CNY" to 7.5),
        )
        val jan = BillingEngine.chargesBetween(listOf(phased), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), today)
        assertEquals(1, jan.size)
        assertEquals(70.0, BillingEngine.chargeBase(jan.first(), "CNY", fx, fxHistory), 0.01)

        val jun = BillingEngine.chargesBetween(listOf(phased), LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30), today)
        assertEquals(1, jun.size)
        assertEquals(150.0, BillingEngine.chargeBase(jun.first(), "CNY", fx, fxHistory), 0.01)
    }

    @Test
    fun shareFactorAndInsightsMatchWebRules() {
        val today = LocalDate.of(2026, 12, 24)
        val shared = SubscriptionDto(
            id = "fam",
            name = "Gemini",
            category = "AI",
            price = 720.0,
            currency = "JPY",
            cycle = CycleDto("month", 1),
            start = "2026-12-08",
            share = ShareDto(
                role = "owner",
                seats = 2,
                members = listOf(
                    ShareMemberDto(id = "m1", name = "Alice", share = 360.0, joined = "2026-12-01"),
                ),
            ),
        )
        val local = SubscriptionDto(
            id = "cn",
            name = "中国联通",
            category = "通信",
            price = 29.0,
            currency = "CNY",
            cycle = CycleDto("month", 1),
            start = "2026-08-01",
            methodId = "m1",
        )
        assertEquals(0.5, BillingEngine.myShareFactor(shared, today), 0.001)
        val settings = SyncedSettingsDto(baseCurrency = "CNY")
        val insights = BillingEngine.computeInsights(listOf(shared, local), emptyList(), settings, fx, today)
        assertTrue(insights.any { it.id == "fx" })
        assertTrue(insights.any { it.id == "top" })
        assertTrue(insights.any { it.id == "nomethod" })
    }

    @Test
    fun twoStageIntroOfferAppliesBeforeUntilDate() {
        val domain = SubscriptionDto(
            id = "dom",
            name = "example.com",
            price = 15.0,
            currency = "USD",
            cycle = CycleDto("year", 1),
            start = "2026-01-01",
            intro = IntroOfferDto(price = 4.99, until = "2027-01-01"),
        )
        assertEquals(4.99, BillingEngine.priceAt(domain, LocalDate.of(2026, 6, 1)), 0.001)
        assertEquals(15.0, BillingEngine.priceAt(domain, LocalDate.of(2027, 1, 1)), 0.001)
    }

    @Test
    fun multiNodeReminderPrecedenceMatchesBackend() {
        val settings = SyncedSettingsDto(remindDays = 5, remindSchedule = listOf(14, 7, 0))
        val subOverride = SubscriptionDto(
            id = "a",
            name = "Domain",
            start = "2026-01-01",
            remindSchedule = listOf(0, 30, 7, 3, 7),
        )
        assertEquals(listOf(30, 7, 3, 0), BillingEngine.effectiveRemindDays(subOverride, settings))

        val subMuted = SubscriptionDto(id = "b", name = "Muted", start = "2026-01-01", remindSchedule = emptyList())
        assertEquals(emptyList<Int>(), BillingEngine.effectiveRemindDays(subMuted, settings))

        val subGlobal = SubscriptionDto(id = "c", name = "Global", start = "2026-01-01")
        assertEquals(listOf(14, 7, 0), BillingEngine.effectiveRemindDays(subGlobal, settings))
    }

    @Test
    fun formatMoneyRespectsMasking() {
        assertEquals("****", BillingEngine.formatMoney(128.5, "CNY", masked = true))
        assertEquals("¥128.50", BillingEngine.formatMoney(128.5, "CNY", masked = false))
    }

    @Test
    fun monthSummaryAndWalletRunwayAndOutlooksComputeOffline() {
        val method = PaymentMethodDto(
            id = "pm1",
            name = "Apple Balance",
            kind = "balance",
            currency = "USD",
            balance = 25.0,
        )
        val sub = SubscriptionDto(
            id = "s1",
            name = "iCloud+",
            category = "工具",
            price = 10.0,
            currency = "USD",
            cycle = CycleDto("month", 1),
            start = "2026-01-10",
            methodId = "pm1",
        )
        val today = LocalDate.of(2026, 3, 5)
        val summary = BillingEngine.monthSpendSummary(listOf(sub), "USD", fx, YearMonth.of(2026, 3), today)
        assertEquals(10.0, summary.total, 0.01)
        assertEquals(1, summary.count)

        val runway = BillingEngine.runwayFor(method, listOf(sub), fx, today)
        assertNotNull(runway)
        assertEquals(2, runway!!.coveredCharges)
        assertEquals(LocalDate.of(2026, 5, 10), runway.runsOutOn)

        val mRep = BillingEngine.monthReport(listOf(sub), "USD", fx, YearMonth.of(2026, 3), today)
        assertEquals(10.0, mRep.total, 0.01)
        assertEquals(6, mRep.months6.size)

        val yOut = BillingEngine.yearOutlook(listOf(sub), "USD", fx, 2026, today)
        assertEquals(120.0, yOut.total, 0.01)
        assertEquals(12, yOut.months.size)

        val allOut = BillingEngine.allOutlook(listOf(sub), "USD", fx, today)
        assertEquals(20.0, allOut.total, 0.01)
    }

    @Test
    fun bubblePackAndTreemapAndSemverCompareWork() {
        val bubbles = dev.subpulse.app.domain.LayoutEngines.packCircles(listOf(100.0, 40.0, 20.0, 10.0))
        assertEquals(4, bubbles.size)
        assertTrue(bubbles.all { it.r > 0f })

        val rects = dev.subpulse.app.domain.LayoutEngines.squarify(listOf(170.0, 75.0, 74.0, 30.0, 28.0), 0f, 0f, 300f, 200f)
        assertEquals(5, rects.size)
        val totalArea = rects.sumOf { (it.w * it.h).toDouble() }
        assertTrue(abs(totalArea - 60000.0) < 5.0)

        assertTrue(dev.subpulse.app.update.AppUpdater.compareVersions("1.1.0", "1.0.0") > 0)
        assertTrue(dev.subpulse.app.update.AppUpdater.compareVersions("v1.0.10", "v1.0.2") > 0)
        assertTrue(dev.subpulse.app.update.AppUpdater.compareVersions("android-v1.2.0", "1.1.2") > 0)
        assertEquals(0, dev.subpulse.app.update.AppUpdater.compareVersions("v1.1.0", "1.1.0"))
        assertTrue(dev.subpulse.app.update.AppUpdater.compareVersions("1.0.0", "1.1.0") < 0)
    }

    @Test
    fun wrappedFxHistoryUnwrapsAndAlignsOverviewConversionWithWeb() {
        val wrapped = Json.parseToJsonElement(
            """{"rates":{"CNY":6.6722829,"JPY":160.55167885,"USD":1},"source":"currency-api"}""",
        ).jsonObject
        val parsed = SubPulseRepository.parseFxRatesObject(wrapped)
        assertEquals(6.6722829, parsed["CNY"]!!, 0.000001)
        assertEquals(160.55167885, parsed["JPY"]!!, 0.000001)
        assertEquals(3, parsed.size)

        // Flat map remains supported defensively
        val flat = Json.parseToJsonElement("""{"cny":7.1,"usd":1}""").jsonObject
        assertEquals(7.1, SubPulseRepository.parseFxRatesObject(flat)["CNY"]!!, 0.000001)

        // Exact Dec 8 2026 JPY 720 -> CNY 29.92 (matches Web -¥98.58 vs stale current rate 29.86 -> -¥98.52)
        val currentFx = FxTableDto(base = "USD", rates = mapOf("USD" to 1.0, "CNY" to 6.711443, "JPY" to 161.81486))
        val fxHistory = mapOf("2026-12-08" to parsed)
        val historical = BillingEngine.convertOn(720.0, "JPY", "CNY", LocalDate.of(2026, 12, 8), fxHistory, currentFx)
        assertEquals(29.92, historical, 0.01)

        val today = LocalDate.of(2026, 12, 24)
        val sub = SubscriptionDto(
            id = "gem",
            name = "Gemini",
            price = 720.0,
            currency = "JPY",
            cycle = CycleDto("month", 1),
            start = "2026-12-08",
        )
        val cov = BillingEngine.fxCoverage(listOf(sub), emptyList(), fxHistory, today)
        assertTrue(cov.needed >= 2)
        assertEquals(1, cov.covered)
        assertEquals("2026-12-08", cov.earliestDate)
    }

    @Test
    fun walletBrandDetectionAndKindLabelsMatchWeb() {
        val cmb = PaymentMethodDto(id = "m1", name = "招商银行万事达卡", kind = "debit", currency = "CNY", network = "mastercard")
        val boc = PaymentMethodDto(id = "m2", name = "中国银行2233", kind = "debit", currency = "CNY")
        val wx = PaymentMethodDto(id = "m3", name = "微信支付", kind = "wechat", currency = "CNY")
        val discount = PaymentMethodDto(id = "m4", name = "Discount Card", kind = "debit", currency = "USD")

        assertEquals("cmbchina", WalletBrandCatalog.bankOf(cmb))
        assertEquals("boc", WalletBrandCatalog.bankOf(boc))
        assertNull(WalletBrandCatalog.bankOf(wx))
        assertNull(WalletBrandCatalog.bankOf(discount))

        assertEquals("银行卡", BillingEngine.methodKindLabelZh("debit"))
        assertEquals("微信支付", BillingEngine.methodKindLabelZh("wechat"))
        assertEquals("支付宝", BillingEngine.methodKindLabelZh("alipay"))
        assertEquals("PayPal", BillingEngine.methodKindLabelZh("paypal"))
        assertEquals("加密卡", BillingEngine.methodKindLabelZh("crypto"))
        assertEquals("App Store 余额", BillingEngine.methodKindLabelZh("appstore"))
    }

    @Test
    fun maskServerEndpointRedactsDomainCompletely() {
        val maskedHttps = maskServerEndpoint("https://subpulse.example-private.dev")
        assertTrue(maskedHttps.contains("HTTPS"))
        assertTrue(!maskedHttps.contains("example-private", ignoreCase = true))
        assertTrue(!maskedHttps.contains(".dev", ignoreCase = true))

        val maskedHttp = maskServerEndpoint("http://192.168.1.50:8787")
        assertTrue(maskedHttp.contains("HTTP"))
        assertTrue(!maskedHttp.contains("192.168"))

        assertEquals("未绑定服务器", maskServerEndpoint(null))
        assertEquals("未绑定服务器", maskServerEndpoint("   "))
    }
}
