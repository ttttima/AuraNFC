package com.auranfc.api

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.auranfc.core.AuraController

/**
 * The notification's Stop button and the expiry alarm. Registered with exported="false", so only
 * our own PendingIntents can reach it; the exported [AuraIntentReceiver] ignores these actions.
 */
class AuraInternalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AuraApi.ACTION_INTERNAL_STOP -> AuraController.deactivate(context)
            AuraApi.ACTION_INTERNAL_EXPIRE -> AuraController.expire(context.applicationContext)
        }
    }
}
