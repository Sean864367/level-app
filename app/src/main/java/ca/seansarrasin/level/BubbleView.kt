package ca.seansarrasin.level

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/**
 * Surface bubble level: a bubble in a circle (two-axis) plus horizontal
 * and vertical edge bars. Tilts are corrected degrees; the bubble moves
 * opposite the low side, like a real bubble vial. The sensitive range
 * is +/-10 degrees mapped to the circle radius; beyond that the bubble
 * pins to the rim.
 */
class BubbleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var tiltXDeg: Double = 0.0
        set(v) {
            field = v
            invalidate()
        }
    var tiltYDeg: Double = 0.0
        set(v) {
            field = v
            invalidate()
        }
    var isLevelNow: Boolean = false
        set(v) {
            field = v
            invalidate()
        }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.rgb(180, 200, 210)
    }
    private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.rgb(120, 140, 150)
    }
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(190, 76, 255, 120)
    }
    private val bubbleEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.rgb(0, 120, 60)
    }
    private val barBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.rgb(50, 60, 66)
    }
    private val barFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.rgb(76, 255, 120)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f - 30f
        val radius = min(w, h) / 2f - 50f
        if (radius <= 0) return

        if (isLevelNow) {
            ringPaint.color = Color.rgb(0, 230, 118)
        } else {
            ringPaint.color = Color.rgb(180, 200, 210)
        }
        canvas.drawCircle(cx, cy, radius, ringPaint)
        canvas.drawCircle(cx, cy, radius * 0.18f, targetPaint)
        // Crosshair through the centre.
        canvas.drawLine(cx - radius, cy, cx + radius, cy, targetPaint)
        canvas.drawLine(cx, cy - radius, cx, cy + radius, targetPaint)

        // Bubble position: like a real vial, the bubble floats toward
        // the HIGH side. tiltX > 0 means the +x (right) side is low, so
        // the bubble moves left; canvas y is device -y, which flips the
        // y sign back. Tilt range +/-10 deg maps to the radius.
        val bx = cx - (tiltXDeg.coerceIn(-RANGE, RANGE) / RANGE).toFloat() * radius * 0.82f
        val by = cy + (tiltYDeg.coerceIn(-RANGE, RANGE) / RANGE).toFloat() * radius * 0.82f
        val bubbleR = radius * 0.16f
        canvas.drawCircle(bx, by, bubbleR, bubblePaint)
        canvas.drawCircle(bx, by, bubbleR, bubbleEdge)

        // Edge bars under the circle: horizontal bar for tiltX, drawn as
        // a centre-out fill; a second bar for tiltY.
        val barW = w * 0.7f
        val barX = (w - barW) / 2f
        val barH = 16f
        val barY1 = cy + radius + 28f
        drawBar(canvas, barX, barY1, barW, barH, tiltXDeg)
        drawBar(canvas, barX, barY1 + barH + 14f, barW, barH, tiltYDeg)
    }

    private fun drawBar(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, tiltDeg: Double) {
        canvas.drawRect(x, y, x + w, y + h, barBg)
        val frac = (tiltDeg.coerceIn(-RANGE, RANGE) / RANGE).toFloat()
        val mid = x + w / 2f
        val end = mid + frac * w / 2f
        canvas.drawRect(min(mid, end), y, maxOf(mid, end), y + h, barFill)
        canvas.drawRect(mid - 1.5f, y - 3f, mid + 1.5f, y + h + 3f, barFill)
    }

    companion object {
        private const val RANGE = 10.0
    }
}
