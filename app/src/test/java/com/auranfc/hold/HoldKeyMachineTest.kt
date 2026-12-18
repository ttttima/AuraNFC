package com.auranfc.hold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HoldKeyMachineTest {

    /** A clock you move by hand. Runs the one pending action when its time comes. */
    private class FakeScheduler : HoldScheduler {
        private var now = 0L
        private var dueAt = -1L
        private var action: (() -> Unit)? = null

        override fun postDelayed(delayMs: Long, action: () -> Unit) {
            this.action = action
            dueAt = now + delayMs
        }

        override fun cancel() {
            action = null
        }

        val pending get() = action != null

        fun advance(ms: Long) {
            now += ms
            val a = action
            if (a != null && now >= dueAt) {
                action = null
                a()
            }
        }
    }

    private class FakeActions(var canTurnOn: Boolean = true) : HoldActions {
        val log = mutableListOf<String>()
        override fun holdStart(): Boolean { log += "start"; return canTurnOn }
        override fun holdEnd() { log += "end" }
        override fun shortPress() { log += "short" }
    }

    private lateinit var clock: FakeScheduler
    private lateinit var actions: FakeActions
    private lateinit var machine: HoldKeyMachine

    @Before fun setUp() {
        clock = FakeScheduler()
        actions = FakeActions()
        machine = HoldKeyMachine(clock, actions)
    }

    @Test fun holdTimeIs300Ms() = assertEquals(300L, HoldKeyMachine.HOLD_MS)

    @Test fun nothingHappensBeforeTheHoldTime() {
        assertTrue(machine.onDown(repeatCount = 0, enabled = true))
        clock.advance(299)
        assertEquals(emptyList<String>(), actions.log)
    }

    @Test fun tagTurnsOnAtExactly300Ms() {
        machine.onDown(0, true)
        clock.advance(300)
        assertEquals(listOf("start"), actions.log)
    }

    @Test fun releaseAfterTheHoldEndsItAndNeverLowersTheVolume() {
        machine.onDown(0, true)
        clock.advance(300)
        assertTrue(machine.onUp(cancelled = false))
        assertEquals(listOf("start", "end"), actions.log)
    }

    @Test fun staysOnForAsLongAsTheKeyIsHeld() {
        machine.onDown(0, true)
        clock.advance(300)
        clock.advance(3_000)
        clock.advance(10_000)
        clock.advance(5 * 60_000)
        assertEquals(listOf("start"), actions.log) // still only "start": nothing turned it off
        machine.onUp(false)
        assertEquals(listOf("start", "end"), actions.log)
    }

    @Test fun autoRepeatIsConsumedAndNeverStartsAgainOrEndsTheHold() {
        machine.onDown(0, true)
        clock.advance(300)
        for (n in 1..50) assertTrue(machine.onDown(repeatCount = n, enabled = true))
        assertEquals(listOf("start"), actions.log)
        // Even a repeat arriving while the switch was just turned off belongs to our press.
        assertTrue(machine.onDown(repeatCount = 51, enabled = false))
        machine.onUp(false)
        assertEquals(listOf("start", "end"), actions.log)
    }

    @Test fun repeatsBeforeTheHoldTimeDoNotRestartTheTimer() {
        machine.onDown(0, true)
        clock.advance(200)
        machine.onDown(repeatCount = 1, enabled = true)
        clock.advance(100) // 300 ms after the real press
        assertEquals(listOf("start"), actions.log)
    }

    @Test fun shortPressLowersTheVolumeOnceAndTurnsNothingOn() {
        assertTrue(machine.onDown(0, true))
        clock.advance(150)
        assertTrue(machine.onUp(cancelled = false))
        assertEquals(listOf("short"), actions.log)
        clock.advance(1_000) // the timer was cancelled
        assertEquals(listOf("short"), actions.log)
        assertFalse(clock.pending)
    }

    @Test fun cancelBeforeTheHoldTimeDoesNothing() {
        machine.onDown(0, true)
        clock.advance(100)
        assertTrue(machine.onUp(cancelled = true))
        clock.advance(1_000)
        assertEquals(emptyList<String>(), actions.log)
    }

    @Test fun cancelWhileHoldingEndsTheHold() {
        machine.onDown(0, true)
        clock.advance(500)
        assertTrue(machine.onUp(cancelled = true))
        assertEquals(listOf("start", "end"), actions.log)
    }

    @Test fun everythingPassesThroughWhenHoldToShareIsOff() {
        assertFalse(machine.onDown(0, enabled = false))
        clock.advance(1_000)
        assertFalse(machine.onUp(false))
        assertEquals(emptyList<String>(), actions.log)
        assertFalse(clock.pending)
    }

    @Test fun aRepeatWithoutAPressOfOursPassesThrough() {
        assertFalse(machine.onDown(repeatCount = 3, enabled = true))
        assertFalse(machine.onUp(false))
        assertEquals(emptyList<String>(), actions.log)
    }

    @Test fun upWithoutADownPassesThrough() = assertFalse(machine.onUp(false))

    @Test fun ifTheTagCannotTurnOnTheKeyStillLowersTheVolumeOnRelease() {
        actions.canTurnOn = false
        machine.onDown(0, true)
        clock.advance(300)
        machine.onUp(false)
        assertEquals(listOf("start", "short"), actions.log) // no "end": nothing was turned on
    }

    @Test fun resetWhileHoldingTurnsTheTagBackOffOnce() {
        machine.onDown(0, true)
        clock.advance(300)
        machine.reset()
        machine.reset()
        assertEquals(listOf("start", "end"), actions.log)
        assertFalse(machine.onUp(false)) // the real release arrives later and is ignored
    }

    @Test fun resetBeforeTheHoldTimeCancelsTheTimer() {
        machine.onDown(0, true)
        machine.reset()
        clock.advance(1_000)
        assertEquals(emptyList<String>(), actions.log)
    }

    @Test fun aNewPressWorksAfterAHold() {
        machine.onDown(0, true); clock.advance(300); machine.onUp(false)
        machine.onDown(0, true); clock.advance(300); machine.onUp(false)
        assertEquals(listOf("start", "end", "start", "end"), actions.log)
    }

    @Test fun aNewPressWorksAfterAShortPress() {
        machine.onDown(0, true); clock.advance(100); machine.onUp(false)
        machine.onDown(0, true); clock.advance(300); machine.onUp(false)
        assertEquals(listOf("short", "start", "end"), actions.log)
    }
}
