package com.auranfc.nfc

import com.auranfc.nfc.Type4Tag.Companion.hex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Replays the exact APDU sequence Android, iOS and NXP readers send to a Type 4 tag. */
class Type4TagTest {

    private val selectApp = hex("00A4040007D276000085010100")
    private val selectCc = hex("00A4000C02E103")
    private val selectNdef = hex("00A4000C02E104")

    private fun sw(r: ByteArray) = "%02X%02X".format(r[r.size - 2], r[r.size - 1])
    private fun data(r: ByteArray) = r.copyOfRange(0, r.size - 2)
    private fun read(offset: Int, le: Int) =
        byteArrayOf(0x00, 0xB0.toByte(), (offset ushr 8).toByte(), offset.toByte(), le.toByte())

    /** Reads the NDEF message the way a real reader does: NLEN first, then MLe-sized chunks. */
    private fun readMessage(tag: Type4Tag, selectAppApdu: ByteArray = selectApp): ByteArray {
        assertEquals("9000", sw(tag.process(selectAppApdu)))
        assertEquals("9000", sw(tag.process(selectCc)))
        val cc = data(tag.process(read(0, 15)))
        assertEquals(15, cc.size)
        val mle = ((cc[3].toInt() and 0xFF) shl 8) or (cc[4].toInt() and 0xFF)
        assertEquals("9000", sw(tag.process(selectNdef)))
        val nlenResp = tag.process(read(0, 2))
        assertEquals("9000", sw(nlenResp))
        val nlen = ((nlenResp[0].toInt() and 0xFF) shl 8) or (nlenResp[1].toInt() and 0xFF)
        val out = ArrayList<Byte>()
        var offset = 2
        while (offset < 2 + nlen) {
            val le = minOf(mle, 2 + nlen - offset)
            val r = tag.process(read(offset, le))
            assertEquals("9000", sw(r))
            val d = data(r)
            assertEquals(le, d.size)
            d.forEach { out += it }
            offset += d.size
        }
        return out.toByteArray()
    }

    @Test
    fun fullReadReturnsTheNdefMessage() {
        val url = "https://www.example.com/hello"
        val tag = Type4Tag({ url })
        assertArrayEquals(NdefUri.message(url), readMessage(tag))
    }

    @Test
    fun longUrlIsChunkedAcrossReads() {
        val url = "https://example.com/" + "x".repeat(1500)
        val tag = Type4Tag({ url })
        assertArrayEquals(NdefUri.message(url), readMessage(tag))
    }

    @Test
    fun capabilityContainerIsWellFormed() {
        val url = "https://example.com"
        val tag = Type4Tag({ url })
        tag.process(selectApp)
        tag.process(selectCc)
        val cc = data(tag.process(read(0, 15)))
        val fileSize = 2 + NdefUri.message(url).size
        val expected = "000F20" + "%04X".format(Type4Tag.MAX_LE) + "%04X".format(Type4Tag.MAX_LE) +
            "0406E104" + "%04X".format(fileSize) + "00FF"
        assertEquals(expected, cc.joinToString("") { "%02X".format(it) })
    }

    @Test
    fun inactiveTagHidesTheApplication() {
        val tag = Type4Tag({ null })
        assertEquals("6A82", sw(tag.process(selectApp)))
        assertEquals("6A82", sw(tag.process(selectCc)))
        assertEquals("6986", sw(tag.process(read(0, 15))))
    }

    @Test
    fun wrongAidIsRejected() {
        val tag = Type4Tag({ "https://a.io" })
        assertEquals("6A82", sw(tag.process(hex("00A4040007A000000003101000"))))
    }

    @Test
    fun fileSelectBeforeApplicationSelectFails() {
        val tag = Type4Tag({ "https://a.io" })
        assertEquals("6A82", sw(tag.process(selectCc)))
    }

    @Test
    fun unknownFileIsNotFound() {
        val tag = Type4Tag({ "https://a.io" })
        tag.process(selectApp)
        assertEquals("6A82", sw(tag.process(hex("00A4000C02E105"))))
    }

    @Test
    fun writesAreDenied() {
        val tag = Type4Tag({ "https://a.io" })
        tag.process(selectApp)
        tag.process(selectNdef)
        assertEquals("6982", sw(tag.process(hex("00D60000020000"))))
    }

    @Test
    fun readPastEndIsRejected() {
        val tag = Type4Tag({ "https://a.io" })
        tag.process(selectApp)
        tag.process(selectNdef)
        assertEquals("6B00", sw(tag.process(read(0x1000, 10))))
    }

