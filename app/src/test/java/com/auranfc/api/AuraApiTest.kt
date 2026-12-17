package com.auranfc.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuraApiTest {
    @Test fun intDuration() = assertEquals(30, AuraApi.parseDuration(30))
    @Test fun longDuration() = assertEquals(60, AuraApi.parseDuration(60L))
    @Test fun stringDuration() = assertEquals(10, AuraApi.parseDuration(" 10 "))
    @Test fun secondsSuffix() = assertEquals(45, AuraApi.parseDuration("45s"))
    @Test fun indefiniteWords() {
        listOf("indefinite", "INF", "forever", "∞", "0").forEach { assertEquals(0, AuraApi.parseDuration(it)) }
    }
    @Test fun negativeIsInvalid() = assertNull(AuraApi.parseDuration(-5))
    @Test fun garbageIsInvalid() = assertNull(AuraApi.parseDuration("soon"))
    @Test fun otherTypesAreInvalid() = assertNull(AuraApi.parseDuration(1.5))
}
