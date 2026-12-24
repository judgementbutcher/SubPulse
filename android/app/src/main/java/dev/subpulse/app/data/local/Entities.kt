package dev.subpulse.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val price: Double,
    val currency: String,
    val cycleUnit: String,
    val cycleEvery: Int,
    val start: String,
    val status: String,
    val datacenter: String?,
    val planToDrop: Boolean,
    val manageUrl: String?,
    val json: String,
    val updatedAt: String,
)

@Entity(tableName = "methods")
data class MethodEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val currency: String,
    val balance: Double?,
    val balanceExpires: String?,
    val json: String,
)

@Entity(tableName = "kv")
data class KvEntity(
    @PrimaryKey val key: String,
    val value: String,
)

/**
 * Offline outbox queue with strictly monotonic client mutation ids (`mid`).
 * Replayed against POST /api/sync/v1/sync until acknowledged by `lastMutationId`.
 */
@Entity(tableName = "sync_outbox")
data class OutboxEntity(
    @PrimaryKey val mid: Long,
    val opJson: String,
    val createdAtMs: Long,
    val status: String = "pending", // "pending" | "rejected"
    val rejectCode: String? = null,
    val rejectDetail: String? = null,
)
