package ca.seansarrasin.level.math

import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

/** Two-point distance math and formatting (pure; JVM-unit-tested). */
object MeasureMath {

    /** Straight-line distance between two world points, in cm. */
    fun distanceCm(a: Vec3, b: Vec3): Double = (a - b).length() * 100.0

    /** The huge-type format: "123 cm". */
    fun formatCm(cm: Double): String = "${cm.roundToInt()} cm"

    /** The under-the-headline format: "3 ft 3.4 in". */
    fun formatFeetInches(cm: Double): String {
        val totalIn = PlacementMath.cmToIn(cm)
        var feet = floor(totalIn / 12.0).toInt()
        var inches = Math.round((totalIn - feet * 12.0) * 10.0) / 10.0
        if (inches >= 12.0) { // 11.97+ rounds to 12.0 — carry it
            feet += 1
            inches -= 12.0
        }
        val v = if (inches == 0.0) 0.0 else inches // avoid "-0.0"
        return String.format(Locale.US, "%d ft %.1f in", feet, v)
    }
}

/** The three states of the Measure flow: tap, tap, done. */
enum class MeasureStep { FIRST, SECOND, DONE }

/**
 * Measure flow state (pure; JVM-unit-tested). Two taps on the wall,
 * then the distance. Taps after DONE are ignored until Again resets
 * the flow — a stray tap can never corrupt a finished measurement.
 */
data class MeasureFlowState(
    val step: MeasureStep = MeasureStep.FIRST,
    val firstPoint: Vec3? = null,
    val secondPoint: Vec3? = null,
) {
    /** Points to render (crosses joined by a line), in tap order. */
    val points: List<Vec3> get() = listOfNotNull(firstPoint, secondPoint)

    val distanceCm: Double?
        get() {
            val a = firstPoint ?: return null
            val b = secondPoint ?: return null
            return MeasureMath.distanceCm(a, b)
        }

    fun onTap(point: Vec3): MeasureFlowState = when (step) {
        MeasureStep.FIRST -> copy(step = MeasureStep.SECOND, firstPoint = point)
        MeasureStep.SECOND -> copy(step = MeasureStep.DONE, secondPoint = point)
        MeasureStep.DONE -> this
    }

    fun again(): MeasureFlowState = MeasureFlowState()

    fun coachingText(): String = when (step) {
        MeasureStep.FIRST -> "Aim the + at the first point on the wall, then tap."
        MeasureStep.SECOND -> "First point set. Aim at the second point, then tap."
        MeasureStep.DONE -> "That's the distance. Tap Again to measure something else."
    }
}
