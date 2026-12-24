package dev.subpulse.app.data.sync

import java.security.MessageDigest

/** Keep private local conversations separate across paired servers and credentials. */
internal fun chatStorageKey(serverUrl: String?, token: String?): String {
    val identity = "${serverUrl?.trimEnd('/').orEmpty()}\u0000${token.orEmpty()}"
    val digest = MessageDigest.getInstance("SHA-256").digest(identity.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    return "assistant_local_chats:$digest"
}
