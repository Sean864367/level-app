package ca.seansarrasin.level.math

import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Pure level/orientation math (no Android APIs; JVM-unit-tested).
 *
 * Frames: vectors are expressed in the Android device frame
 * (x = right along the screen, y = up along the screen, z = out of the
 * screen toward the user). The back camera looks along -z.
 *
 * "Down" is the physical gravity direction (where gravity pulls), e.g.
 * derived from a rotation matrix by [downFromRotationMatrix], or taken
 * from a gravity/accelerometer sensor in device coordinates.
 */
object LevelMath {

    /** Tolerance, in degrees, for the "level" green state. */
    const val LEVEL_TOLERANCE_DEG: Double = 0.1

    /**
     * Gravity (down) direction in device coordinates from a rotation
     * matrix R (float[9] or float[16], as produced by
     * SensorManager.getRotationMatrixFromVector). R maps device coords
     * to world coords (v_world = R * v_device), so world up expressed in
     * device coords is R-transpose applied to (0,0,1) — the third ROW of
     * R — and down is its negation.
     * 9-element: down = (-R[6], -R[7], -R[8]).
     * 16-element: the 3x3 sits at 0,1,2 / 4,5,6 / 8,9,10, so
     * down = (-R[8], -R[9], -R[10]).
     */
    fun downFromRotationMatrix(r: FloatArray): Vec3 {
        require(r.size >= 9) { "rotation matrix needs at least 9 elements" }
        // "+ 0.0" normalizes -0.0 (from negating zero entries) to 0.0.
        return if (r.size >= 16) {
            Vec3(-r[8].toDouble() + 0.0, -r[9].toDouble() + 0.0, -r[10].toDouble() + 0.0)
        } else {
            Vec3(-r[6].toDouble() + 0.0, -r[7].toDouble() + 0.0, -r[8].toDouble() + 0.0)
        }
    }

    /**
     * Angle (degrees, math convention: measured from the image's right
     * axis toward its up axis) of the true horizon line as seen by the
     * camera. [right] and [up] are the image-plane basis vectors in
     * device coordinates for the current display rotation; [forward] is
     * the camera's viewing direction in device coordinates.
     *
     * The horizon direction is down x forward (perpendicular to gravity
     * and to the viewing direction, so it lies in the image plane and is
     * truly horizontal). Returns null when the camera looks almost
     * straight up or down (horizon undefined).
     */
    fun horizonAngleDeg(down: Vec3, forward: Vec3, right: Vec3, up: Vec3): Double? {
        val h = down.cross(forward).normalized() ?: return null
        return Math.toDegrees(atan2(h.dot(up), h.dot(right)))
    }

    /**
     * Image-plane basis (right, up, forward) in device coordinates for a
     * display rotation, for the back camera. [displayRotationDeg] is the
     * clockwise rotation of the display relative to the device's natural
     * (portrait) orientation: 0, 90, 180 or 270.
     */
    fun basisForDisplayRotation(displayRotationDeg: Int): Triple<Vec3, Vec3, Vec3> {
        val forward = Vec3(0.0, 0.0, -1.0)
        return when (((displayRotationDeg % 360) + 360) % 360) {
            90 -> Triple(Vec3(0.0, -1.0, 0.0), Vec3(1.0, 0.0, 0.0), forward)
            180 -> Triple(Vec3(-1.0, 0.0, 0.0), Vec3(0.0, -1.0, 0.0), forward)
            270 -> Triple(Vec3(0.0, 1.0, 0.0), Vec3(-1.0, 0.0, 0.0), forward)
            else -> Triple(Vec3(1.0, 0.0, 0.0), Vec3(0.0, 1.0, 0.0), forward)
        }
    }

    /**
     * Two-axis tilt of the device from flat, in degrees, for bubble mode.
     * Returns (tiltX, tiltY): the signed angle of the device x axis and
     * y axis away from the horizontal plane. Flat face-up gives (0, 0);
     * standing upright in portrait gives tiltY = -90.
     */
    fun bubbleTiltsDeg(down: Vec3): Pair<Double, Double> {
        val len = down.length()
        require(len > 1e-9) { "zero gravity vector" }
        val tx = Math.toDegrees(asin((down.x / len).coerceIn(-1.0, 1.0)))
        val ty = Math.toDegrees(asin((down.y / len).coerceIn(-1.0, 1.0)))
        return Pair(tx, ty)
    }

