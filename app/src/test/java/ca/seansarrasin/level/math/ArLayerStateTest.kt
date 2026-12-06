package ca.seansarrasin.level.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArLayerStateTest {

    @Test
    fun `all layers are on by default`() {
        val s = ArLayerState()
        assertTrue(s.isOn(ArLayer.LINE))
        assertTrue(s.isOn(ArLayer.STUDS))
        assertTrue(s.isOn(ArLayer.MEASURE))
    }

    @Test
    fun `toggling one layer leaves the others untouched`() {
        val s = ArLayerState().toggled(ArLayer.STUDS)
        assertTrue(s.isOn(ArLayer.LINE))
        assertFalse(s.isOn(ArLayer.STUDS))
        assertTrue(s.isOn(ArLayer.MEASURE))
    }

    @Test
    fun `toggling twice restores the layer`() {
        val s = ArLayerState().toggled(ArLayer.LINE).toggled(ArLayer.LINE)
        assertEquals(ArLayerState(), s)
    }

    @Test
    fun `withOn forces a layer on and is idempotent`() {
        val off = ArLayerState().toggled(ArLayer.MEASURE)
        assertFalse(off.isOn(ArLayer.MEASURE))
        val on = off.withOn(ArLayer.MEASURE)
        assertTrue(on.isOn(ArLayer.MEASURE))
        assertEquals(on, on.withOn(ArLayer.MEASURE))
    }
}
