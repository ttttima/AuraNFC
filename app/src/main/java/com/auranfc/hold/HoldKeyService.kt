package com.auranfc.hold

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.auranfc.core.ActivationResult
import com.auranfc.core.AuraController
import com.auranfc.core.AuraStore

/**
 * Hold volume down to share: while "Hold to share" is on, holding volume-down for [HOLD_MS] turns
 * the tag on and releasing it turns it off. A short press still lowers the volume.
 *
 * The side (power) key can't do this: apps never see it being released. This service only filters
 * key events; it reads no window content and performs no gestures.
 */
class HoldKeyService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())

    /** A volume-down press this service took over (consumed). */
    private var pressed = false
    /** The press lasted [HOLD_MS], so releasing it must not lower the volume. */
    private var longPress = false
    /** The long press turned the tag on. */
    private var holding = false

    private val onLongPress = Runnable {
        if (!pressed) return@Runnable
        longPress = true
        if (AuraController.startHold(this) == ActivationResult.Activated) {
            holding = true
            tick()
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> when {
                pressed -> true // key repeat while held
                event.repeatCount > 0 -> false // a press that started before we were interested
                !AuraStore.get(this).current().holdToShare -> false
                else -> {
                    pressed = true
                    longPress = false
                    handler.postDelayed(onLongPress, HOLD_MS)
                    true
                }
            }
            KeyEvent.ACTION_UP -> {
                if (!pressed) return false
                handler.removeCallbacks(onLongPress)
                pressed = false
                when {
                    holding -> release()
                    // Short press: we swallowed the key, so do what it would have done.
                    !longPress && !event.isCanceled -> lowerVolume()
                }
                longPress = false
                true
            }
            else -> false
        }
    }

    /** Tag off, if this service's hold turned it on. */
    private fun release() {
        if (!holding) return
        holding = false
        AuraController.endHold(this)
        tick()
    }

    private fun lowerVolume() {
        getSystemService(AudioManager::class.java)?.adjustSuggestedStreamVolume(
            AudioManager.ADJUST_LOWER,
            AudioManager.USE_DEFAULT_STREAM_TYPE,
            AudioManager.FLAG_SHOW_UI,
        )
    }

    private fun tick() {
        val vibrator = getSystemService(Vibrator::class.java) ?: return
        if (vibrator.hasVibrator()) vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
    }

    private fun reset() {
        handler.removeCallbacks(onLongPress)
        pressed = false
        longPress = false
        release()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = reset()

    override fun onUnbind(intent: Intent?): Boolean {
        reset()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        reset()
        super.onDestroy()
    }

    companion object {
        const val HOLD_MS = 400L

        /** True if the user turned this service on in Accessibility settings. */
        fun isEnabled(context: Context): Boolean {
            val me = ComponentName(context, HoldKeyService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
