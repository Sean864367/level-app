package ca.seansarrasin.level.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MagMathTest {

    @Test
    fun magnitude_345() {
        assertEquals(5.0, MagMath.magnitudeUt(3.0, 4.0, 0.0), 1e-9)
        assertEquals(45.0, MagMath.magnitudeUt(0.0, 0.0, 45.0), 1e-9)
    }

    @Test
    fun baseline_isMean() {
        assertEquals(42.0, MagMath.baselineUt(listOf(40.0, 42.0, 44.0)), 1e-9)
    }

    @Test
    fun isSpike_threshold() {
        assertTrue(MagMath.isSpike(60.0, 45.0, 15.0))
        assertFalse(MagMath.isSpike(59.9, 45.0, 15.0))
        assertFalse(MagMath.isSpike(45.0, 45.0, 15.0))
    }

    @Test
    fun spikeIndices_risingEdgesOnly() {
        val series = listOf(45.0, 46.0, 44.0, 70.0, 72.0, 45.0, 46.0, 80.0, 45.0)
        assertEquals(listOf(3, 7), MagMath.spikeIndices(series, 45.0, 15.0))
    }

    @Test
    fun spikeIndices_noneWhenQuiet() {
        val series = listOf(45.0, 47.0, 43.0, 46.0)
        assertTrue(MagMath.spikeIndices(series, 45.0, 15.0).isEmpty())
    }

    @Test
    fun spikeIndices_startsAbove_countsOnce() {
        val series = listOf(80.0, 82.0, 45.0)
        assertEquals(listOf(0), MagMath.spikeIndices(series, 45.0, 15.0))
    }
}
