package dev.subpulse.app

import dev.subpulse.app.data.sync.PairingParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PairingParserTest {
    @Test
    fun parsesValidSubPulseConnectDeepLink() {
        val uri = "subpulse://connect?server=https%3A%2F%2Fsub.example.com%2F&code=ABCD-EFGH-2345"
        val parsed = PairingParser.parse(uri)
        assertEquals("https://sub.example.com", parsed?.serverUrl)
        assertEquals("ABCD-EFGH-2345", parsed?.code)
    }

    @Test
    fun rejectsInvalidSchemesOrMissingParams() {
        assertNull(PairingParser.parse("https://example.com"))
        assertNull(PairingParser.parse("subpulse://other?server=https://a.test&code=1234"))
        assertNull(PairingParser.parse("subpulse://connect?server=ftp://a.test&code=1234"))
        assertNull(PairingParser.parse("subpulse://connect?server=https://a.test"))
    }
}
