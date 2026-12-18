package com.auranfc.ui

/** The countdown is shown dimmer during the last this many milliseconds. */
const val ORB_FADE_WARNING_MS = 5_000L

/**
 * What the round button shows at one moment.
 *
 * @param secondsLeft whole seconds left, rounded up (so it reads 1 until the very end, never 0 early)
 * @param progress 1 when the countdown starts, down to 0 when it ends
 * @param forever true when there is no time limit
 * @param fading true in the last [ORB_FADE_WARNING_MS]
 */
data class OrbTime(
    val secondsLeft: Int,
    val progress: Float,
    val forever: Boolean,
    val fading: Boolean,
)

/**
 * All times are epoch milliseconds. [expiresAt] == 0 means no time limit. If [activatedAt] is
 * unknown (0) or not before [expiresAt], the total length is unknown and progress stays at 1 until
 * the time is up.
 */
fun orbTime(now: Long, activatedAt: Long, expiresAt: Long): OrbTime {
    if (expiresAt == 0L) return OrbTime(secondsLeft = 0, progress = 1f, forever = true, fading = false)

    val left = (expiresAt - now).coerceAtLeast(0L)
    val total = expiresAt - activatedAt
    val progress = when {
        left == 0L -> 0f
        activatedAt <= 0L || total <= 0L -> 1f
        else -> (left.toFloat() / total).coerceIn(0f, 1f)
    }
    return OrbTime(
        secondsLeft = ((left + 999) / 1000).toInt(),
        progress = progress,
        forever = false,
        fading = left <= ORB_FADE_WARNING_MS,
    )
}
