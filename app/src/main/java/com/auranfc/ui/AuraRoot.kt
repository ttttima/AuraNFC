package com.auranfc.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auranfc.core.AuraNotifications
import com.auranfc.core.AuraStore
import com.auranfc.core.NfcStatus
import com.auranfc.tile.AuraTileService
import com.auranfc.ui.theme.Aura

/**
 * The whole app: a short permission walk-through (NFC, overlay, notifications), re-checked on
 * every resume, followed by the single main screen.
 */
@Composable
fun AuraRoot() {
    val context = LocalContext.current
    val store = remember(context) { AuraStore.get(context) }
    val state by store.state.collectAsStateWithLifecycle()

    // Bumped on every resume so the checks below re-read system state.
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }

    // "Skip" is remembered for good, so a skipped step never comes back on the next launch.
    val overlaySkipped = state.overlaySkipped
    val notificationsSkipped = state.notificationsSkipped
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // A refused (or permanently blocked) request would otherwise ask forever.
        if (!granted) store.skipNotifications()
    }

    val nfc = remember(resumeTick) { NfcStatus.of(context) }
    val overlayAllowed = remember(resumeTick) { Settings.canDrawOverlays(context) }
    val notificationsAllowed = remember(resumeTick) { AuraNotifications.canPost(context) }

    // Offer the Quick panel tile once, after the permission steps are done.
    val permissionsDone = nfc == NfcStatus.READY &&
        (overlayAllowed || overlaySkipped) &&
        (notificationsAllowed || notificationsSkipped || Build.VERSION.SDK_INT < 33)
    LaunchedEffect(permissionsDone) {
        if (permissionsDone && Build.VERSION.SDK_INT >= 33 && store.consumeTileOffer()) {
            AuraTileService.requestAdd(context)
        }
    }

    Box(Modifier.fillMaxSize().background(Aura.Black)) {
        when {
            nfc == NfcStatus.UNAVAILABLE ->
                PermissionPage("This phone can't emulate NFC tags.", onAllow = null, onSkip = null)

            nfc == NfcStatus.DISABLED -> PermissionPage(
                "Turn on NFC so this phone can act as a tag.",
                onAllow = { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
                onSkip = null,
            )

            !overlayAllowed && !overlaySkipped -> PermissionPage(
                "Allow display over other apps to show the glow.",
                onAllow = {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")),
                    )
                },
                onSkip = { store.skipOverlay() },
                // Sideloaded apps get a greyed-out switch on Android 13+ until restricted
                // settings are allowed in App info.
                hint = if (Build.VERSION.SDK_INT >= 33) {
                    "Greyed out? Open App info › ⋮ › Allow restricted settings, then try again."
                } else null,
                onAppInfo = if (Build.VERSION.SDK_INT >= 33) {
                    {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                        )
                    }
                } else null,
            )

            !notificationsAllowed && !notificationsSkipped && Build.VERSION.SDK_INT >= 33 -> PermissionPage(
                "Allow notifications to get a Stop button while the tag is on.",
                onAllow = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                onSkip = { store.skipNotifications() },
            )

            else -> MainScreen(state = state)
        }
    }
}

/** A black page with one sentence, an "Allow" button and, for optional steps, a small "Skip". */
@Composable
private fun PermissionPage(
    text: String,
    onAllow: (() -> Unit)?,
    onSkip: (() -> Unit)?,
    hint: String? = null,
    onAppInfo: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, color = Color.White, fontSize = 18.sp, textAlign = TextAlign.Center)
        if (onAllow != null) {
            Spacer(Modifier.height(32.dp))
            Button(
                onClick = onAllow,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) { Text("Allow") }
        }
        if (hint != null) {
            Spacer(Modifier.height(16.dp))
            Text(hint, color = Color(0xFF8A8A93), fontSize = 12.sp, textAlign = TextAlign.Center)
        }
        if (onAppInfo != null) {
            TextButton(onClick = onAppInfo) {
                Text("App info", color = Color(0xFF8A8A93), fontSize = 12.sp)
            }
        }
        if (onSkip != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onSkip) {
                Text("Skip", color = Color(0xFF8A8A93), fontSize = 13.sp)
            }
        }
    }
}
