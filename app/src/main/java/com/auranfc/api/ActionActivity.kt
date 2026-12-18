package com.auranfc.api

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Invisible trampoline for launcher shortcuts, the "NFC tag toggle" launcher entry and
 * start-activity automation (Tasker). It runs the command and finishes before drawing anything.
 *
 * The side key does not come through here: AuraNFC is a voice-interaction service (see assist/),
 * which toggles the tag without starting any activity.
 */
class ActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The launcher alias arrives as MAIN/LAUNCHER and toggles the tag.
        val action = intent.action
        val intent = if (action == null || action == Intent.ACTION_MAIN) {
            Intent(intent).setAction(AuraApi.ACTION_SHORTCUT_TOGGLE)
        } else {
            intent
        }
        ToggleFeedback.give(this, AuraCommands.handle(this, intent))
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
