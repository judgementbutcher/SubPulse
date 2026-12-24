package dev.subpulse.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

@RunWith(AndroidJUnit4::class)
class PermissionScannerActivityTest {
    @Test fun denyingSystemPermissionReturnsToScannerWithoutLeavingTheApp() {
        val app = ApplicationProvider.getApplicationContext<SubPulseApp>()
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        app.secureStore.biometricLockEnabled = false
        assertEquals("Run this test on a fresh install, before granting camera access", PackageManager.PERMISSION_DENIED,
            ContextCompat.checkSelfPermission(app, Manifest.permission.CAMERA))
        ActivityScenario.launch(MainActivity::class.java).use {
            assertTrue(device.wait(Until.hasObject(By.text("去连接服务器")), 5_000))
            device.findObject(By.text("去连接服务器")).click()
            assertTrue(device.wait(Until.hasObject(By.text("扫码配对")), 5_000))
            device.findObject(By.text("扫码配对")).click()
            val deny = By.res(Pattern.compile(".*:id/permission_deny_button"))
            assertTrue("Tapping pair must request system camera access", device.wait(Until.hasObject(deny), 5_000))
            device.findObject(deny).click()
            assertTrue(device.wait(Until.hasObject(By.text("需要相机权限以扫描配对二维码")), 5_000))
            assertEquals(app.packageName, device.currentPackageName)
            device.pressBack()
            assertTrue(device.wait(Until.hasObject(By.text("手动配对码")), 5_000))
        }
    }
}
