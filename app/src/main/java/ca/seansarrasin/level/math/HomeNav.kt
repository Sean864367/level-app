package ca.seansarrasin.level.math

/** The three flows of the v1.2 surface — the three big bottom buttons. */
enum class HomeTool { LEVEL, FIND_STUDS, MEASURE }

/**
 * Mapping between the flows and the AR screen's mode strings (pure;
 * JVM-unit-tested). Guide deep links arrive as mode strings ("STUD",
 * "MEASURE", "LINE"); the Level flow owns the AR anchored line, so
 * "LINE" — and anything missing or unknown — lands on Level.
 */
object HomeNav {

    fun toolForArMode(mode: String?): HomeTool = when (mode) {
        "STUD" -> HomeTool.FIND_STUDS
        "MEASURE" -> HomeTool.MEASURE
        else -> HomeTool.LEVEL
    }

    fun arModeFor(tool: HomeTool): String = when (tool) {
        HomeTool.LEVEL -> "LINE"
        HomeTool.FIND_STUDS -> "STUD"
        HomeTool.MEASURE -> "MEASURE"
    }
}
