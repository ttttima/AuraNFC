package com.auranfc.nfc

/**
 * Builds NFC Forum NDEF messages containing a single well-known URI record
 * (NFC Forum "URI Record Type Definition", RTD-URI 1.0).
 *
 * Pure Kotlin, so the encoding is unit-tested on the JVM.
 */
object NdefUri {

    /** URI identifier codes, longest prefixes first so the best match wins. */
    private val PREFIXES: List<Pair<String, Byte>> = listOf(
        "http://www." to 0x01,
        "https://www." to 0x02,
        "http://" to 0x03,
        "https://" to 0x04,
        "tel:" to 0x05,
        "mailto:" to 0x06,
        "ftp://anonymous:anonymous@" to 0x07,
        "ftp://ftp." to 0x08,
        "ftps://" to 0x09,
        "sftp://" to 0x0A,
        "smb://" to 0x0B,
        "nfs://" to 0x0C,
        "ftp://" to 0x0D,
        "dav://" to 0x0E,
        "news:" to 0x0F,
        "telnet://" to 0x10,
        "imap:" to 0x11,
        "rtsp://" to 0x12,
        "urn:" to 0x13,
        "pop:" to 0x14,
        "sip:" to 0x15,
        "sips:" to 0x16,
        "tftp:" to 0x17,
        "btspp://" to 0x18,
        "btl2cap://" to 0x19,
        "btgoep://" to 0x1A,
        "tcpobex://" to 0x1B,
        "irdaobex://" to 0x1C,
        "file://" to 0x1D,
        "urn:epc:id:" to 0x1E,
        "urn:epc:tag:" to 0x1F,
        "urn:epc:pat:" to 0x20,
        "urn:epc:raw:" to 0x21,
        "urn:epc:" to 0x22,
        "urn:nfc:" to 0x23,
    ).map { (p, c) -> p to c.toByte() }.sortedByDescending { it.first.length }

    private const val TNF_WELL_KNOWN = 0x01
    private const val FLAG_MB = 0x80
    private const val FLAG_ME = 0x40
    private const val FLAG_SR = 0x10
    private const val TYPE_URI: Byte = 0x55 // 'U'

    /** Returns the RTD-URI payload: identifier code followed by the UTF-8 remainder. */
    fun uriPayload(uri: String): ByteArray {
        val match = PREFIXES.firstOrNull { uri.startsWith(it.first, ignoreCase = true) }
        val code: Byte = match?.second ?: 0x00
        val rest = if (match != null) uri.substring(match.first.length) else uri
        return byteArrayOf(code) + rest.toByteArray(Charsets.UTF_8)
    }

    /** Encodes a complete single-record NDEF message for [uri]. */
    fun message(uri: String): ByteArray {
        val payload = uriPayload(uri)
        val short = payload.size <= 0xFF
        var header = FLAG_MB or FLAG_ME or TNF_WELL_KNOWN
        if (short) header = header or FLAG_SR
        val out = ArrayList<Byte>(payload.size + 7)
        out += header.toByte()
        out += 0x01 // type length
        if (short) {
            out += payload.size.toByte()
        } else {
            out += (payload.size ushr 24).toByte()
            out += (payload.size ushr 16).toByte()
            out += (payload.size ushr 8).toByte()
            out += payload.size.toByte()
        }
        out += TYPE_URI
        payload.forEach { out += it }
        return out.toByteArray()
    }
}
