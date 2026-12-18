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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val OffFill = Color(0xFF0A0A0A)
private val OffOutline = Color(0xFF3A3A3A)
private val OffText = Color(0xFF8A8A93)
private val RingTrack = Color(0xFF2A2A2A)

/** In the last few seconds the number and ring are drawn at this strength. */
private const val DIMMED = 0.5f

/**
 * The tag indicator and switch. Off: a dark outlined disc saying "Start". On: a white disc with a
 * pulsing glow, the time left in the middle and a thin ring around it that drains clockwise from
 * the top. With no time limit it shows "∞" and a full, slowly pulsing ring. Tapping toggles the tag.
 *
 * The time left and the ring come only from [expiresAt] and [activatedAt], so they are right after
 * the app is closed and reopened mid-countdown.
 */
@Composable
fun AuraOrb(
    active: Boolean,
    expiresAt: Long,
    activatedAt: Long,
    onToggle: () -> Unit,
    size: Dp = 240.dp,
    /** Hold-to-share: the button works by press-and-hold ([onHoldStart] / [onHoldEnd]) instead of tapping. */
    holdMode: Boolean = false,
    /** A finger is holding the button right now and that is what turned the tag on. */
    held: Boolean = false,
    onHoldStart: () -> Unit = {},
    onHoldEnd: () -> Unit = {},
) {
    val forever = expiresAt == 0L
    // No countdown: full, pulsing ring. A tag the tile or side key turned on still shows its
    // real countdown, even in hold mode.
    val steady = forever || held
    val currentHoldStart by rememberUpdatedState(onHoldStart)
    val currentHoldEnd by rememberUpdatedState(onHoldEnd)

    // Ticks every frame while counting down. Only the draw phase reads it, except through the
    // derived values below, which change at most once a second.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active, expiresAt) {
        now = System.currentTimeMillis()
        if (active && !forever) {
            while (now < expiresAt) {
                withFrameMillis { }
                now = System.currentTimeMillis()
            }
        }
    }

    // Goes false the moment the time is up, even if the stored state flips a moment later.
    val showOn by remember(active, expiresAt) {
        derivedStateOf { active && (forever || now < expiresAt) }
    }
    val seconds by remember(activatedAt, expiresAt) {
        derivedStateOf { orbTime(now, activatedAt, expiresAt).secondsLeft }
    }
    val fading by remember(activatedAt, expiresAt) {
        derivedStateOf { orbTime(now, activatedAt, expiresAt).fading }
    }

    val on by animateFloatAsState(
        if (showOn) 1f else 0f,
        if (showOn) tween(600, easing = FastOutSlowInEasing) else tween(300),
        label = "on",
    )
    val dim by animateFloatAsState(if (showOn && fading) DIMMED else 1f, tween(400), label = "dim")
    val pulse by rememberInfiniteTransition(label = "orb").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse",
    )

    Box(
        modifier = Modifier
            .size(size)
            .semantics {
                contentDescription = when {
                    holdMode -> "Hold to share"
                    active -> "Turn tag off"
                    else -> "Turn tag on"
                }
            }
            .then(
                if (holdMode) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown()
                            currentHoldStart()
                            try {
                                // Returns on lift, or null when the touch is cancelled or slides off the button.
                                waitForUpOrCancellation()
                            } finally {
                                // Also runs if the screen is torn down while the finger is still down.
                                currentHoldEnd()
                            }
                        }
                    }
                } else {
                    Modifier.toggleable(
                        value = active,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Switch,
                        onValueChange = { onToggle() },
                    )
                },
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

            if (on > 0f) {
                val ringRadius = core + 18.dp.toPx()
                val ringStroke = Stroke(2.dp.toPx())
                drawCircle(RingTrack.copy(alpha = on), radius = ringRadius, center = c, style = ringStroke)

                val progress = if (steady) 1f else orbTime(now, activatedAt, expiresAt).progress
                if (progress > 0f) {
                    val strength = on * dim * (if (steady) 0.55f + 0.45f * pulse else 1f)
                    // The remaining arc ends at the top and loses its start first, so the ring
                    // empties clockwise from the top.
                    drawArc(
                        Color.White.copy(alpha = strength),
                        startAngle = -90f + 360f * (1f - progress),
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(c.x - ringRadius, c.y - ringRadius),
                        size = Size(ringRadius * 2, ringRadius * 2),
                        style = ringStroke,
                    )
                }
            }
        }

        if (on < 1f) {
            Text(
                if (holdMode) "Hold" else "Start",
                color = OffText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Normal,
                modifier = Modifier.alpha(1f - on),
            )
        }
        if (on > 0f) {
            Text(
                countdownText(forever, held, seconds),
                color = Color.Black,
                fontSize = if (held) 24.sp else 44.sp,
                fontWeight = FontWeight.Light,
                modifier = Modifier.alpha(on * dim),
            )
        }
    }
}

/** "Sharing" while held, "28" with a small "s", "4:59" from 60 seconds up, or "∞". */
private fun countdownText(forever: Boolean, held: Boolean, seconds: Int) = buildAnnotatedString {
    when {
        held -> append("Sharing")
        forever -> append("∞")
        seconds >= 60 -> append("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}")
        else -> {
            append(seconds.toString())
            withStyle(SpanStyle(fontSize = 16.sp)) { append("s") }
        }
    }
}
