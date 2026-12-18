package com.auranfc.api

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.widget.Toast
import com.auranfc.core.AuraStore

/** What the user feels and sees after a toggle that has no screen of its own (side key, shortcuts). */
object ToggleFeedback {

    fun give(context: Context, outcome: AuraCommands.Outcome?) {
        val overlayVisible = Settings.canDrawOverlays(context) && AuraStore.get(context).current().showAura
        when (outcome) {
            is AuraCommands.Outcome.Failed -> Toast.makeText(context, outcome.message, Toast.LENGTH_SHORT).show()
            is AuraCommands.Outcome.Ok -> {
                if (!overlayVisible) Toast.makeText(context, outcome.message, Toast.LENGTH_SHORT).show()
                // The overlay is hidden on the lock screen, so confirm with a tap you can feel.
                outcome.tagOn?.let { vibrate(context, on = it) }
            }
            null -> Unit
        }
    }

    /** One click when the tag turned on, a double click when it turned off. */
    private fun vibrate(context: Context, on: Boolean) {
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        if (!vibrator.hasVibrator()) return
        vibrator.vibrate(
            VibrationEffect.createPredefined(
                if (on) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_DOUBLE_CLICK,
            ),
        )
    }
}
