package ca.seansarrasin.level.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerdictTest {

    @Test
    fun `zero angle is level`() {
        val v = Verdict.verdictFor(0.0)
        assertEquals(VerdictKind.LEVEL, v.kind)
        assertEquals("Level ✓", v.headline)
        assertTrue(v.isLevel)
        assertEquals("0.0°", v.degreesText)
    }

    @Test
    fun `exactly at the tolerance still counts as level`() {
        assertEquals(VerdictKind.LEVEL, Verdict.verdictFor(0.5).kind)
        assertEquals(VerdictKind.LEVEL, Verdict.verdictFor(-0.5).kind)
        assertEquals(0.5, Verdict.TOLERANCE_DEG, 0.0)
    }

    @Test
    fun `positive angle means the right side is low`() {
        // Phone/object rolled clockwise: the horizon angle goes
        // positive (see LevelMath convention) and the right side dips.
        val v = Verdict.verdictFor(0.51)
        assertEquals(VerdictKind.RIGHT_LOW, v.kind)
        assertEquals("Tilted — right side low", v.headline)
        assertFalse(v.isLevel)
    }

    @Test
    fun `negative angle means the left side is low`() {
        val v = Verdict.verdictFor(-0.51)
        assertEquals(VerdictKind.LEFT_LOW, v.kind)
        assertEquals("Tilted — left side low", v.headline)
        assertFalse(v.isLevel)
    }

    @Test
    fun `degrees text is absolute and rounded to a tenth`() {
        assertEquals("2.3°", Verdict.verdictFor(2.34).degreesText)
        assertEquals("2.3°", Verdict.verdictFor(-2.34).degreesText)
        assertEquals("12.0°", Verdict.verdictFor(12.04).degreesText)
    }

    @Test
    fun `tiny negative angle never renders as minus zero`() {
        assertEquals("0.0°", Verdict.formatDegrees(-0.04))
        assertEquals("0.0°", Verdict.formatDegrees(0.0))
    }

    @Test
    fun `plumb verdicts use straight and leaning words`() {
        val straight = Verdict.verdictFor(0.3, plumb = true)
        assertEquals(VerdictKind.STRAIGHT, straight.kind)
        assertEquals("Straight ✓", straight.headline)
        assertTrue(straight.isLevel)

        val right = Verdict.verdictFor(1.2, plumb = true)
        assertEquals(VerdictKind.LEANS_RIGHT, right.kind)
        assertEquals("Leaning — top to the right", right.headline)
        assertFalse(right.isLevel)

        val left = Verdict.verdictFor(-1.2, plumb = true)
        assertEquals(VerdictKind.LEANS_LEFT, left.kind)
        assertEquals("Leaning — top to the left", left.headline)
    }

    @Test
    fun `plumb tolerance matches level tolerance`() {
        assertEquals(VerdictKind.STRAIGHT, Verdict.verdictFor(0.5, plumb = true).kind)
        assertEquals(VerdictKind.LEANS_RIGHT, Verdict.verdictFor(0.51, plumb = true).kind)
    }
}
