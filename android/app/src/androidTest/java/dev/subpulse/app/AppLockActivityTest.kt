package dev.subpulse.app

import android.app.KeyguardManager
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

@RunWith(AndroidJUnit4::class)
class AppLockActivityTest {
    @Test fun coldLaunchOpensSystemCredentialPromptAndCancellationAllowsRetry() {
        // The CI emulator has a test screen-lock PIN (1234), with no enrolled biometrics.
        val app = ApplicationProvider.getApplicationContext<SubPulseApp>()
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        assertFalse("The emulator screen must be unlocked so this checks the app prompt", app.getSystemService(KeyguardManager::class.java).isKeyguardLocked)
        val pinEntry = By.res(Pattern.compile(".*:id/(pinEntry|password_entry|lockPassword)"))
        app.secureStore.biometricLockEnabled = true
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                assertTrue("System unlock must open without tapping an app button", device.wait(Until.hasObject(pinEntry), 10_000))
                device.pressBack()
                device.waitForIdle()
                // On Android 10 the first Back dismisses the credential keyboard.
                if (device.hasObject(pinEntry)) device.pressBack()
                assertTrue("Cancellation must keep the ledger locked", device.wait(Until.hasObject(By.text("SubPulse 已锁定")), 5_000))
                device.findObject(By.text("生物识别解锁")).click()
                assertTrue("Manual retry must reopen system unlock", device.wait(Until.hasObject(pinEntry), 5_000))
                device.pressBack()
                device.waitForIdle()
                if (device.hasObject(pinEntry)) device.pressBack()
            }
        } finally {
            app.secureStore.biometricLockEnabled = false
        }
    }
}
