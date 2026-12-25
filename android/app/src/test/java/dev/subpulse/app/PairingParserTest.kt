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

    @Test fun validatesManualAndScannedServerAddresses() {
        assertEquals("https://example.org/proxy", PairingParser.serverBase(" HTTPS://Example.org:443/proxy/ "))
        assertEquals("http://[::1]:8080", PairingParser.serverBase("http://[::1]:8080"))
        for (bad in listOf("http:", "http:///foo", "https://user@host", "https://host?key=a", "https://host#fragment", "https://a b")) {
            assertNull(PairingParser.serverBase(bad))
            val encoded = java.net.URLEncoder.encode(bad, "UTF-8")
            assertNull(PairingParser.parse("subpulse://connect?server=$encoded&code=123456"))
        }
    }

    @Test fun legacyChatErrorsNeverDisplayNetworkDetails() {
        val safe = dev.subpulse.app.ui.screens.safeAssistantError("请求失败 (HTTP 401) private.example")
        assertEquals("助手请求失败，请检查服务配置", safe)
        assertEquals("请求失败 (HTTP 401)", dev.subpulse.app.ui.screens.safeAssistantError("请求失败 (HTTP 401)"))
    }
}
