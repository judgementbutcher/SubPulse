package dev.subpulse.app

import android.Manifest
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import dev.subpulse.app.ui.components.QrScannerOverlay
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScannerActivityTest {
    @get:Rule(order = 0) val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Test fun externalPairingRequiresConfirmationBeforeNetworkAccess() {
        val server = okhttp3.mockwebserver.MockWebServer()
        server.start()
        try {
            val uri = android.net.Uri.parse("subpulse://connect").buildUpon()
                .appendQueryParameter("server", server.url("/").toString())
                .appendQueryParameter("code", "123456").build()
            compose.runOnIdle {
                compose.activity.startActivity(android.content.Intent(compose.activity, MainActivity::class.java).setData(uri))
            }
            compose.waitUntil(10000) {
                compose.onAllNodesWithText("确认配对服务器？").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("取消").performClick()
            compose.waitForIdle()
            assertEquals(0, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test fun pairingButtonOpensScannerAndBackReturnsToSettings() {
        compose.onNodeWithText("去连接服务器").performClick()
        compose.onNodeWithText("扫码配对").performClick()
        compose.onNodeWithText("扫码配对").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(Lifecycle.State.RESUMED, compose.activity.lifecycle.currentState)
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.onNodeWithText("手动配对码").assertIsDisplayed()
        compose.onNodeWithText("扫码配对").performClick()
        compose.onNodeWithText("扫码配对").assertIsDisplayed()
        compose.runOnIdle { assertFalse(compose.activity.isFinishing) }
    }

    @Test fun deniedPermissionStaysInScannerAndDoesNotLaunchAnotherRequest() {
        var requests = 0
        var galleries = 0
        var dismissed = false
        compose.runOnUiThread {
            compose.activity.setContent {
                MaterialTheme {
                    QrScannerOverlay(false, { requests++ }, { galleries++ }, {}, { dismissed = true })
                }
            }
        }
        compose.onNodeWithText("需要相机权限以扫描配对二维码").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(0, requests)
            assertEquals(Lifecycle.State.RESUMED, compose.activity.lifecycle.currentState)
        }
        compose.onNodeWithText("授予相机权限").performClick()
        compose.runOnIdle { assertEquals(1, requests) }
        // The central gallery button remains usable without camera permission.
        compose.onAllNodesWithText("相册扫码")[0].performClick()
        compose.runOnIdle {
            assertEquals(1, galleries)
            compose.activity.onBackPressedDispatcher.onBackPressed()
            assertTrue(dismissed)
            assertFalse(compose.activity.isFinishing)
        }
    }

    @Test fun cameraCanBeClosedReopenedAndResumedWithoutFinishingActivity() {
        val visible = mutableStateOf(true)
        compose.runOnUiThread {
            compose.activity.setContent {
                MaterialTheme {
                    if (visible.value) QrScannerOverlay(true, {}, {}, {}, { visible.value = false })
                }
            }
        }
        compose.onNodeWithText("扫码配对").assertIsDisplayed()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.onNodeWithText("扫码配对").assertIsDisplayed()
        compose.runOnIdle { visible.value = false }
        compose.waitForIdle()
        compose.runOnIdle { visible.value = true }
        compose.onNodeWithText("扫码配对").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(Lifecycle.State.RESUMED, compose.activity.lifecycle.currentState)
            assertFalse(compose.activity.isFinishing)
        }
    }
}
