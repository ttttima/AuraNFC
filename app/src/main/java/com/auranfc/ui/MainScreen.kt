package com.auranfc.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auranfc.core.ActivationResult
import com.auranfc.core.AuraController
import com.auranfc.core.AuraNotifications
import com.auranfc.core.AuraState
import com.auranfc.core.AuraStore
import com.auranfc.core.NfcStatus
import com.auranfc.nfc.UrlNormalizer
import com.auranfc.ui.theme.Aura
import kotlinx.coroutines.delay

@Composable
fun MainScreen(state: AuraState, resumeTick: Int, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val focus = LocalFocusManager.current

    var input by rememberSaveable { mutableStateOf(state.url.removePrefix("https://")) }
    var focused by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val nfc = remember(resumeTick) { NfcStatus.of(context) }
    val live = state.isLive()

    // Keep the field in sync when the URL changes elsewhere (Tasker, another screen).
    LaunchedEffect(state.url) {
        if (!focused && UrlNormalizer.normalize(input) != state.url) input = state.url.removePrefix("https://")
    }
    LaunchedEffect(message) {
        if (message != null) { delay(3200); message = null }
    }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun commitUrl(): Boolean {
        if (input.isBlank()) { message = "Enter a URL"; return false }
        val saved = AuraController.setUrl(context, input)
        if (saved == null) { message = "That doesn't look like a valid URL"; return false }
        return true
    }

    fun toggle() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (live) {
            AuraController.deactivate(context)
            return
        }
        focus.clearFocus()
        if (!commitUrl()) return
        message = when (AuraController.activate(context)) {
            ActivationResult.Activated -> null
            ActivationResult.NoUrl -> "Enter a URL"
            ActivationResult.NfcDisabled -> "Turn on NFC to activate"
            ActivationResult.NfcUnavailable -> "This phone can't emulate NFC tags"
        }
        if (Build.VERSION.SDK_INT >= 33 && !AuraNotifications.canPost(context) &&
            AuraStore.get(context).consumeFirstNotificationPrompt()
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("AURA", style = MaterialTheme.typography.labelMedium, color = Aura.TextSecondary)
            Text(" NFC", style = MaterialTheme.typography.labelMedium, color = Aura.TextTertiary)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = Aura.TextSecondary)
            }
        }

        AnimatedVisibility(
            visible = nfc != NfcStatus.READY,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            NfcBanner(nfc) {
                context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }

        Spacer(Modifier.weight(1f))

        AuraOrb(
            active = live,
            expiresAt = state.expiresAt,
            enabled = nfc == NfcStatus.READY || live,
            onToggle = ::toggle,
        )

        Spacer(Modifier.height(20.dp))
        StatusLine(state = state, live = live, message = message)

        Spacer(Modifier.weight(1f))

        // URL input
        val underline by animateColorAsState(
            when {
                focused -> Aura.Cyan
                live -> Aura.Cyan.copy(alpha = 0.35f)
                else -> Aura.Hairline
            },
            tween(300), label = "underline",
        )
        Text(
            "URL",
            style = MaterialTheme.typography.labelSmall,
            color = if (focused) Aura.Cyan else Aura.TextTertiary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth()) {
            if (input.isEmpty()) {
                Text("example.com", style = MaterialTheme.typography.bodyLarge, color = Aura.TextTertiary)
            }
            BasicTextField(
                value = input,
                onValueChange = { input = it.replace("\n", "") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Aura.TextPrimary),
                cursorBrush = SolidColor(Aura.Cyan),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done,
                    autoCorrectEnabled = false,
                ),
                keyboardActions = KeyboardActions(onDone = {
                    if (commitUrl()) message = "Saved"
                    focus.clearFocus()
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged {
                        if (focused && !it.isFocused && input.isNotBlank()) commitUrl()
                        focused = it.isFocused
                    },
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(underline))
        Spacer(Modifier.height(36.dp))
    }
}

@Composable
private fun StatusLine(state: AuraState, live: Boolean, message: String?) {
    val text = when {
        message != null -> message
        live && state.lastReadAt > 0 && System.currentTimeMillis() - state.lastReadAt < 60_000 ->
            "Sent to a reader just now"
        live -> "Hold another phone to the back of yours"
        state.url.isEmpty() -> "Enter a URL below, then activate"
        else -> state.url.removePrefix("https://")
    }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (message != null) Aura.Ice else Aura.TextSecondary,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().height(40.dp),
    )
}

@Composable
private fun NfcBanner(status: NfcStatus, onOpen: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Aura.Surface)
            .clickable(enabled = status == NfcStatus.DISABLED, onClick = onOpen)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(Aura.Danger))
        Text(
            if (status == NfcStatus.DISABLED) "NFC is off" else "NFC card emulation isn't available",
            style = MaterialTheme.typography.bodyMedium,
            color = Aura.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (status == NfcStatus.DISABLED) {
            Text("Turn on", style = MaterialTheme.typography.labelLarge, color = Aura.Cyan)
        }
    }
}
