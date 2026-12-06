package ca.seansarrasin.level.math

import java.util.Locale
import kotlin.math.abs

/** What the big plain-language verdict on the home screen says. */
enum class VerdictKind {
    LEVEL, RIGHT_LOW, LEFT_LOW,
    STRAIGHT, LEANS_RIGHT, LEANS_LEFT,
}

/** The home-screen verdict: a headline in plain words plus big degrees. */
data class LevelVerdict(
    val kind: VerdictKind,
    val headline: String,
    val degreesText: String,
) {
    val isLevel: Boolean
        get() = kind == VerdictKind.LEVEL || kind == VerdictKind.STRAIGHT
}

/**
 * Plain-language level verdicts (pure; JVM-unit-tested).
 *
 * Sign convention (from [LevelMath.horizonAngleDeg]): a positive
 * corrected angle means the phone — and anything it is held against —
 * has rolled clockwise, so its right side sits low. The plumb reading
 * is the same angle: a positive angle tips the top of the phone to
 * the right.
 *
 * The verdict tolerance (0.5°) is deliberately looser than the
 * precise 0.1° line/feedback threshold in [LevelMath]: the verdict
 * answers "is this good?" in plain words, the line still answers
 * "is this exact?".
 */
object Verdict {

    /** Within this many degrees, the verdict calls it level. */
    const val TOLERANCE_DEG: Double = 0.5

    fun verdictFor(angleDeg: Double, plumb: Boolean = false): LevelVerdict {
        val degreesText = formatDegrees(angleDeg)
        return if (plumb) {
            when {
                abs(angleDeg) <= TOLERANCE_DEG ->
                    LevelVerdict(VerdictKind.STRAIGHT, "Straight ✓", degreesText)
                angleDeg > 0 ->
                    LevelVerdict(VerdictKind.LEANS_RIGHT, "Leaning — top to the right", degreesText)
                else ->
                    LevelVerdict(VerdictKind.LEANS_LEFT, "Leaning — top to the left", degreesText)
            }
        } else {
            when {
                abs(angleDeg) <= TOLERANCE_DEG ->
                    LevelVerdict(VerdictKind.LEVEL, "Level ✓", degreesText)
                angleDeg > 0 ->
                    LevelVerdict(VerdictKind.RIGHT_LOW, "Tilted — right side low", degreesText)
                else ->
                    LevelVerdict(VerdictKind.LEFT_LOW, "Tilted — left side low", degreesText)
            }
        }
    }

    /** "1.2°" — absolute value at 0.1° resolution, never "-0.0°". */
    fun formatDegrees(deg: Double): String {
        val rounded = Math.round(abs(deg) * 10.0) / 10.0
        val v = if (rounded == 0.0) 0.0 else rounded
        return String.format(Locale.US, "%.1f°", v)
    }
}
