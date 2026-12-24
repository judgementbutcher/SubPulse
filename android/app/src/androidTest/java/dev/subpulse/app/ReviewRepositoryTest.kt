package dev.subpulse.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.subpulse.app.data.local.KvEntity
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.sync.SyncResponseDto
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReviewRepositoryTest {
    private val app = ApplicationProvider.getApplicationContext<SubPulseApp>()
    private val dao get() = app.database.dao()
    private val repo get() = app.repository
    @Before fun reset() = runBlocking {
        app.secureStore.disconnect()
        dao.clearSubscriptions()
        dao.clearMethods()
        dao.clearOutbox()
        dao.deleteKv("people")
    }
    @After fun cleanup() = reset()

    @Test fun malformedFullPagePreservesExistingDataAndValidFullPageClearsStalePeople() = runBlocking {
        repo.addSubscriptionOffline(SubscriptionDto("fixture", "Existing", start = "2026-01-01"))
        dao.putKv(KvEntity("people", "[{\"id\":\"old\",\"name\":\"Old ledger\"}]"))
        val invalid = repo.json.decodeFromString<SyncResponseDto>("""{"full":true,"objects":[["sub/broken",{"id":"broken","name":"Broken","start":"2026-01-01","price":"invalid"}]]}""")
        assertTrue(runCatching { repo.applyResponsePage(invalid) }.isFailure)
        assertEquals("Existing", repo.getAllSubscriptions().single().name)
        assertNotNull(dao.getKv("people"))
        repo.applyResponsePage(SyncResponseDto(full = true))
        assertTrue(repo.getAllSubscriptions().isEmpty())
        assertNull(dao.getKv("people"))
    }

    @Test fun priceEditsUseServerArgumentsAndDoNotOverwriteUnknownFields() = runBlocking {
        val page = repo.json.decodeFromString<SyncResponseDto>("""{"objects":[["sub/fixture",{"id":"fixture","name":"Service","start":"2026-01-01","price":10,"currency":"USD","futureField":{"value":7}}]]}""")
        repo.applyResponsePage(page)
        val original = repo.getAllSubscriptions().single()
        repo.updateSubscriptionOffline(original, original.copy(price = 12.0))
        val op = Json.parseToJsonElement(dao.pendingOutbox().single().opJson).jsonObject
        assertEquals("change_price@1", op["name"]?.toString()?.trim('"'))
        assertEquals("12.0", op["args"]!!.jsonObject["amount"].toString())
        assertNotNull(op["args"]!!.jsonObject["from"])
        assertTrue(dao.getSubscription("fixture")!!.json.contains("futureField"))
    }

    @Test fun largeHistoryReadsAcrossUtf8Boundaries() = runBlocking {
        val large = "账本🙂".repeat(350000)
        try {
            repo.putKvRaw("large-test", large)
            assertTrue(repo.getKvRaw("large-test") == large)
        } finally {
            repo.deleteKvRaw("large-test")
        }
    }

    @Test fun walletEditPreservesTopUpsAndSyncsCalibrationDate() = runBlocking {
        val page = repo.json.decodeFromString<SyncResponseDto>("""{"objects":[["method/a",{"id":"a","name":"Card","balance":10,"balanceAsOf":"2026-01-01","topUps":[{"amount":10}]}]]}""")
        repo.applyResponsePage(page)
        val m = repo.getAllMethods().single()
        repo.saveMethodOffline(m, m.copy(balanceAsOf = "2026-02-01"))
        val op = Json.parseToJsonElement(dao.pendingOutbox().single().opJson).jsonObject
        assertEquals("2026-02-01", op["args"]!!.jsonObject["set"]!!.jsonObject["balanceAsOf"].toString().trim('"'))
        assertTrue(dao.getAllMethods().single().json.contains("topUps"))
        assertFalse(repo.saveMethodOffline(m, m.copy(name = "Stale")))
        assertEquals(1, dao.pendingOutbox().size)
    }

    @Test fun cannotDeleteWalletUsedBySplitPayment() = runBlocking {
        val page = repo.json.decodeFromString<SyncResponseDto>("""{"objects":[["method/a",{"id":"a","name":"Card"}],["sub/s",{"id":"s","name":"S","start":"2026-01-01","payments":[{"date":"2026-01-01","amount":10,"funding":[{"methodId":"a","amount":4},{"methodId":"b","amount":6}]}]}]]}""")
        repo.applyResponsePage(page)
        assertFalse(repo.deleteMethodOffline("a"))
        assertEquals(1, dao.getAllMethods().size)
        assertTrue(dao.pendingOutbox().isEmpty())
    }

    @Test fun reconnectDoesNotReusePendingMutationIds() = runBlocking {
        repo.addSubscriptionOffline(SubscriptionDto("a", "A", start = "2026-01-01"))
        app.secureStore.clearSyncState()
        repo.addSubscriptionOffline(SubscriptionDto("b", "B", start = "2026-01-01"))
        val pending = dao.pendingOutbox()
        assertEquals(2, pending.size)
        assertTrue(pending[1].mid > pending[0].mid)
    }
}
