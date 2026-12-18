package com.auranfc.update

import com.auranfc.update.UpdateChecker.Asset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateCheckerTest {

    // --- version comparison ---

    @Test fun higherPatchIsNewer() = assertTrue(UpdateChecker.isNewer("1.0.4", "1.0.3"))
    @Test fun lowerPatchIsNotNewer() = assertFalse(UpdateChecker.isNewer("1.0.2", "1.0.3"))
    @Test fun sameVersionIsNotNewer() = assertFalse(UpdateChecker.isNewer("1.0.3", "1.0.3"))
    @Test fun partsAreComparedAsNumbers() = assertTrue(UpdateChecker.isNewer("1.0.10", "1.0.9"))
    @Test fun minorBeatsPatch() = assertTrue(UpdateChecker.isNewer("1.1.0", "1.0.99"))
    @Test fun majorBeatsMinor() = assertTrue(UpdateChecker.isNewer("2.0.0", "1.9.9"))
    @Test fun leadingVIsIgnored() = assertTrue(UpdateChecker.isNewer("v1.0.4", "1.0.3"))
    @Test fun missingPartsCountAsZero() {
        assertFalse(UpdateChecker.isNewer("1.0", "1.0.0"))
        assertTrue(UpdateChecker.isNewer("1.0.1", "1.0"))
    }
    @Test fun buildSuffixIsIgnored() {
        assertFalse(UpdateChecker.isNewer("1.0.3", "1.0.3-debug"))
        assertTrue(UpdateChecker.isNewer("1.0.4", "1.0.3-debug"))
    }

    // --- check on every open, with a 60-second guard against double checks ---

    private val t0 = 1_700_000_000_000L

    @Test fun firstOpenAlwaysChecks() = assertTrue(UpdateChecker.shouldCheck(now = t0, lastCheckAt = 0L))
    @Test fun secondOpenWithinAMinuteIsSkipped() {
        assertFalse(UpdateChecker.shouldCheck(now = t0 + 1_000, lastCheckAt = t0))
        assertFalse(UpdateChecker.shouldCheck(now = t0 + 59_999, lastCheckAt = t0))
    }
    @Test fun openAfterAMinuteChecksAgain() {
        assertTrue(UpdateChecker.shouldCheck(now = t0 + 60_000, lastCheckAt = t0))
        assertTrue(UpdateChecker.shouldCheck(now = t0 + 5 * 60_000, lastCheckAt = t0))
    }
    @Test fun clockSetBackwardsDoesNotBlockChecks() =
        assertTrue(UpdateChecker.shouldCheck(now = t0 - 10_000, lastCheckAt = t0))

    // --- picking the release out of a releases/latest response ---

    private val apk = Asset("AuraNFC-v1.0.5.apk", "https://github.com/ttttima/AuraNFC/releases/download/v1.0.5/AuraNFC-v1.0.5.apk", 1843840)
    private val sums = Asset("SHA256SUMS.txt", "https://github.com/ttttima/AuraNFC/releases/download/v1.0.5/SHA256SUMS.txt", 85)

    @Test fun normalReleaseIsPicked() {
        val release = UpdateChecker.pick("v1.0.5", draft = false, prerelease = false, assets = listOf(sums, apk))!!
        assertEquals("1.0.5", release.version)
        assertEquals("AuraNFC-v1.0.5.apk", release.apkName)
        assertEquals(apk.url, release.apkUrl)
        assertEquals(1843840L, release.apkSize)
        assertEquals(sums.url, release.sumsUrl)
    }

    @Test fun draftsAndPrereleasesAreIgnored() {
        assertNull(UpdateChecker.pick("v1.0.5", draft = true, prerelease = false, assets = listOf(apk, sums)))
        assertNull(UpdateChecker.pick("v1.0.5", draft = false, prerelease = true, assets = listOf(apk, sums)))
    }

    @Test fun releaseWithoutApkOrChecksumsIsUnusable() {
        assertNull(UpdateChecker.pick("v1.0.5", draft = false, prerelease = false, assets = listOf(sums)))
        assertNull(UpdateChecker.pick("v1.0.5", draft = false, prerelease = false, assets = listOf(apk)))
    }

    // --- SHA256SUMS.txt ---

    @Test fun hashIsFoundByFileName() {
        val text = "ABCDEF0123  AuraNFC-v1.0.4.apk\n1234abcd5678  AuraNFC-v1.0.5.apk\n"
        assertEquals("1234abcd5678", UpdateChecker.expectedHash(text, "AuraNFC-v1.0.5.apk"))
    }

    @Test fun binaryModeMarkerIsAccepted() =
        assertEquals("aabb", UpdateChecker.expectedHash("AABB *AuraNFC-v1.0.5.apk", "AuraNFC-v1.0.5.apk"))

    @Test fun missingFileHasNoHash() =
        assertNull(UpdateChecker.expectedHash("aabb  other.apk\n", "AuraNFC-v1.0.5.apk"))

    @Test fun sha256OfAFileMatchesKnownValue() {
        val file = File.createTempFile("aura-update", ".bin")
        try {
            file.writeText("abc")
            assertEquals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                UpdateInstaller.sha256Hex(file),
            )
        } finally {
            file.delete()
        }
    }
}
