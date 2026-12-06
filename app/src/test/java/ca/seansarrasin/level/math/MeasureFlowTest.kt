package ca.seansarrasin.level.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MeasureFlowTest {

    @Test
    fun `distance is the straight line between the two points in cm`() {
        // 3-4-5 triangle: legs 0.03 m and 0.04 m -> 0.05 m = 5 cm.
        assertEquals(
            5.0,
            MeasureMath.distanceCm(Vec3(0.0, 0.0, 0.0), Vec3(0.03, 0.04, 0.0)),
            1e-9,
        )
        assertEquals(
            100.0,
            MeasureMath.distanceCm(Vec3(1.0, 2.0, 3.0), Vec3(2.0, 2.0, 3.0)),
            1e-9,
        )
        assertEquals(
            0.0,
            MeasureMath.distanceCm(Vec3(1.0, 1.0, 1.0), Vec3(1.0, 1.0, 1.0)),
            1e-9,
        )
    }

    @Test
    fun `big format is whole centimetres`() {
        assertEquals("123 cm", MeasureMath.formatCm(123.4))
        assertEquals("99 cm", MeasureMath.formatCm(98.6))
        assertEquals("0 cm", MeasureMath.formatCm(0.2))
    }

    @Test
    fun `feet and inches format splits at 12 inches`() {
        assertEquals("3 ft 3.4 in", MeasureMath.formatFeetInches(100.0))
        assertEquals("1 ft 0.0 in", MeasureMath.formatFeetInches(30.48))
        assertEquals("0 ft 3.9 in", MeasureMath.formatFeetInches(10.0))
    }

    @Test
    fun `inches that round up to 12 carry into feet`() {
        // 121.84 cm = 47.9685 in = 3 ft 11.9685 in -> rounds to 4 ft 0.0 in.
        assertEquals("4 ft 0.0 in", MeasureMath.formatFeetInches(121.84))
    }

    @Test
    fun `flow walks first tap, second tap, done`() {
        var s = MeasureFlowState()
        assertEquals(MeasureStep.FIRST, s.step)
        assertEquals(
            "Aim the + at the first point on the wall, then tap.",
            s.coachingText(),
        )
        assertNull(s.distanceCm)

        s = s.onTap(Vec3(0.0, 0.0, 0.0))
        assertEquals(MeasureStep.SECOND, s.step)
        assertEquals(1, s.points.size)
        assertNull(s.distanceCm)
        assertEquals(
            "First point set. Aim at the second point, then tap.",
            s.coachingText(),
        )

        s = s.onTap(Vec3(0.0, 1.5, 0.0))
        assertEquals(MeasureStep.DONE, s.step)
        assertEquals(2, s.points.size)
        assertEquals(150.0, s.distanceCm!!, 1e-9)
        assertEquals(
            "That's the distance. Tap Again to measure something else.",
            s.coachingText(),
        )
    }

    @Test
    fun `taps after done are ignored until Again`() {
        val done = MeasureFlowState()
            .onTap(Vec3(0.0, 0.0, 0.0))
            .onTap(Vec3(1.0, 0.0, 0.0))
        val after = done.onTap(Vec3(9.0, 9.0, 9.0))
        assertEquals(done, after)

        val fresh = done.again()
        assertEquals(MeasureStep.FIRST, fresh.step)
        assertEquals(0, fresh.points.size)
        assertNull(fresh.distanceCm)
    }
}
