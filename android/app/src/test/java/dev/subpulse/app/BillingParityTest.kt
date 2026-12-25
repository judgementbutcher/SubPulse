package dev.subpulse.app

import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.domain.BillingEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class BillingParityTest {
    @Test
    fun sharedBillingFixturesMatchKotlinResults() {
        val stream = checkNotNull(javaClass.classLoader?.getResourceAsStream("billing-parity.json"))
        val fixtures = Json.parseToJsonElement(stream.bufferedReader().use { it.readText() }).jsonArray
        for (entry in fixtures) {
            val row = entry.jsonObject
            val name = row.getValue("name").jsonPrimitive.content
            val today = LocalDate.parse(row.getValue("today").jsonPrimitive.content)
            val sub = Json.decodeFromJsonElement(SubscriptionDto.serializer(), row.getValue("subscription"))
            row["instant"]?.let {
                assertEquals(name, today, BillingEngine.todayIn(row.getValue("zone").jsonPrimitive.content, java.time.Instant.parse(it.jsonPrimitive.content)))
            }
            val missing = BillingEngine.missingCurrencies(listOf(sub), "USD", dev.subpulse.app.data.model.FxTableDto())
            assertEquals(name, row.getValue("incomplete").jsonPrimitive.content.toBooleanStrict(), missing.isNotEmpty())
            val expected = row.getValue("nextDue").let { if (it.toString() == "null") null else LocalDate.parse(it.jsonPrimitive.content) }
            assertEquals(name, expected, BillingEngine.nextDueDate(sub, today))
            val from = LocalDate.parse(row.getValue("from").jsonPrimitive.content)
            val to = LocalDate.parse(row.getValue("to").jsonPrimitive.content)
            val charges = BillingEngine.chargesForSub(sub, from, to, today).map {
                Triple(BillingEngine.formatDate(it.date), it.amount, it.currency)
            }
            val expectedCharges = row.getValue("charges").jsonArray.map {
                val charge = it.jsonObject
                Triple(charge.getValue("date").jsonPrimitive.content, charge.getValue("amount").jsonPrimitive.content.toDouble(), charge.getValue("currency").jsonPrimitive.content)
            }
            assertEquals(name, expectedCharges, charges)
        }
    }
}
