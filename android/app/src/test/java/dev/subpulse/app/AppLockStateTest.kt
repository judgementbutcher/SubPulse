package dev.subpulse.app

import dev.subpulse.app.security.AppLockState
import org.junit.Assert.*
import org.junit.Test

class AppLockStateTest {
    @Test fun coldLaunchWaitsForForegroundWithoutConsumingAutomaticAttempt() {
        val state = AppLockState(locked = true)
        assertNull(state.beginPrompt(resumed = false, focused = true, automatic = true))
        assertNull(state.beginPrompt(resumed = true, focused = false, automatic = true))
        assertTrue(state.autoPromptPending)
        assertFalse(state.showFallback)
        assertTrue(state.beginPrompt(resumed = true, focused = true, automatic = true)!!.promptInFlight)
    }

    @Test fun focusChangesDoNotCreateDuplicatePrompts() {
        val started = start()
        assertNull(started.beginPrompt(resumed = true, focused = true, automatic = true))
        assertNull(started.beginPrompt(resumed = true, focused = true, automatic = false))
    }

    @Test fun systemCancellationRetriesOnlyOnce() {
        val retry = start().failed("canceled by system", retryAutomatically = true)
        assertTrue(retry.locked)
        assertTrue(retry.autoPromptPending)
        assertFalse(retry.showFallback)
        val failed = retry.beginPrompt(true, true, true)!!.failed("canceled again", retryAutomatically = true)
        assertFalse(failed.autoPromptPending)
        assertTrue(failed.showFallback)
        assertTrue(failed.locked)
    }

    @Test fun userCancellationWaitsForManualRetry() {
        val failed = start().failed("canceled by user", retryAutomatically = false)
        assertTrue(failed.showFallback)
        assertNull(failed.beginPrompt(true, true, true))
        assertNotNull(failed.beginPrompt(true, true, false))
    }

    @Test fun unavailableAuthenticationNeverRevealsTheLedger() {
        val failed = start().failed("no authenticator", retryAutomatically = false)
        assertTrue(failed.locked)
        assertTrue(failed.showFallback)
    }

    @Test fun deviceCredentialActivityDoesNotRestartTheLockCycle() {
        val started = start()
        assertEquals(started, started.backgrounded(lockEnabled = true))
        assertFalse(started.authenticated().locked)
    }

    @Test fun returningFromBackgroundRequestsAuthenticationAgain() {
        val unlocked = start().authenticated()
        val returning = unlocked.backgrounded(lockEnabled = true)
        assertTrue(returning.locked)
        assertFalse(returning.showFallback)
        assertNotNull(returning.beginPrompt(true, true, true))
    }

    @Test fun disabledLockDoesNotRequestAuthentication() {
        val state = AppLockState().backgrounded(lockEnabled = false)
        assertFalse(state.locked)
        assertNull(state.beginPrompt(true, true, true))
    }

    private fun start() = AppLockState(locked = true).beginPrompt(true, true, true)!!
}
