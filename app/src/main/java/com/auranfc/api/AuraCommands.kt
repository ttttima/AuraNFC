package com.auranfc.api

import android.content.Context
import android.content.Intent
import android.util.Log
import com.auranfc.core.ActivationResult
import com.auranfc.core.AuraController
import com.auranfc.core.AuraStore

/** Executes an API intent. Shared by the broadcast receiver and the trampoline activity. */
object AuraCommands {

    private const val TAG = "AuraNFC"

    sealed interface Outcome {
        /** [tagOn] is true/false when the command turned the tag on/off, null if it did neither. */
        data class Ok(val message: String, val tagOn: Boolean? = null) : Outcome
        data class Failed(val message: String) : Outcome
    }

    fun handle(context: Context, intent: Intent): Outcome? {
        val app = context.applicationContext
        val action = intent.action ?: return null
        val duration = AuraApi.durationFrom(intent.extras)
        val url = intent.getStringExtra(AuraApi.EXTRA_URL)
        val allowExternalUrl = AuraStore.get(app).current().allowExternalUrl
        when (val decision = UrlPolicy.decide(action, url, allowExternalUrl)) {
            UrlPolicy.Decision.Refuse -> {
                Log.w(TAG, "Refused $action: changing the link from other apps is off")
                return Outcome.Failed("Changing the link from other apps is off")
            }
            is UrlPolicy.Decision.Apply -> if (AuraController.setUrl(app, decision.url) == null) {
                Log.w(TAG, "Rejected invalid URL from $action")
                return Outcome.Failed("Invalid URL")
            }
            UrlPolicy.Decision.Ignore -> if (url != null && action == AuraApi.ACTION_ACTIVATE) {
                Log.w(TAG, "Ignored the url extra of $action: changing the link from other apps is off")
            }
        }
        return when (action) {
            AuraApi.ACTION_ACTIVATE, AuraApi.ACTION_SHORTCUT_ACTIVATE ->
                describe(AuraController.activate(app, duration))
            AuraApi.ACTION_TOGGLE, AuraApi.ACTION_SHORTCUT_TOGGLE ->
                AuraController.toggle(app, duration)?.let(::describe) ?: Outcome.Ok("NFC tag off", tagOn = false)
            AuraApi.ACTION_DEACTIVATE, AuraApi.ACTION_SHORTCUT_DEACTIVATE -> {
                AuraController.deactivate(app); Outcome.Ok("NFC tag off", tagOn = false)
            }
            AuraApi.ACTION_SET_URL ->
                if (url == null) Outcome.Failed("Missing url extra") else Outcome.Ok("URL updated")
            else -> null
        }.also { if (it != null) Log.i(TAG, "$action -> $it") }
    }

    private fun describe(result: ActivationResult): Outcome = when (result) {
        ActivationResult.Activated -> Outcome.Ok("NFC tag on", tagOn = true)
        ActivationResult.NoUrl -> Outcome.Failed("Set a URL in AuraNFC first")
        ActivationResult.NfcDisabled -> Outcome.Failed("Turn on NFC first")
        ActivationResult.NfcUnavailable -> Outcome.Failed("This device can't emulate NFC tags")
    }
}
