package com.auranfc.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.RoundedCorner
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import kotlin.math.abs
import kotlin.math.cos

/**
 * A white edge glow that hugs the top of the screen, follows both rounded top corners and runs a
 * short way down each side before fading out.
 *
 * The glow is rendered into two bitmaps once per size (a wide blurred bloom and a crisp core line).
 * Animation then only changes the alpha of those bitmaps and a horizontal mask, so a glow that
 * pulses for minutes costs almost nothing.
 */
class AuraGlowView(context: Context) : View(context) {

    private val density = resources.displayMetrics.density

    private var bloom: Bitmap? = null
    private var core: Bitmap? = null

    /** 0..1: how far the light has spread out from the top center. */
    private var spread = 0f
    /** 0..1: overall opacity, used by the fade-out. */
    private var fade = 1f
    /** 0..1: pulse brightness, 1 = brightest. */
    private var breath = 1f

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val maskPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val maskMatrix = Matrix()
    private val maskShader = LinearGradient(
        0f, 0f, 1f, 0f,
        intArrayOf(Color.TRANSPARENT, Color.WHITE, Color.WHITE, Color.TRANSPARENT),
        floatArrayOf(0f, MASK_SOFT, 1f - MASK_SOFT, 1f),
        Shader.TileMode.CLAMP,
    )

    private var spreadAnim: ValueAnimator? = null
    private var pulseAnim: ValueAnimator? = null
    private var outAnim: ValueAnimator? = null

    /**
     * Spreads the light out from the top center, then pulses. [pulses] is the number of breaths,
     * or 0 to keep pulsing until [stop] is called. After a finite run the glow fades out by itself
     * and calls [onFinished].
     */
    fun play(pulses: Int, onFinished: () -> Unit) {
        cancelAll()
        spread = 0f
        fade = 1f
        breath = 1f
        val forever = pulses <= 0
        spreadAnim = animate(SPREAD_MS, DecelerateInterpolator(1.6f), { spread = it }) {
            // ValueAnimator repeats count extra plays, so N breaths = N - 1 repeats.
            val repeats = if (forever) ValueAnimator.INFINITE else pulses - 1
            val pulseStart = SystemClock.uptimeMillis()
            pulseAnim = animate(
                PULSE_MS, LinearInterpolator(),
                { f ->
                    breath = 0.5f + 0.5f * cos(f * TWO_PI)
                    // After a minute of endless pulsing, stop on the way past a gentle brightness
                    // (so there is no visible jump) and let the animator rest.
                    if (forever && SystemClock.uptimeMillis() - pulseStart >= SETTLE_AFTER_MS &&
                        abs(breath - SETTLED_BREATH) < 0.03f
                    ) {
                        settle()
                    }
                },
                repeats,
                // The endless pulse is slow and soft, so 30 fps looks the same and costs less.
                minFrameMs = if (forever) THROTTLE_MS else 0L,
            ) {
                stop(onFinished)
            }
        }
    }

    /** Freezes the glow at a steady, gentle brightness and stops animating altogether. */
    private fun settle() {
        pulseAnim?.cancel()
        pulseAnim = null
        breath = SETTLED_BREATH
        invalidate()
    }

    /** Shrinks the light back to the center and fades it out, then calls [onFinished]. */
    fun stop(onFinished: () -> Unit) {
        cancelAll()
        val s0 = spread
        val f0 = fade
        outAnim = animate(OUT_MS, LinearInterpolator(), {
            spread = s0 * (1f - it * it * (3f - 2f * it))
            fade = f0 * (1f - it)
        }) { onFinished() }
    }

    private fun animate(
        durationMs: Long,
        interpolator: android.animation.TimeInterpolator,
        onValue: (Float) -> Unit,
        repeats: Int = 0,
        minFrameMs: Long = 0L,
        onDone: () -> Unit,
    ): ValueAnimator = ValueAnimator.ofFloat(0f, 1f).also { a ->
        a.duration = durationMs
        a.repeatCount = repeats
        a.interpolator = interpolator
        var lastDraw = 0L
        a.addUpdateListener {
            onValue(it.animatedValue as Float)
            if (minFrameMs > 0L) {
                val now = SystemClock.uptimeMillis()
                if (now - lastDraw < minFrameMs) return@addUpdateListener
                lastDraw = now
            }
            invalidate()
        }
        a.addListener(object : AnimatorListenerAdapter() {
            private var canceled = false
            override fun onAnimationCancel(animation: Animator) { canceled = true }
            override fun onAnimationEnd(animation: Animator) { if (!canceled) onDone() }
        })
        a.start()
    }

