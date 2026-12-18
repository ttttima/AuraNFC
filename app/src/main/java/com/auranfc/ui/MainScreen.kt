package com.auranfc.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auranfc.core.ActivationResult
import com.auranfc.core.AuraController
import com.auranfc.core.AuraState
import com.auranfc.core.AuraStore
import com.auranfc.core.DURATION_STEPS
import com.auranfc.core.durationLabel
import com.auranfc.hold.HoldKeyService
import com.auranfc.nfc.UrlNormalizer
import com.auranfc.ui.theme.Aura
import com.auranfc.update.UpdateChecker
import com.auranfc.update.UpdateInstaller
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val Grey = Color(0xFF8A8A93)
private val DimGrey = Color(0xFF3A3A3A)

@Composable
fun MainScreen(state: AuraState) {
    val context = LocalContext.current
    val store = remember(context) { AuraStore.get(context) }
    val haptics = LocalHapticFeedback.current
    val focus = LocalFocusManager.current
    val live = state.isLive()

    var input by rememberSaveable { mutableStateOf(state.url.removePrefix("https://")) }
    var focused by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(false) }
    var step by rememberSaveable {
        mutableIntStateOf(DURATION_STEPS.indexOf(state.durationSeconds).coerceAtLeast(0))
    }

    // Keep the field in sync when the link changes elsewhere (Tasker).
    LaunchedEffect(state.url) {
        if (!focused && state.url.isNotEmpty() && UrlNormalizer.normalize(input) != state.url) {
            input = state.url.removePrefix("https://")
        }
    }
    LaunchedEffect(saved) {
        if (saved) { delay(2000); saved = false }
    }

    /** Normalizes and stores the typed link. Returns false (and shows the error) if invalid. */
    fun save(): Boolean {
        val url = AuraController.setUrl(context, input)
        if (url == null) { error = "Invalid link"; saved = false; return false }
        error = null
        input = url.removePrefix("https://")
        return true
    }

    /**
     * Saves what is in the field before turning the tag on, so the tag always shares the link you
     * see. An empty field means no link, even if an older one is still stored.
     */
    fun readyToShare(): Boolean {
        focus.clearFocus()
        if (input.isBlank()) { error = "Add a link first"; return false }
        return save()
    }

    /** Shows why the tag didn't turn on (or clears the message if it did). */
    fun report(result: ActivationResult) {
        error = when (result) {
            ActivationResult.Activated -> null
            ActivationResult.NoUrl -> "Add a link first"
            ActivationResult.NfcDisabled -> "Turn on NFC first"
            ActivationResult.NfcUnavailable -> "This phone can't emulate NFC tags"
        }
    }

    fun toggle() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (live) {
            AuraController.deactivate(context)
            return
        }
        if (!readyToShare()) return
        report(AuraController.activate(context))
    }

    // True only while a finger is holding the button and that press turned the tag on.
    var holding by remember { mutableStateOf(false) }

    /** Hold-to-share: finger down turns the tag on with no time limit. */
    fun holdStart() {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (!readyToShare()) return
        val result = AuraController.startHold(context)
        report(result)
        holding = result == ActivationResult.Activated
    }

    /** Finger lifted or the touch was cancelled: tag off right away. */
    fun holdEnd() {
        AuraController.endHold(context)
        holding = false
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    val update by UpdateChecker.latest.collectAsStateWithLifecycle()
    val updateStatus by UpdateInstaller.status.collectAsStateWithLifecycle()
    val updateDismissed by UpdateChecker.dismissed.collectAsStateWithLifecycle()

    // Re-checked on every resume, e.g. when coming back from Accessibility settings.
    var holdKeyServiceOn by remember { mutableStateOf(HoldKeyService.isEnabled(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { holdKeyServiceOn = HoldKeyService.isEnabled(context) }

    Box(Modifier.fillMaxSize().background(Aura.Black)) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))

        AuraOrb(
            active = live,
            expiresAt = state.expiresAt,
            activatedAt = state.activatedAt,
            onToggle = ::toggle,
            holdMode = state.holdToShare,
            held = holding && live,
            onHoldStart = ::holdStart,
            onHoldEnd = ::holdEnd,
        )

        Spacer(Modifier.height(24.dp))

        // The duration doesn't apply while holding, so the slider slides away.
        AnimatedVisibility(visible = !state.holdToShare) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = step.toFloat(),
                onValueChange = {
                    val i = it.roundToInt().coerceIn(0, DURATION_STEPS.lastIndex)
                    if (i != step) {
                        step = i
                        store.setDurationSeconds(DURATION_STEPS[i])
                    }
                },
                valueRange = 0f..DURATION_STEPS.lastIndex.toFloat(),
                steps = DURATION_STEPS.size - 2,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = DimGrey,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f),
            )
            Text(
                durationLabel(DURATION_STEPS[step]),
                color = Color.White,
                fontSize = 15.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.width(64.dp),
            )
        }
        }

        SmallSwitchRow("Hold to share", state.holdToShare, store::setHoldToShare)

        // Holding volume down needs the accessibility service; say how to turn it on.
        if (!holdKeyServiceOn) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "To share while holding volume down, turn on AuraNFC in Accessibility.",
                    color = Grey,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) { Text("Open", color = Color.White, fontSize = 12.sp) }
            }
            Text(
                "Greyed out? App info › ⋮ › Allow restricted settings.",
                color = Grey,
                fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.weight(1f))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth()) {
                    if (input.isEmpty()) Text("example.com", color = DimGrey, fontSize = 17.sp)
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it.replace("\n", ""); error = null; saved = false },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done,
                            autoCorrectEnabled = false,
                        ),
                        keyboardActions = KeyboardActions(onDone = {
                            if (save()) saved = true
                            focus.clearFocus()
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focused = it.isFocused },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(if (focused) Color.White else DimGrey))
            }
            Button(
                onClick = {
                    if (save()) saved = true
                    focus.clearFocus()
                },
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) { Text("Save") }
        }

        Box(Modifier.fillMaxWidth().height(36.dp).padding(top = 8.dp)) {
            when {
                error != null -> Text(error!!, color = Aura.Danger, fontSize = 13.sp)
                saved -> Text("Saved", color = Grey, fontSize = 13.sp)
            }
        }

        // The only setting left: whether other apps may change the link (off by default).
        SmallSwitchRow(
            "Let other apps change the link",
            state.allowExternalUrl,
            store::setAllowExternalUrl,
            Modifier.padding(bottom = 8.dp),
        )
    }

    }

    // A newer release: ask once per app open.
    val release = update
    if (release != null && !updateDismissed) {
        UpdateDialog(
            version = release.version,
            status = updateStatus,
            onUpdate = { UpdateInstaller.start(context, release) },
            onLater = {
                UpdateChecker.later()
                UpdateInstaller.reset()
            },
            onOpenReleases = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateInstaller.RELEASES_PAGE)))
                } catch (_: ActivityNotFoundException) {
                }
            },
        )
    }
}

