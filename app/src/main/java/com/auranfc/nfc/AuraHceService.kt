package com.auranfc.nfc

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import android.util.Log
import com.auranfc.core.AuraController
import com.auranfc.core.AuraStore

/**
 * Host Card Emulation service presenting an NFC Forum Type 4 Tag with one NDEF URI record.
 *
 * Android routes the NDEF Tag Application AIDs (D2760000850101 and the older ...0100) here
 * whenever the screen is on. While AuraNFC is inactive, the application SELECT is answered with
 * "file not found", so a reader sees no NDEF tag at all.
 *
 * Watch it live with: adb logcat -s AuraNFC
 */
class AuraHceService : HostApduService() {

    private lateinit var tag: Type4Tag

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "HCE service created")
        val store = AuraStore.get(this)
        tag = Type4Tag(
            urlProvider = {
                val s = store.current()
                if (s.isLive()) {
                    s.url
                } else {
                    Log.i(
                        TAG,
                        "Reader selected the tag but it is OFF (active=${s.active}, " +
                            "urlEmpty=${s.url.isEmpty()}, expiresAt=${s.expiresAt}, now=${System.currentTimeMillis()})",
                    )
                    null
                }
            },
            onMessageRead = { url ->
                Log.i(TAG, "Reader read the whole NDEF message: $url")
                AuraController.onTagRead(this, url)
            },
        )
    }

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        if (commandApdu == null) {
            Log.i(TAG, "C-APDU <null> -> ${Type4Tag.toHex(Type4Tag.SW_WRONG_LENGTH)}")
            return Type4Tag.SW_WRONG_LENGTH
        }
        val response = tag.process(commandApdu)
        Log.i(TAG, "C-APDU ${Type4Tag.toHex(commandApdu)} -> R-APDU ${Type4Tag.toHex(response)}")
        return response
    }

    override fun onDeactivated(reason: Int) {
        val why = when (reason) {
            DEACTIVATION_LINK_LOSS -> "link loss"
            DEACTIVATION_DESELECTED -> "deselected"
            else -> "unknown"
        }
        Log.i(TAG, "onDeactivated(reason=$reason: $why)")
        tag.reset()
    }

    private companion object {
        const val TAG = "AuraNFC"
    }
}
