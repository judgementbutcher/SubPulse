package dev.subpulse.app

import dev.subpulse.app.reminder.ReminderScheduler.NotificationState
import org.junit.Assert.*
import org.junit.Test

class ReminderStateTest {
    @Test fun requiresBothPermissionAndChannel() {
        assertFalse(NotificationState(false, true).ready)
        assertFalse(NotificationState(true, false).ready)
        assertFalse(NotificationState(false, false).ready)
        assertTrue(NotificationState(true, true).ready)
    }
}