/** Black dialog with white text: offer, download progress, install, or what went wrong. */
@Composable
private fun UpdateDialog(
    version: String,
    status: UpdateInstaller.Status,
    onUpdate: () -> Unit,
    onLater: () -> Unit,
    onOpenReleases: () -> Unit,
) {
    val downloading = status is UpdateInstaller.Status.Downloading
    val shape = RoundedCornerShape(20.dp)
    AlertDialog(
        onDismissRequest = { if (!downloading) onLater() },
        modifier = Modifier.border(1.dp, DimGrey, shape),
        shape = shape,
        containerColor = Color.Black,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("Update available: v$version", fontSize = 18.sp) },
        text = when (status) {
            UpdateInstaller.Status.Idle -> null
            is UpdateInstaller.Status.Downloading -> { { Text("Downloading… ${status.percent}%") } }
            UpdateInstaller.Status.Installing -> { { Text("Installing…") } }
            is UpdateInstaller.Status.Failed -> { { Text(status.message) } }
        },
        confirmButton = {
            when (status) {
                UpdateInstaller.Status.Idle -> DialogButton("Update", onUpdate)
                is UpdateInstaller.Status.Failed ->
                    if (status.reinstall) DialogButton("Open release page", onOpenReleases)
                    else DialogButton("Try again", onUpdate)
                else -> Unit
            }
        },
        dismissButton = if (downloading) null else {
            { DialogButton("Later", onLater) }
        },
    )
}

@Composable
private fun DialogButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(text, color = Color.White) }
}

/** A small grey label with a small white/grey switch at the end of the row. */
@Composable
private fun SmallSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Grey, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.scale(0.7f),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Grey,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = Grey,
                uncheckedTrackColor = Color.Black,
                uncheckedBorderColor = DimGrey,
            ),
        )
    }
}
