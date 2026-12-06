package ca.seansarrasin.level.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudFlowTest {

    @Test
    fun `starts at step 1 with 16 inch spacing`() {
        val s = StudFlowState()
        assertEquals(StudStep.SET_REFERENCE, s.step)
        assertEquals(StudMath.SPACING_16_IN_CM, s.spacingCm(), 0.0)
        assertEquals(
            "Step 1 of 2 — Point at one edge of the wall and tap Start.",
            s.coachingText(),
        )
        assertFalse(s.canPlaceConfirmed)
    }

    @Test
    fun `wide switch selects 24 inch spacing`() {
        val s = StudFlowState().withWideSpacing(true)
        assertTrue(s.wideSpacing)
        assertEquals(StudMath.SPACING_24_IN_CM, s.spacingCm(), 0.0)
        assertEquals(StudMath.SPACING_16_IN_CM, s.withWideSpacing(false).spacingCm(), 0.0)
    }

    @Test
    fun `setting the reference moves to step 2`() {
        val s = StudFlowState().onReferenceSet()
        assertEquals(StudStep.LINES_SHOWN, s.step)
        assertEquals(
            "Step 2 of 2 — These lines show where the studs should be. " +
                "Check one with the magnet before you drill.",
            s.coachingText(),
        )
    }

    @Test
    fun `place confirmed is offered only after a magnet spike on step 2`() {
        val step1Spike = StudFlowState().onMagnetSpike()
        assertFalse(step1Spike.canPlaceConfirmed)

        val ready = StudFlowState().onReferenceSet().onMagnetSpike()
        assertTrue(ready.canPlaceConfirmed)

        val noSpike = StudFlowState().onReferenceSet()
        assertFalse(noSpike.canPlaceConfirmed)
    }

    @Test
    fun `start over clears the reference and spike but keeps the spacing choice`() {
        val s = StudFlowState()
            .withWideSpacing(true)
            .onReferenceSet()
            .onMagnetSpike()
            .onStartOver()
        assertEquals(StudStep.SET_REFERENCE, s.step)
        assertFalse(s.magnetChecked)
        assertTrue(s.wideSpacing)
        assertFalse(s.canPlaceConfirmed)
    }

    @Test
    fun `honest label is the exact v1_1 wording`() {
        assertEquals(
            "Probable studs — standard framing layout, not detected. Verify before drilling.",
            StudFlowState.HONEST_LABEL,
        )
    }
}