    private fun cancelAll() {
        spreadAnim?.cancel()
        pulseAnim?.cancel()
        outAnim?.cancel()
        spreadAnim = null
        pulseAnim = null
        outAnim = null
    }

    override fun onDetachedFromWindow() {
        cancelAll()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bloom?.recycle()
        core?.recycle()
        bloom = null
        core = null
        if (w > 0 && h > 0) render(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val bloomBmp = bloom ?: return
        val coreBmp = core ?: return
        if (fade <= 0.002f || spread <= 0.002f) return

        val masked = spread < 1f
        val layer = if (masked) canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null) else 0

        paint.alpha = (255f * (0.35f + 0.65f * breath) * fade).toInt()
        canvas.drawBitmap(bloomBmp, 0f, 0f, paint)
        paint.alpha = (255f * (0.7f + 0.3f * breath) * fade).toInt()
        canvas.drawBitmap(coreBmp, 0f, 0f, paint)

        if (masked) {
            // Reveal only a soft-edged band around the center; it widens as [spread] grows.
            val half = spread * (width / 2f) * MASK_REACH
            maskMatrix.setScale(half * 2f, 1f)
            maskMatrix.postTranslate(width / 2f - half, 0f)
            maskShader.setLocalMatrix(maskMatrix)
            maskPaint.shader = maskShader
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), maskPaint)
            canvas.restoreToCount(layer)
        }
    }

    /** Draws the glow once: a blurred bloom bitmap and a crisp core-line bitmap. */
    private fun render(w: Int, h: Int) {
        val r = cornerRadiusPx()
        val inset = 1.5f * density
        val sideLen = (SIDE_LENGTH_DP * density).coerceAtMost(h.toFloat())
        val arc = (r - inset).coerceAtLeast(1f)

        // The path runs up the left side, around the top-left corner, across, and down the right.
        val path = Path().apply {
            moveTo(inset, sideLen)
            lineTo(inset, r)
            arcTo(RectF(inset, inset, inset + 2 * arc, inset + 2 * arc), 180f, 90f)
            lineTo(w - r, inset)
            arcTo(RectF(w - inset - 2 * arc, inset, w - inset, inset + 2 * arc), 270f, 90f)
            lineTo(w - inset, sideLen)
        }

        // Fade the side runs out between the end of the corner and sideLen.
        val fadeShader = LinearGradient(
            0f, r, 0f, sideLen,
            intArrayOf(Color.WHITE, 0x66FFFFFF, Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )

        bloom = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = Color.WHITE
                strokeCap = Paint.Cap.ROUND
            }
            // Wide, soft bloom.
            p.strokeWidth = 12f * density
            p.maskFilter = BlurMaskFilter(22f * density, BlurMaskFilter.Blur.NORMAL)
            p.alpha = 210
            c.drawPath(path, p)
            // Tighter, brighter band close to the edge.
            p.strokeWidth = 5f * density
            p.maskFilter = BlurMaskFilter(7f * density, BlurMaskFilter.Blur.NORMAL)
            p.alpha = 255
            c.drawPath(path, p)
            applyFade(c, w, h, fadeShader)
        }

        core = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
            val c = Canvas(bmp)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = Color.WHITE
                strokeWidth = 2f * density
                strokeCap = Paint.Cap.ROUND
            }
            c.drawPath(path, p)
            applyFade(c, w, h, fadeShader)
        }
    }

    private fun applyFade(canvas: Canvas, w: Int, h: Int, shader: Shader) {
        val p = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            this.shader = shader
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    }

    /** The phone's real top corner radius (Android 12+), or a typical value elsewhere. */
    private fun cornerRadiusPx(): Float {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val radius = display?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
            if (radius > 0) return radius.toFloat()
        }
        return FALLBACK_CORNER_DP * density
    }

    companion object {
        const val WINDOW_HEIGHT_DP = 170
        private const val SIDE_LENGTH_DP = 100
        private const val FALLBACK_CORNER_DP = 28f
        private const val SPREAD_MS = 700L
        private const val PULSE_MS = 1700L
        private const val OUT_MS = 500L
        /** Minimum time between redraws during the endless pulse (about 30 fps). */
        private const val THROTTLE_MS = 33L
        /** After this long of endless pulsing the glow settles into a steady brightness. */
        private const val SETTLE_AFTER_MS = 60_000L
        private const val SETTLED_BREATH = 0.6f
        /** Soft edge of the spreading mask, as a fraction of its width. */
        private const val MASK_SOFT = 0.15f
        /** Lets the mask grow past the screen edges so it is fully open when spread reaches 1. */
        private const val MASK_REACH = 1.8f
        private const val TWO_PI = (2.0 * Math.PI).toFloat()
    }
}
