package dev.subpulse.app.security

/** Authentication attempts belong to the Activity lifecycle, not a recomposition. */
data class AppLockState(
    val locked: Boolean = false,
    val promptInFlight: Boolean = false,
    val autoPromptPending: Boolean = locked,
    val showFallback: Boolean = false,
    val error: String? = null,
    val automaticRetries: Int = 1,
) {
    fun beginPrompt(resumed: Boolean, focused: Boolean, automatic: Boolean): AppLockState? {
        if (!locked || promptInFlight || !resumed || !focused || (automatic && !autoPromptPending)) return null
        return copy(promptInFlight = true, autoPromptPending = false, showFallback = false, error = null)
    }

    fun authenticated(): AppLockState = AppLockState()

    fun failed(message: String, retryAutomatically: Boolean): AppLockState {
        val retry = retryAutomatically && automaticRetries > 0
        return copy(
            promptInFlight = false,
            autoPromptPending = retry,
            showFallback = !retry,
            error = message,
            automaticRetries = if (retry) automaticRetries - 1 else automaticRetries,
        )
    }

    fun backgrounded(lockEnabled: Boolean): AppLockState = when {
        !lockEnabled -> AppLockState()
        // Device credential verification can temporarily stop the Activity itself.
        promptInFlight -> this
        else -> AppLockState(locked = true)
    }
}
