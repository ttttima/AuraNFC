package com.auranfc.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.auranfc.core.AuraState
import com.auranfc.core.AuraStore

/** What the floating aura is announcing. */
sealed interface AuraPulse {
    /** Emulation started. [expiresAt] is 0 for indefinite. */
    data class On(val expiresAt: Long) : AuraPulse
    /** A reader just fetched the URL. */
    data class Read(val host: String) : AuraPulse
    data object Off : AuraPulse
}

/**
 * The floating top-center aura shown over other apps (requires "Display over other apps").
 *
 * A non-focusable, non-touchable TYPE_APPLICATION_OVERLAY window hosting a ComposeView. The
 * window is added on demand and removed once its fade-out finishes, so nothing lingers.
 * Adding it is also what lets background callers (tile, Tasker) surface UI without a service.
 */
object AuraOverlay {

    private val main = Handler(Looper.getMainLooper())
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private val pulse = mutableStateOf<AuraPulse>(AuraPulse.Off)
    private val shown = MutableTransitionState(false)
    private val token = Any()
    private var afterHide: (() -> Unit)? = null

    /** Polls until the fade-out transition settles, then removes the window. */
    private fun scheduleRemoveCheck() {
        main.postAtTime({
            if (shown.isIdle && !shown.currentState) removeWindow() else scheduleRemoveCheck()
        }, token, SystemClock.uptimeMillis() + 120)
    }

    fun canShow(context: Context): Boolean =
        Settings.canDrawOverlays(context) && AuraStore.get(context).current().showAura

    fun showActivated(context: Context, state: AuraState) =
        show(context, AuraPulse.On(state.expiresAt), if (state.keepAuraVisible) null else 2800L)

    fun showRead(context: Context, url: String) {
        val state = AuraStore.get(context).current()
        val host = url.substringAfter("://").substringBefore('/').removePrefix("www.")
        show(context, AuraPulse.Read(host), 2400L) {
            if (state.keepAuraVisible && AuraStore.get(context).current().isLive()) {
                show(context, AuraPulse.On(AuraStore.get(context).current().expiresAt), null)
            }
        }
    }

    fun showDeactivated(context: Context) = show(context, AuraPulse.Off, 1500L)

    fun dismiss() {
        main.post {
            main.removeCallbacksAndMessages(token)
            afterHide = null
            hide()
        }
    }

    /** Shows [p]; hides after [autoHideMs], or stays up while active when null. */
    private fun show(context: Context, p: AuraPulse, autoHideMs: Long?, then: (() -> Unit)? = null) {
        main.post {
            val app = context.applicationContext
            if (!canShow(app)) return@post
            ensureWindow(app) ?: return@post
            main.removeCallbacksAndMessages(token)
            afterHide = null
            pulse.value = p
            shown.targetState = true
            if (autoHideMs != null) {
                main.postAtTime({
                    afterHide = then
                    hide()
                }, token, SystemClock.uptimeMillis() + autoHideMs)
            }
        }
    }

    private fun hide() {
        if (view == null) return
        shown.targetState = false
        scheduleRemoveCheck()
    }

    private fun ensureWindow(context: Context): ComposeView? {
        view?.let { return it }
        val wm = context.getSystemService(WindowManager::class.java)
        val o = OverlayOwner().also { it.start() }
        val density = context.resources.displayMetrics.density
        val topInset = statusBarHeight(context)
        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(o)
            setViewTreeSavedStateRegistryOwner(o)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { AuraPill(pulse = pulse.value, visible = shown, topInsetPx = topInset) }
        }
        val params = WindowManager.LayoutParams(
            (AURA_WINDOW_WIDTH_DP * density).toInt(),
            topInset + (AURA_WINDOW_HEIGHT_DP * density).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            title = "AuraNFC aura"
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            // Android 12+ only lets touches pass through untrusted overlays at or below the
            // maximum obscuring opacity; staying under it keeps the status bar tappable.
            alpha = maxPassThroughAlpha(context)
        }
        return try {
            wm.addView(composeView, params)
            view = composeView
            owner = o
            composeView
        } catch (e: RuntimeException) {
            o.stop()
            null
        }
    }

    private fun removeWindow() {
        val v = view ?: return
        try {
            v.context.getSystemService(WindowManager::class.java).removeViewImmediate(v)
        } catch (_: RuntimeException) {
        }
        owner?.stop()
        view = null
        owner = null
        afterHide?.let { cb -> afterHide = null; cb() }
    }

    private fun maxPassThroughAlpha(context: Context): Float =
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch.coerceAtMost(0.8f)
        } else {
            1f
        }

    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun statusBarHeight(context: Context): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) context.resources.getDimensionPixelSize(id) else (32 * context.resources.displayMetrics.density).toInt()
    }

    const val AURA_WINDOW_WIDTH_DP = 320
    const val AURA_WINDOW_HEIGHT_DP = 96

    /** Minimal lifecycle + saved-state owner so Compose can run outside an Activity. */
    private class OverlayOwner : SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val savedState = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry get() = savedState.savedStateRegistry

        fun start() {
            savedState.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun stop() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }
}
