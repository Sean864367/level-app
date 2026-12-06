package ca.seansarrasin.level.math

import kotlin.math.sqrt

/** Minimal immutable 3-vector for the pure math layer (no Android APIs). */
data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3): Vec3 = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3): Vec3 = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Double): Vec3 = Vec3(x * s, y * s, z * s)

    fun dot(o: Vec3): Double = x * o.x + y * o.y + z * o.z

    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x,
    )

    fun length(): Double = sqrt(x * x + y * y + z * z)

    /** Unit vector in the same direction, or null when (near-)zero length. */
    fun normalized(): Vec3? {
        val len = length()
        if (len < 1e-9) return null
        return Vec3(x / len, y / len, z / len)
    }
}
