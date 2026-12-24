package dev.subpulse.app.data.sync

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Apply only typed changes to the stored document, preserving newer/unknown fields. */
internal fun mergeJsonChanges(raw: JsonElement?, before: JsonElement?, after: JsonElement?): JsonElement? {
    if (before == after) return raw ?: after
    if (before is JsonObject && after is JsonObject) {
        val fields = (raw as? JsonObject)?.toMutableMap() ?: before.toMutableMap()
        for (key in before.keys + after.keys) {
            if (before[key] == after[key]) continue
            val value = mergeJsonChanges(fields[key], before[key], after[key])
            if (value == null) fields.remove(key) else fields[key] = value
        }
        return JsonObject(fields)
    }
    if (before is JsonArray && after is JsonArray && before.size == after.size && raw is JsonArray && raw.size == before.size) {
        return JsonArray(after.indices.map { mergeJsonChanges(raw[it], before[it], after[it]) ?: after[it] })
    }
    return after
}
