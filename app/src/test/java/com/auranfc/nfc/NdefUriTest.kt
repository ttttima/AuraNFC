package com.auranfc.nfc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class NdefUriTest {

    private fun hex(b: ByteArray) = b.joinToString("") { "%02X".format(it) }

    @Test
    fun httpsWwwUsesPrefixCode02() {
        val payload = NdefUri.uriPayload("https://www.example.com")
        assertEquals(0x02, payload[0].toInt())
        assertEquals("example.com", String(payload, 1, payload.size - 1, Charsets.UTF_8))
    }

    @Test
    fun httpsUsesPrefixCode04() {
        assertEquals(0x04, NdefUri.uriPayload("https://example.com/a?b=c")[0].toInt())
    }

    @Test
    fun longestPrefixWins() {
        // "http://www." must beat "http://"
        assertEquals(0x01, NdefUri.uriPayload("http://www.a.io")[0].toInt())
        assertEquals(0x03, NdefUri.uriPayload("http://a.io")[0].toInt())
        assertEquals(0x1E, NdefUri.uriPayload("urn:epc:id:x")[0].toInt())
    }

    @Test
    fun unknownSchemeKeepsWholeUri() {
        val payload = NdefUri.uriPayload("geo:1,2")
        assertEquals(0x00, payload[0].toInt())
        assertEquals("geo:1,2", String(payload, 1, payload.size - 1, Charsets.UTF_8))
    }

    @Test
    fun shortRecordMatchesSpecLayout() {
        // Canonical example from the NFC Forum RTD-URI spec family: https://example.com
        val msg = NdefUri.message("https://example.com")
        // D1 = MB|ME|SR|TNF=1, type length 1, payload length 12, type 'U', code 04, "example.com"
        assertEquals("D1010C5504" + hex("example.com".toByteArray()), hex(msg))
    }

    @Test
    fun longRecordUsesFourBytePayloadLength() {
        val url = "https://example.com/" + "a".repeat(300)
        val msg = NdefUri.message(url)
        val payloadLen = 1 + url.length - "https://".length
        assertEquals(0xC1, msg[0].toInt() and 0xFF) // MB|ME, SR clear, TNF=1
        assertEquals(1, msg[1].toInt())
        val len = ((msg[2].toInt() and 0xFF) shl 24) or ((msg[3].toInt() and 0xFF) shl 16) or
            ((msg[4].toInt() and 0xFF) shl 8) or (msg[5].toInt() and 0xFF)
        assertEquals(payloadLen, len)
        assertEquals('U'.code.toByte(), msg[6])
        assertEquals(7 + payloadLen, msg.size)
    }

    @Test
    fun utf8IsPreserved() {
        val msg = NdefUri.message("https://例え.jp/ü")
        val payload = msg.copyOfRange(4, msg.size)
        assertArrayEquals(byteArrayOf(0x04) + "例え.jp/ü".toByteArray(Charsets.UTF_8), payload)
    }
}
