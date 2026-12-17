package com.auranfc.api

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.auranfc.core.AuraController
import com.auranfc.core.AuraNotifications
import com.auranfc.core.AuraStore

/** Exported receiver for automation broadcasts, plus the internal Stop and expiry actions. */
class AuraIntentReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            AuraController.reconcile(context)
            // An indefinite (or still-running) activation survives reboots; restore its notification.
            val state = AuraStore.get(context).current()
            if (state.isLive()) AuraNotifications.showActive(context.applicationContext, state)
            return
        }
        when (val outcome = AuraCommands.handle(context, intent)) {
            is AuraCommands.Outcome.Ok -> resultCodeIfOrdered(RESULT_OK, outcome.message)
            is AuraCommands.Outcome.Failed -> {
                resultCodeIfOrdered(RESULT_FAILED, outcome.message)
                Toast.makeText(context, "AuraNFC: ${outcome.message}", Toast.LENGTH_SHORT).show()
            }
            null -> Unit
        }
    }

    private fun resultCodeIfOrdered(code: Int, data: String) {
        if (isOrderedBroadcast) setResult(code, data, null)
    }

    companion object {
        const val RESULT_OK = -1
        const val RESULT_FAILED = 1
    }
}
