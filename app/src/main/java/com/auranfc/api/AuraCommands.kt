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
        data class Ok(val message: String) : Outcome
        data class Failed(val message: String) : Outcome
    }

    fun handle(context: Context, intent: Intent): Outcome? {
        val app = context.applicationContext
        val store = AuraStore.get(app)
        val action = intent.action ?: return null
        val external = action.startsWith("com.auranfc.action.")
        if (external && !store.current().externalControl) {
            Log.w(TAG, "Ignored $action: external control is disabled in settings")
            return Outcome.Failed("External control is disabled")
        }
        val duration = AuraApi.durationFrom(intent.extras)
        val url = intent.getStringExtra(AuraApi.EXTRA_URL)
        if (url != null && (action == AuraApi.ACTION_ACTIVATE || action == AuraApi.ACTION_SET_URL)) {
            if (AuraController.setUrl(app, url) == null) {
                Log.w(TAG, "Rejected invalid URL from $action")
                return Outcome.Failed("Invalid URL")
            }
        }
        return when (action) {
            AuraApi.ACTION_ACTIVATE, AuraApi.ACTION_SHORTCUT_ACTIVATE ->
                describe(AuraController.activate(app, duration))
            AuraApi.ACTION_TOGGLE, AuraApi.ACTION_SHORTCUT_TOGGLE ->
                AuraController.toggle(app, duration)?.let(::describe) ?: Outcome.Ok("Aura off")
            AuraApi.ACTION_DEACTIVATE, AuraApi.ACTION_SHORTCUT_DEACTIVATE, AuraApi.ACTION_INTERNAL_STOP -> {
                AuraController.deactivate(app); Outcome.Ok("Aura off")
            }
            AuraApi.ACTION_SET_URL ->
                if (url == null) Outcome.Failed("Missing url extra") else Outcome.Ok("URL updated")
            AuraApi.ACTION_INTERNAL_EXPIRE -> {
                AuraController.expire(app); null
            }
            else -> null
        }.also { if (it != null) Log.i(TAG, "$action -> $it") }
    }

    private fun describe(result: ActivationResult): Outcome = when (result) {
        ActivationResult.Activated -> Outcome.Ok("Aura on")
        ActivationResult.NoUrl -> Outcome.Failed("Set a URL in AuraNFC first")
        ActivationResult.NfcDisabled -> Outcome.Failed("Turn on NFC first")
        ActivationResult.NfcUnavailable -> Outcome.Failed("This device can't emulate NFC tags")
    }
}
