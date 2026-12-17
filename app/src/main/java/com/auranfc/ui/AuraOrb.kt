package com.auranfc.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val OffFill = Color(0xFF0A0A0A)
private val OffOutline = Color(0xFF3A3A3A)
private val OffText = Color(0xFF8A8A93)

/**
 * The tag indicator and switch: a dark outlined disc when off, a white disc with a slowly
 * pulsing glow and the time left when on. Tapping it toggles the tag.
 */
@Composable
fun AuraOrb(
    active: Boolean,
    expiresAt: Long,
    onToggle: () -> Unit,
    size: Dp = 240.dp,
) {
    val on by animateFloatAsState(if (active) 1f else 0f, tween(600, easing = FastOutSlowInEasing), label = "on")
    val pulse by rememberInfiniteTransition(label = "orb").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse",
    )

    Box(
        modifier = Modifier
            .size(size)
            .semantics { contentDescription = if (active) "Turn tag off" else "Turn tag on" }
            .toggleable(
                value = active,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onValueChange = { onToggle() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val core = this.size.minDimension * 0.30f

            if (on > 0f) {
                val r = core * (1.55f + 0.1f * pulse)
                drawCircle(
                    Brush.radialGradient(
                        0f to Color.White.copy(alpha = (0.35f + 0.25f * pulse) * on),
                        0.55f to Color.White.copy(alpha = 0.10f * on),
                        1f to Color.Transparent,
                        center = c, radius = r,
                    ),
                    radius = r, center = c,
                )
            }
            drawCircle(lerp(OffFill, Color.White, on), radius = core, center = c)
            drawCircle(OffOutline.copy(alpha = 1f - on), radius = core, center = c, style = Stroke(1.dp.toPx()))
        }
        if (active) {
            Text(
                countdown(expiresAt),
                color = Color.Black,
                fontSize = 40.sp,
                fontWeight = FontWeight.Light,
            )
        } else {
            Text("Off", color = OffText, fontSize = 22.sp, fontWeight = FontWeight.Normal)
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
    return if (s >= 60) "%d:%02d".format(s / 60, s % 60) else "${s}s"
}
