package ca.seansarrasin.level.math

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameWatchdogTest {

    @Test
    fun `no warning before the deadline`() {
        val w = FrameWatchdog(timeoutMs = 2_000)
        w.arm(1_000)
        assertFalse(w.poll(1_000))
        assertFalse(w.poll(2_999))
    }

    @Test
    fun `warning fires at the deadline exactly once`() {
        val w = FrameWatchdog(timeoutMs = 2_000)
        w.arm(1_000)
        assertTrue(w.poll(3_000))
        assertFalse(w.poll(3_001))
        assertFalse(w.poll(10_000))
    }

    @Test
    fun `a frame before the deadline silences the warning`() {
        val w = FrameWatchdog(timeoutMs = 2_000)
        w.arm(0)
        w.noteFrame()
        assertTrue(w.isFlowing)
        assertFalse(w.poll(2_000))
        assertFalse(w.poll(60_000))
    }

    @Test
    fun `unarmed watchdog never warns`() {
        val w = FrameWatchdog(timeoutMs = 2_000)
        assertFalse(w.poll(999_999))
    }

    @Test
    fun `re-arming resets the deadline and the warning`() {
        val w = FrameWatchdog(timeoutMs = 2_000)
        w.arm(0)
        assertTrue(w.poll(2_000))
        w.arm(5_000)
        assertFalse(w.isFlowing)
        assertFalse(w.poll(6_999))
        assertTrue(w.poll(7_000))
    }

    @Test
    fun `disarm cancels a pending warning`() {
        val w = FrameWatchdog(timeoutMs = 2_000)
        w.arm(0)
        w.disarm()
        assertFalse(w.poll(5_000))
    }
}
