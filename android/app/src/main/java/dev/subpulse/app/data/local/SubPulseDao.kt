package dev.subpulse.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SubPulseDao {
    @Transaction
    suspend fun applySyncPage(
        full: Boolean,
        subscriptions: List<SubscriptionEntity>,
        deletedSubscriptions: List<String>,
        methods: List<MethodEntity>,
        deletedMethods: List<String>,
        kv: List<KvEntity>,
        deletedKv: List<String>,
    ) {
        if (full) {
            clearSubscriptions()
            clearMethods()
            deleteKv("settings")
            deleteKv("people")
            deleteKv("fx_history")
        }
        subscriptions.forEach { upsertSubscription(it) }
        deletedSubscriptions.forEach { deleteSubscription(it) }
        methods.forEach { upsertMethod(it) }
        deletedMethods.forEach { deleteMethod(it) }
        deletedKv.forEach { deleteKv(it) }
        kv.forEach { putKv(it) }
    }
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE")
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions")
    suspend fun getAllSubscriptions(): List<SubscriptionEntity>

    @Query("SELECT * FROM subscriptions WHERE id = :id")
    suspend fun getSubscription(id: String): SubscriptionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubscription(entity: SubscriptionEntity)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun deleteSubscription(id: String)

    @Query("DELETE FROM subscriptions")
    suspend fun clearSubscriptions()

    @Query("SELECT * FROM methods ORDER BY name COLLATE NOCASE")
    fun observeMethods(): Flow<List<MethodEntity>>

    @Query("SELECT * FROM methods")
    suspend fun getAllMethods(): List<MethodEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMethod(entity: MethodEntity)

    @Query("DELETE FROM methods WHERE id = :id")
    suspend fun deleteMethod(id: String)

    @Query("DELETE FROM methods")
    suspend fun clearMethods()

    @Query("SELECT value FROM kv WHERE `key` = :key")
    suspend fun getKv(key: String): String?

    @Query("SELECT value FROM kv WHERE `key` = :key")
    fun observeKv(key: String): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putKv(entity: KvEntity)

    @Query("DELETE FROM kv WHERE `key` = :key")
    suspend fun deleteKv(key: String)

    @Query("SELECT * FROM sync_outbox ORDER BY mid ASC")
    fun observeOutbox(): Flow<List<OutboxEntity>>

    @Query("SELECT * FROM sync_outbox WHERE status = 'pending' ORDER BY mid ASC LIMIT :limit")
    suspend fun pendingOutbox(limit: Int = 300): List<OutboxEntity>

    @Query("SELECT COALESCE(MAX(mid), 0) FROM sync_outbox")
    suspend fun maxOutboxMid(): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOutbox(item: OutboxEntity)

    @Query("DELETE FROM sync_outbox WHERE mid <= :ackedMid AND status = 'pending'")
    suspend fun deleteAckedOutbox(ackedMid: Long)

    @Query("UPDATE sync_outbox SET status = 'rejected', rejectCode = :code, rejectDetail = :detail WHERE mid = :mid")
    suspend fun markOutboxRejected(mid: Long, code: String, detail: String)

    @Query("DELETE FROM sync_outbox")
    suspend fun clearOutbox()
}
