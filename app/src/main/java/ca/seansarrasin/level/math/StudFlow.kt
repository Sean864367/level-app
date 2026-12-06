package ca.seansarrasin.level.math

/** The two coached steps of the Find studs flow. */
enum class StudStep { SET_REFERENCE, LINES_SHOWN }

/**
 * Find-studs flow state (pure; JVM-unit-tested).
 *
 * Step 1 sets the reference (the tap is treated as a wall
 * edge/corner — the activity applies the corner rule from
 * [StudMath]); step 2 shows the predicted lines. "Place confirmed"
 * is offered only after the magnet sweep has found a spike. The one
 * setting is the spacing switch: 16″ on-centre by default, 24″ for
 * wider-spaced framing.
 */
data class StudFlowState(
    val step: StudStep = StudStep.SET_REFERENCE,
    val wideSpacing: Boolean = false,
    val magnetChecked: Boolean = false,
) {
    fun spacingCm(): Double = StudMath.spacingCm(if (wideSpacing) 24 else 16)

    fun onReferenceSet(): StudFlowState = copy(step = StudStep.LINES_SHOWN)

    fun onMagnetSpike(): StudFlowState = copy(magnetChecked = true)

    /** Back to step 1; the spacing choice survives (it describes the wall). */
    fun onStartOver(): StudFlowState = StudFlowState(wideSpacing = wideSpacing)

    fun withWideSpacing(wide: Boolean): StudFlowState = copy(wideSpacing = wide)

    /** "Place confirmed" shows only on step 2 after a magnet spike. */
    val canPlaceConfirmed: Boolean
        get() = step == StudStep.LINES_SHOWN && magnetChecked

    fun coachingText(): String = when (step) {
        StudStep.SET_REFERENCE ->
            "Step 1 of 2 — Point at one edge of the wall and tap Start."
        StudStep.LINES_SHOWN ->
            "Step 2 of 2 — These lines show where the studs should be. " +
                "Check one with the magnet before you drill."
    }

    companion object {
        /** The honest label, unchanged since v1.0, shown whenever lines are. */
        const val HONEST_LABEL =
            "Probable studs — standard framing layout, not detected. Verify before drilling."
    }
}
