package ca.seansarrasin.level.math

/** The three composited layers of the combined AR view. */
enum class ArLayer { LINE, STUDS, MEASURE }

/**
 * Which AR layers are shown in the single combined camera view.
 * All layers default ON: a layer renders whenever it is switched on
 * AND its data exists (an anchored line, a laid-out stud map, a
 * measured wall) — the renderer checks the data side.
 */
data class ArLayerState(
    val line: Boolean = true,
    val studs: Boolean = true,
    val measure: Boolean = true,
) {
    fun isOn(layer: ArLayer): Boolean = when (layer) {
        ArLayer.LINE -> line
        ArLayer.STUDS -> studs
        ArLayer.MEASURE -> measure
    }

    fun toggled(layer: ArLayer): ArLayerState = when (layer) {
        ArLayer.LINE -> copy(line = !line)
        ArLayer.STUDS -> copy(studs = !studs)
        ArLayer.MEASURE -> copy(measure = !measure)
    }

    /** Force a layer on (guide deep links land on their layer). */
    fun withOn(layer: ArLayer): ArLayerState = when (layer) {
        ArLayer.LINE -> copy(line = true)
        ArLayer.STUDS -> copy(studs = true)
        ArLayer.MEASURE -> copy(measure = true)
    }
}
