package com.auranfc.nfc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UrlNormalizerTest {

    @Test fun addsHttpsToBareDomain() = assertEquals("https://example.com", UrlNormalizer.normalize("example.com"))
    @Test fun keepsExistingScheme() = assertEquals("http://example.com/x", UrlNormalizer.normalize("http://example.com/x"))
    @Test fun trimsWhitespace() = assertEquals("https://a.io", UrlNormalizer.normalize("  https://a.io \n"))
    @Test fun hostWithPortIsNotAScheme() = assertEquals("https://example.com:8080/x", UrlNormalizer.normalize("example.com:8080/x"))
    @Test fun allowsOtherSchemes() = assertEquals("mailto:hi@example.com", UrlNormalizer.normalize("mailto:hi@example.com"))
    @Test fun allowsLocalhost() = assertEquals("http://localhost:3000", UrlNormalizer.normalize("http://localhost:3000"))
    @Test fun rejectsEmpty() = assertNull(UrlNormalizer.normalize("   "))
    @Test fun rejectsInnerSpaces() = assertNull(UrlNormalizer.normalize("exa mple.com"))
    @Test fun rejectsHostWithoutDot() = assertNull(UrlNormalizer.normalize("hello"))
    @Test fun rejectsTooLong() = assertNull(UrlNormalizer.normalize("a.io/" + "x".repeat(UrlNormalizer.MAX_LENGTH)))
}
