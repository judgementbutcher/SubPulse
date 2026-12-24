package dev.subpulse.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SubscriptionEntity::class,
        MethodEntity::class,
        KvEntity::class,
        OutboxEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class SubPulseDatabase : RoomDatabase() {
    abstract fun dao(): SubPulseDao

    companion object {
        @Volatile
        private var instance: SubPulseDatabase? = null

        fun get(context: Context): SubPulseDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SubPulseDatabase::class.java,
                    "subpulse.db",
                ).build().also { instance = it }
            }
    }
}
