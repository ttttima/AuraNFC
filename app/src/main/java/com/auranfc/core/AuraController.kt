package com.auranfc.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.quicksettings.TileService
import android.util.Log
import com.auranfc.api.AuraInternalReceiver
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

    /** [notify] is false for hold-to-share: a Stop notification makes no sense while a finger is the switch. */
    fun activate(context: Context, durationSeconds: Int? = null, notify: Boolean = true): ActivationResult {
        val app = context.applicationContext
        val store = AuraStore.get(app)
        val state = store.current()
        if (state.url.isEmpty()) return ActivationResult.NoUrl
        when (NfcStatus.of(app)) {
            NfcStatus.UNAVAILABLE -> return ActivationResult.NfcUnavailable
            NfcStatus.DISABLED -> return ActivationResult.NfcDisabled
            NfcStatus.READY -> Unit
        }
        val seconds = durationSeconds ?: state.durationSeconds
        val now = System.currentTimeMillis()
        val expiresAt = if (seconds > 0) now + seconds * 1000L else 0L
        store.setActive(true, expiresAt, activatedAt = now)
        Log.i("AuraNFC", "Tag ON url=${state.url} for ${if (seconds > 0) "${seconds}s" else "no time limit"}")
        scheduleExpiry(app, seconds)
        if (notify) AuraNotifications.showActive(app, store.current()) else AuraNotifications.cancelActive(app)
        AuraOverlay.showActivated(app, store.current())
        refreshTile(app)
        app.sendBroadcast(AuraApi.stateChanged(true))
        return ActivationResult.Activated
    }

    /** True while the tag was turned on (or kept on) by holding a key or the in-app button. */
    @Volatile private var heldByHand = false

    /** The state from before the hold, if the tag was already on (from Start, the tile ...). */
    private var beforeHold: AuraState? = null

    /**
     * Hold-to-share press: tag on with no time limit until [endHold], whatever the slider says and
     * whether or not it was already on. Nothing but [endHold] may turn it off meanwhile.
     */
    fun startHold(context: Context): ActivationResult {
        if (heldByHand) return ActivationResult.Activated // already held; keep what the first hold saved
        val app = context.applicationContext
        val before = AuraStore.get(app).current().takeIf { it.isLive() }
        // A tag that was already on keeps its notification; a plain hold doesn't need one.
        val result = activate(app, durationSeconds = 0, notify = before != null)
        if (result == ActivationResult.Activated) {
            beforeHold = before
            heldByHand = true
        }
        return result
    }

    /**
     * Hold-to-share release (or cancel, or the app leaving the screen). Puts the tag back the way
     * it was before the hold: off if the hold turned it on, otherwise on as it was.
     */
    fun endHold(context: Context) {
        if (!heldByHand) return
        heldByHand = false
        val app = context.applicationContext
        val before = beforeHold
        beforeHold = null
        val now = System.currentTimeMillis()
        when (holdRestore(before != null, before?.expiresAt ?: 0L, now)) {
            HoldRestore.TURN_OFF -> deactivate(app)
            HoldRestore.KEEP_UNLIMITED -> Unit
            HoldRestore.RESTORE_TIMER -> {
                val b = before!!
                val store = AuraStore.get(app)
                store.setActive(true, b.expiresAt, b.activatedAt)
                scheduleExpiry(app, ((b.expiresAt - now + 999) / 1000).toInt())
                AuraNotifications.showActive(app, store.current())
            }
        }
    }

    fun deactivate(context: Context) {
        // Turning the tag off by any route ends a hold, so a later release can't turn it back on.
        heldByHand = false
        beforeHold = null
        val app = context.applicationContext
        val store = AuraStore.get(app)
        val wasActive = store.current().active
        store.setActive(false, 0L)
        Log.i("AuraNFC", "Tag OFF (url=${store.current().url}, wasActive=$wasActive)")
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
        if (store.current().isLive() && !heldByHand) AuraNotifications.showActive(context.applicationContext, store.current())
        return url
    }

    /** Called from the HCE service (binder thread) after a reader fetched the whole message. */
    fun onTagRead(context: Context, url: String) {
        val app = context.applicationContext
        AuraStore.get(app).markRead(System.currentTimeMillis())
        main.post { AuraOverlay.showRead(app) }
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
        Intent(context, AuraInternalReceiver::class.java).setAction(AuraApi.ACTION_INTERNAL_EXPIRE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun refreshTile(context: Context) {
        TileService.requestListeningState(context, ComponentName(context, AuraTileService::class.java))
    }
}

/** What to do with the tag when a hold ends. */
enum class HoldRestore { TURN_OFF, KEEP_UNLIMITED, RESTORE_TIMER }

/**
 * [wasOn]: the tag was already on when the hold began, with [previousExpiresAt] (0 = no limit).
 * A timer that ran out during the hold means the tag is off now.
 */
fun holdRestore(wasOn: Boolean, previousExpiresAt: Long, now: Long): HoldRestore = when {
    !wasOn -> HoldRestore.TURN_OFF
    previousExpiresAt == 0L -> HoldRestore.KEEP_UNLIMITED
    now < previousExpiresAt -> HoldRestore.RESTORE_TIMER
    else -> HoldRestore.TURN_OFF
}
