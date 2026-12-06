package ca.seansarrasin.level.math

/** The steps of the Fix accuracy flow: hold, flip, done. */
enum class FixStep { HOLD_STILL, FLIP, DONE }

/**
 * Fix-accuracy flow wording and progression (pure; JVM-unit-tested).
 * The flow itself is two captures: hold the phone still, flip it
 * 180°, hold it again — [LevelMath.flipAverageBiasDeg] does the math
 * on the pair. Nothing is stored until the second capture lands.
 */
object FixAccuracyFlow {

    fun promptFor(step: FixStep): String = when (step) {
        FixStep.HOLD_STILL ->
            "Hold the phone flat against the wall — or lay it flat on a table — " +
                "and keep it still."
        FixStep.FLIP ->
            "Now flip it around: turn the phone 180° and hold it in exactly the same spot."
        FixStep.DONE -> "Accuracy fixed ✓"
    }

    fun buttonTextFor(step: FixStep): String = when (step) {
        FixStep.HOLD_STILL, FixStep.FLIP -> "I'm holding it still"
        FixStep.DONE -> "Done"
    }

    fun next(step: FixStep): FixStep = when (step) {
        FixStep.HOLD_STILL -> FixStep.FLIP
        FixStep.FLIP -> FixStep.DONE
        FixStep.DONE -> FixStep.DONE
    }
}

/**
 * When to suggest Fix accuracy on the home screen (pure;
 * JVM-unit-tested). The values mirror SensorManager's accuracy
 * constants (0 = unreliable, 1 = low, 2 = medium, 3 = high); the
 * hint shows only when drift is plausible — low or unreliable —
 * and never blocks anything.
 */
object DriftHint {
    const val ACCURACY_UNRELIABLE: Int = 0
    const val ACCURACY_LOW: Int = 1

    fun shouldShow(accuracy: Int): Boolean =
        accuracy == ACCURACY_UNRELIABLE || accuracy == ACCURACY_LOW
}
