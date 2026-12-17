package com.auranfc.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auranfc.BuildConfig
import com.auranfc.api.AuraApi
import com.auranfc.core.AuraController
import com.auranfc.core.AuraDuration
import com.auranfc.core.AuraNotifications
import com.auranfc.core.AuraState
import com.auranfc.core.AuraStore
import com.auranfc.core.NfcStatus
import com.auranfc.ui.theme.Aura

@Composable
fun SettingsScreen(state: AuraState, resumeTick: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { AuraStore.get(context) }
    val overlayGranted = remember(resumeTick) { Settings.canDrawOverlays(context) }
    val notifGranted = remember(resumeTick) { AuraNotifications.canPost(context) }
    val nfc = remember(resumeTick) { NfcStatus.of(context) }
    val assistantHeld = remember(resumeTick) {
        context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = Aura.TextSecondary)
            }
            Text("Settings", style = MaterialTheme.typography.titleLarge, color = Aura.TextPrimary)
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Section("Activation") {
                Text(
                    "Duration",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Aura.TextPrimary,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                )
                DurationPicker(selected = state.duration, onSelect = store::setDuration)
                Spacer(Modifier.height(14.dp))
            }

            Section("Aura") {
                SwitchRow("Floating aura", "Glow at the top of the screen on activation and taps", state.showAura, store::setShowAura)
                Divider()
                SwitchRow("Keep visible while active", "Stay on screen until the tag turns off", state.keepAuraVisible, store::setKeepAuraVisible)
                Divider()
                LinkRow(
                    "Display over other apps",
                    if (overlayGranted) "Allowed" else "Required for the aura outside AuraNFC",
                    status = if (overlayGranted) Status.OK else Status.NEEDED,
                ) {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }

            Section("System") {
                LinkRow(
                    "NFC",
                    when (nfc) {
                        NfcStatus.READY -> "On"
                        NfcStatus.DISABLED -> "Off: AuraNFC needs it on"
                        NfcStatus.UNAVAILABLE -> "Card emulation not supported"
                    },
                    status = if (nfc == NfcStatus.READY) Status.OK else Status.NEEDED,
                ) {
                    context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                Divider()
                LinkRow(
                    "Notifications",
                    if (notifGranted) "Countdown and Stop button while active" else "Off",
                    status = if (notifGranted) Status.OK else Status.OPTIONAL,
                ) {
                    if (Build.VERSION.SDK_INT >= 33 && !notifGranted) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }
            }

            Section("Side key") {
                LinkRow(
                    "Press and hold side key",
                    if (assistantHeld) {
                        "Ready: AuraNFC is your digital assistant. Now set Side key › Press and hold › Digital assistant."
                    } else {
                        "Tap, then choose AuraNFC as the Digital assistant app"
                    },
                    status = if (assistantHeld) Status.OK else Status.OPTIONAL,
                ) {
                    openDefaultAssistantSettings(context)
                }
                Divider()
                LinkRow(
                    "Side key settings",
                    "Advanced features › Side key › Press and hold › Digital assistant",
                    status = Status.OPTIONAL,
                ) {
                    openSideKeySettings(context)
                }
                Divider()
                SwitchRow(
                    "Aura Toggle shortcut",
                    "Adds an \"Aura Toggle\" app that switches the tag on or off instantly",
                    state.sideKeyLauncher,
                ) { AuraController.setSideKeyLauncher(context, it) }
                Note(
                    "Press and hold: with AuraNFC as the digital assistant, holding the side key toggles " +
                        "the tag (this replaces Gemini/Bixby on that gesture). Holding the side key + " +
                        "volume down still opens the power menu.\n" +
                        "Double press: turn on Aura Toggle above, then Side key › Double press › Open app › Aura Toggle.",
                )
            }

            Section("Automation") {
                SwitchRow(
                    "Allow other apps",
                    "Tasker, MacroDroid and others can control AuraNFC via intents",
                    state.externalControl,
                    store::setExternalControl,
                )
                Divider()
                ApiReference()
            }

            Spacer(Modifier.height(24.dp))
            Text(
                "AuraNFC ${BuildConfig.VERSION_NAME} · NFC Forum Type 4 tag via Host Card Emulation",
                style = MaterialTheme.typography.bodySmall,
                color = Aura.TextTertiary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
        }
    }
}

