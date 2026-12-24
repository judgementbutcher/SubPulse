package dev.subpulse.app

import android.Manifest
import android.app.KeyguardManager
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

@RunWith(AndroidJUnit4::class)
class PermissionScannerActivityTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun denyingSystemPermissionReturnsToScannerWithoutLeavingTheApp() {
        val app = compose.activity.application as SubPulseApp
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        assertFalse("The test device must be unlocked before launching the scanner", app.getSystemService(KeyguardManager::class.java).isKeyguardLocked)
        app.secureStore.biometricLockEnabled = false
        assertEquals("Run this test on a fresh install, before granting camera access", PackageManager.PERMISSION_DENIED,
            ContextCompat.checkSelfPermission(app, Manifest.permission.CAMERA))
        compose.onNodeWithText("去连接服务器").performClick()
        compose.onNodeWithText("扫码配对").performClick()
        val deny = By.res(Pattern.compile(".*:id/permission_deny_button"))
        assertTrue("Tapping pair must request system camera access", device.wait(Until.hasObject(deny), 5_000))
        device.findObject(deny).click()
        compose.onNodeWithText("需要相机权限以扫描配对二维码").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(Lifecycle.State.RESUMED, compose.activity.lifecycle.currentState)
            assertFalse(compose.activity.isFinishing)
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.onNodeWithText("手动配对码").assertIsDisplayed()
    }
}
