package ca.seansarrasin.level.math

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeNavTest {

    @Test
    fun `guide deep links map to the three flows`() {
        assertEquals(HomeTool.FIND_STUDS, HomeNav.toolForArMode("STUD"))
        assertEquals(HomeTool.MEASURE, HomeNav.toolForArMode("MEASURE"))
        assertEquals(HomeTool.LEVEL, HomeNav.toolForArMode("LINE"))
    }

    @Test
    fun `missing or unknown modes land on Level`() {
        assertEquals(HomeTool.LEVEL, HomeNav.toolForArMode(null))
        assertEquals(HomeTool.LEVEL, HomeNav.toolForArMode(""))
        assertEquals(HomeTool.LEVEL, HomeNav.toolForArMode("nonsense"))
    }

    @Test
    fun `ar mode strings round trip through the mapping`() {
        for (tool in HomeTool.entries) {
            assertEquals(tool, HomeNav.toolForArMode(HomeNav.arModeFor(tool)))
        }
        assertEquals("LINE", HomeNav.arModeFor(HomeTool.LEVEL))
        assertEquals("STUD", HomeNav.arModeFor(HomeTool.FIND_STUDS))
        assertEquals("MEASURE", HomeNav.arModeFor(HomeTool.MEASURE))
    }
}
