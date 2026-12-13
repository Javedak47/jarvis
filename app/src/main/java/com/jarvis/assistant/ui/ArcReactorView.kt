package com.jarvis.assistant.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Futuristic Jarvis core. A lightweight Canvas HUD that reflects the real service phase:
 * OFF = dim, IDLE = breathing, LISTENING = expanding pulse, WORKING = rotating scan arcs.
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

    /** Disable animation for screenshots/tests so a deterministic frame is drawn. */
    var animate = true

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val arcBounds = RectF()
    private val startTime = System.currentTimeMillis()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val t = if (animate) (System.currentTimeMillis() - startTime) / 1000f else 0.35f
        val cx = width / 2f
        val cy = height / 2f
        val size = min(width, height).toFloat()
        if (size <= 0f) return
        val outer = size * 0.47f
        val core = size * 0.205f
        val active = mode != Mode.OFF
        val primary = when (mode) {
            Mode.OFF -> Color.rgb(75, 78, 86)
            Mode.LISTENING -> Color.rgb(67, 207, 224)
            Mode.WORKING -> Color.rgb(255, 70, 75)
            Mode.IDLE -> Color.rgb(232, 166, 67)
        }
        val secondary = when (mode) {
            Mode.LISTENING -> Color.rgb(115, 238, 245)
            Mode.WORKING -> Color.rgb(255, 150, 92)
            else -> Color.rgb(255, 190, 92)
        }

        // Outer halo and concentric HUD rings.
        ring.strokeWidth = size * 0.008f
        ring.color = withAlpha(primary, if (active) 58 else 24)
        canvas.drawCircle(cx, cy, outer, ring)
        ring.strokeWidth = size * 0.0035f
        ring.color = withAlpha(secondary, if (active) 105 else 35)
        canvas.drawCircle(cx, cy, outer * 0.88f, ring)
        ring.color = withAlpha(primary, if (active) 70 else 25)
        canvas.drawCircle(cx, cy, outer * 0.68f, ring)

        // Radial instrument marks; every fourth mark is longer/brighter.
        canvas.save()
        canvas.rotate(if (animate && active) t * if (mode == Mode.WORKING) 18f else 5f else 0f, cx, cy)
        for (i in 0 until 48) {
            val angle = Math.toRadians(i * 7.5)
            val major = i % 4 == 0
            val r1 = outer * if (major) 0.91f else 0.94f
            val r2 = outer * if (major) 0.99f else 0.975f
            line.strokeWidth = size * if (major) 0.009f else 0.004f
            line.color = withAlpha(primary, if (active) if (major) 190 else 85 else 45)
            canvas.drawLine(
                cx + cos(angle).toFloat() * r1,
                cy + sin(angle).toFloat() * r1,
                cx + cos(angle).toFloat() * r2,
                cy + sin(angle).toFloat() * r2,
                line,
            )
        }
        canvas.restore()

        // Four separated orbit arcs give the core a mechanical, HUD-like silhouette.
        ring.strokeWidth = size * 0.018f
        ring.color = withAlpha(primary, if (active) 185 else 65)
        arcBounds.set(cx - outer * 0.79f, cy - outer * 0.79f, cx + outer * 0.79f, cy + outer * 0.79f)
        val rotation = if (animate && active) t * if (mode == Mode.WORKING) 145f else 28f else 32f
        canvas.drawArc(arcBounds, rotation, 58f, false, ring)
        canvas.drawArc(arcBounds, rotation + 91f, 36f, false, ring)
        canvas.drawArc(arcBounds, rotation + 190f, 72f, false, ring)
        canvas.drawArc(arcBounds, rotation + 292f, 24f, false, ring)

        // Live state animation.
        when (mode) {
            Mode.LISTENING -> {
                ring.strokeWidth = size * 0.009f
                for (i in 0 until 3) {
                    val phase = (t * 0.72f + i / 3f) % 1f
                    ring.color = withAlpha(primary, (150 * (1f - phase)).toInt())
                    canvas.drawCircle(cx, cy, core * 1.55f + outer * 0.58f * phase, ring)
                }
            }
            Mode.WORKING -> {
                ring.strokeWidth = size * 0.024f
                ring.color = withAlpha(primary, 45)
                val radius = core * 1.72f
                arcBounds.set(cx - radius, cy - radius, cx + radius, cy + radius)
                canvas.drawCircle(cx, cy, radius, ring)
                ring.color = primary
                canvas.drawArc(arcBounds, t * 235f, 104f, false, ring)
                ring.strokeWidth = size * 0.008f
                ring.color = secondary
                canvas.drawArc(arcBounds, -t * 170f, 42f, false, ring)
            }
            else -> Unit
        }

        // Core glow, dark inner lens and bright center.
        val breathe = if (mode == Mode.IDLE && animate) 1f + 0.035f * sin(t * 1.7f) else 1f
        val coreRadius = core * breathe
        fill.shader = RadialGradient(
            cx, cy, coreRadius * 1.8f,
            intArrayOf(withAlpha(secondary, if (active) 95 else 20), withAlpha(primary, if (active) 35 else 10), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, coreRadius * 1.8f, fill)
        fill.shader = null
        fill.color = Color.rgb(12, 16, 23)
        canvas.drawCircle(cx, cy, coreRadius * 0.91f, fill)
        ring.strokeWidth = size * 0.012f
        ring.color = withAlpha(primary, if (active) 220 else 75)
        canvas.drawCircle(cx, cy, coreRadius * 0.91f, ring)
        fill.shader = RadialGradient(
            cx - coreRadius * 0.22f, cy - coreRadius * 0.25f, coreRadius * 1.1f,
            intArrayOf(withAlpha(secondary, if (active) 245 else 90), withAlpha(primary, if (active) 190 else 65), withAlpha(primary, 12)),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, coreRadius * 0.72f, fill)
        fill.shader = null

        // Orbiting data nodes.
        if (active) {
            for (i in 0 until 4) {
                val angle = t * if (mode == Mode.WORKING) 1.15f else 0.32f + i * (Math.PI.toFloat() / 2f)
                val a = angle + i * (Math.PI.toFloat() / 2f)
                val radius = outer * 0.56f
                fill.color = withAlpha(if (i % 2 == 0) secondary else primary, 220)
                canvas.drawCircle(cx + cos(a) * radius, cy + sin(a) * radius, size * 0.018f, fill)
            }
        }

        if (animate && active && isAttachedToWindow) postInvalidateOnAnimation()
    }

    private fun withAlpha(color: Int, alpha: Int) =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
