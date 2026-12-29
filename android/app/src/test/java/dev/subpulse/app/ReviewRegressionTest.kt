package dev.subpulse.app

import dev.subpulse.app.data.sync.*
import dev.subpulse.app.data.model.*
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.ui.components.imageSampleSize
import dev.subpulse.app.ui.components.readLimitedBytes
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class ReviewRegressionTest {
    @Test fun changingPairedServerOrCredentialDoesNotReusePrivateChats() {
        assertEquals(chatStorageKey("https://a.test/", "one"), chatStorageKey("https://a.test", "one"))
        assertNotEquals(chatStorageKey("https://a.test", "one"), chatStorageKey("https://b.test", "one"))
        assertNotEquals(chatStorageKey("https://a.test", "one"), chatStorageKey("https://a.test", "two"))
        assertFalse(chatStorageKey("https://a.test", "secret-value").contains("secret-value"))
    }
    @Test fun cancellingAssistantRequestReleasesAnUnresponsiveConnection() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        server.start()
        try {
            val client = AssistantClient()
            val job = async(Dispatchers.Default) { client.streamChat(server.url("/").toString(), "fixture", emptyList(), "hello", emptyList(), "thread").toList() }
            assertNotNull(withContext(Dispatchers.IO) { server.takeRequest(3, TimeUnit.SECONDS) })
            withTimeout(1500) { job.cancelAndJoin() }
        } finally { server.shutdown() }
    }

    @Test fun prematureSseEofIsAnErrorAndBufferedEventsAreNotDropped() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody((1..140).joinToString("") { "data: {\"type\":\"text\",\"delta\":\"x\"}\n\n" }))
        server.start()
        try {
            val events = withTimeout(5000) { AssistantClient().streamChat(server.url("/").toString(), "fixture", emptyList(), "hello", emptyList(), "thread").toList() }
            assertEquals(140, events.filterIsInstance<AssistantStreamEvent.TextDelta>().size)
            assertTrue(events.last() is AssistantStreamEvent.Error)
            assertTrue(events.none { it is AssistantStreamEvent.Done })
        } finally { server.shutdown() }
    }

    @Test fun terminalServerErrorIsNotOverwrittenByAnEofMessage() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("data: {\"type\":\"error\",\"message\":\"provider unavailable\"}\n\n"))
        server.start()
        try {
            val events = withTimeout(5000) { AssistantClient().streamChat(server.url("/").toString(), "fixture", emptyList(), "hello", emptyList(), "thread").toList() }
            assertEquals("provider unavailable", (events.single() as AssistantStreamEvent.Error).message)
        } finally { server.shutdown() }
    }

    @Test fun oversizedResponseStopsAtTheLimitBeforeAllocatingTheWholeBody() {
        var read = 0
        val input = object : InputStream() {
            override fun read(): Int { read++; return 1 }
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int { read += length; return length }
        }
        assertNull(readLimitedBytes(input, 4096))
        assertEquals(4097, read)
        assertEquals(64, imageSampleSize(12000, 6000, 192))
        assertNull(imageSampleSize(0, 20, 192))
    }

    @Test fun unknownFieldsSurviveAnUnrelatedTypedEditAndExplicitRemovalStillWorks() {
        val json = Json
        val raw = json.parseToJsonElement("""{"name":"before","notes":"old","meters":[{"id":"private-meter"}],"phases":[{"start":"2026-01-01","price":10,"futureField":7}]}""")
        val before = json.parseToJsonElement("""{"name":"before","notes":"old","phases":[{"start":"2026-01-01","price":10}]}""")
        val after = json.parseToJsonElement("""{"name":"after","phases":[{"start":"2026-01-01","price":12}]}""")
        val merged = mergeJsonChanges(raw, before, after)!!.jsonObject
        assertEquals(raw.jsonObject["meters"], merged["meters"])
        assertFalse(merged.containsKey("notes"))
        assertTrue(merged.toString().contains("futureField"))
    }

    @Test fun editingTodaysPhasePreservesFuturePlansAndPayments() {
        val original = SubscriptionDto("fixture", "Service", start = "2025-01-01", phases = listOf(
            PhaseDto("2025-01-01", price = 10.0, payments = listOf(PaymentDto(date = "2025-01-01", amount = 10.0))),
            PhaseDto("2027-01-01", price = 30.0, planned = true),
        ))
        val changed = applyPhaseForm(original, original.copy(price = 12.0, currency = "USD", cycle = CycleDto(), methodId = "card"), LocalDate.of(2026, 12, 24))
        assertEquals(12.0, changed.phases!![0].price, 0.001)
        assertEquals(original.phases!![0].payments, changed.phases[0].payments)
        assertEquals(original.phases[1], changed.phases[1])
    }

    @Test fun historicalStopLossDoesNotDisappearAfterThreeYears() {
        val sub = SubscriptionDto("fixture", "Stopped", start = "2020-01-01", price = 120.0, cycle = CycleDto("year"),
            status = "cancelled", stop = StopDto("2020-06-01", "cancel", "2020-12-31"),
            payments = listOf(PaymentDto(date = "2020-01-01", amount = 120.0)))
        val history = BillingEngine.stopHistory(listOf(sub), "USD", FxTableDto(), LocalDate.of(2026, 12, 24))
        assertTrue(history.single().loss > 60.0)
        assertTrue(AssistantClient.verificationWarning("""{"verification":{"status":"unverified"}}""") != null)
    }

    @Test fun unknownCurrencyIsExcludedAndIdentifiedInsteadOfRelabeledAsBaseCurrency() {
        val sub = SubscriptionDto("fixture", "Foreign", start = "2026-01-01", price = 20.0, currency = "XYZ")
        assertEquals(0.0, BillingEngine.convert(20.0, "XYZ", "USD", FxTableDto()), 0.001)
        assertEquals(listOf("XYZ"), BillingEngine.missingCurrencies(listOf(sub), "USD", FxTableDto()))
        assertTrue(BillingEngine.missingCurrencies(listOf(sub), "XYZ", FxTableDto()).isEmpty())
    }

    @Test fun editingUpcomingOrEndedSinglePhasePriceDoesNotAppendTodayHistoryPoint() {
        val upcoming = SubscriptionDto("future", "Future", start = "2027-02-01", price = 10.0)
        val changedFuture = applyPhaseForm(upcoming, upcoming.copy(price = 15.0), LocalDate.of(2026, 12, 29))
        assertNull(changedFuture.priceHistory)
        assertEquals(15.0, changedFuture.price, 0.001)

        val ended = SubscriptionDto("ended", "Ended", start = "2025-01-01", end = "2025-12-31", status = "cancelled", price = 10.0)
        val changedEnded = applyPhaseForm(ended, ended.copy(price = 12.0), LocalDate.of(2026, 12, 29))
        assertNull(changedEnded.priceHistory)
        assertEquals(12.0, changedEnded.price, 0.001)
    }
}
