package com.auranfc.nfc

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import com.auranfc.core.AuraController
import com.auranfc.core.AuraStore

/**
 * Host Card Emulation service presenting an NFC Forum Type 4 Tag with one NDEF URI record.
 *
 * Android routes the NDEF Tag Application AID (D2760000850101) here whenever the screen is on.
 * While AuraNFC is inactive, the application SELECT is answered with "file not found", so a
 * reader sees no NDEF tag at all.
 */
class AuraHceService : HostApduService() {

    private lateinit var tag: Type4Tag

    override fun onCreate() {
        super.onCreate()
        val store = AuraStore.get(this)
        tag = Type4Tag(
            urlProvider = { store.current().takeIf { it.isLive() }?.url },
            onMessageRead = { url -> AuraController.onTagRead(this, url) },
        )
    }

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray =
        if (commandApdu == null) Type4Tag.SW_WRONG_LENGTH else tag.process(commandApdu)

    override fun onDeactivated(reason: Int) {
        tag.reset()
    }
}
