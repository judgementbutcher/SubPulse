package dev.subpulse.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.subpulse.app.data.local.KvEntity
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.sync.SyncResponseDto
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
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
        dao.deleteKv("sync_ledger")
        dao.deleteKv("sync_ack")
        dao.deleteKv("people")
    }
    @After fun cleanup() = reset()

    @Test fun secondOutboxFailureRollsBackPausedSubscriptionAndFirstMid() = runBlocking {
        val db = app.database.openHelper.writableDatabase
        db.execSQL("CREATE TRIGGER fail_second BEFORE INSERT ON sync_outbox WHEN NEW.mid = 2 BEGIN SELECT RAISE(ABORT, 'fixture'); END")
        try {
            val sub = SubscriptionDto("fixture", "Paused", start = "2026-01-01", status = "paused")
            assertTrue(runCatching { repo.addSubscriptionOffline(sub) }.isFailure)
            assertNull(dao.getSubscription(sub.id))
            assertTrue(dao.pendingOutbox().isEmpty())
            repo.addSubscriptionOffline(sub.copy(status = "active"))
            assertEquals(1L, dao.pendingOutbox().single().mid)
        } finally {
            db.execSQL("DROP TRIGGER IF EXISTS fail_second")
        }
    }

    @Test fun exportRetainsLedgerAndQueueWithoutCredentials() = runBlocking {
        repo.connectWithToken("https://example.org", "private-token")
        app.secureStore.recordSync("original", "epoch", 0L, "g", 3L)
        repo.addSubscriptionOffline(SubscriptionDto("fixture", "Original", start = "2026-01-01"))
        repo.addSubscriptionOffline(SubscriptionDto("second", "Second", start = "2026-01-01"))
        dao.markOutboxRejected(1L, "conflict", "changed")
        val before = dao.allOutbox()
        val json = repo.exportOfflineChangesJson()
        assertFalse(json.contains("private-token"))
        assertFalse(json.contains("example.org"))
        repo.disconnect()
        val doc = Json.parseToJsonElement(repo.exportOfflineChangesJson()).jsonObject
        assertEquals(setOf("currentLedgerId", "version", "format", "exportedAt", "changes"), doc.keys)
        assertEquals("\"original\"", doc["currentLedgerId"].toString())
        val changes = doc.getValue("changes").jsonArray
        assertEquals(2, changes.size)
        assertEquals(setOf("mid", "status", "createdAt", "op", "rejectCode", "rejectDetail"), changes.first().jsonObject.keys)
        assertEquals("\"pending\"", changes.last().jsonObject["status"].toString())
        assertEquals(before, dao.allOutbox())
    }

    @Test fun malformedOperationCannotProduceAPartialExportOrClearTheQueue() = runBlocking {
        repo.addSubscriptionOffline(SubscriptionDto("fixture", "Original", start = "2026-01-01"))
        dao.insertOutbox(dev.subpulse.app.data.local.OutboxEntity(2L, "{", 1L))
        val before = dao.allOutbox()
        assertTrue(runCatching { repo.exportOfflineChangesJson() }.isFailure)
        assertEquals(before, dao.allOutbox())
    }

    @Test fun staleEditorCannotOverwriteNewerSubscription() = runBlocking {
        val sub = SubscriptionDto("fixture", "Original", start = "2026-01-01")
        repo.addSubscriptionOffline(sub)
        assertTrue(repo.updateSubscriptionOffline(sub, sub.copy(name = "New")))
        assertFalse(repo.updateSubscriptionOffline(sub, sub.copy(name = "Old")))
        assertEquals("New", repo.getSubscriptionById(sub.id)?.name)
        assertEquals(2, dao.pendingOutbox().size)
    }

    @Test fun invalidPageCannotAcknowledgeEditsOrSendThemToAnotherLedger() = runBlocking {
        val server = okhttp3.mockwebserver.MockWebServer()
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest): okhttp3.mockwebserver.MockResponse {
                val body = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
                val ledger = if (body["register"].toString() == "true") "other" else "original"
                return okhttp3.mockwebserver.MockResponse().setBody(
                    """{"reqId":${body["reqId"]},"ledgerId":"$ledger","drEpoch":"epoch","lastMutationId":1,"full":true,"more":false,"rejections":[],"cookie":{"gen":"new","seq":4},"objects":[["sub/bad"]]}"""
                )
            }
        }
        server.start()
        try {
            val base = server.url("/").toString()
            repo.connectWithToken(base, "fixture")
            app.secureStore.recordSync("original", "epoch", 0L, "g", 3L)
            repo.addSubscriptionOffline(SubscriptionDto("fixture", "Original", start = "2026-01-01"))
            assertTrue(repo.syncNow() is dev.subpulse.app.data.sync.SyncResult.Error)
            assertEquals(0L, app.secureStore.ackedMid)
            assertEquals(3L, app.secureStore.cookieSeq)
            repo.disconnect()
            repo.connectWithToken(base, "new")
            assertTrue(repo.syncNow() is dev.subpulse.app.data.sync.SyncResult.Error)
            assertEquals(2, server.requestCount)
            assertEquals(1L, dao.pendingOutbox().single().mid)
            assertEquals("Original", repo.getSubscriptionById("fixture")?.name)
        } finally {
            server.shutdown()
        }
    }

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

    @Test fun fxRefreshOnlyCommitsCompleteHistoryAndLeavesLedgerAlone() = runBlocking {
        repo.addSubscriptionOffline(SubscriptionDto("offline", "Offline", start = "2026-01-01"))
        val old = """{"2026-01-01":{"CNY":7.0}}"""
        dao.putKv(KvEntity("fx_history", old))
        val first = repo.json.decodeFromString<SyncResponseDto>("""{"full":true,"more":true,"cookie":{"gen":"g","seq":1},"objects":[["sub/offline",null],["fx/2026-02-01",{"rates":{"CNY":6.8}}]]}""")
        val last = repo.json.decodeFromString<SyncResponseDto>("""{"cookie":{"gen":"g","seq":2},"objects":[["fx/2026-02-02",{"rates":{"CNY":6.7}}]]}""")
        assertTrue(runCatching { repo.replaceFxHistory { if (it == null) first else error("offline") } }.isFailure)
        assertEquals(old, dao.getKv("fx_history"))
        assertEquals(2, repo.replaceFxHistory { if (it == null) first else last })
        assertEquals(setOf("2026-02-01", "2026-02-02"), repo.getFxHistory().keys)
        assertEquals("offline", repo.getAllSubscriptions().single().id)
        assertTrue(dao.pendingOutbox().isNotEmpty())
        dao.deleteKv("fx_history")
    }

    @Test fun pairedServerCannotBeReplacedAndSyncErrorsHideResponseBody() = runBlocking {
        val server = okhttp3.mockwebserver.MockWebServer()
        server.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(403).setBody("private.example SECRET"))
        server.start()
        try {
            val base = server.url("/").toString().trimEnd('/')
            repo.connectWithToken(base, "original")
            assertTrue(repo.pair(base, "unused").isFailure)
            assertTrue(runCatching { repo.connectWithToken("$base/other", "replacement") }.isFailure)
            assertEquals("original", app.secureStore.syncToken)
            assertEquals(base, app.secureStore.serverUrl)
            val result = repo.syncNow() as dev.subpulse.app.data.sync.SyncResult.Error
            assertFalse(result.message.contains("private.example"))
            assertFalse(result.message.contains("SECRET"))
            assertEquals(1, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test fun publicWalletLogoNeverRetriesWithCredentials() = runBlocking {
        val server = okhttp3.mockwebserver.MockWebServer()
        repeat(2) { server.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(401)) }
        server.start()
        try {
            val url = server.url("/logo.png").toString()
            assertNull(dev.subpulse.app.ui.components.SubIconLoader.loadServerAsset(app, url, "https://paired.example"))
            assertEquals(1, server.requestCount)
            assertNull(server.takeRequest().getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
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
