package com.auranfc.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auranfc.ui.theme.Aura
import kotlinx.coroutines.delay

/**
 * The single activation control: a dark disc that ignites into a breathing cyan aura with
 * outward ripples while the tag is live.
 */
@Composable
fun AuraOrb(
    active: Boolean,
    expiresAt: Long,
    enabled: Boolean,
    onToggle: () -> Unit,
    size: Dp = 232.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.94f else 1f, spring(0.5f, 600f), label = "press")
    val glow by animateFloatAsState(
        if (active) 1f else 0f, tween(900, easing = FastOutSlowInEasing), label = "glow",
    )

    val infinite = rememberInfiniteTransition(label = "orb")
    val breathe by infinite.animateFloat(
        0f, 1f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe",
    )
    val ripple by infinite.animateFloat(
        0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "ripple",
    )
    val spin by infinite.animateFloat(
        0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "spin",
    )

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer { scaleX = press; scaleY = press }
            .semantics { contentDescription = if (active) "Deactivate NFC tag" else "Activate NFC tag" }
            .toggleable(
                value = active,
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Switch,
                onValueChange = { onToggle() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val core = this.size.minDimension * 0.30f

            // Outer aura: layered radial light that breathes.
            if (glow > 0f) {
                val r = core * (2.05f + 0.12f * breathe)
                drawCircle(
                    Brush.radialGradient(
                        0f to Aura.Cyan.copy(alpha = 0.42f * glow),
                        0.38f to Aura.Blue.copy(alpha = 0.22f * glow),
                        0.7f to Aura.Blue.copy(alpha = 0.06f * glow),
                        1f to Color.Transparent,
                        center = c, radius = r,
                    ),
                    radius = r, center = c,
                )
                // Two staggered ripples expanding outward.
                for (i in 0..1) {
                    val t = (ripple + i * 0.5f) % 1f
                    drawCircle(
                        color = Aura.Cyan.copy(alpha = (1f - t) * 0.45f * glow),
                        radius = core * (1.05f + t * 0.95f),
                        center = c,
                        style = Stroke(width = (1.6f - t) .coerceAtLeast(0.4f) * density),
                    )
                }
            }

            // Core disc.
            drawCircle(Color.Black, radius = core, center = c)
            drawCircle(
                Brush.radialGradient(
                    0f to Aura.Cyan.copy(alpha = 0.10f * glow),
                    1f to Color.Transparent,
                    center = c, radius = core,
                ),
                radius = core, center = c,
            )

            // Rim: hairline when idle, rotating cyan/blue light when live.
            drawCircle(
                color = Aura.Hairline.copy(alpha = 1f - glow),
                radius = core, center = c, style = Stroke(1.dp.toPx()),
            )
            if (glow > 0f) {
                rotateSweep(spin) { brush ->
                    drawCircle(brush = brush, radius = core, center = c, alpha = glow, style = Stroke(1.6.dp.toPx()))
                }
            }
        }
        OrbLabel(active = active, expiresAt = expiresAt, enabled = enabled)
    }
}

private fun DrawScope.rotateSweep(degrees: Float, block: DrawScope.(Brush) -> Unit) {
    val brush = Brush.sweepGradient(
        listOf(Aura.Cyan, Aura.Blue, Aura.Ice, Aura.Blue.copy(alpha = 0.4f), Aura.Cyan),
        center,
    )
    // A circle is rotation-invariant, so rotating the canvas only moves the gradient.
    rotate(degrees, center) { block(brush) }
}

@Composable
private fun OrbLabel(active: Boolean, expiresAt: Long, enabled: Boolean) {
    AnimatedContent(
        targetState = active,
        transitionSpec = {
            (fadeIn(tween(380, 120)) + scaleIn(tween(380, 120), initialScale = 0.9f))
                .togetherWith(fadeOut(tween(180)))
        },
        label = "orbLabel",
    ) { live ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (live) {
                Text(
                    countdown(expiresAt),
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp, fontWeight = FontWeight.ExtraLight),
                    color = Aura.TextPrimary,
                )
                Text("LIVE", style = MaterialTheme.typography.labelMedium, color = Aura.Cyan)
            } else {
                Text(
                    "ACTIVATE",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (enabled) Aura.TextPrimary else Aura.TextTertiary,
                )
            }
        }
    }
}

@Composable
private fun countdown(expiresAt: Long): String {
    if (expiresAt == 0L) return "∞"
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(expiresAt) {
        while (now < expiresAt) {
            delay(200)
            now = System.currentTimeMillis()
        }
    }
    val s = ((expiresAt - now + 999) / 1000).coerceAtLeast(0)
    return if (s >= 60) "%d:%02d".format(s / 60, s % 60) else "$s"
}
