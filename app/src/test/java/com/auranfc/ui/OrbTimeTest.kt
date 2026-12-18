package com.auranfc.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbTimeTest {

    private val start = 1_000_000L

    @Test fun fullAtTheStart() {
        val t = orbTime(now = start, activatedAt = start, expiresAt = start + 60_000)
        assertEquals(60, t.secondsLeft)
        assertEquals(1f, t.progress, 0.0001f)
        assertFalse(t.forever)
        assertFalse(t.fading)
    }

    @Test fun halfwayThrough() {
        val t = orbTime(now = start + 30_000, activatedAt = start, expiresAt = start + 60_000)
        assertEquals(30, t.secondsLeft)
        assertEquals(0.5f, t.progress, 0.0001f)
    }

    @Test fun secondsRoundUp() {
        assertEquals(29, orbTime(start + 1_500, start, start + 30_000).secondsLeft)
        assertEquals(28, orbTime(start + 2_000, start, start + 30_000).secondsLeft)
        assertEquals(1, orbTime(start + 29_999, start, start + 30_000).secondsLeft)
    }

    @Test fun progressIsSmoothBetweenWholeSeconds() {
        val a = orbTime(start + 10_000, start, start + 30_000).progress
        val b = orbTime(start + 10_100, start, start + 30_000).progress
        assertTrue(b < a)
    }

    @Test fun zeroAtAndAfterExpiry() {
        for (now in listOf(start + 30_000, start + 45_000)) {
            val t = orbTime(now, start, start + 30_000)
            assertEquals(0, t.secondsLeft)
            assertEquals(0f, t.progress, 0f)
        }
    }

    @Test fun dimmedOnlyInTheLastFiveSeconds() {
        assertFalse(orbTime(start + 24_999, start, start + 30_000).fading)
        assertTrue(orbTime(start + 25_000, start, start + 30_000).fading)
        assertTrue(orbTime(start + 29_000, start, start + 30_000).fading)
    }

    @Test fun reopeningMidCountdownGivesTheSameAnswer() {
        // Only the stored timestamps matter, not when the screen was opened.
        val t = orbTime(now = start + 45_000, activatedAt = start, expiresAt = start + 60_000)
        assertEquals(15, t.secondsLeft)
        assertEquals(0.25f, t.progress, 0.0001f)
    }

    @Test fun noTimeLimitIsForeverAndFull() {
        val t = orbTime(now = start + 999_999, activatedAt = start, expiresAt = 0L)
        assertTrue(t.forever)
        assertEquals(1f, t.progress, 0f)
        assertFalse(t.fading)
    }

    @Test fun unknownStartKeepsRingFullUntilTheEnd() {
        assertEquals(1f, orbTime(start, activatedAt = 0L, expiresAt = start + 20_000).progress, 0f)
        assertEquals(0f, orbTime(start + 20_000, activatedAt = 0L, expiresAt = start + 20_000).progress, 0f)
    }

    @Test fun clockMovingBackwardsNeverGoesAboveOne() {
        val t = orbTime(now = start - 5_000, activatedAt = start, expiresAt = start + 10_000)
        assertEquals(1f, t.progress, 0f)
    }
}
