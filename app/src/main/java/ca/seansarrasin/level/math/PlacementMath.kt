package ca.seansarrasin.level.math

import java.util.Locale

/**
 * Placement-guide math (pure; JVM-unit-tested). All heights in cm from
 * the floor unless stated. Every suggestion carries the rule it came
 * from so the UI can show its working.
 */
object PlacementMath {

    const val CM_PER_INCH: Double = 2.54

    /** Gallery standard: centre of a piece at 145 cm (57 in) from the floor. */
    const val GALLERY_CENTRE_CM: Double = 145.0

    /** Seated eye level for TV centre: 107 cm (42 in) from the floor. */
    const val TV_CENTRE_CM: Double = 107.0

    /** Mirror centre band: 145-152 cm (57-60 in); suggested midpoint. */
    const val MIRROR_CENTRE_MIN_CM: Double = 145.0
    const val MIRROR_CENTRE_MAX_CM: Double = 152.0
    const val MIRROR_CENTRE_CM: Double = 148.5

    /** Decorative floating-shelf height (centre-ish), cm from the floor. */
    const val DECORATIVE_SHELF_CM: Double = 145.0

    /** Wall-ratio variant band for picture centre on tall walls. */
    const val RATIO_MIN_FRACTION: Double = 0.57
    const val RATIO_MAX_FRACTION: Double = 0.60
    const val RATIO_FRACTION: Double = 0.585

    fun cmToIn(cm: Double): Double = cm / CM_PER_INCH
    fun inToCm(inches: Double): Double = inches * CM_PER_INCH

    /** Top edge height from a centre height and the item's height. */
    fun topEdgeFromCentre(centreCm: Double, itemHeightCm: Double): Double =
        centreCm + itemHeightCm / 2.0

    /** Bottom edge height from a centre height and the item's height. */
    fun bottomEdgeFromCentre(centreCm: Double, itemHeightCm: Double): Double =
        centreCm - itemHeightCm / 2.0

    /** Centre height from a bottom edge and the item's height. */
    fun centreFromBottom(bottomCm: Double, itemHeightCm: Double): Double =
        bottomCm + itemHeightCm / 2.0

    /** Picture centre by the wall-ratio method: 57-60% of wall height from the floor. */
    fun ratioCentreCm(wallHeightCm: Double): Double = wallHeightCm * RATIO_FRACTION

    /** Above-furniture rule: bottom edge 15-20 cm above the furniture top; midpoint suggested. */
    fun aboveFurnitureBottomCm(furnitureTopCm: Double): Double = furnitureTopCm + 17.5
    fun aboveFurnitureBottomRangeCm(furnitureTopCm: Double): Pair<Double, Double> =
        Pair(furnitureTopCm + 15.0, furnitureTopCm + 20.0)

    /** Shelf above a desk/counter: 40-60 cm above the surface; midpoint suggested. */
    fun shelfAboveSurfaceCm(surfaceHeightCm: Double): Double = surfaceHeightCm + 50.0
    fun shelfAboveSurfaceRangeCm(surfaceHeightCm: Double): Pair<Double, Double> =
        Pair(surfaceHeightCm + 40.0, surfaceHeightCm + 60.0)

    /** Curtain rod above the window frame: 10-15 cm; midpoint suggested. */
    fun curtainRodAboveFrameCm(frameTopCm: Double): Double = frameTopCm + 12.5
    fun curtainRodAboveFrameRangeCm(frameTopCm: Double): Pair<Double, Double> =
        Pair(frameTopCm + 10.0, frameTopCm + 15.0)

    /** Curtain rod halfway between the window frame top and the ceiling. */
    fun curtainRodHalfwayCm(frameTopCm: Double, ceilingHeightCm: Double): Double =
        (frameTopCm + ceilingHeightCm) / 2.0

    /** "178 cm (70.1 in)" style dual-unit label. */
    fun formatCm(cm: Double): String =
        String.format(Locale.US, "%.0f cm (%.1f in)", cm, cmToIn(cm))

    /** "178 cm" compact label. */
    fun formatCmShort(cm: Double): String = String.format(Locale.US, "%.0f cm", cm)
}

/** One placement suggestion: the mark to make plus the rule behind it. */
data class PlacementSuggestion(
    val title: String,
    /** The height (cm from floor) Sean actually marks on the wall. */
    val markHeightCm: Double,
    /** Short description of the mark, e.g. "Top edge". */
    val markLabel: String,
    /** The rule used, shown with the number. */
    val ruleText: String,
)

enum class PlacementType { PICTURE, SHELF, TV, MIRROR, CURTAIN_ROD }

/**
 * Build the suggestions for one placement job. Inputs that do not apply
 * to a type are ignored; missing required inputs yield an empty list.
 *
 * @param wallHeightCm total wall height (floor to ceiling)
 * @param itemHeightCm height of the item being placed (picture, mirror, TV)
 * @param furnitureTopCm top of furniture below the item, if any
 * @param surfaceHeightCm desk/counter surface height (shelf jobs)
 * @param frameTopCm top of the window frame (curtain rod jobs)
 */
