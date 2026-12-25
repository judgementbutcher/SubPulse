package dev.subpulse.app.data.sync

import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.SyncCookieDto
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

const val SYNC_PROTOCOL_VERSION = 1

@Serializable
data class PairRedeemRequest(
    val code: String,
    val name: String,
)

@Serializable
data class PairRedeemResponse(
    val token: String,
    val id: String,
    val name: String,
)

@Serializable
data class SyncMutationDto(
    val mid: Long,
    val op: JsonObject,
)

@Serializable
data class SyncRequestDto(
    val protocol: Int = SYNC_PROTOCOL_VERSION,
    val reqId: String,
    val installId: String,
    val ledgerId: String? = null,
    val register: Boolean = false,
    val drEpoch: String? = null,
    val cookie: SyncCookieDto? = null,
    val ackedMid: Long = 0L,
    val mutations: List<SyncMutationDto> = emptyList(),
)

@Serializable
data class SyncRejectionDto(
    val mid: Long,
    val code: String,
    val detail: String = "",
)

@Serializable
data class SyncGoneDto(
    val lastMutationId: Long = 0L,
    val rejections: List<SyncRejectionDto> = emptyList(),
)

@Serializable
data class SyncResponseDto(
    val reqId: String = "",
    val ledgerId: String? = null,
    val drEpoch: String? = null,
    val ledgerMismatch: Boolean = false,
    val gone: SyncGoneDto? = null,
    val lastMutationId: Long = 0L,
    val expected: Long? = null,
    val rejections: List<SyncRejectionDto> = emptyList(),
    val full: Boolean = false,
    val objects: List<List<JsonElement>> = emptyList(),
    val cookie: SyncCookieDto? = null,
    val more: Boolean = false,
    val fx: FxTableDto? = null,
)

/** Check the response against the actual request before touching the local ledger or outbox. */
internal fun SyncResponseDto.validateFor(request: SyncRequestDto) {
    require(reqId == request.reqId)
    if (gone != null || ledgerMismatch) return
    require(!ledgerId.isNullOrBlank() && !drEpoch.isNullOrBlank())
    if (!request.register) require(ledgerId == request.ledgerId && drEpoch == request.drEpoch)
    val next = requireNotNull(cookie)
    require(next.gen.isNotBlank() && next.seq >= 0L)
    val prior = request.cookie
    require(full == (prior == null || next.gen != prior.gen))
    val start = if (full) 0L else requireNotNull(prior).seq
    require(next.seq >= start && (!more || next.seq > start))
    require(expected == null && lastMutationId >= request.ackedMid)
    if (request.mutations.isNotEmpty()) require(lastMutationId in request.mutations.first().mid..request.mutations.last().mid)
    require(rejections.all { it.mid > request.ackedMid && it.mid <= lastMutationId })
}

@Serializable
data class AssistantHelloDto(
    val configured: Boolean = false,
    val provider: String? = null,
    val model: String? = null,
)

@Serializable
data class HelloResponseDto(
    val protocol: Int = 1,
    val runtime: String? = null,
    val ledgerId: String? = null,
    val assistant: AssistantHelloDto? = null,
)
