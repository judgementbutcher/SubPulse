package dev.subpulse.app

import android.Manifest
import android.app.NotificationManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.rule.GrantPermissionRule
import dev.subpulse.app.reminder.ReminderScheduler
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ReminderDiagnosticTest {
    @get:Rule val permission: org.junit.rules.TestRule =
        if (Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
        else org.junit.rules.RuleChain.emptyRuleChain()

    @Test fun repeatedTestsUseOneDedicatedRenewalNotification() {
        val app = ApplicationProvider.getApplicationContext<SubPulseApp>()
        val manager = app.getSystemService(NotificationManager::class.java)
        try {
            repeat(2) { assertTrue(ReminderScheduler.postTestNotification(app)) }
            val deadline = android.os.SystemClock.elapsedRealtime() + 5000
            while (manager.activeNotifications.none { it.tag == "reminder-test" } &&
                android.os.SystemClock.elapsedRealtime() < deadline) {
                android.os.SystemClock.sleep(50)
            }
            val posted = manager.activeNotifications.single { it.tag == "reminder-test" }
            assertEquals(ReminderScheduler.CHANNEL_ID, posted.notification.channelId)
        } finally {
            manager.cancel("reminder-test", 0x5350)
        }
    }
}
