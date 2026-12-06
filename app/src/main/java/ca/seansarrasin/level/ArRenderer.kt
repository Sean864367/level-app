package ca.seansarrasin.level

import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import ca.seansarrasin.level.math.ArLayer
import ca.seansarrasin.level.math.FrameWatchdog
import ca.seansarrasin.level.math.StudMath
import ca.seansarrasin.level.math.Vec3
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Minimal ARCore renderer in the hello_ar pattern: camera background
 * quad + world-space line segments (anchored level line, stud map,
 * measure crosses), with world labels projected to screen points for
 * the 2D label overlay. Lines are drawn without depth testing so the
 * mark guides stay visible against the wall.
 */
class ArRenderer(private val listener: Listener) : GLSurfaceView.Renderer {

    interface Listener {
        /** [anchor] is created from the hit on the GL thread when one lands. */
        fun onHitResult(action: ArAction, hit: HitData?, anchor: com.google.ar.core.Anchor?)
        fun onTrackingChanged(state: TrackingState)
        fun onLabels(labels: List<ScreenLabel>)
        fun onSessionError(message: String)

        /** No new camera image within the watchdog window after AR started. */
        fun onNoCameraFrame()

        /** Camera images are flowing (clears a previous no-frame warning). */
        fun onCameraFlowing()
    }

    @Volatile
    var session: Session? = null

    @Volatile
    var displayRotation: Int = 0
    val scene = ArSceneState()

    private val pendingActions = ConcurrentLinkedQueue<ArAction>()
    fun queueAction(action: ArAction) {
        pendingActions.add(action)
    }

    private var viewportWidth = 0
    private var viewportHeight = 0
    private var cameraTextureId = -1
    private var bgProgram = 0
    private var lineProgram = 0
    private var lastTracking: TrackingState? = null
    private var glErrorReported = false

    // Session sync state: the camera texture name and display geometry
    // are (re)applied on the GL thread whenever the session, texture,
    // viewport or rotation changes — surface callbacks alone race with
    // session creation, and a session that never gets the texture name
    // renders a black background while tracking happily.
    private var appliedSession: Session? = null
    private var appliedTextureId = -1
    private var appliedRotation = -1
    private var appliedWidth = -1
    private var appliedHeight = -1

    // No-frame guard (pure timing logic in FrameWatchdog).
    private val frameWatchdog = FrameWatchdog()
    private var lastFrameTimestamp = Long.MIN_VALUE
    private var flowingNotified = false

    /** Start the no-frame countdown; call when an AR session resumes. */
    fun armFrameWatchdog() {
        frameWatchdog.arm(SystemClock.elapsedRealtime())
        lastFrameTimestamp = Long.MIN_VALUE
        flowingNotified = false
    }

    fun disarmFrameWatchdog() {
        frameWatchdog.disarm()
    }

