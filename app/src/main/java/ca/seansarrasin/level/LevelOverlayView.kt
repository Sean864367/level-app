package ca.seansarrasin.level

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Overlay drawn on top of the camera preview: the gravity-locked level
 * line (and optional plumb line), centre crosshair.
 *
 * [angleDeg] is the corrected horizon angle in image math convention
 * (degrees from image-right toward image-up). Canvas y points down, so
 * the draw direction negates the sine.
 *
 * When [locked] is true the angle is frozen, the line renders thicker
 * in the locked colour with pencil-mark ticks at the midpoint and
 * quarter points, and the "level" green state no longer applies — the
 * lock is the reference.
 */
class LevelOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var angleDeg: Double = 0.0
        set(v) {
            field = v
            invalidate()
        }

    var showPlumb: Boolean = false
        set(v) {
            field = v
            invalidate()
        }

    var isLevelNow: Boolean = false
        set(v) {
            field = v
            invalidate()
        }

    var locked: Boolean = false
        set(v) {
            field = v
            invalidate()
        }

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(200, 0, 0, 0)
    }
    private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(230, 255, 255, 255)
        strokeWidth = 3f
    }
    private val crossOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(160, 0, 0, 0)
        strokeWidth = 6f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val half = hypot(width.toDouble(), height.toDouble()).toFloat() / 2f

        val rad = Math.toRadians(-angleDeg)
        val dx = cos(rad).toFloat()
        val dy = sin(rad).toFloat()

        val baseColor = when {
            locked -> Color.rgb(255, 193, 7) // amber: the lock is the reference
            isLevelNow -> Color.rgb(0, 230, 118)
            else -> Color.rgb(76, 255, 120)
        }
        linePaint.color = baseColor
        linePaint.strokeWidth = if (locked) 14f else 7f
        outlinePaint.strokeWidth = if (locked) 20f else 12f

        // Level line (outline first for contrast on any wall colour).
        canvas.drawLine(cx - dx * half, cy - dy * half, cx + dx * half, cy + dy * half, outlinePaint)
        canvas.drawLine(cx - dx * half, cy - dy * half, cx + dx * half, cy + dy * half, linePaint)

        if (showPlumb) {
            // Perpendicular to the level line.
            canvas.drawLine(cx + dy * half, cy - dx * half, cx - dy * half, cy + dx * half, outlinePaint)
            canvas.drawLine(cx + dy * half, cy - dx * half, cx - dy * half, cy + dx * half, linePaint)
        }

        if (locked) {
            // Pencil-mark ticks at the midpoint and the two quarter
            // points of the line (the line spans -half..+half).
            val tick = 34f
            val nx = -dy
            val ny = dx
            for (t in listOf(-0.5f, 0f, 0.5f)) {
                val px = cx + dx * half * t
                val py = cy + dy * half * t
                canvas.drawLine(px - nx * tick, py - ny * tick, px + nx * tick, py + ny * tick, outlinePaint)
                canvas.drawLine(px - nx * tick, py - ny * tick, px + nx * tick, py + ny * tick, linePaint)
            }
        }

        // Centre crosshair.
        val arm = 26f
        canvas.drawLine(cx - arm, cy, cx + arm, cy, crossOutline)
        canvas.drawLine(cx, cy - arm, cx, cy + arm, crossOutline)
        canvas.drawLine(cx - arm, cy, cx + arm, cy, crossPaint)
        canvas.drawLine(cx, cy - arm, cx, cy + arm, crossPaint)
    }
}
