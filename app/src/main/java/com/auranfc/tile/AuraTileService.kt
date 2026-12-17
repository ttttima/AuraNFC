package com.auranfc.tile

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.auranfc.R
import com.auranfc.core.ActivationResult
import com.auranfc.core.AuraController
import com.auranfc.core.AuraStore

/** Quick Settings tile: one tap toggles the tag. Long-press opens AuraNFC settings. */
class AuraTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        AuraController.reconcile(this)
        render()
    }

    override fun onClick() {
        super.onClick()
        when (AuraController.toggle(this)) {
            ActivationResult.NoUrl -> toast(R.string.error_no_url)
            ActivationResult.NfcDisabled -> toast(R.string.error_nfc_off)
            ActivationResult.NfcUnavailable -> toast(R.string.error_no_hce)
            ActivationResult.Activated, null -> Unit
        }
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val state = AuraStore.get(this).current()
        val live = state.isLive()
        tile.state = if (live) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        tile.subtitle = when {
            !live -> getString(R.string.tile_off)
            state.expiresAt == 0L -> getString(R.string.tile_on)
            else -> getString(R.string.tile_until, android.text.format.DateFormat.getTimeFormat(this).format(state.expiresAt))
        }
        tile.updateTile()
    }

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()
}
