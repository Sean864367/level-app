package ca.seansarrasin.level.math

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Stud-layout math (pure; JVM-unit-tested). All distances in cm along
 * the wall, measured from the reference feature Sean tapped.
 *
 * These are PREDICTED positions from standard framing layout — the app
 * labels them "probable, not detected" everywhere they appear.
 */
object StudMath {

    /** Framing spacings: 16 in and 24 in on-centre. */
    const val SPACING_16_IN_CM: Double = 40.64
    const val SPACING_24_IN_CM: Double = 60.96

    /** Half the width of a standard 38 mm (2x) stud: corner-face to first stud centre. */
    const val CORNER_CENTRE_OFFSET_CM: Double = 1.9

    fun spacingCm(onCentreInches: Int): Double = PlacementMath.inToCm(onCentreInches.toDouble())

    /**
     * The effective reference position: when Sean taps a corner FACE,
     * the first stud centre sits about one half stud-width (19 mm) in
     * from the corner, so the layout grid starts there. For doorframe,
     * window-frame and outlet references the tapped feature is treated
     * as being at a stud centre already.
     */
    fun effectiveReferenceCm(referenceCm: Double, isCorner: Boolean): Double =
        if (isCorner) referenceCm + CORNER_CENTRE_OFFSET_CM else referenceCm

    /**
     * All predicted stud-centre positions: reference + n * spacing for
     * every integer n (both directions) landing inside [minCm, maxCm],
     * sorted ascending.
     */
    fun studPositionsCm(
        referenceCm: Double,
        spacingCm: Double,
        minCm: Double,
        maxCm: Double,
    ): List<Double> {
        require(spacingCm > 0) { "spacing must be positive" }
        val out = mutableListOf<Double>()
        var n = Math.floor((minCm - referenceCm) / spacingCm).toInt()
        while (true) {
            val pos = referenceCm + n * spacingCm
            if (pos > maxCm + 1e-9) break
            if (pos >= minCm - 1e-9) out += pos
            n++
        }
        return out
    }

    /**
     * Apply a marked opening (door/window): predicted studs strictly
     * inside the opening span are suppressed, and studs are added at
     * both edges (king/jack studs). Result sorted, duplicates removed.
     */
    fun applyOpeningCm(
        positions: List<Double>,
        openingStartCm: Double,
        openingEndCm: Double,
    ): List<Double> {
        val lo = minOf(openingStartCm, openingEndCm)
        val hi = maxOf(openingStartCm, openingEndCm)
        val kept = positions.filter { it <= lo + 1e-9 || it >= hi - 1e-9 }
        return (kept + listOf(lo, hi)).distinctBy { Math.round(it * 100.0) }.sorted()
    }

    /** Nearest candidate within [toleranceCm], or null. */
    fun snapToNearestCm(valueCm: Double, candidates: List<Double>, toleranceCm: Double): Double? =
        candidates.minByOrNull { abs(it - valueCm) }?.takeIf { abs(it - valueCm) <= toleranceCm }

    /** Distance label for a stud line, e.g. "81 cm". */
    fun distanceLabelCm(distanceCm: Double): String = "${distanceCm.roundToInt()} cm"
}

/**
 * Magnetometer spike detection (pure; JVM-unit-tested).
 *
 * A nail or screw head in a stud locally distorts the magnetic field;
 * sweeping the phone along the wall shows a sharp rise in total field
 * magnitude over the ambient baseline.
 */
object MagMath {

    /** Default spike threshold over baseline, in microtesla. */
    const val DEFAULT_SPIKE_THRESHOLD_UT: Double = 15.0

    fun magnitudeUt(x: Double, y: Double, z: Double): Double = vectorMagnitude(x, y, z)

    /** Baseline = mean of the calibration samples taken away from the wall. */
    fun baselineUt(samples: List<Double>): Double {
        require(samples.isNotEmpty()) { "need at least one sample" }
        return samples.average()
    }

    fun isSpike(magnitudeUt: Double, baselineUt: Double, thresholdUt: Double): Boolean =
        magnitudeUt - baselineUt >= thresholdUt

    /**
     * Indices of rising-edge spike crossings in a magnitude series:
     * each index where the value first reaches baseline + threshold
     * after having been below it.
     */
    fun spikeIndices(magnitudes: List<Double>, baselineUt: Double, thresholdUt: Double): List<Int> {
        val out = mutableListOf<Int>()
        var above = false
        for ((i, v) in magnitudes.withIndex()) {
            val nowAbove = isSpike(v, baselineUt, thresholdUt)
            if (nowAbove && !above) out += i
            above = nowAbove
        }
        return out
    }
}
