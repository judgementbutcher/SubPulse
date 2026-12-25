package dev.subpulse.app

import dev.subpulse.app.data.model.SyncCookieDto
import dev.subpulse.app.data.sync.SyncMutationDto
import dev.subpulse.app.data.sync.SyncRequestDto
import dev.subpulse.app.data.sync.SyncResponseDto
import dev.subpulse.app.data.sync.validateFor
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertThrows
import org.junit.Test

class SyncPageTest {
    @Test fun validateProgressAndIdentityBeforeAcknowledging() {
        val request = SyncRequestDto(
            reqId = "r", installId = "i", ledgerId = "a", drEpoch = "e",
            cookie = SyncCookieDto("g", 7), ackedMid = 2,
            mutations = listOf(SyncMutationDto(3, JsonObject(emptyMap()))),
        )
        val page = SyncResponseDto(
            reqId = "r", ledgerId = "a", drEpoch = "e", cookie = SyncCookieDto("g", 8), lastMutationId = 3,
        )
        page.validateFor(request)
        page.copy(full = true, cookie = SyncCookieDto("new", 0)).validateFor(request)
        for (bad in listOf(
            page.copy(reqId = "old"), page.copy(ledgerId = "b"), page.copy(drEpoch = "other"),
            page.copy(cookie = null), page.copy(cookie = SyncCookieDto("g", 6)), page.copy(full = true),
            page.copy(cookie = request.cookie, more = true), page.copy(lastMutationId = 4), page.copy(expected = 2),
        )) assertThrows(IllegalArgumentException::class.java) { bad.validateFor(request) }
    }
}
