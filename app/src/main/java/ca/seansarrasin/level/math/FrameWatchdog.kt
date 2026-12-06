package ca.seansarrasin.level.math

/**
 * No-frame guard for AR: armed when an AR session is (re)started;
 * if no new camera image has arrived within [timeoutMs], [poll]
 * reports the timeout exactly once so the UI can explain instead of
 * sitting on a silent black screen. Once a frame is noted, the
 * watchdog stays satisfied until it is re-armed. Times are injected
 * (monotonic milliseconds) so the logic is unit-testable.
 */
class FrameWatchdog(private val timeoutMs: Long = DEFAULT_TIMEOUT_MS) {

    private var armedAtMs: Long? = null
    private var frameSeen = false
    private var warned = false

    /** A frame carrying a fresh camera image arrived. */
    val isFlowing: Boolean get() = frameSeen

    fun arm(nowMs: Long) {
        armedAtMs = nowMs
        frameSeen = false
        warned = false
    }

    fun disarm() {
        armedAtMs = null
    }

    fun noteFrame() {
        frameSeen = true
    }

    /** True exactly once: the deadline passed with no frame seen. */
    fun poll(nowMs: Long): Boolean {
        val start = armedAtMs ?: return false
        if (frameSeen || warned) return false
        if (nowMs - start >= timeoutMs) {
            warned = true
            return true
        }
        return false
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 2_000L
    }
}