    /** Apply a calibration offset to a reading, wrapping to (-180, 180]. */
    fun applyOffsetDeg(readingDeg: Double, offsetDeg: Double): Double =
        wrapDeg(readingDeg + offsetDeg)

    /** Wrap an angle in degrees to the (-180, 180] range. */
    fun wrapDeg(deg: Double): Double {
        var d = deg % 360.0
        if (d <= -180.0) d += 360.0
        if (d > 180.0) d -= 360.0
        return d
    }

    /**
     * Flip-average calibration. With the device in place, reading r1 is
     * taken; the device is then rotated 180 degrees in place and reading
     * r2 is taken. A constant sensor bias b shows up as r1 = t + b and
     * r2 = -t + b, so the bias is (r1 + r2) / 2 and the true tilt is
     * (r1 - r2) / 2. Returns the bias; the offset to store is -bias.
     */
    fun flipAverageBiasDeg(reading1Deg: Double, reading2Deg: Double): Double =
        wrapDeg((reading1Deg + reading2Deg) / 2.0)

    /** True tilt recovered by a flip-average pair. */
    fun flipAverageTrueDeg(reading1Deg: Double, reading2Deg: Double): Double =
        wrapDeg((reading1Deg - reading2Deg) / 2.0)

    /** True when |angle| is within the level tolerance. */
    fun isLevel(angleDeg: Double): Boolean = abs(angleDeg) <= LEVEL_TOLERANCE_DEG

    /** Format an angle to 0.1 degree resolution with an explicit sign. */
    fun formatDeg(angleDeg: Double): String {
        val rounded = Math.round(angleDeg * 10.0) / 10.0
        val v = if (rounded == 0.0) 0.0 else rounded // avoid "-0.0"
        return String.format(Locale.US, "%+.1f°", v)
    }

    /**
     * Direction of a level line lying in a wall plane: perpendicular to
     * gravity (truly horizontal) and perpendicular to the plane normal
     * (lies in the plane). Returns null when gravity is (near-)parallel
     * to the normal (e.g. a floor plane), where "the" horizontal
     * in-plane direction is undefined.
     */
    fun anchoredLineDirection(down: Vec3, planeNormal: Vec3): Vec3? =
        down.cross(planeNormal).normalized()

    /**
     * Fallback line direction for a horizontal plane (floor/ceiling):
     * the world-east-ish direction projected into the plane — device
     * x axis made horizontal and in-plane. Used only when
     * [anchoredLineDirection] is degenerate.
     */
    fun horizontalFallbackDirection(down: Vec3, planeNormal: Vec3, deviceX: Vec3): Vec3? {
        val n = planeNormal.normalized() ?: return null
        val d = down.normalized() ?: return null
        // Remove normal and gravity components from deviceX.
        val inPlane = deviceX - n * deviceX.dot(n)
        val horizontal = inPlane - d * inPlane.dot(d)
        return horizontal.normalized()
    }
}

/** One-pole low-pass filter for a scalar stream (jitter damping). */
class LowPassFilter(private val alpha: Double) {
    init {
        require(alpha > 0.0 && alpha <= 1.0) { "alpha must be in (0, 1]" }
    }

    private var value: Double? = null

    /** Feed one sample; returns the filtered value (first sample passes through). */
    fun next(sample: Double): Double {
        val current = value
        val out = if (current == null) sample else current + alpha * (sample - current)
        value = out
        return out
    }

    fun reset() {
        value = null
    }

    val current: Double? get() = value
}

/**
 * Low-pass filter for angles: filters on the unit circle so the
 * +/-180 degree wrap does not cause a swing through zero.
 */
class AngleLowPassFilter(private val alpha: Double) {
    private var sinAvg: Double? = null
    private var cosAvg: Double? = null

    fun next(angleDeg: Double): Double {
        val rad = Math.toRadians(angleDeg)
        val s = kotlin.math.sin(rad)
        val c = kotlin.math.cos(rad)
        val ps = sinAvg
        val pc = cosAvg
        val ns = if (ps == null) s else ps + alpha * (s - ps)
        val nc = if (pc == null) c else pc + alpha * (c - pc)
        sinAvg = ns
        cosAvg = nc
        return Math.toDegrees(atan2(ns, nc))
    }

    fun reset() {
        sinAvg = null
        cosAvg = null
    }
}

/** Small helper: magnitude of a 3-axis sensor reading (e.g. magnetometer uT). */
fun vectorMagnitude(x: Double, y: Double, z: Double): Double = sqrt(x * x + y * y + z * z)
