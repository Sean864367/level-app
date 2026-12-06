package ca.seansarrasin.level

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/** Live magnetometer magnitude graph with a baseline + spike threshold line. */
class MagGraphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val samples = ArrayDeque<Double>()
    var baselineUt: Double? = null
    var thresholdUt: Double = 15.0

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.rgb(140, 220, 255)
    }
    private val thresholdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.rgb(255, 120, 120)
    }
    private val baselinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.rgb(160, 160, 160)
    }

    fun addSample(magnitudeUt: Double) {
        samples.addLast(magnitudeUt)
        while (samples.size > MAX_SAMPLES) samples.removeFirst()
        invalidate()
    }

    fun clear() {
        samples.clear()
        baselineUt = null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawColor(Color.rgb(16, 28, 34))
        if (samples.isEmpty()) return
        // Scale: from 0 to baseline + 3x threshold (or sample max).
        val base = baselineUt ?: 45.0
        val top = maxOf(base + thresholdUt * 3, samples.max() * 1.1)
        fun y(v: Double): Float = h - (v / top).toFloat() * h

        canvas.drawLine(0f, y(base), w, y(base), baselinePaint)
        canvas.drawLine(0f, y(base + thresholdUt), w, y(base + thresholdUt), thresholdPaint)

        val stepX = w / MAX_SAMPLES
        var prevX = 0f
        var prevY = y(samples.first())
        samples.forEachIndexed { i, v ->
            val x = i * stepX
            val yy = y(v)
            if (i > 0) canvas.drawLine(prevX, prevY, x, yy, linePaint)
            prevX = x
            prevY = yy
        }
    }

    companion object {
        private const val MAX_SAMPLES = 240
    }
}