fun placementSuggestions(
    type: PlacementType,
    wallHeightCm: Double?,
    itemHeightCm: Double?,
    furnitureTopCm: Double?,
    surfaceHeightCm: Double?,
    frameTopCm: Double?,
): List<PlacementSuggestion> {
    val out = mutableListOf<PlacementSuggestion>()
    when (type) {
        PlacementType.PICTURE -> {
            val itemH = itemHeightCm ?: return emptyList()
            if (furnitureTopCm != null) {
                val bottom = PlacementMath.aboveFurnitureBottomCm(furnitureTopCm)
                val range = PlacementMath.aboveFurnitureBottomRangeCm(furnitureTopCm)
                out += PlacementSuggestion(
                    title = "Above furniture",
                    markHeightCm = PlacementMath.topEdgeFromCentre(
                        PlacementMath.centreFromBottom(bottom, itemH), itemH,
                    ),
                    markLabel = "Top edge",
                    ruleText = "Bottom edge 15-20 cm (6-8 in) above the furniture top: " +
                        "bottom at ${PlacementMath.formatCm(bottom)} " +
                        "(range ${PlacementMath.formatCmShort(range.first)}-" +
                        "${PlacementMath.formatCmShort(range.second)}).",
                )
            } else {
                val centre = PlacementMath.GALLERY_CENTRE_CM
                out += PlacementSuggestion(
                    title = "Gallery eye level",
                    markHeightCm = PlacementMath.topEdgeFromCentre(centre, itemH),
                    markLabel = "Top edge",
                    ruleText = "Gallery standard: centre of the piece at 145 cm (57 in) " +
                        "from the floor.",
                )
                if (wallHeightCm != null) {
                    val ratioCentre = PlacementMath.ratioCentreCm(wallHeightCm)
                    out += PlacementSuggestion(
                        title = "Wall ratio (tall walls)",
                        markHeightCm = PlacementMath.topEdgeFromCentre(ratioCentre, itemH),
                        markLabel = "Top edge",
                        ruleText = "Wall-ratio method: centre at 57-60% of the " +
                            "${PlacementMath.formatCmShort(wallHeightCm)} wall height from " +
                            "the floor (used ${(PlacementMath.RATIO_FRACTION * 100).toInt()}%: " +
                            "centre ${PlacementMath.formatCm(ratioCentre)}).",
                    )
                }
            }
        }
        PlacementType.TV -> {
            val itemH = itemHeightCm ?: return emptyList()
            val centre = PlacementMath.TV_CENTRE_CM
            out += PlacementSuggestion(
                title = "Seated eye level",
                markHeightCm = PlacementMath.topEdgeFromCentre(centre, itemH),
                markLabel = "Top edge",
                ruleText = "TV centre at seated eye level, about 107 cm (42 in) from the floor.",
            )
        }
        PlacementType.MIRROR -> {
            val itemH = itemHeightCm ?: return emptyList()
            val centre = PlacementMath.MIRROR_CENTRE_CM
            out += PlacementSuggestion(
                title = "Mirror centre",
                markHeightCm = PlacementMath.topEdgeFromCentre(centre, itemH),
                markLabel = "Top edge",
                ruleText = "Mirror centre at 145-152 cm (57-60 in) from the floor " +
                    "(used ${PlacementMath.formatCm(centre)}).",
            )
        }
        PlacementType.SHELF -> {
            if (surfaceHeightCm != null) {
                val shelf = PlacementMath.shelfAboveSurfaceCm(surfaceHeightCm)
                val range = PlacementMath.shelfAboveSurfaceRangeCm(surfaceHeightCm)
                out += PlacementSuggestion(
                    title = "Above desk / counter",
                    markHeightCm = shelf,
                    markLabel = "Shelf line",
                    ruleText = "Shelf 40-60 cm above the surface: " +
                        "${PlacementMath.formatCm(shelf)} from the floor " +
                        "(range ${PlacementMath.formatCmShort(range.first)}-" +
                        "${PlacementMath.formatCmShort(range.second)}).",
                )
            } else {
                out += PlacementSuggestion(
                    title = "Decorative floating shelf",
                    markHeightCm = PlacementMath.DECORATIVE_SHELF_CM,
                    markLabel = "Shelf line",
                    ruleText = "Decorative floating shelf at about 145 cm (57 in) from " +
                        "the floor, eye level like a picture centre.",
                )
            }
        }
        PlacementType.CURTAIN_ROD -> {
            val frameTop = frameTopCm ?: return emptyList()
            val above = PlacementMath.curtainRodAboveFrameCm(frameTop)
            val range = PlacementMath.curtainRodAboveFrameRangeCm(frameTop)
            out += PlacementSuggestion(
                title = "Above the frame",
                markHeightCm = above,
                markLabel = "Rod line",
                ruleText = "Curtain rod 10-15 cm (4-6 in) above the window frame: " +
                    "${PlacementMath.formatCm(above)} " +
                    "(range ${PlacementMath.formatCmShort(range.first)}-" +
                    "${PlacementMath.formatCmShort(range.second)}).",
            )
            if (wallHeightCm != null) {
                val halfway = PlacementMath.curtainRodHalfwayCm(frameTop, wallHeightCm)
                out += PlacementSuggestion(
                    title = "Halfway to the ceiling",
                    markHeightCm = halfway,
                    markLabel = "Rod line",
                    ruleText = "Halfway between the frame top " +
                        "(${PlacementMath.formatCmShort(frameTop)}) and the ceiling " +
                        "(${PlacementMath.formatCmShort(wallHeightCm)}): " +
                        PlacementMath.formatCm(halfway) + ".",
                )
            }
        }
    }
    return out
}
