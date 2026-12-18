package com.auranfc.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DurationStepsTest {

    @Test fun stepsAreOneToSixtySecondsThenTwoAndFiveMinutesThenAlways() {
        assertEquals((1..60).toList() + listOf(120, 300, 0), DURATION_STEPS)
        assertEquals(63, DURATION_STEPS.size)
    }

    @Test fun defaultIsAValidStep() = assertTrue(DEFAULT_DURATION_SECONDS in DURATION_STEPS)

    @Test fun validValuesStayAsTheyAre() {
        for (s in DURATION_STEPS) assertEquals(s, nearestDurationStep(s))
    }

    @Test fun oldStepsAreStillValid() {
        for (s in listOf(10, 20, 30, 45, 60, 120, 300, 0)) assertEquals(s, nearestDurationStep(s))
    }

    @Test fun valueBetweenTwoStepsSnapsToTheCloserOne() {
        assertEquals(120, nearestDurationStep(100))
        assertEquals(60, nearestDurationStep(80))
        assertEquals(120, nearestDurationStep(150))
        assertEquals(300, nearestDurationStep(250))
    }

    @Test fun tieGoesToTheShorterStep() = assertEquals(60, nearestDurationStep(90))

    @Test fun tooLargeSnapsToFiveMinutes() = assertEquals(300, nearestDurationStep(100_000))

    @Test fun zeroOrNegativeNeverBecomesAlwaysByAccident() {
        assertEquals(0, nearestDurationStep(0)) // 0 really is "Always"
        assertEquals(1, nearestDurationStep(-5))
    }

    @Test fun labels() {
        assertEquals("1s", durationLabel(1))
        assertEquals("7s", durationLabel(7))
        assertEquals("59s", durationLabel(59))
        assertEquals("60s", durationLabel(60))
        assertEquals("2 min", durationLabel(120))
        assertEquals("5 min", durationLabel(300))
        assertEquals("Always", durationLabel(0))
    }

    @Test fun alwaysIsTheLastPosition() = assertEquals(0, DURATION_STEPS.last())
}
