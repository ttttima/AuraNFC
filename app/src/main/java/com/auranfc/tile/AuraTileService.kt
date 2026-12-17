package com.auranfc.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.auranfc.MainActivity
import com.auranfc.R
import com.auranfc.core.AuraController
import com.auranfc.core.AuraStore
import com.auranfc.core.NfcStatus

/**
 * Quick Settings tile: one tap toggles the tag, also from the lock screen. Long-press opens the
 * app (the QS_TILE_PREFERENCES filter on MainActivity). While visible, the subtitle counts down.
 */
class AuraTileService : TileService() {

    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onTileAdded() {
        super.onTileAdded()
        AuraStore.get(this).setTileAdded(true)
    }

    override fun onTileRemoved() {
        AuraStore.get(this).setTileAdded(false)
        super.onTileRemoved()
    }

    override fun onStartListening() {
        super.onStartListening()
        AuraController.reconcile(this)
        handler.removeCallbacks(tick)
        tick.run()
    }

    override fun onStopListening() {
        handler.removeCallbacks(tick)
        super.onStopListening()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val state = AuraStore.get(this).current()
        val live = state.isLive()
        when (NfcStatus.of(this)) {
            NfcStatus.UNAVAILABLE -> return
            NfcStatus.DISABLED -> if (!live) {
                openAndCollapse(Intent(Settings.ACTION_NFC_SETTINGS))
                return
            }
            NfcStatus.READY -> Unit
        }
        if (!live && state.url.isEmpty()) {
            openAndCollapse(Intent(this, MainActivity::class.java))
            return
        }
        // No unlockAndRun: emulation is allowed from the lock screen.
        AuraController.toggle(this)
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val state = AuraStore.get(this).current()
        val live = state.isLive()
        val nfc = NfcStatus.of(this)

        val newState = when {
            nfc == NfcStatus.UNAVAILABLE -> Tile.STATE_UNAVAILABLE
            live -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        val subtitle = when {
            nfc == NfcStatus.UNAVAILABLE -> getString(R.string.tile_unsupported)
            live -> timeLeft(state.expiresAt)
            nfc == NfcStatus.DISABLED -> getString(R.string.tile_nfc_off)
            else -> getString(R.string.tile_off)
        }
        val label = getString(R.string.tile_label)

        // Only talk to the system when something actually changed.
        if (tile.state == newState && tile.subtitle == subtitle && tile.label == label) return
        tile.state = newState
        tile.label = label
        tile.subtitle = subtitle
        tile.updateTile()
    }

    private fun timeLeft(expiresAt: Long): String {
        if (expiresAt == 0L) return "∞"
        val s = ((expiresAt - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0)
        return if (s >= 60) "%d:%02d".format(s / 60, s % 60) else "${s}s"
    }

    // The Intent overload is only used below API 34, where the PendingIntent one doesn't exist.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openAndCollapse(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        /** Shows the system "Add to Quick panel?" dialog (Android 13+). */
        fun requestAdd(context: Context) {
            if (Build.VERSION.SDK_INT < 33) return
            context.getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(context, AuraTileService::class.java),
                context.getString(R.string.tile_label),
                Icon.createWithResource(context, R.drawable.ic_aura),
                context.mainExecutor,
            ) { }
        }
    }
}
