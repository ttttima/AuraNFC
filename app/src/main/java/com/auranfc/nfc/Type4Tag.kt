package com.auranfc.nfc

/**
 * NFC Forum Type 4 Tag (T4T Operation Specification v2.0) emulated over ISO 7816-4 APDUs.
 *
 * Implements the read-only NDEF Tag Application:
 *  1. SELECT NDEF Tag Application by name (AID D2760000850101, or the older ...0100, which is
 *     answered the same way but with mapping version 1.0 in the capability container)
 *  2. SELECT Capability Container file (E103), READ BINARY it
 *  3. SELECT NDEF file (E104), READ BINARY NLEN, then the message in chunks
 *
 * Pure Kotlin with no Android dependencies, so it is unit-tested on the JVM.
 *
 * @param urlProvider returns the URL to publish, or null when emulation is inactive. It is
 *   queried once per reader session (on application SELECT), so a URL change applies on the
 *   next tap.
 * @param onMessageRead called once per session when the reader has read the whole NDEF message.
 */
class Type4Tag(
    private val urlProvider: () -> String?,
    private val onMessageRead: (String) -> Unit = {},
) {
    private enum class File { NONE, CC, NDEF }

    private var appSelected = false
    private var mappingVersion = MAPPING_V2
    private var selected = File.NONE
    private var ndefFile: ByteArray = ByteArray(0)
    private var ccFile: ByteArray = ByteArray(0)
    private var url: String = ""
    private var reported = false

    /** Resets session state; call when the reader link is lost. */
    fun reset() {
        appSelected = false
        selected = File.NONE
        reported = false
    }

    fun process(apdu: ByteArray): ByteArray {
        if (apdu.size < 4) return SW_WRONG_LENGTH
        val cla = apdu[0].toInt() and 0xFF
        val ins = apdu[1].toInt() and 0xFF
        val p1 = apdu[2].toInt() and 0xFF
        val p2 = apdu[3].toInt() and 0xFF
        if (cla != 0x00) return SW_CLA_NOT_SUPPORTED
        return when (ins) {
            INS_SELECT -> select(apdu, p1)
            INS_READ_BINARY -> readBinary(apdu, p1, p2)
            INS_UPDATE_BINARY -> SW_SECURITY_NOT_SATISFIED // tag is read-only
            else -> SW_INS_NOT_SUPPORTED
        }
    }

    private fun select(apdu: ByteArray, p1: Int): ByteArray {
        if (apdu.size < 5) return SW_WRONG_LENGTH
        val lc = apdu[4].toInt() and 0xFF
        if (apdu.size < 5 + lc) return SW_WRONG_LENGTH
        val data = apdu.copyOfRange(5, 5 + lc)
        return when (p1) {
            0x04 -> selectApplication(data)
            // 0x00 = select by file id (T4T 2.0); 0x02 = select EF under current DF (some readers).
            0x00, 0x02 -> selectFile(data)
            else -> SW_WRONG_P1P2
        }
    }

    private fun selectApplication(aid: ByteArray): ByteArray {
        reset()
        mappingVersion = when {
            aid.contentEquals(NDEF_AID) -> MAPPING_V2
            aid.contentEquals(NDEF_AID_V1) -> MAPPING_V1
            else -> return SW_FILE_NOT_FOUND
        }
        val current = urlProvider() ?: return SW_FILE_NOT_FOUND
        url = current
        val message = NdefUri.message(current)
        if (message.size + 2 > MAX_NDEF_FILE_SIZE) return SW_FILE_NOT_FOUND
        ndefFile = byteArrayOf((message.size ushr 8).toByte(), message.size.toByte()) + message
        ccFile = capabilityContainer(ndefFile.size, mappingVersion)
        appSelected = true
        return SW_OK
    }

    private fun selectFile(fileId: ByteArray): ByteArray {
        if (!appSelected) return SW_FILE_NOT_FOUND
        selected = when {
            fileId.contentEquals(CC_FILE_ID) -> File.CC
            fileId.contentEquals(NDEF_FILE_ID) -> File.NDEF
            else -> return SW_FILE_NOT_FOUND
        }
        return SW_OK
    }

    private fun readBinary(apdu: ByteArray, p1: Int, p2: Int): ByteArray {
        val file = when (selected) {
            File.CC -> ccFile
            File.NDEF -> ndefFile
            File.NONE -> return SW_COMMAND_NOT_ALLOWED
        }
        if (p1 and 0x80 != 0) return SW_WRONG_P1P2 // short EF identifier mode not supported
        val offset = (p1 shl 8) or p2
        if (offset > file.size) return SW_WRONG_P1P2
        // Absent Le or Le = 0 means "as much as possible", bounded by our advertised MLe.
        val le = if (apdu.size >= 5) apdu[apdu.size - 1].toInt() and 0xFF else 0
        val requested = if (le == 0) MAX_LE else minOf(le, MAX_LE)
        val end = minOf(file.size, offset + requested)
        val chunk = file.copyOfRange(offset, end)
        // The reader has fetched the final byte of the message: the tap succeeded.
        if (selected == File.NDEF && end == file.size && end > 2 && !reported) {
            reported = true
            onMessageRead(url)
        }
        return chunk + SW_OK
    }

    companion object {
        const val INS_SELECT = 0xA4
        const val INS_READ_BINARY = 0xB0
        const val INS_UPDATE_BINARY = 0xD6

        /** Maximum response data per READ BINARY (MLe) advertised in the CC file. */
        const val MAX_LE = 0xF6

        /** Largest NDEF file (NLEN + message) a T4T v2.0 short file can hold. */
        const val MAX_NDEF_FILE_SIZE = 0x7FFF

        /** NDEF Tag Application, mapping version 2.0 (what current readers select first). */
        val NDEF_AID = hex("D2760000850101")
        /** NDEF Tag Application, mapping version 1.0 (tried by some older readers). */
        val NDEF_AID_V1 = hex("D2760000850100")

        const val MAPPING_V2 = 0x20
        const val MAPPING_V1 = 0x10

        val CC_FILE_ID = hex("E103")
        val NDEF_FILE_ID = hex("E104")

        val SW_OK = hex("9000")
        val SW_WRONG_LENGTH = hex("6700")
        val SW_SECURITY_NOT_SATISFIED = hex("6982")
        val SW_COMMAND_NOT_ALLOWED = hex("6986")
        val SW_FILE_NOT_FOUND = hex("6A82")
        val SW_WRONG_P1P2 = hex("6B00")
        val SW_INS_NOT_SUPPORTED = hex("6D00")
        val SW_CLA_NOT_SUPPORTED = hex("6E00")

        /** Capability Container for a read-only NDEF file of [ndefFileSize] bytes. */
        fun capabilityContainer(ndefFileSize: Int, mappingVersion: Int = MAPPING_V2): ByteArray = byteArrayOf(
            0x00, 0x0F,                 // CCLEN: 15 bytes
            mappingVersion.toByte(),    // mapping version: 0x20 = 2.0, 0x10 = 1.0
            0x00, MAX_LE.toByte(),      // MLe: max R-APDU data size
            0x00, MAX_LE.toByte(),      // MLc: max C-APDU data size
            0x04, 0x06,                 // NDEF File Control TLV, length 6
            0xE1.toByte(), 0x04,        // NDEF file identifier
            (ndefFileSize ushr 8).toByte(), ndefFileSize.toByte(), // max NDEF file size
            0x00,                       // read access: granted
            0xFF.toByte(),              // write access: denied (read-only tag)
        )

        fun hex(s: String): ByteArray =
            ByteArray(s.length / 2) { i -> s.substring(i * 2, i * 2 + 2).toInt(16).toByte() }

        /** Upper-case hex for logging, e.g. "00A4040007...". */
        fun toHex(bytes: ByteArray): String = bytes.joinToString("") { "%02X".format(it) }
    }
}
