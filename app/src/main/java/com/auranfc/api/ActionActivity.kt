package com.auranfc.api

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import com.auranfc.core.AuraStore

/**
 * Invisible trampoline: launcher shortcuts, the "Aura Toggle" launcher entry (for the Samsung
 * side key via Settings or Good Lock RegiStar) and start-activity automation land here.
 * It runs the command and finishes before drawing anything.
 */
class ActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The launcher alias arrives as MAIN/LAUNCHER: treat it as a toggle.
        val intent = intent.takeUnless { it.action == null || it.action == android.content.Intent.ACTION_MAIN }
            ?: intent.setAction(AuraApi.ACTION_SHORTCUT_TOGGLE)
        val outcome = AuraCommands.handle(this, intent)
        val overlayVisible = android.provider.Settings.canDrawOverlays(this) && AuraStore.get(this).current().showAura
        when (outcome) {
            is AuraCommands.Outcome.Failed -> Toast.makeText(this, outcome.message, Toast.LENGTH_SHORT).show()
            is AuraCommands.Outcome.Ok -> if (!overlayVisible) Toast.makeText(this, outcome.message, Toast.LENGTH_SHORT).show()
            null -> Unit
        }
        finish()
        overridePendingTransitionCompat()
    }

    @Suppress("DEPRECATION")
    private fun overridePendingTransitionCompat() {
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }
    }
}
