package ca.seansarrasin.level.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideProgressTest {

    @Test
    fun nextStep_progression() {
        assertEquals(0, GuideProgress.nextStep(emptySet(), 4))
        assertEquals(2, GuideProgress.nextStep(setOf(0, 1), 4))
        assertEquals(1, GuideProgress.nextStep(setOf(0, 2), 4))
        assertEquals(4, GuideProgress.nextStep(setOf(0, 1, 2, 3), 4))
    }

    @Test
    fun isComplete_cases() {
        assertTrue(GuideProgress.isComplete(setOf(0, 1, 2, 3), 4))
        assertFalse(GuideProgress.isComplete(setOf(0, 1, 2), 4))
        assertTrue(GuideProgress.isComplete(emptySet(), 0))
    }

    @Test
    fun fraction_cases() {
        assertEquals(0.5, GuideProgress.fraction(setOf(0, 1), 4), 1e-9)
        assertEquals(0.0, GuideProgress.fraction(emptySet(), 4), 1e-9)
        assertEquals(1.0, GuideProgress.fraction(setOf(0, 1, 2, 3), 4), 1e-9)
        // Out-of-range indices do not count.
        assertEquals(0.25, GuideProgress.fraction(setOf(0, 9), 4), 1e-9)
    }

    @Test
    fun toggle_addsAndRemoves() {
        assertEquals(setOf(1), GuideProgress.toggle(emptySet(), 1))
        assertEquals(emptySet<Int>(), GuideProgress.toggle(setOf(1), 1))
    }

    @Test
    fun encodeDecode_roundTrip() {
        assertEquals("0,2,3", GuideProgress.encode(setOf(3, 0, 2)))
        assertEquals("", GuideProgress.encode(emptySet()))
        assertEquals(setOf(0, 2, 3), GuideProgress.decode("0,2,3"))
        assertEquals(emptySet<Int>(), GuideProgress.decode(null))
        assertEquals(emptySet<Int>(), GuideProgress.decode(""))
        assertEquals(setOf(1), GuideProgress.decode("x,1,"))
    }

    @Test
    fun guides_catalogueShape() {
        assertEquals(4, Guides.ALL.size)
        assertEquals(5, Guides.HANG_PICTURE.steps.size)
        assertEquals(4, Guides.PUT_UP_SHELF.steps.size)
        assertEquals(4, Guides.MOUNT_TV.steps.size)
        assertEquals(3, Guides.HANG_CURTAIN_ROD.steps.size)
        assertTrue(Guides.ALL.all { it.steps.isNotEmpty() })
        assertEquals(Guides.HANG_PICTURE, Guides.byId("hang-picture"))
    }
}
