package ca.seansarrasin.level

import ca.seansarrasin.level.math.ArLayerState
import ca.seansarrasin.level.math.Vec3
import com.google.ar.core.Anchor

/** One rendered stud line: offset along the wall axis from the reference. */
data class StudLineRender(
    val offsetCm: Double,
    val confirmed: Boolean,
    val isEdge: Boolean,
)

/** A hit-test result distilled for the activity (GL thread -> UI thread). */
data class HitData(
    val position: Vec3,
    /** Plane normal in world coords, or null for non-plane hits. */
    val normal: Vec3?,
    val isVerticalPlane: Boolean,
    val cameraPosition: Vec3,
)

/** Actions the UI queues for the GL thread to perform with a live frame. */
enum class ArAction {
    ANCHOR_LINE, SET_REFERENCE, MARK_OPENING_EDGE, PLACE_CONFIRMED, MEASURE_TAP,
}

/**
 * Shared scene state: written by the activity (and by the renderer when
 * it creates anchors), read by the renderer every frame.
 */
class ArSceneState {
    /** Combined view: which layers render (all on by default). */
    @Volatile var layers: ArLayerState = ArLayerState()

    @Volatile var lineAnchor: Anchor? = null
    @Volatile var lineDir: Vec3? = null

    @Volatile var studAnchor: Anchor? = null
    @Volatile var studAxisH: Vec3? = null
    @Volatile var studLines: List<StudLineRender> = emptyList()
    @Volatile var studVerticalExtentM: Double = 1.1

    @Volatile var measurePoints: List<Vec3> = emptyList()
}
