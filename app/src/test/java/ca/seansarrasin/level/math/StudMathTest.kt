package ca.seansarrasin.level.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudMathTest {

    private val eps = 1e-6

    @Test
    fun spacing_conversions() {
        assertEquals(40.64, StudMath.spacingCm(16), eps)
        assertEquals(60.96, StudMath.spacingCm(24), eps)
    }

    @Test
    fun positions_bothDirectionsFromReference() {
        val pos = StudMath.studPositionsCm(0.0, StudMath.spacingCm(16), -100.0, 100.0)
        assertEquals(5, pos.size)
        assertEquals(-81.28, pos[0], eps)
        assertEquals(-40.64, pos[1], eps)
        assertEquals(0.0, pos[2], eps)
        assertEquals(40.64, pos[3], eps)
        assertEquals(81.28, pos[4], eps)
    }

    @Test
    fun positions_24in() {
        val pos = StudMath.studPositionsCm(0.0, StudMath.spacingCm(24), 0.0, 130.0)
        assertEquals(listOf(0.0, 60.96, 121.92), pos.map { Math.round(it * 100) / 100.0 })
    }

    @Test
    fun cornerReference_offsetsFirstStudCentre() {
        assertEquals(1.9, StudMath.effectiveReferenceCm(0.0, isCorner = true), eps)
        assertEquals(0.0, StudMath.effectiveReferenceCm(0.0, isCorner = false), eps)
        // From a corner face, the grid starts 19 mm in.
        val ref = StudMath.effectiveReferenceCm(0.0, isCorner = true)
        val pos = StudMath.studPositionsCm(ref, StudMath.spacingCm(16), 0.0, 200.0)
        assertEquals(1.9, pos.first(), eps)
        assertEquals(42.54, pos[1], eps)
        assertEquals(164.46, pos.last(), eps)
    }

    @Test
    fun opening_suppressesInsideAndAddsEdges() {
        val base = StudMath.studPositionsCm(0.0, StudMath.spacingCm(16), -100.0, 200.0)
        val withOpening = StudMath.applyOpeningCm(base, 30.0, 90.0)
        // 40.64 and 81.28 fall inside the opening and are suppressed;
        // edge studs appear at 30 and 90.
        assertEquals(false, withOpening.any { Math.abs(it - 40.64) < eps })
        assertEquals(false, withOpening.any { Math.abs(it - 81.28) < eps })
        assertEquals(true, withOpening.any { Math.abs(it - 30.0) < eps })
        assertEquals(true, withOpening.any { Math.abs(it - 90.0) < eps })
        assertEquals(true, withOpening.any { Math.abs(it - 0.0) < eps })
        assertEquals(true, withOpening.any { Math.abs(it - 121.92) < eps })
        assertEquals(withOpening.sorted(), withOpening)
    }

    @Test
    fun opening_reversedEdges_sameResult() {
        val base = listOf(0.0, 40.64, 81.28)
        assertEquals(
            StudMath.applyOpeningCm(base, 30.0, 90.0),
            StudMath.applyOpeningCm(base, 90.0, 30.0),
        )
    }

    @Test
    fun snapToNearest_withinAndOutsideTolerance() {
        val candidates = listOf(40.64, 81.28)
        assertEquals(40.64, StudMath.snapToNearestCm(45.0, candidates, 10.0)!!, eps)
        assertNull(StudMath.snapToNearestCm(60.0, candidates, 10.0))
        assertNull(StudMath.snapToNearestCm(45.0, emptyList(), 10.0))
    }

    @Test
    fun distanceLabel_rounds() {
        assertEquals("81 cm", StudMath.distanceLabelCm(81.28))
        assertEquals("41 cm", StudMath.distanceLabelCm(40.64))
        assertEquals("0 cm", StudMath.distanceLabelCm(0.0))
    }
}
