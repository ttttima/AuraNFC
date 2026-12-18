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
import com.auranfc.update.UpdateChecker
import com.auranfc.ui.theme.AuraTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            AuraTheme { AuraRoot() }
        }
    }

    // onStart, not onResume: a system dialog over the app (permission, installer) isn't a new "app open".
    override fun onStart() {
        super.onStart()
        UpdateChecker.onForeground(this)
    }

    override fun onResume() {
        super.onResume()
        AuraController.reconcile(this)
        ForegroundNfc.onResume(this)
    }

    override fun onPause() {
        // A tag that is on only because a finger is holding the button must never outlive the screen.
        AuraController.endHold(this)
        ForegroundNfc.onPause(this)
        super.onPause()
    }
}
