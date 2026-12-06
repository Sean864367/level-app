package ca.seansarrasin.level.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FixAccuracyFlowTest {

    @Test
    fun `prompts are the two plain steps then done`() {
        assertEquals(
            "Hold the phone flat against the wall — or lay it flat on a table — " +
                "and keep it still.",
            FixAccuracyFlow.promptFor(FixStep.HOLD_STILL),
        )
        assertEquals(
            "Now flip it around: turn the phone 180° and hold it in exactly the same spot.",
            FixAccuracyFlow.promptFor(FixStep.FLIP),
        )
        assertEquals("Accuracy fixed ✓", FixAccuracyFlow.promptFor(FixStep.DONE))
    }

    @Test
    fun `one capture button wording serves both readings`() {
        assertEquals("I'm holding it still", FixAccuracyFlow.buttonTextFor(FixStep.HOLD_STILL))
        assertEquals("I'm holding it still", FixAccuracyFlow.buttonTextFor(FixStep.FLIP))
        assertEquals("Done", FixAccuracyFlow.buttonTextFor(FixStep.DONE))
    }

    @Test
    fun `steps advance hold, flip, done and then stay done`() {
        assertEquals(FixStep.FLIP, FixAccuracyFlow.next(FixStep.HOLD_STILL))
        assertEquals(FixStep.DONE, FixAccuracyFlow.next(FixStep.FLIP))
        assertEquals(FixStep.DONE, FixAccuracyFlow.next(FixStep.DONE))
    }

    @Test
    fun `drift hint shows only on low or unreliable sensor accuracy`() {
        // SensorManager accuracy values: 0 unreliable, 1 low, 2 medium, 3 high.
        assertTrue(DriftHint.shouldShow(0))
        assertTrue(DriftHint.shouldShow(1))
        assertFalse(DriftHint.shouldShow(2))
        assertFalse(DriftHint.shouldShow(3))
        assertFalse(DriftHint.shouldShow(-1))
    }
}
