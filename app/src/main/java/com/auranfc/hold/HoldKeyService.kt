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
 * Hold volume down to share: while "Hold to share" is on, holding volume-down for 300 ms turns the
 * tag on (no time limit) and releasing it turns the tag back off. A short press still lowers the
 * volume. The logic lives in [HoldKeyMachine]; this class only connects it to Android.
 *
 * Everything happens right here: this service never starts an activity, so the app in front stays
 * in front. The side (power) key can't do this: apps never see it being released. The service only
 * filters key events; it reads no window content and performs no gestures.
 */
class HoldKeyService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

    private val machine = HoldKeyMachine(
        scheduler = object : HoldScheduler {
            override fun postDelayed(delayMs: Long, action: () -> Unit) {
                cancel()
                val run = Runnable { pending = null; action() }
                pending = run
                handler.postDelayed(run, delayMs)
            }

            override fun cancel() {
                pending?.let(handler::removeCallbacks)
                pending = null
            }
        },
        actions = object : HoldActions {
            override fun holdStart(): Boolean {
                val on = AuraController.startHold(this@HoldKeyService) == ActivationResult.Activated
                if (on) tick()
                return on
            }

            override fun holdEnd() {
                AuraController.endHold(this@HoldKeyService)
                tick()
            }

            override fun shortPress() = lowerVolume()
        },
    )

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        return when (event.action) {
            KeyEvent.ACTION_DOWN ->
                machine.onDown(event.repeatCount, enabled = AuraStore.get(this).current().holdToShare)
            KeyEvent.ACTION_UP -> machine.onUp(cancelled = event.isCanceled)
            else -> false
        }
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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = machine.reset()

    override fun onUnbind(intent: Intent?): Boolean {
        machine.reset()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        machine.reset()
        super.onDestroy()
    }

    companion object {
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