/** Opens the screen where the default digital assistant app is chosen. */
private fun openDefaultAssistantSettings(context: Context) {
    val candidates = listOf(
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    startFirst(context, candidates)
    Toast.makeText(context, "Choose Digital assistant app › AuraNFC", Toast.LENGTH_LONG).show()
}

/** Opens One UI's side key settings when available, else Advanced features or Settings. */
private fun openSideKeySettings(context: Context) {
    val candidates = listOf(
        Intent().setClassName("com.android.settings", "com.android.settings.Settings\$FunctionKeySettingsActivity"),
        Intent("com.samsung.settings.FUNCTION_KEY_SETTING"),
        Intent().setClassName("com.android.settings", "com.android.settings.Settings\$AdvancedFeaturesActivity"),
        Intent(Settings.ACTION_SETTINGS),
    )
    startFirst(context, candidates)
    Toast.makeText(context, "Side key › Press and hold › Digital assistant", Toast.LENGTH_LONG).show()
}

private fun startFirst(context: Context, intents: List<Intent>) {
    for (intent in intents) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(26.dp))
    Text(
        title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = Aura.TextTertiary,
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Aura.Surface),
        content = content,
    )
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().padding(start = 18.dp).height(0.5.dp).background(Aura.Hairline))
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Aura.TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Aura.TextSecondary)
        }
        Spacer(Modifier.width(16.dp))
        AuraSwitch(checked)
    }
}

/** A quiet, glowing switch in place of the stock Material one. */
@Composable
private fun AuraSwitch(checked: Boolean) {
    val track by animateColorAsState(if (checked) Aura.Cyan.copy(alpha = 0.22f) else Aura.SurfaceHigh, tween(250), label = "track")
    val thumb by animateColorAsState(if (checked) Aura.Cyan else Aura.TextTertiary, tween(250), label = "thumb")
    val x by animateDpAsState(if (checked) 20.dp else 0.dp, spring(0.7f, 700f), label = "x")
    Box(
        Modifier
            .size(width = 46.dp, height = 26.dp)
            .clip(CircleShape)
            .background(track)
            .border(0.5.dp, if (checked) Aura.Cyan.copy(alpha = 0.5f) else Aura.Hairline, CircleShape)
            .padding(3.dp),
    ) {
        Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.size(20.dp).clip(CircleShape).background(thumb))
    }
}

private enum class Status { OK, NEEDED, OPTIONAL }

@Composable
private fun LinkRow(title: String, subtitle: String, status: Status, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Aura.TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Aura.TextSecondary)
        }
        val dot = when (status) {
            Status.OK -> Aura.Cyan
            Status.NEEDED -> Aura.Danger
            Status.OPTIONAL -> Aura.TextTertiary
        }
        Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
    }
}

@Composable
private fun DurationPicker(selected: AuraDuration, onSelect: (AuraDuration) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Aura.Black)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AuraDuration.entries.forEach { d ->
            val isSel = d == selected
            val bg by animateColorAsState(if (isSel) Aura.SurfaceHigh else Color.Transparent, tween(220), label = "bg")
            val fg by animateColorAsState(if (isSel) Aura.Cyan else Aura.TextSecondary, tween(220), label = "fg")
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
                    .selectable(selected = isSel, role = Role.RadioButton) { onSelect(d) },
                contentAlignment = Alignment.Center,
            ) {
                Text(d.label, style = MaterialTheme.typography.labelLarge, color = fg)
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = Aura.TextSecondary,
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
    )
}

@Composable
private fun ApiReference() {
    val context = LocalContext.current
    val pkg = context.packageName
    val lines = listOf(
        AuraApi.ACTION_ACTIVATE to "extras: url (optional), duration seconds (optional, 0 = ∞)",
        AuraApi.ACTION_DEACTIVATE to "",
        AuraApi.ACTION_TOGGLE to "extras: duration (optional)",
        AuraApi.ACTION_SET_URL to "extras: url",
    )
    Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
        Text("Broadcast intents · package $pkg", style = MaterialTheme.typography.bodySmall, color = Aura.TextSecondary)
        Spacer(Modifier.height(10.dp))
        lines.forEach { (action, extras) ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm.setPrimaryClip(ClipData.newPlainText("AuraNFC action", action))
                        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }
                    .padding(vertical = 6.dp),
            ) {
                Text(action, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Aura.Ice)
                if (extras.isNotEmpty()) {
                    Text(extras, style = MaterialTheme.typography.bodySmall, color = Aura.TextTertiary)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Tap an action to copy it.", style = MaterialTheme.typography.bodySmall, color = Aura.TextTertiary)
    }
}