    private val quadCoords: FloatBuffer = floatBuffer(NDC_QUAD)
    private val quadTexCoords: FloatBuffer = floatBuffer(NDC_QUAD)
    private val quadTexInput: FloatBuffer = floatBuffer(NDC_QUAD)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        cameraTextureId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTextureId)
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE,
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE,
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR,
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR,
        )
        bgProgram = buildProgram(BG_VERTEX, BG_FRAGMENT)
        lineProgram = buildProgram(LINE_VERTEX, LINE_FRAGMENT)
        // A fresh texture id invalidates what the frame sync applied;
        // onDrawFrame re-hands the name to the session before update().
        appliedSession = null
        appliedTextureId = -1
        session?.setCameraTextureName(cameraTextureId)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width
        viewportHeight = height
        GLES20.glViewport(0, 0, width, height)
        session?.setDisplayGeometry(displayRotation, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (frameWatchdog.poll(SystemClock.elapsedRealtime())) {
            listener.onNoCameraFrame()
        }
        val session = this.session ?: return
        try {
            syncSession(session)
            val frame = session.update()
            if (frame.timestamp != lastFrameTimestamp) {
                // A fresh camera image actually arrived.
                lastFrameTimestamp = frame.timestamp
                frameWatchdog.noteFrame()
                if (!flowingNotified) {
                    flowingNotified = true
                    listener.onCameraFlowing()
                }
            }
            drawBackground(frame)
            val camera = frame.camera
            val tracking = camera.trackingState
            if (tracking != lastTracking) {
                lastTracking = tracking
                listener.onTrackingChanged(tracking)
            }
            processActions(frame)
            when (tracking) {
                TrackingState.TRACKING -> drawScene(frame, amberTint = false)
                // Tracking is degraded: keep the lines on screen but
                // tint them amber so Sean knows not to trust them.
                TrackingState.PAUSED -> drawScene(frame, amberTint = true)
                TrackingState.STOPPED -> listener.onLabels(emptyList())
            }
        } catch (e: CameraNotAvailableException) {
            listener.onSessionError("Camera not available for AR")
        } catch (e: Exception) {
            listener.onSessionError("AR session error: ${e.message}")
        }
    }

    /**
     * Hand the camera texture name and display geometry to the session
     * whenever they change. Doing this only from the surface callbacks
     * races with session creation (the surface can exist before the
     * session does), which leaves the background texture unfed — a
     * black screen with live tracking.
     */
    private fun syncSession(session: Session) {
        if (cameraTextureId < 0) return
        if (session !== appliedSession || cameraTextureId != appliedTextureId) {
            session.setCameraTextureName(cameraTextureId)
            appliedSession = session
            appliedTextureId = cameraTextureId
            appliedRotation = -1 // force geometry re-apply for this session
        }
        if (viewportWidth > 0 && viewportHeight > 0 &&
            (displayRotation != appliedRotation ||
                viewportWidth != appliedWidth || viewportHeight != appliedHeight)
        ) {
            session.setDisplayGeometry(displayRotation, viewportWidth, viewportHeight)
            appliedRotation = displayRotation
            appliedWidth = viewportWidth
            appliedHeight = viewportHeight
        }
    }

    // ------------------------------------------------------------- background
    private fun drawBackground(frame: Frame) {
        if (bgProgram == 0) return // shader failed; reported via onSessionError
        frame.transformCoordinates2d(
            Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,
            quadTexInput,
            Coordinates2d.TEXTURE_NORMALIZED,
            quadTexCoords,
        )
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(bgProgram)
        val posLoc = GLES20.glGetAttribLocation(bgProgram, "a_Position")
        val texLoc = GLES20.glGetAttribLocation(bgProgram, "a_TexCoord")
        val uniformLoc = GLES20.glGetUniformLocation(bgProgram, "u_Texture")
        quadCoords.position(0)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 0, quadCoords)
        GLES20.glEnableVertexAttribArray(posLoc)
        quadTexCoords.position(0)
        GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 0, quadTexCoords)
        GLES20.glEnableVertexAttribArray(texLoc)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTextureId)
        GLES20.glUniform1i(uniformLoc, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(texLoc)
    }

    // ---------------------------------------------------------------- scene
    private data class Segment(val a: Vec3, val b: Vec3, val rgba: FloatArray)
    private data class WorldLabel(val pos: Vec3, val text: String, val color: Int)

    private fun drawScene(frame: Frame, amberTint: Boolean) {
        val camera = frame.camera
        val proj = FloatArray(16)
        val view = FloatArray(16)
        val mvp = FloatArray(16)
        camera.getProjectionMatrix(proj, 0, 0.1f, 100f)
        camera.getViewMatrix(view, 0)
        Matrix.multiplyMM(mvp, 0, proj, 0, view, 0)

        val segments = mutableListOf<Segment>()
        val labels = mutableListOf<WorldLabel>()
        val up = Vec3(0.0, 1.0, 0.0)

        // Anchored level line: ~2 m centred on the anchor.
        val lineAnchor = scene.lineAnchor
        val lineDir = scene.lineDir
        if (scene.layers.isOn(ArLayer.LINE) && lineAnchor != null && lineDir != null) {
            val c = posePosition(lineAnchor)
            val a = c - lineDir * 1.0
            val b = c + lineDir * 1.0
            segments += Segment(a, b, GREEN)
            labels += WorldLabel(c + up * 0.06, "LEVEL", android.graphics.Color.rgb(120, 255, 150))
            cross(segments, c, 0.05, GREEN)
        }

        // Stud map.
        val studAnchor = scene.studAnchor
        val axisH = scene.studAxisH
        if (scene.layers.isOn(ArLayer.STUDS) && studAnchor != null && axisH != null) {
            val origin = posePosition(studAnchor)
            for (line in scene.studLines) {
                val base = origin + axisH * (line.offsetCm / 100.0)
                val extent = scene.studVerticalExtentM
                val color = when {
                    line.confirmed -> ORANGE
                    line.isEdge -> MAGENTA
                    else -> CYAN
                }
                segments += Segment(base - up * extent, base + up * extent, color)
                val labelColor = when {
                    line.confirmed -> android.graphics.Color.rgb(255, 176, 84)
                    line.isEdge -> android.graphics.Color.rgb(255, 130, 255)
                    else -> android.graphics.Color.rgb(140, 220, 255)
                }
                val text = if (line.offsetCm == 0.0) "REF"
                else StudMath.distanceLabelCm(kotlin.math.abs(line.offsetCm))
                labels += WorldLabel(base + up * (extent + 0.05), text, labelColor)
            }
            cross(segments, origin, 0.05, CYAN)
        }

        // Measure points: small crosses, joined in order.
        val pts = if (scene.layers.isOn(ArLayer.MEASURE)) scene.measurePoints else emptyList()
        for (p in pts) cross(segments, p, 0.06, WHITE)
        for (i in 0 until pts.size - 1) segments += Segment(pts[i], pts[i + 1], WHITE)

        if (amberTint) {
            for (i in segments.indices) {
                segments[i] = segments[i].copy(rgba = AMBER)
            }
            for (i in labels.indices) {
                labels[i] = labels[i].copy(color = android.graphics.Color.rgb(255, 193, 7))
            }
        }
        if (segments.isNotEmpty()) drawSegments(mvp, segments)
        listener.onLabels(labels.mapNotNull { projectLabel(mvp, it) })
    }

    private fun cross(out: MutableList<Segment>, c: Vec3, r: Double, color: FloatArray) {
        out += Segment(c - Vec3(r, 0.0, 0.0), c + Vec3(r, 0.0, 0.0), color)
        out += Segment(c - Vec3(0.0, r, 0.0), c + Vec3(0.0, r, 0.0), color)
        out += Segment(c - Vec3(0.0, 0.0, r), c + Vec3(0.0, 0.0, r), color)
    }

    private fun drawSegments(mvp: FloatArray, segments: List<Segment>) {
        if (lineProgram == 0) return // shader failed; reported via onSessionError
        val verts = FloatArray(segments.size * 2 * 3)
        val colors = FloatArray(segments.size * 2 * 4)
        segments.forEachIndexed { i, seg ->
            verts[i * 6 + 0] = seg.a.x.toFloat()
            verts[i * 6 + 1] = seg.a.y.toFloat()
            verts[i * 6 + 2] = seg.a.z.toFloat()
            verts[i * 6 + 3] = seg.b.x.toFloat()
            verts[i * 6 + 4] = seg.b.y.toFloat()
            verts[i * 6 + 5] = seg.b.z.toFloat()
            for (v in 0..1) {
                colors[(i * 2 + v) * 4 + 0] = seg.rgba[0]
                colors[(i * 2 + v) * 4 + 1] = seg.rgba[1]
                colors[(i * 2 + v) * 4 + 2] = seg.rgba[2]
                colors[(i * 2 + v) * 4 + 3] = seg.rgba[3]
            }
        }
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(lineProgram)
        val posLoc = GLES20.glGetAttribLocation(lineProgram, "a_Position")
        val colLoc = GLES20.glGetAttribLocation(lineProgram, "a_Color")
        val mvpLoc = GLES20.glGetUniformLocation(lineProgram, "u_MVPMatrix")
        GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
        val vb = floatBuffer(verts)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, vb)
        GLES20.glEnableVertexAttribArray(posLoc)
        val cb = floatBuffer(colors)
        GLES20.glVertexAttribPointer(colLoc, 4, GLES20.GL_FLOAT, false, 0, cb)
        GLES20.glEnableVertexAttribArray(colLoc)
        GLES20.glLineWidth(5f)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, segments.size * 2)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(colLoc)
    }

    private fun projectLabel(mvp: FloatArray, label: WorldLabel): ScreenLabel? {
        val p = label.pos
        val clipX = mvp[0] * p.x + mvp[4] * p.y + mvp[8] * p.z + mvp[12]
        val clipY = mvp[1] * p.x + mvp[5] * p.y + mvp[9] * p.z + mvp[13]
        val clipW = mvp[3] * p.x + mvp[7] * p.y + mvp[11] * p.z + mvp[15]
        if (clipW <= 0.01) return null
        val ndcX = clipX / clipW
        val ndcY = clipY / clipW
        if (ndcX < -1.1 || ndcX > 1.1 || ndcY < -1.1 || ndcY > 1.1) return null
        val sx = ((ndcX * 0.5 + 0.5) * viewportWidth).toFloat()
        val sy = ((0.5 - ndcY * 0.5) * viewportHeight).toFloat()
        return ScreenLabel(sx, sy, label.text, label.color)
    }

    private fun posePosition(anchor: com.google.ar.core.Anchor): Vec3 {
        val pose = anchor.pose
        return Vec3(pose.tx().toDouble(), pose.ty().toDouble(), pose.tz().toDouble())
    }

    // --------------------------------------------------------------- actions
    private fun processActions(frame: Frame) {
        while (true) {
            val action = pendingActions.poll() ?: break
            val result = hitTestCenter(frame)
            val anchor = result?.first?.createAnchor()
            listener.onHitResult(action, result?.second, anchor)
        }
    }

    /** Centre-screen hit test: vertical planes first, then any plane, then points. */
    private fun hitTestCenter(frame: Frame): Pair<com.google.ar.core.HitResult, HitData>? {
        if (viewportWidth == 0 || viewportHeight == 0) return null
        val cx = viewportWidth / 2f
        val cy = viewportHeight / 2f
        val hits = frame.hitTest(cx, cy)
        val camPose = frame.camera.pose
        val cameraPos = Vec3(
            camPose.tx().toDouble(), camPose.ty().toDouble(), camPose.tz().toDouble(),
        )
        fun data(
            hit: com.google.ar.core.HitResult, normal: Vec3?, vertical: Boolean,
        ): Pair<com.google.ar.core.HitResult, HitData> {
            val p = hit.hitPose
            return hit to HitData(
                position = Vec3(p.tx().toDouble(), p.ty().toDouble(), p.tz().toDouble()),
                normal = normal,
                isVerticalPlane = vertical,
                cameraPosition = cameraPos,
            )
        }
        // 1) Vertical planes with the pose inside the polygon.
        for (hit in hits) {
            val trackable = hit.trackable
            if (trackable is Plane && trackable.type == Plane.Type.VERTICAL &&
                trackable.isPoseInPolygon(hit.hitPose)
            ) {
                return data(hit, planeNormal(trackable), true)
            }
        }
        // 2) Any plane with the pose inside the polygon.
        for (hit in hits) {
            val trackable = hit.trackable
            if (trackable is Plane && trackable.isPoseInPolygon(hit.hitPose)) {
                return data(hit, planeNormal(trackable), false)
            }
        }
        // 3) Feature points (no plane normal available).
        for (hit in hits) {
            if (hit.trackable is Point) return data(hit, null, false)
        }
        return null
    }

    private fun planeNormal(plane: Plane): Vec3 {
        val y = plane.centerPose.yAxis
        return Vec3(y[0].toDouble(), y[1].toDouble(), y[2].toDouble())
    }

    // ------------------------------------------------------------------ gl
    private fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compile(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        if (vs == 0 || fs == 0) return 0
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            reportGlError("AR shader link failed: $log")
            return 0
        }
        return program
    }

    private fun compile(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            reportGlError("AR shader compile failed: $log")
            return 0
        }
        return shader
    }

    /** Shader failures used to be silent (black screen); surface them once. */
    private fun reportGlError(message: String) {
        if (!glErrorReported) {
            glErrorReported = true
            listener.onSessionError(message)
        }
    }

    private fun floatBuffer(values: FloatArray): FloatBuffer {
        val buf = ByteBuffer.allocateDirect(values.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        buf.put(values)
        buf.position(0)
        return buf
    }

    companion object {
        private val NDC_QUAD = floatArrayOf(-1f, -1f, -1f, 1f, 1f, -1f, 1f, 1f)
        private val GREEN = floatArrayOf(0.25f, 1f, 0.45f, 1f)
        private val AMBER = floatArrayOf(1f, 0.75f, 0.1f, 1f)
        private val CYAN = floatArrayOf(0.35f, 0.85f, 1f, 1f)
        private val ORANGE = floatArrayOf(1f, 0.62f, 0.15f, 1f)
        private val MAGENTA = floatArrayOf(1f, 0.45f, 1f, 1f)
        private val WHITE = floatArrayOf(1f, 1f, 1f, 1f)

        private const val BG_VERTEX = """
            attribute vec4 a_Position;
            attribute vec2 a_TexCoord;
            varying vec2 v_TexCoord;
            void main() {
                gl_Position = a_Position;
                v_TexCoord = a_TexCoord;
            }
        """
        // ES 2.0 context + ESSL 1.00 shader: the extension is
        // GL_OES_EGL_image_external. The _essl3 variant exists only for
        // ESSL 3.00 / ES 3.x — requiring it here fails compilation on
        // spec-conformant drivers and the background stays black.
        private const val BG_FRAGMENT = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES u_Texture;
            varying vec2 v_TexCoord;
            void main() {
                gl_FragColor = texture2D(u_Texture, v_TexCoord);
            }
        """
        private const val LINE_VERTEX = """
            attribute vec4 a_Position;
            attribute vec4 a_Color;
            uniform mat4 u_MVPMatrix;
            varying vec4 v_Color;
            void main() {
                v_Color = a_Color;
                gl_Position = u_MVPMatrix * a_Position;
            }
        """
        private const val LINE_FRAGMENT = """
            precision mediump float;
            varying vec4 v_Color;
            void main() {
                gl_FragColor = v_Color;
            }
        """
    }
}
