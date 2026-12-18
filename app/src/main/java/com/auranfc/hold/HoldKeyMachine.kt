package com.auranfc.hold

/** Runs one delayed action at a time. The service backs it with a Handler; tests use a fake clock. */
interface HoldScheduler {
    fun postDelayed(delayMs: Long, action: () -> Unit)
    fun cancel()
}

/** What the machine asks the outside world to do. */
interface HoldActions {
    /** The key has been down for the hold time. Turn the tag on; returns false if that wasn't possible. */
    fun holdStart(): Boolean

    /** The held key was released (or cancelled). Turn the tag back to how it was before the hold. */
    fun holdEnd()

    /** A short press, which the machine consumed: do what the key would have done. */
    fun shortPress()
}

/**
 * The volume-down hold, as a pure state machine (no Android classes).
 *
 *  - The first DOWN starts a timer and is consumed.
 *  - Key auto-repeat DOWNs (repeatCount > 0) are ignored, never treated as new presses.
 *  - When the timer fires while the key is still down, the hold starts, and it lasts until UP.
 *  - UP (or a cancelled UP) ends the hold immediately; a release before the timer is a short press.
 *
 * Every method returns true when the key event was consumed.
 */
class HoldKeyMachine(
    private val scheduler: HoldScheduler,
    private val actions: HoldActions,
    private val holdMs: Long = HOLD_MS,
) {
    private enum class State { IDLE, PRESSED, HOLDING, HOLD_FAILED }

    private var state = State.IDLE

    /** [enabled] is only looked at for a new press: a press that began while enabled always finishes. */
    fun onDown(repeatCount: Int, enabled: Boolean): Boolean = when (state) {
        State.IDLE ->
            // A repeat with no press of ours (the key was already down) belongs to someone else.
            if (!enabled || repeatCount > 0) {
                false
            } else {
                state = State.PRESSED
                scheduler.postDelayed(holdMs, ::onTimeout)
                true
            }
        else -> true // auto-repeat of our press
    }

    fun onUp(cancelled: Boolean): Boolean = when (state) {
        State.IDLE -> false
        State.PRESSED -> {
            scheduler.cancel()
            state = State.IDLE
            if (!cancelled) actions.shortPress()
            true
        }
        State.HOLDING -> {
            state = State.IDLE
            actions.holdEnd()
            true
        }
        State.HOLD_FAILED -> {
            // The tag couldn't turn on (no link, NFC off): still let the key do its normal thing once.
            state = State.IDLE
            if (!cancelled) actions.shortPress()
            true
        }
    }

    /** The service is going away or was interrupted: never leave the tag on. */
    fun reset() {
        scheduler.cancel()
        val wasHolding = state == State.HOLDING
        state = State.IDLE
        if (wasHolding) actions.holdEnd()
    }

    private fun onTimeout() {
        if (state != State.PRESSED) return
        state = if (actions.holdStart()) State.HOLDING else State.HOLD_FAILED
    }

    companion object {
        const val HOLD_MS = 300L
    }
}
