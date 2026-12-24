package dev.subpulse.app

import android.app.Application
import androidx.camera.camera2.Camera2Config
import androidx.camera.core.CameraXConfig
import dev.subpulse.app.data.local.SecureStore
import dev.subpulse.app.data.local.SubPulseDatabase
import dev.subpulse.app.data.sync.SubPulseRepository
import dev.subpulse.app.data.sync.SyncWorker
import dev.subpulse.app.reminder.ReminderScheduler

class SubPulseApp : Application(), CameraXConfig.Provider {
    lateinit var database: SubPulseDatabase
        private set
    lateinit var secureStore: SecureStore
        private set
    lateinit var repository: SubPulseRepository
        private set

    override fun getCameraXConfig(): CameraXConfig = Camera2Config.defaultConfig()

    override fun onCreate() {
        super.onCreate()
        database = SubPulseDatabase.get(this)
        secureStore = SecureStore(this)
        repository = SubPulseRepository(database.dao(), secureStore)
        ReminderScheduler.ensureChannel(this)
        if (secureStore.isPaired) {
            SyncWorker.schedulePeriodic(this)
        }
    }
}
