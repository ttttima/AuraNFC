package com.auranfc.core

import android.content.Context
import android.content.pm.PackageManager
import android.nfc.NfcAdapter

enum class NfcStatus {
    READY, DISABLED, UNAVAILABLE;

    companion object {
        fun of(context: Context): NfcStatus {
            val pm = context.packageManager
            if (!pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)) return UNAVAILABLE
            val adapter = NfcAdapter.getDefaultAdapter(context) ?: return UNAVAILABLE
            return if (adapter.isEnabled) READY else DISABLED
        }
    }
}
