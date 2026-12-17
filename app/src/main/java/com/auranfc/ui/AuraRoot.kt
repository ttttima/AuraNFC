package com.auranfc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auranfc.core.AuraStore
import com.auranfc.ui.theme.Aura

@Composable
fun AuraRoot(startInSettings: Boolean) {
    val context = LocalContext.current
    val store = remember(context) { AuraStore.get(context) }
    val state by store.state.collectAsStateWithLifecycle()
    var inSettings by rememberSaveable { mutableStateOf(startInSettings) }
    // Bumped on every resume so permission / NFC rows re-read system state.
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }

    BackHandler(enabled = inSettings) { inSettings = false }

    Box(Modifier.fillMaxSize().background(Aura.Black)) {
        AnimatedContent(
            targetState = inSettings,
            transitionSpec = {
                val dir = if (targetState) 1 else -1
                (slideInHorizontally(tween(420, easing = FastOutSlowInEasing)) { it / 5 * dir } +
                    fadeIn(tween(320, delayMillis = 60)))
                    .togetherWith(
                        slideOutHorizontally(tween(420, easing = FastOutSlowInEasing)) { -it / 5 * dir } +
                            fadeOut(tween(200)),
                    )
            },
            label = "screen",
        ) { settings ->
            if (settings) {
                SettingsScreen(state = state, resumeTick = resumeTick, onBack = { inSettings = false })
            } else {
                MainScreen(state = state, resumeTick = resumeTick, onOpenSettings = { inSettings = true })
            }
        }
    }
}
