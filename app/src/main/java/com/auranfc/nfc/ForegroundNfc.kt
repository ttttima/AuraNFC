package com.auranfc.nfc

import android.app.Activity
import android.content.ComponentName
import android.nfc.NfcAdapter
import android.nfc.cardemulation.CardEmulation
import android.os.Build
import android.util.Log

/**
 * Keeps this phone behaving purely as a tag while AuraNFC is on screen:
 *  - makes [AuraHceService] the preferred service, so it wins the NDEF AIDs over other apps;
 *  - on Android 15+, switches this phone's own NFC reader off (card emulation keeps listening),
 *    so it never tries to read the other phone instead.
 *
 * Nothing here uses reader mode or foreground dispatch, which would stop card emulation.
 */
object ForegroundNfc {

    private const val TAG = "AuraNFC"

    fun onResume(activity: Activity) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        preferOurService(activity, adapter)
        if (Build.VERSION.SDK_INT < 35) return
        try {
            adapter.setDiscoveryTechnology(activity, NfcAdapter.FLAG_READER_DISABLE, NfcAdapter.FLAG_LISTEN_KEEP)
            Log.i(TAG, "Reader polling disabled, card emulation kept")
        } catch (e: RuntimeException) {
            Log.w(TAG, "setDiscoveryTechnology unsupported", e)
        }
    }

    fun onPause(activity: Activity) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        try {
            CardEmulation.getInstance(adapter).unsetPreferredService(activity)
        } catch (e: RuntimeException) {
            Log.w(TAG, "unsetPreferredService failed", e)
        }
        if (Build.VERSION.SDK_INT < 35) return
        try {
            adapter.resetDiscoveryTechnology(activity)
            Log.i(TAG, "Reader polling restored")
        } catch (e: RuntimeException) {
            Log.w(TAG, "resetDiscoveryTechnology unsupported", e)
        }
    }

    private fun preferOurService(activity: Activity, adapter: NfcAdapter) {
        try {
            val service = ComponentName(activity, AuraHceService::class.java)
            val emulation = CardEmulation.getInstance(adapter)
            val preferred = emulation.setPreferredService(activity, service)
            Log.i(TAG, "setPreferredService -> $preferred; registered AIDs: " +
                emulation.getAidsForService(service, CardEmulation.CATEGORY_OTHER))
            for (aid in listOf(Type4Tag.toHex(Type4Tag.NDEF_AID), Type4Tag.toHex(Type4Tag.NDEF_AID_V1))) {
                val isDefault = emulation.isDefaultServiceForAid(service, aid)
                if (isDefault) Log.i(TAG, "AID $aid: AuraNFC is the default service")
                else Log.w(TAG, "AID $aid: another app owns it, AuraNFC is NOT the default service")
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Card emulation routing check failed", e)
        }
    }
}
