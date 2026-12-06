package ca.seansarrasin.level.math

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementMathTest {

    @Test
    fun conversions() {
        assertEquals(1.0, PlacementMath.cmToIn(2.54), 1e-9)
        assertEquals(144.78, PlacementMath.inToCm(57.0), 1e-9)
        assertEquals(25.4, PlacementMath.inToCm(10.0), 1e-9)
    }

    @Test
    fun edgesFromCentre() {
        assertEquals(170.0, PlacementMath.topEdgeFromCentre(145.0, 50.0), 1e-9)
        assertEquals(120.0, PlacementMath.bottomEdgeFromCentre(145.0, 50.0), 1e-9)
        assertEquals(145.0, PlacementMath.centreFromBottom(120.0, 50.0), 1e-9)
    }

    @Test
    fun ratioCentre_usesMidBand() {
        assertEquals(142.74, PlacementMath.ratioCentreCm(244.0), 1e-9)
        val c = PlacementMath.ratioCentreCm(244.0)
        assertTrue(c >= 244.0 * 0.57 && c <= 244.0 * 0.60)
    }

    @Test
    fun aboveFurniture_rule() {
        assertEquals(107.5, PlacementMath.aboveFurnitureBottomCm(90.0), 1e-9)
        val (lo, hi) = PlacementMath.aboveFurnitureBottomRangeCm(90.0)
        assertEquals(105.0, lo, 1e-9)
        assertEquals(110.0, hi, 1e-9)
    }

    @Test
    fun shelfAboveSurface_rule() {
        assertEquals(125.0, PlacementMath.shelfAboveSurfaceCm(75.0), 1e-9)
        val (lo, hi) = PlacementMath.shelfAboveSurfaceRangeCm(75.0)
        assertEquals(115.0, lo, 1e-9)
        assertEquals(135.0, hi, 1e-9)
    }

    @Test
    fun curtainRod_rules() {
        assertEquals(222.5, PlacementMath.curtainRodAboveFrameCm(210.0), 1e-9)
        assertEquals(227.0, PlacementMath.curtainRodHalfwayCm(210.0, 244.0), 1e-9)
    }

    @Test
    fun suggestions_picture_eyeLevelAndRatio() {
        val s = placementSuggestions(
            PlacementType.PICTURE,
            wallHeightCm = 244.0, itemHeightCm = 50.0,
            furnitureTopCm = null, surfaceHeightCm = null, frameTopCm = null,
        )
        assertEquals(2, s.size)
        assertEquals(170.0, s[0].markHeightCm, 1e-9) // top edge = 145 + 25
        assertEquals("Top edge", s[0].markLabel)
        assertEquals(167.74, s[1].markHeightCm, 1e-6) // ratio centre 142.74 + 25
        assertTrue(s[0].ruleText.contains("145 cm"))
    }

    @Test
    fun suggestions_picture_aboveFurnitureWins() {
        val s = placementSuggestions(
            PlacementType.PICTURE,
            wallHeightCm = 244.0, itemHeightCm = 50.0,
            furnitureTopCm = 90.0, surfaceHeightCm = null, frameTopCm = null,
        )
        assertEquals(1, s.size)
        // bottom at 90 + 17.5 = 107.5, top edge = 107.5 + 50 = 157.5
        assertEquals(157.5, s[0].markHeightCm, 1e-9)
        assertTrue(s[0].ruleText.contains("15-20 cm"))
    }

    @Test
    fun suggestions_tv() {
        val s = placementSuggestions(
            PlacementType.TV,
            wallHeightCm = null, itemHeightCm = 60.0,
            furnitureTopCm = null, surfaceHeightCm = null, frameTopCm = null,
        )
        assertEquals(1, s.size)
        assertEquals(137.0, s[0].markHeightCm, 1e-9) // 107 + 30
    }

    @Test
    fun suggestions_mirror() {
        val s = placementSuggestions(
            PlacementType.MIRROR,
            wallHeightCm = null, itemHeightCm = 80.0,
            furnitureTopCm = null, surfaceHeightCm = null, frameTopCm = null,
        )
        assertEquals(1, s.size)
        assertEquals(188.5, s[0].markHeightCm, 1e-9) // 148.5 + 40
    }

    @Test
    fun suggestions_shelf() {
        val above = placementSuggestions(
            PlacementType.SHELF,
            wallHeightCm = null, itemHeightCm = null,
            furnitureTopCm = null, surfaceHeightCm = 75.0, frameTopCm = null,
        )
        assertEquals(1, above.size)
        assertEquals(125.0, above[0].markHeightCm, 1e-9)
        val decorative = placementSuggestions(
            PlacementType.SHELF,
            wallHeightCm = null, itemHeightCm = null,
            furnitureTopCm = null, surfaceHeightCm = null, frameTopCm = null,
        )
        assertEquals(145.0, decorative[0].markHeightCm, 1e-9)
    }

    @Test
    fun suggestions_curtainRod_bothRules() {
        val s = placementSuggestions(
            PlacementType.CURTAIN_ROD,
            wallHeightCm = 244.0, itemHeightCm = null,
            furnitureTopCm = null, surfaceHeightCm = null, frameTopCm = 210.0,
        )
        assertEquals(2, s.size)
        assertEquals(222.5, s[0].markHeightCm, 1e-9)
        assertEquals(227.0, s[1].markHeightCm, 1e-9)
    }

    @Test
    fun suggestions_missingInputs_empty() {
        assertTrue(
            placementSuggestions(
                PlacementType.PICTURE,
                wallHeightCm = 244.0, itemHeightCm = null,
                furnitureTopCm = null, surfaceHeightCm = null, frameTopCm = null,
            ).isEmpty(),
        )
        assertTrue(
            placementSuggestions(
                PlacementType.CURTAIN_ROD,
                wallHeightCm = 244.0, itemHeightCm = null,
                furnitureTopCm = null, surfaceHeightCm = null, frameTopCm = null,
            ).isEmpty(),
        )
    }
}
