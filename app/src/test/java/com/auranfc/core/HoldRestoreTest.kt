package com.auranfc.core

import org.junit.Assert.assertEquals
import org.junit.Test

class HoldRestoreTest {
    private val now = 1_000_000L

    @Test fun aHoldThatTurnedTheTagOnTurnsItOff() =
        assertEquals(HoldRestore.TURN_OFF, holdRestore(wasOn = false, previousExpiresAt = 0L, now = now))

    @Test fun aTagAlreadyOnWithoutALimitStaysOn() =
        assertEquals(HoldRestore.KEEP_UNLIMITED, holdRestore(wasOn = true, previousExpiresAt = 0L, now = now))

    @Test fun aTagAlreadyOnWithTimeLeftGetsItsTimerBack() =
        assertEquals(HoldRestore.RESTORE_TIMER, holdRestore(wasOn = true, previousExpiresAt = now + 5_000, now = now))

    @Test fun aTimerThatRanOutDuringTheHoldMeansOff() {
        assertEquals(HoldRestore.TURN_OFF, holdRestore(wasOn = true, previousExpiresAt = now - 1, now = now))
        assertEquals(HoldRestore.TURN_OFF, holdRestore(wasOn = true, previousExpiresAt = now, now = now))
    }
}
