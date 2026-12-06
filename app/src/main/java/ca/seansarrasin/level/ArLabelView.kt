package ca.seansarrasin.level

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/** A text label projected from a world position to a screen point. */
data class ScreenLabel(val x: Float, val y: Float, val text: String, val color: Int)

/** Transparent overlay that draws AR labels (distances, REF, LEVEL) at projected points. */
class ArLabelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    @Volatile
    var labels: List<ScreenLabel> = emptyList()
        set(v) {
            field = v
            postInvalidate()
        }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 34f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        setShadowLayer(6f, 0f, 0f, Color.BLACK)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (label in labels) {
            textPaint.color = label.color
            canvas.drawText(label.text, label.x, label.y, textPaint)
        }
    }
}
