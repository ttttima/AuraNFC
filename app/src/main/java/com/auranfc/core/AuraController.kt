package com.auranfc.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.quicksettings.TileService
import com.auranfc.api.AuraIntentReceiver
import com.auranfc.api.AuraApi
import com.auranfc.nfc.UrlNormalizer
import com.auranfc.overlay.AuraOverlay
import com.auranfc.tile.AuraTileService

/** Outcome of an activation request, surfaced to the UI and to intent callers. */
sealed interface ActivationResult {
    data object Activated : ActivationResult
    data object NoUrl : ActivationResult
    data object NfcUnavailable : ActivationResult
    data object NfcDisabled : ActivationResult
}

/**
 * Single entry point for turning emulation on and off. Every surface (UI, Quick Settings tile,
 * intents, shortcuts) goes through here so state, aura, notification and tile stay in sync.
 *
 * Emulation needs no foreground service: the HCE service is bound by the system NFC stack on
 * demand and checks [AuraState.isLive] against the persisted expiry on every tap. Timers here
 * only tidy up the UI surfaces.
 */
object AuraController {

    private val main = Handler(Looper.getMainLooper())
    private val expiryRunnable = Runnable { pendingContext?.let { expire(it) } }
    private var pendingContext: Context? = null

    fun activate(context: Context, durationSeconds: Int? = null): ActivationResult {
        val app = context.applicationContext
        val store = AuraStore.get(app)
        val state = store.current()
        if (state.url.isEmpty()) return ActivationResult.NoUrl
        when (NfcStatus.of(app)) {
            NfcStatus.UNAVAILABLE -> return ActivationResult.NfcUnavailable
            NfcStatus.DISABLED -> return ActivationResult.NfcDisabled
            NfcStatus.READY -> Unit
        }
        val seconds = durationSeconds ?: state.duration.seconds
        val expiresAt = if (seconds > 0) System.currentTimeMillis() + seconds * 1000L else 0L
        store.setActive(true, expiresAt)
        scheduleExpiry(app, seconds)
        AuraNotifications.showActive(app, store.current())
        AuraOverlay.showActivated(app, store.current())
        refreshTile(app)
        app.sendBroadcast(AuraApi.stateChanged(true))
        return ActivationResult.Activated
    }

    fun deactivate(context: Context) {
        val app = context.applicationContext
        val store = AuraStore.get(app)
        val wasActive = store.current().active
        store.setActive(false, 0L)
        cancelExpiry(app)
        AuraNotifications.cancelActive(app)
        if (wasActive) AuraOverlay.showDeactivated(app) else AuraOverlay.dismiss()
        refreshTile(app)
        if (wasActive) app.sendBroadcast(AuraApi.stateChanged(false))
    }

    fun toggle(context: Context, durationSeconds: Int? = null): ActivationResult? =
        if (AuraStore.get(context).current().isLive()) {
            deactivate(context); null
        } else {
            activate(context, durationSeconds)
        }

    /** Validates and stores [input]. Returns the normalized URL, or null if invalid. */
    fun setUrl(context: Context, input: String): String? {
        val url = UrlNormalizer.normalize(input) ?: return null
        val store = AuraStore.get(context)
        store.setUrl(url)
        if (store.current().isLive()) AuraNotifications.showActive(context.applicationContext, store.current())
        return url
    }

    /** Called from the HCE service (binder thread) after a reader fetched the whole message. */
    fun onTagRead(context: Context, url: String) {
        val app = context.applicationContext
        AuraStore.get(app).markRead(System.currentTimeMillis())
        main.post { AuraOverlay.showRead(app, url) }
    }

    /** Enables or disables the separate "Aura Toggle" launcher entry used for the side key. */
    fun setSideKeyLauncher(context: Context, enabled: Boolean) {
        AuraStore.get(context).setSideKeyLauncher(enabled)
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, AuraApi.TOGGLE_LAUNCHER_ALIAS),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }

    /** Clears stale "active" state left behind by an expiry that happened while we were dead. */
    fun reconcile(context: Context) {
        val store = AuraStore.get(context)
        val s = store.current()
        if (s.active && !s.isLive()) expire(context.applicationContext)
    }

    internal fun expire(context: Context) {
        val store = AuraStore.get(context)
        val s = store.current()
        if (!s.active) return
        if (s.expiresAt != 0L && System.currentTimeMillis() + 250 < s.expiresAt) {
            // Woken early (e.g. a re-activation extended the time); re-arm instead.
            scheduleExpiry(context, ((s.expiresAt - System.currentTimeMillis()) / 1000).toInt() + 1)
            return
        }
        deactivate(context)
    }

    private fun scheduleExpiry(context: Context, seconds: Int) {
        cancelExpiry(context)
        if (seconds <= 0) return
        pendingContext = context
        main.postDelayed(expiryRunnable, seconds * 1000L)
        // Backup for when the process is frozen or killed: an inexact alarm that tidies the
        // notification and tile. Emulation itself already stops exactly on time.
        val am = context.getSystemService(AlarmManager::class.java)
        am.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + seconds * 1000L,
            expiryIntent(context),
        )
    }

    private fun cancelExpiry(context: Context) {
        main.removeCallbacks(expiryRunnable)
        context.getSystemService(AlarmManager::class.java).cancel(expiryIntent(context))
    }

    private fun expiryIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        1,
        Intent(context, AuraIntentReceiver::class.java).setAction(AuraApi.ACTION_INTERNAL_EXPIRE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun refreshTile(context: Context) {
        TileService.requestListeningState(context, ComponentName(context, AuraTileService::class.java))
    }
}
