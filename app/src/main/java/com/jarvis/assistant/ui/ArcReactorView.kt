package com.jarvis.assistant.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Multi-layer Jarvis HUD reactor. OFF is dormant, IDLE is a calm cyan pulse,
 * LISTENING energizes the cyan voice rings, and WORKING energizes the crimson core.
 * All effects are drawn on one hardware-accelerated Canvas for a low-overhead HUD.
 */
class ArcReactorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    enum class Mode { OFF, IDLE, LISTENING, WORKING }

    var mode: Mode = Mode.OFF
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** Disable animation for screenshots and deterministic UI tests. */
    var animate = true

    @Volatile private var lifecycleRunning = true

    /** Stops the frame loop immediately while the containing screen is not visible. */
    fun setAnimationRunning(running: Boolean) {
        if (lifecycleRunning == running) return
        lifecycleRunning = running
        if (running && isAttachedToWindow) postInvalidateOnAnimation() else invalidate()
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.SQUARE
    }
    private val bounds = RectF()
    private val startedAt = System.nanoTime()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val elapsed = (System.nanoTime() - startedAt) / 1_000_000_000f
        val activeAnimation = animate && lifecycleRunning && isShown
        val time = if (activeAnimation) elapsed else 0.42f
        val cx = width / 2f
        val cy = height / 2f
        val size = min(width, height).toFloat()
        if (size <= 0f) return

        val outer = size * 0.465f
        val core = size * 0.19f
        val active = mode != Mode.OFF
        val cyan = Color.rgb(58, 220, 255)
        val cyanBright = Color.rgb(153, 247, 255)
        val crimson = Color.rgb(255, 58, 92)
        val crimsonBright = Color.rgb(255, 132, 151)
        val primary = when (mode) {
            Mode.OFF -> Color.rgb(58, 72, 86)
            Mode.IDLE -> cyan
            Mode.LISTENING -> cyanBright
            Mode.WORKING -> crimson
        }
        val secondary = if (mode == Mode.WORKING) crimsonBright else cyan

        // Soft dual-colour atmospheric halo.
        fill.shader = RadialGradient(
            cx, cy, outer * 1.18f,
            intArrayOf(alpha(cyan, if (active) 25 else 7), alpha(crimson, if (mode == Mode.WORKING) 28 else 4), Color.TRANSPARENT),
            floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, outer * 1.18f, fill)
        fill.shader = null

        // Three independent rings rotate at different speeds for a layered mechanical silhouette.
        ring.strokeWidth = size * 0.008f
        ring.color = alpha(cyan, if (active) 90 else 28)
        canvas.drawCircle(cx, cy, outer, ring)
        ring.strokeWidth = size * 0.004f
        ring.color = alpha(crimson, if (mode == Mode.WORKING) 150 else 48)
        canvas.drawCircle(cx, cy, outer * 0.86f, ring)
        ring.color = alpha(cyan, if (active) 100 else 32)
        canvas.drawCircle(cx, cy, outer * 0.69f, ring)

        // Precision angular tick marks, with major indices every fifth division.
        canvas.save()
        canvas.rotate(if (activeAnimation && active) time * if (mode == Mode.WORKING) -16f else 4.5f else 0f, cx, cy)
        for (i in 0 until 72) {
            val angle = Math.toRadians(i * 5.0)
            val major = i % 6 == 0
            val medium = i % 3 == 0
            val inner = outer * when {
                major -> 0.89f
                medium -> 0.92f
                else -> 0.945f
            }
            val out = outer * if (major) 1.035f else 0.985f
            tick.strokeWidth = size * if (major) 0.008f else 0.0035f
            tick.color = alpha(if (i % 2 == 0) cyan else crimson, if (active) if (major) 210 else 78 else 42)
            canvas.drawLine(
                cx + cos(angle).toFloat() * inner,
                cy + sin(angle).toFloat() * inner,
                cx + cos(angle).toFloat() * out,
                cy + sin(angle).toFloat() * out,
                tick,
            )
        }
        canvas.restore()

        // Rotating segmented outer rails.
        val railRadius = outer * 0.78f
        bounds.set(cx - railRadius, cy - railRadius, cx + railRadius, cy + railRadius)
        ring.strokeWidth = size * 0.019f
        ring.color = alpha(primary, if (active) 185 else 60)
        val spin = if (activeAnimation) time * if (mode == Mode.WORKING) 132f else 25f else 26f
        canvas.drawArc(bounds, spin, 72f, false, ring)
        canvas.drawArc(bounds, spin + 102f, 34f, false, ring)
        canvas.drawArc(bounds, spin + 184f, 56f, false, ring)
        canvas.drawArc(bounds, spin + 270f, 48f, false, ring)

        // Inner counter-rotating cyan/crimson segments.
        val innerRadius = outer * 0.55f
        bounds.set(cx - innerRadius, cy - innerRadius, cx + innerRadius, cy + innerRadius)
        ring.strokeWidth = size * 0.012f
        ring.color = alpha(cyan, if (active) 190 else 48)
        canvas.drawArc(bounds, -spin * 0.72f + 22f, 96f, false, ring)
        ring.color = alpha(crimson, if (mode == Mode.WORKING) 220 else 72)
        canvas.drawArc(bounds, spin * 0.48f + 198f, 52f, false, ring)

        // Listening rings breathe outward; working state adds a fast red scanner.
        when (mode) {
            Mode.LISTENING -> {
                ring.strokeWidth = size * 0.008f
                for (i in 0 until 3) {
                    val phase = (time * 0.72f + i / 3f) % 1f
                    ring.color = alpha(cyanBright, (170 * (1f - phase)).toInt())
                    canvas.drawCircle(cx, cy, core * 1.7f + outer * 0.34f * phase, ring)
                }
            }
            Mode.WORKING -> {
                ring.strokeWidth = size * 0.024f
                ring.color = alpha(crimson, 52)
                val r = core * 1.9f
                bounds.set(cx - r, cy - r, cx + r, cy + r)
                canvas.drawCircle(cx, cy, r, ring)
                ring.color = crimsonBright
                canvas.drawArc(bounds, time * 245f, 112f, false, ring)
                ring.strokeWidth = size * 0.008f
                ring.color = cyanBright
                canvas.drawArc(bounds, -time * 178f, 38f, false, ring)
            }
            else -> Unit
        }

        // Reactor lens and two-colour plasma core.
        val breathe = if (mode == Mode.IDLE && activeAnimation) 1f + 0.035f * sin(time * 1.65f) else 1f
        val coreRadius = core * breathe
        fill.shader = RadialGradient(
            cx, cy, coreRadius * 2.0f,
            intArrayOf(alpha(secondary, if (active) 115 else 22), alpha(primary, if (active) 38 else 8), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, coreRadius * 2.0f, fill)
        fill.shader = null
        fill.color = Color.rgb(5, 8, 14)
        canvas.drawCircle(cx, cy, coreRadius * 0.94f, fill)
        ring.strokeWidth = size * 0.012f
        ring.color = alpha(primary, if (active) 230 else 75)
        canvas.drawCircle(cx, cy, coreRadius * 0.94f, ring)
        fill.shader = RadialGradient(
            cx - coreRadius * 0.2f, cy - coreRadius * 0.24f, coreRadius * 1.1f,
            intArrayOf(alpha(secondary, if (active) 250 else 92), alpha(primary, if (active) 188 else 58), alpha(crimson, 12)),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, coreRadius * 0.72f, fill)
        fill.shader = null

        // Four orbiting energy nodes.
        for (i in 0 until 4) {
            val speed = if (mode == Mode.WORKING) 1.12f else 0.34f
            val angle = time * speed + i * (Math.PI.toFloat() / 2f)
            val radius = outer * 0.57f
            fill.color = alpha(if (i % 2 == 0) cyanBright else crimsonBright, if (active) 225 else 70)
            canvas.drawCircle(cx + cos(angle) * radius, cy + sin(angle) * radius, size * 0.014f, fill)
        }

        if (activeAnimation && isAttachedToWindow) postInvalidateOnAnimation()
    }

    private fun alpha(color: Int, value: Int) =
        Color.argb(value.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

}
