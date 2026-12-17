package com.auranfc.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auranfc.ui.theme.Aura
import kotlinx.coroutines.delay

private val PILL_WIDTH = 176.dp
private val PILL_HEIGHT = 40.dp

/**
 * The floating aura: a black capsule with a slowly rotating cyan/blue rim, a breathing
 * elliptical glow behind it, and a ring that expands outward each time a new pulse arrives.
 */
@Composable
fun AuraPill(pulse: AuraPulse, visible: MutableTransitionState<Boolean>, topInsetPx: Int) {
    val topInset = with(LocalDensity.current) { topInsetPx.toDp() }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visibleState = visible,
            modifier = Modifier.padding(top = topInset + 6.dp),
            enter = fadeIn(tween(420, easing = FastOutSlowInEasing)) +
                scaleIn(spring(dampingRatio = 0.62f, stiffness = 380f), initialScale = 0.6f),
            exit = fadeOut(tween(520, easing = FastOutSlowInEasing)) +
                scaleOut(tween(520, easing = FastOutSlowInEasing), targetScale = 0.86f),
        ) {
            PillBody(pulse)
        }
    }
}

@Composable
private fun PillBody(pulse: AuraPulse) {
    val dim = pulse is AuraPulse.Off
    val glowColor = if (dim) Aura.TextTertiary else Aura.Cyan

    val infinite = rememberInfiniteTransition(label = "aura")
    val breathe by infinite.animateFloat(
        initialValue = 0.82f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe",
    )
    val spin by infinite.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing)),
        label = "spin",
    )

    // One expanding ring per new pulse.
    val ring = remember { Animatable(0f) }
    LaunchedEffect(pulse) {
        ring.snapTo(0f)
        ring.animateTo(1f, tween(if (pulse is AuraPulse.Read) 900 else 1200, easing = FastOutSlowInEasing))
    }

    Box(
        modifier = Modifier.size(PILL_WIDTH + 120.dp, PILL_HEIGHT + 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val pillW = PILL_WIDTH.toPx()
            val pillH = PILL_HEIGHT.toPx()
            val center = Offset(size.width / 2, size.height / 2)
            drawGlow(center, pillW, pillH, glowColor, breathe)
            drawRing(center, pillW, pillH, glowColor, ring.value)
            drawCapsule(center, pillW, pillH, spin, dim)
        }
        PillContent(pulse)
    }
}

private fun DrawScope.drawGlow(center: Offset, w: Float, h: Float, color: Color, breathe: Float) {
    // Radial gradient squashed into an ellipse that hugs the capsule.
    val radius = h * 1.15f
    scale(scaleX = (w / h) * 0.62f, scaleY = 1f, pivot = center) {
        drawCircle(
            brush = Brush.radialGradient(
                0f to color.copy(alpha = 0.55f * breathe),
                0.45f to color.copy(alpha = 0.18f * breathe),
                1f to Color.Transparent,
                center = center, radius = radius * (0.9f + 0.18f * breathe),
            ),
            radius = radius * (0.9f + 0.18f * breathe),
            center = center,
        )
    }
}

private fun DrawScope.drawRing(center: Offset, w: Float, h: Float, color: Color, t: Float) {
    if (t <= 0f || t >= 1f) return
    val grow = 1f + t * 0.5f
    val rw = w * grow
    val rh = h * (1f + t * 1.0f)
    drawRoundRect(
        color = color.copy(alpha = (1f - t) * 0.7f),
        topLeft = Offset(center.x - rw / 2, center.y - rh / 2),
        size = Size(rw, rh),
        cornerRadius = CornerRadius(rh / 2, rh / 2),
        style = Stroke(width = 1.5.dp.toPx() * (1f - t * 0.6f)),
    )
}

private fun DrawScope.drawCapsule(center: Offset, w: Float, h: Float, spin: Float, dim: Boolean) {
    val topLeft = Offset(center.x - w / 2, center.y - h / 2)
    val corner = CornerRadius(h / 2, h / 2)
    drawRoundRect(color = Color.Black, topLeft = topLeft, size = Size(w, h), cornerRadius = corner)
    // The capsule stays put while its sweep-gradient rim rotates, so light travels around it.
    drawRoundRect(
        brush = rotatedSweep(center, spin, dim),
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = corner,
        style = Stroke(width = 1.2.dp.toPx()),
    )
}

/** A sweep gradient whose color stops are shifted by [spin] degrees. */
private fun rotatedSweep(center: Offset, spin: Float, dim: Boolean): Brush {
    val base = if (dim) {
        listOf(Aura.Hairline, Aura.TextTertiary, Aura.Hairline)
    } else {
        listOf(Aura.Cyan, Aura.Blue, Aura.Ice, Aura.Cyan.copy(alpha = 0.25f), Aura.Cyan)
    }
    val shift = (spin / 360f) % 1f
    val stops = base.mapIndexed { i, c -> ((i.toFloat() / (base.size - 1)) + shift) % 1f to c }
        .sortedBy { it.first }
    // Close the loop so the seam at 0/1 is continuous.
    val first = stops.first()
    val last = stops.last()
    val seam = lerpColor(last.second, first.second, (1f - last.first) / (1f - last.first + first.first).coerceAtLeast(1e-4f))
    val full = listOf(0f to seam) + stops + listOf(1f to seam)
    return Brush.sweepGradient(*full.toTypedArray(), center = center)
}

private fun lerpColor(a: Color, b: Color, t: Float) = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = a.alpha + (b.alpha - a.alpha) * t,
)

@Composable
private fun PillContent(pulse: AuraPulse) {
    Row(
        modifier = Modifier.width(PILL_WIDTH).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val dotColor = if (pulse is AuraPulse.Off) Aura.TextTertiary else Aura.Cyan
        val infinite = rememberInfiniteTransition(label = "dot")
        val dotAlpha by infinite.animateFloat(
            0.45f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "dotAlpha",
        )
        Canvas(Modifier.size(7.dp)) {
            drawCircle(dotColor.copy(alpha = if (pulse is AuraPulse.Off) 1f else dotAlpha))
        }
        Spacer(Modifier.width(10.dp))
        val primary = TextStyle(color = Aura.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp)
        val secondary = TextStyle(color = Aura.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Normal)
        when (pulse) {
            is AuraPulse.On -> {
                Text("Aura on", style = primary)
                Spacer(Modifier.width(8.dp))
                Text(remainingLabel(pulse.expiresAt), style = secondary, maxLines = 1)
            }
            is AuraPulse.Read -> {
                Text("Sent", style = primary)
                Spacer(Modifier.width(8.dp))
                Text(pulse.host, style = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            AuraPulse.Off -> Text("Aura off", style = primary.copy(color = Aura.TextSecondary))
        }
    }
}

@Composable
private fun remainingLabel(expiresAt: Long): String {
    if (expiresAt == 0L) return "∞"
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(expiresAt) {
        while (now < expiresAt) {
            delay(250)
            now = System.currentTimeMillis()
        }
    }
    val s = ((expiresAt - now + 999) / 1000).coerceAtLeast(0)
    return if (s >= 60) "%d:%02d".format(s / 60, s % 60) else "${s}s"
}
