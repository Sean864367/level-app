package ca.seansarrasin.level.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class LevelMathTest {

    private val s = sqrt(2.0) / 2.0 // sin/cos 45 deg
    private val forward = Vec3(0.0, 0.0, -1.0)

    private fun horizon(down: Vec3, rotation: Int = 0): Double? {
        val (right, up, fwd) = LevelMath.basisForDisplayRotation(rotation)
        return LevelMath.horizonAngleDeg(down, fwd, right, up)
    }

    @Test
    fun horizon_uprightPortrait_isZero() {
        assertEquals(0.0, horizon(Vec3(0.0, -1.0, 0.0))!!, 1e-9)
    }

    @Test
    fun horizon_rolledClockwise45_isPlus45() {
        // Phone rolled clockwise (top tilts right): gravity in device
        // coords gains +x; the true horizon rises to the right in frame.
        assertEquals(45.0, horizon(Vec3(s, -s, 0.0))!!, 1e-6)
    }

    @Test
    fun horizon_rolledCounterClockwise45_isMinus45() {
        assertEquals(-45.0, horizon(Vec3(-s, -s, 0.0))!!, 1e-6)
    }

    @Test
    fun horizon_onSide_is90() {
        assertEquals(90.0, horizon(Vec3(1.0, 0.0, 0.0))!!, 1e-9)
    }

    @Test
    fun horizon_landscapeLevel_isZero() {
        // Device rotated 90 deg CCW (display rotation 90), held level:
        // gravity points along device -x.
        assertEquals(0.0, horizon(Vec3(-1.0, 0.0, 0.0), rotation = 90)!!, 1e-9)
    }

    @Test
    fun horizon_lookingStraightDown_isNull() {
        assertNull(LevelMath.horizonAngleDeg(Vec3(0.0, 0.0, -1.0), forward, Vec3(1.0, 0.0, 0.0), Vec3(0.0, 1.0, 0.0)))
    }

    @Test
    fun downFromRotationMatrix_identity9() {
        val r = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        assertEquals(Vec3(0.0, 0.0, -1.0), LevelMath.downFromRotationMatrix(r))
    }

    @Test
    fun downFromRotationMatrix_identity16() {
        val r = FloatArray(16)
        r[0] = 1f; r[5] = 1f; r[10] = 1f; r[15] = 1f
        assertEquals(Vec3(0.0, 0.0, -1.0), LevelMath.downFromRotationMatrix(r))
    }

    @Test
    fun downFromRotationMatrix_uprightPortrait() {
        // Device upright in portrait: device x -> world x, device y ->
        // world up, device z -> world -y (toward the user, south).
        val r9 = floatArrayOf(
            1f, 0f, 0f,
            0f, 0f, -1f,
            0f, 1f, 0f,
        )
        assertEquals(Vec3(0.0, -1.0, 0.0), LevelMath.downFromRotationMatrix(r9))
        val r16 = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 0f, -1f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f,
        )
        assertEquals(Vec3(0.0, -1.0, 0.0), LevelMath.downFromRotationMatrix(r16))
    }

    @Test
    fun bubble_flat_isZeroZero() {
        val (tx, ty) = LevelMath.bubbleTiltsDeg(Vec3(0.0, 0.0, -9.81))
        assertEquals(0.0, tx, 1e-9)
        assertEquals(0.0, ty, 1e-9)
    }

    @Test
    fun bubble_uprightPortrait_tiltYminus90() {
        val (_, ty) = LevelMath.bubbleTiltsDeg(Vec3(0.0, -9.81, 0.0))
        assertEquals(-90.0, ty, 1e-6)
    }

    @Test
    fun bubble_rightEdgeLifted30_tiltX30() {
        val down = Vec3(9.81 * 0.5, 0.0, -9.81 * sqrt(3.0) / 2.0)
        val (tx, _) = LevelMath.bubbleTiltsDeg(down)
        assertEquals(30.0, tx, 1e-6)
    }

    @Test
    fun wrapDeg_cases() {
        assertEquals(-170.0, LevelMath.wrapDeg(190.0), 1e-9)
        assertEquals(170.0, LevelMath.wrapDeg(-190.0), 1e-9)
        assertEquals(180.0, LevelMath.wrapDeg(180.0), 1e-9)
        assertEquals(180.0, LevelMath.wrapDeg(-180.0), 1e-9)
        assertEquals(0.0, LevelMath.wrapDeg(360.0), 1e-9)
    }

    @Test
    fun applyOffset_wraps() {
        assertEquals(-179.0, LevelMath.applyOffsetDeg(179.0, 2.0), 1e-9)
        assertEquals(3.5, LevelMath.applyOffsetDeg(3.0, 0.5), 1e-9)
    }

    @Test
    fun flipAverage_cancelsConstantBias() {
        // True tilt 5.0 deg, sensor bias +0.3: r1 = 5.3, flipped r2 = -4.7.
        assertEquals(0.3, LevelMath.flipAverageBiasDeg(5.3, -4.7), 1e-9)
        assertEquals(5.0, LevelMath.flipAverageTrueDeg(5.3, -4.7), 1e-9)
        // The stored offset (-bias) corrects a later biased reading.
        val corrected = LevelMath.applyOffsetDeg(5.3, -LevelMath.flipAverageBiasDeg(5.3, -4.7))
        assertEquals(5.0, corrected, 1e-9)
    }

    @Test
    fun flipAverage_nearWrap() {
        assertEquals(0.0, LevelMath.flipAverageBiasDeg(179.0, -179.0), 1e-9)
        assertEquals(179.0, LevelMath.flipAverageTrueDeg(179.0, -179.0), 1e-9)
    }

    @Test
    fun lowPass_firstStepAndConvergence() {
        val f = LowPassFilter(0.5)
        assertEquals(10.0, f.next(10.0), 1e-9) // first sample passes through
        assertEquals(15.0, f.next(20.0), 1e-9)
        assertEquals(17.5, f.next(20.0), 1e-9)
        val g = LowPassFilter(0.2)
        g.next(0.0)
        var v = 0.0
        repeat(200) { v = g.next(10.0) }
        assertEquals(10.0, v, 1e-6)
    }

    @Test
    fun angleLowPass_doesNotSwingThroughZeroAtWrap() {
        val f = AngleLowPassFilter(0.5)
        f.next(179.0)
        var v = 0.0
        repeat(10) { v = f.next(-179.0) }
        assertTrue("expected near +/-180, was $v", kotlin.math.abs(v) > 170.0)
    }

    @Test
    fun formatDeg_cases() {
        assertEquals("+0.0°", LevelMath.formatDeg(0.0))
        assertEquals("+0.0°", LevelMath.formatDeg(-0.04))
        assertEquals("+2.3°", LevelMath.formatDeg(2.34))
        assertEquals("-1.3°", LevelMath.formatDeg(-1.26))
        assertEquals("+45.0°", LevelMath.formatDeg(45.0))
    }

    @Test
    fun isLevel_tolerance() {
        assertTrue(LevelMath.isLevel(0.1))
        assertTrue(LevelMath.isLevel(-0.09))
        assertFalse(LevelMath.isLevel(0.11))
    }

    @Test
    fun anchoredLineDirection_isHorizontalAndInPlane() {
        val down = Vec3(0.0, -1.0, 0.0)
        val normal = Vec3(0.0, 0.0, 1.0)
        val dir = LevelMath.anchoredLineDirection(down, normal)!!
        assertEquals(0.0, dir.dot(down), 1e-9)
        assertEquals(0.0, dir.dot(normal), 1e-9)
        assertEquals(1.0, dir.length(), 1e-9)
    }

    @Test
    fun anchoredLineDirection_floorPlane_isNull() {
        assertNull(LevelMath.anchoredLineDirection(Vec3(0.0, 0.0, -1.0), Vec3(0.0, 0.0, 1.0)))
    }

    @Test
    fun horizontalFallback_forFloorPlane() {
        val dir = LevelMath.horizontalFallbackDirection(
            Vec3(0.0, 0.0, -1.0), Vec3(0.0, 0.0, 1.0), Vec3(1.0, 0.0, 0.0),
        )!!
        assertEquals(Vec3(1.0, 0.0, 0.0), dir)
    }
}
