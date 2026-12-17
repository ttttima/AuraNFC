package com.auranfc.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import com.auranfc.core.AuraState
import com.auranfc.core.AuraStore

/**
 * The edge glow shown over other apps (requires "Display over other apps").
 *
 * A non-focusable, non-touchable TYPE_APPLICATION_OVERLAY window hosting an [AuraGlowView]. The
 * window is added on demand and removed once the glow has faded out, so nothing lingers.
 * Adding it is also what lets background callers (tile, Tasker) surface UI without a service.
 */
object AuraOverlay {

    /** Number of pulses before fading out when "Pulse while active" is off. */
    private const val FINITE_PULSES = 3

    private val main = Handler(Looper.getMainLooper())
    private var view: AuraGlowView? = null

    fun canShow(context: Context): Boolean =
        Settings.canDrawOverlays(context) && AuraStore.get(context).current().showAura

    fun showActivated(context: Context, state: AuraState) =
        show(context, pulses(state.keepAuraVisible))

    /** A reader just fetched the URL: spread the wave again, then keep pulsing. */
    fun showRead(context: Context) =
        show(context, pulses(AuraStore.get(context).current().keepAuraVisible))

    fun showDeactivated(context: Context) = dismiss()

    /** Shrinks the glow back to the center, fades it out and removes the window. */
    fun dismiss() {
        main.post { view?.stop { removeWindow() } }
    }

    /** 0 means pulse until stopped. */
    private fun pulses(pulseWhileActive: Boolean) = if (pulseWhileActive) 0 else FINITE_PULSES

    private fun show(context: Context, pulses: Int) {
        main.post {
            val app = context.applicationContext
            if (!canShow(app)) return@post
            val v = ensureWindow(app) ?: return@post
            v.play(pulses) { removeWindow() }
        }
    }

    private fun ensureWindow(context: Context): AuraGlowView? {
        view?.let { return it }
        val wm = context.getSystemService(WindowManager::class.java)
        val density = context.resources.displayMetrics.density
        val glow = AuraGlowView(context)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            (AuraGlowView.WINDOW_HEIGHT_DP * density).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP
            x = 0
            y = 0
            title = "AuraNFC glow"
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            // Android 12+ only lets touches pass through untrusted overlays at or below the
            // maximum obscuring opacity; staying under it keeps the screen below tappable.
            alpha = maxPassThroughAlpha(context)
        }
        return try {
            wm.addView(glow, params)
            view = glow
            glow
        } catch (e: RuntimeException) {
            null
        }
    }

    private fun removeWindow() {
        val v = view ?: return
        try {
            v.context.getSystemService(WindowManager::class.java).removeViewImmediate(v)
        } catch (_: RuntimeException) {
        }
        view = null
    }

    private fun maxPassThroughAlpha(context: Context): Float =
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch.coerceAtMost(0.8f)
        } else {
            1f
        }
}
