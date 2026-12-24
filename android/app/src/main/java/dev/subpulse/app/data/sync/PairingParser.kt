package dev.subpulse.app.data.sync

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class PairingPayload(
    val serverUrl: String,
    val code: String,
)

/**
 * Parses `subpulse://connect?server=https%3A%2F%2F...&code=XXXX-XXXX-XXXX`
 * produced by Web Settings → Devices QR pairing.
 */
object PairingParser {
    fun parse(rawUri: String?): PairingPayload? {
        if (rawUri.isNullOrBlank()) return null
        val trimmed = rawUri.trim()
        return runCatching {
            val uri = URI(trimmed)
            if (!uri.scheme.equals("subpulse", ignoreCase = true)) return null
            if (!uri.host.equals("connect", ignoreCase = true)) return null
            val params = parseQuery(uri.rawQuery ?: return null)
            val server = params["server"]?.trim()?.trimEnd('/') ?: return null
            val code = params["code"]?.trim() ?: return null
            if (server.isEmpty() || code.isEmpty()) return null
            if (!server.startsWith("http://") && !server.startsWith("https://")) return null
            PairingPayload(serverUrl = server, code = code)
        }.getOrNull()
    }

    private fun parseQuery(query: String): Map<String, String> =
        query.split("&")
            .mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else {
                    val k = URLDecoder.decode(part.substring(0, idx), StandardCharsets.UTF_8.name())
                    val v = URLDecoder.decode(part.substring(idx + 1), StandardCharsets.UTF_8.name())
                    k to v
                }
            }
            .toMap()
}
