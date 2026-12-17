package com.auranfc.nfc

import android.app.Activity
import android.nfc.NfcAdapter
import android.os.Build
import android.util.Log

/**
 * Phone-to-phone taps are most reliable when only one side polls. While AuraNFC is on screen
 * (Android 15+), we switch this phone's NFC reader off and keep card emulation listening, so
 * it behaves purely as a tag and never tries to read the other phone instead.
 */
object ForegroundNfc {

    fun onResume(activity: Activity) {
        if (Build.VERSION.SDK_INT < 35) return
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        try {
            adapter.setDiscoveryTechnology(activity, NfcAdapter.FLAG_READER_DISABLE, NfcAdapter.FLAG_LISTEN_KEEP)
        } catch (e: RuntimeException) {
            Log.w("AuraNFC", "setDiscoveryTechnology unsupported", e)
        }
    }

    fun onPause(activity: Activity) {
        if (Build.VERSION.SDK_INT < 35) return
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        try {
            adapter.resetDiscoveryTechnology(activity)
        } catch (e: RuntimeException) {
            Log.w("AuraNFC", "resetDiscoveryTechnology unsupported", e)
        }
    }
}