    @Test
    fun leZeroReturnsUpToMle() {
        val url = "https://example.com/" + "y".repeat(600)
        val tag = Type4Tag({ url })
        tag.process(selectApp)
        tag.process(selectNdef)
        assertEquals(Type4Tag.MAX_LE, data(tag.process(read(0, 0))).size)
    }

    @Test
    fun selectWithoutLeAndP2ZeroIsAccepted() {
        val tag = Type4Tag({ "https://a.io" })
        assertEquals("9000", sw(tag.process(hex("00A4040007D2760000850101"))))
        assertEquals("9000", sw(tag.process(hex("00A4000002E103"))))
    }

    @Test
    fun unsupportedClassAndInstruction() {
        val tag = Type4Tag({ "https://a.io" })
        assertEquals("6E00", sw(tag.process(hex("80A4040007D276000085010100"))))
        assertEquals("6D00", sw(tag.process(hex("00CA000000"))))
        assertEquals("6700", sw(tag.process(hex("00A4"))))
    }

    @Test
    fun readCallbackFiresOncePerSession() {
        val reads = mutableListOf<String>()
        val url = "https://example.com/" + "z".repeat(400)
        val tag = Type4Tag({ url }, onMessageRead = { reads += it })
        readMessage(tag)
        // Re-reading the tail in the same session does not fire again.
        tag.process(read(2, 10))
        assertEquals(listOf(url), reads)
        tag.reset()
        readMessage(tag)
        assertEquals(2, reads.size)
    }

    @Test
    fun readingOnlyNlenDoesNotCountAsRead() {
        var fired = false
        val tag = Type4Tag({ "https://a.io" }, onMessageRead = { fired = true })
        tag.process(selectApp)
        tag.process(selectNdef)
        tag.process(read(0, 2))
        assertEquals(false, fired)
    }

    private val selectAppV1 = hex("00A4040007D276000085010000")

    @Test
    fun mappingV1AidReadsTheSameMessage() {
        val url = "https://www.example.com/v1"
        val tag = Type4Tag({ url })
        assertArrayEquals(NdefUri.message(url), readMessage(tag, selectAppV1))
    }

    @Test
    fun mappingV1CapabilityContainerAdvertisesVersion10() {
        val url = "https://example.com"
        val tag = Type4Tag({ url })
        tag.process(selectAppV1)
        tag.process(selectCc)
        val cc = data(tag.process(read(0, 15)))
        val fileSize = 2 + NdefUri.message(url).size
        val expected = "000F10" + "%04X".format(Type4Tag.MAX_LE) + "%04X".format(Type4Tag.MAX_LE) +
            "0406E104" + "%04X".format(fileSize) + "00FF"
        assertEquals(expected, cc.joinToString("") { "%02X".format(it) })
    }

    @Test
    fun selectingV2AfterV1GoesBackToVersion20() {
        val tag = Type4Tag({ "https://a.io" })
        tag.process(selectAppV1)
        tag.process(selectApp)
        tag.process(selectCc)
        assertEquals(0x20, data(tag.process(read(0, 15)))[2].toInt() and 0xFF)
    }

    @Test
    fun inactiveTagHidesTheV1Application() {
        val tag = Type4Tag({ null })
        assertEquals("6A82", sw(tag.process(selectAppV1)))
    }

    @Test
    fun selectWithoutLeAcceptsV1Aid() {
        val tag = Type4Tag({ "https://a.io" })
        assertEquals("9000", sw(tag.process(hex("00A4040007D2760000850100"))))
        assertEquals("9000", sw(tag.process(hex("00A4000002E103"))))
    }

    @Test
    fun fileSelectByP1Equals02IsAccepted() {
        val tag = Type4Tag({ "https://a.io" })
        tag.process(selectApp)
        assertEquals("9000", sw(tag.process(hex("00A4020C02E103"))))
        assertEquals(15, data(tag.process(read(0, 15))).size)
    }

    @Test
    fun toHexIsUpperCaseAndZeroPadded() {
        assertEquals("00A40400", Type4Tag.toHex(hex("00A40400")))
        assertEquals("", Type4Tag.toHex(ByteArray(0)))
    }

    @Test
    fun urlChangeAppliesOnNextSession() {
        var url = "https://one.example"
        val tag = Type4Tag({ url })
        assertArrayEquals(NdefUri.message("https://one.example"), readMessage(tag))
        url = "https://two.example"
        tag.reset()
        assertArrayEquals(NdefUri.message("https://two.example"), readMessage(tag))
    }
}
