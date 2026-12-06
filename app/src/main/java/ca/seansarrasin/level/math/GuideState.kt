package ca.seansarrasin.level.math

/**
 * Guided-job definitions and step-progression logic (pure;
 * JVM-unit-tested). Persistence (which steps are checked) lives in the
 * app layer; the progression rules live here.
 */
data class GuideStep(
    val title: String,
    val detail: String,
    /** Deep-link target: which app screen this step opens. */
    val target: GuideTarget,
)

enum class GuideTarget {
    PLACEMENT, STUD_MAP, ANCHOR_LINE, CAMERA_MARK, MEASURE_WALL, NONE,
}

data class Guide(
    val id: String,
    val title: String,
    val steps: List<GuideStep>,
)

object Guides {
    val HANG_PICTURE = Guide(
        id = "hang-picture",
        title = "Hang a picture",
        steps = listOf(
            GuideStep(
                "Measure the wall and picture",
                "Enter the wall height and the picture's height (or measure the wall in AR).",
                GuideTarget.MEASURE_WALL,
            ),
            GuideStep(
                "Pick the placement",
                "Choose the eye-level (145 cm) target or the wall-ratio target, then tap Use this target.",
                GuideTarget.PLACEMENT,
            ),
            GuideStep(
                "Check for a stud",
                "Open the stud map: is there a stud near the hanging point? If not, use a wall anchor instead of a screw.",
                GuideTarget.STUD_MAP,
            ),
            GuideStep(
                "Anchor the level line",
                "Measure up from the floor with a tape to the target height, aim the crosshair there and anchor the line to the wall.",
                GuideTarget.ANCHOR_LINE,
            ),
            GuideStep(
                "Mark and hang",
                "Walk up to the wall and mark along the anchored line. Done.",
                GuideTarget.NONE,
            ),
        ),
    )

    val PUT_UP_SHELF = Guide(
        id = "put-up-shelf",
        title = "Put up a shelf",
        steps = listOf(
            GuideStep(
                "Map the studs first",
                "Shelves carry weight: set a reference and mark two studs on the stud map.",
                GuideTarget.STUD_MAP,
            ),
            GuideStep(
                "Pick the shelf height",
                "Above a desk or counter (40-60 cm over the surface) or decorative height (145 cm).",
                GuideTarget.PLACEMENT,
            ),
            GuideStep(
                "Anchor the level line",
                "Anchor the line at the shelf height so the brackets land level.",
                GuideTarget.ANCHOR_LINE,
            ),
            GuideStep(
                "Mark the bracket holes",
                "Mark where the stud lines cross the level line. Done.",
                GuideTarget.NONE,
            ),
        ),
    )

    val MOUNT_TV = Guide(
        id = "mount-tv",
        title = "Mount a TV",
        steps = listOf(
            GuideStep(
                "Pick the placement",
                "TV centre at seated eye level, about 107 cm (42 in) from the floor.",
                GuideTarget.PLACEMENT,
            ),
            GuideStep(
                "Map the studs",
                "Lag bolts must hit studs: set a reference and check the stud map across the mount width.",
                GuideTarget.STUD_MAP,
            ),
            GuideStep(
                "Anchor the level line",
                "Anchor the line at the mount height from the placement target.",
                GuideTarget.ANCHOR_LINE,
            ),
            GuideStep(
                "Mark and mount",
                "Mark the bolt holes on the stud lines along the level line. Done.",
                GuideTarget.NONE,
            ),
        ),
    )

    val HANG_CURTAIN_ROD = Guide(
        id = "hang-curtain-rod",
        title = "Hang a curtain rod",
        steps = listOf(
            GuideStep(
                "Pick the rod height",
                "10-15 cm above the window frame, or halfway between the frame top and the ceiling.",
                GuideTarget.PLACEMENT,
            ),
            GuideStep(
                "Anchor the level line",
                "Measure up to the rod height, aim and anchor the line to the wall.",
                GuideTarget.ANCHOR_LINE,
            ),
            GuideStep(
                "Mark and hang",
                "Mark the bracket positions along the anchored line. Done.",
                GuideTarget.NONE,
            ),
        ),
    )

    val ALL: List<Guide> = listOf(HANG_PICTURE, PUT_UP_SHELF, MOUNT_TV, HANG_CURTAIN_ROD)

    fun byId(id: String): Guide? = ALL.firstOrNull { it.id == id }
}

/** Step-progression rules over a set of completed step indices. */
object GuideProgress {
    /** Index of the first incomplete step, or the step count when all are done. */
    fun nextStep(completed: Set<Int>, stepCount: Int): Int {
        for (i in 0 until stepCount) if (i !in completed) return i
        return stepCount
    }

    fun isComplete(completed: Set<Int>, stepCount: Int): Boolean =
        nextStep(completed, stepCount) >= stepCount

    fun fraction(completed: Set<Int>, stepCount: Int): Double =
        if (stepCount == 0) 1.0 else completed.count { it in 0 until stepCount }.toDouble() / stepCount

    fun toggle(completed: Set<Int>, step: Int): Set<Int> =
        if (step in completed) completed - step else completed + step

    /** Encode progress for storage: "0,2,3" (empty string = none). */
    fun encode(completed: Set<Int>): String = completed.sorted().joinToString(",")

    fun decode(raw: String?): Set<Int> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    }
}
