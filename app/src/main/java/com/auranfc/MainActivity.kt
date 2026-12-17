package com.auranfc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.graphics.Color
import com.auranfc.core.AuraController
import com.auranfc.nfc.ForegroundNfc
import com.auranfc.ui.AuraRoot
import com.auranfc.ui.theme.AuraTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val openSettings = intent?.action == ACTION_OPEN_SETTINGS ||
            intent?.action == "android.service.quicksettings.action.QS_TILE_PREFERENCES"
        setContent {
            AuraTheme { AuraRoot(startInSettings = openSettings) }
        }
    }

    override fun onResume() {
        super.onResume()
        AuraController.reconcile(this)
        ForegroundNfc.onResume(this)
    }

    override fun onPause() {
        ForegroundNfc.onPause(this)
        super.onPause()
    }

    companion object {
        const val ACTION_OPEN_SETTINGS = "com.auranfc.internal.OPEN_SETTINGS"
    }
}
