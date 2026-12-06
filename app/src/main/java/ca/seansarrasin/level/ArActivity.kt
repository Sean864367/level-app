package ca.seansarrasin.level

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import ca.seansarrasin.level.math.ArLayerState
import ca.seansarrasin.level.math.HomeNav
import ca.seansarrasin.level.math.HomeTool
import ca.seansarrasin.level.math.LevelMath
import ca.seansarrasin.level.math.MeasureFlowState
import ca.seansarrasin.level.math.MeasureMath
import ca.seansarrasin.level.math.MeasureStep
import ca.seansarrasin.level.math.StudFlowState
import ca.seansarrasin.level.math.StudMath
import ca.seansarrasin.level.math.StudStep
import ca.seansarrasin.level.math.Vec3
import com.google.ar.core.Anchor
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableException
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * The three AR flows (v1.2): Level (pin the line to the wall), Find
 * studs (two coached steps) and Measure (tap two points). One ARCore
 * session and one combined renderer sit underneath — each flow just
 * switches the other layers off ([ArLayerState]) and shows its own
 * controls, so the bottom nav can swap flows without restarting AR.
 * Everything degrades gracefully: if ARCore is unavailable the
 * screen explains why and the rest of the app keeps working.
 */
class ArActivity : ComponentActivity(), ArRenderer.Listener {

    private lateinit var prefs: LevelPrefs
    private lateinit var glView: GLSurfaceView
    private lateinit var labelView: ArLabelView
    private lateinit var statusView: TextView
    private lateinit var coachView: TextView
    private lateinit var hintView: TextView
    private lateinit var renderer: ArRenderer

    private var session: Session? = null
    private var userRequestedInstall = true
    private var arUnavailableReason: String? = null

    /** Which of the three flows is on screen. */
    private var flow: HomeTool = HomeTool.LEVEL

    // Camera-busy retry: the camera level's CameraX binding releases
    // the camera only when the home screen stops, which happens after
    // this screen resumes — a resume can lose that race. Retry a few
    // times before declaring the camera busy for good.
    private val mainHandler = Handler(Looper.getMainLooper())
    private var cameraRetryCount = 0
    private val sessionRetry = Runnable {
        if (!isFinishing && !isDestroyed && arUnavailableReason == null) {
            ensureSession()
        }
    }

    @Volatile
    private var noFrameHintShown = false

    // ------------------------------------------------------------- stud state
    private var studFlow = StudFlowState()
    private var refOrigin: Vec3? = null
    private var positionsCm: List<Double> = emptyList()
    private val confirmedCm = mutableSetOf<Long>()

    // ---------------------------------------------------------- measure state
    private var measureFlow = MeasureFlowState()

    private val verifyLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                studFlow = studFlow.onMagnetSpike()
                refreshStudUi()
                toast("Spike found. Aim the + at that spot on the wall and tap Place confirmed.")
            }
        }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                showHint("Camera permission is needed for AR mode")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ar)
        prefs = LevelPrefs(this)
        glView = findViewById(R.id.gl_surface)
        labelView = findViewById(R.id.label_view)
        statusView = findViewById(R.id.ar_status)
        coachView = findViewById(R.id.ar_coach)
        hintView = findViewById(R.id.ar_hint)

        renderer = ArRenderer(this)
        glView.preserveEGLContextOnPause = true
        glView.setEGLContextClientVersion(2)
        glView.setRenderer(renderer)
        glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY

        // Target banner (placement target rides along into AR).
        val target = prefs.targetText
        if (!target.isNullOrBlank()) {
            val tv = findViewById<TextView>(R.id.ar_target)
            tv.visibility = View.VISIBLE
            tv.text = "TARGET — $target"
        }

        findViewById<Button>(R.id.btn_anchor).setOnClickListener {
            hideHint()
            renderer.queueAction(ArAction.ANCHOR_LINE)
        }
        findViewById<Button>(R.id.btn_release).setOnClickListener { releaseLineAnchor() }

        findViewById<Button>(R.id.btn_start).setOnClickListener {
            hideHint()
            renderer.queueAction(ArAction.SET_REFERENCE)
        }
        findViewById<Button>(R.id.btn_magnet).setOnClickListener {
            verifyLauncher.launch(Intent(this, StudVerifyActivity::class.java))
        }
        findViewById<Button>(R.id.btn_confirmed).setOnClickListener {
            if (refOrigin == null) {
                toast("Tap Start first")
                return@setOnClickListener
            }
            hideHint()
            renderer.queueAction(ArAction.PLACE_CONFIRMED)
        }
        findViewById<Button>(R.id.btn_stud_over).setOnClickListener { resetStuds() }

        findViewById<Button>(R.id.btn_tap).setOnClickListener {
            hideHint()
            renderer.queueAction(ArAction.MEASURE_TAP)
        }
        findViewById<Button>(R.id.btn_again).setOnClickListener {
            measureFlow = measureFlow.again()
            renderer.scene.measurePoints = emptyList()
            refreshMeasureUi()
            refreshCoach()
        }

        // Bottom nav: Level goes back home (this activity finishes);
        // the other two swap the flow in place over the same session.
        findViewById<Button>(R.id.nav_level).setOnClickListener { finish() }
        findViewById<Button>(R.id.nav_studs).setOnClickListener { switchFlow(HomeTool.FIND_STUDS) }
        findViewById<Button>(R.id.nav_measure).setOnClickListener { switchFlow(HomeTool.MEASURE) }

        // Guide deep links name the flow they need.
        flow = HomeNav.toolForArMode(intent.getStringExtra(EXTRA_MODE))
        renderer.scene.layers = layersFor(flow)
        refreshFlowUi()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    /** Only the current flow's layer renders; the scene stays combined. */
    private fun layersFor(tool: HomeTool): ArLayerState = ArLayerState(
        line = tool == HomeTool.LEVEL,
        studs = tool == HomeTool.FIND_STUDS,
        measure = tool == HomeTool.MEASURE,
    )

    private fun switchFlow(tool: HomeTool) {
        if (tool == flow) return
        flow = tool
        renderer.scene.layers = layersFor(tool)
        refreshFlowUi()
    }

    private fun refreshFlowUi() {
        findViewById<View>(R.id.panel_anchor).visibility =
            if (flow == HomeTool.LEVEL) View.VISIBLE else View.GONE
        findViewById<View>(R.id.panel_studs).visibility =
            if (flow == HomeTool.FIND_STUDS) View.VISIBLE else View.GONE
        findViewById<View>(R.id.panel_measure).visibility =
            if (flow == HomeTool.MEASURE) View.VISIBLE else View.GONE
        bindNavButton(R.id.nav_level, HomeTool.LEVEL)
        bindNavButton(R.id.nav_studs, HomeTool.FIND_STUDS)
        bindNavButton(R.id.nav_measure, HomeTool.MEASURE)
        refreshStudUi()
        refreshMeasureUi()
        refreshCoach()
    }

    private fun bindNavButton(id: Int, tool: HomeTool) {
        findViewById<Button>(id).alpha = if (tool == flow) 1f else 0.55f
    }

    private fun refreshCoach() {
        coachView.text = when (flow) {
            HomeTool.LEVEL ->
                "Aim the + at the wall, then tap Anchor line here. " +
                    "The line stays on the wall while you walk up and mark it."
            HomeTool.FIND_STUDS -> studFlow.coachingText()
            HomeTool.MEASURE -> measureFlow.coachingText()
        }
    }

    private fun refreshStudUi() {
        val started = studFlow.step == StudStep.LINES_SHOWN
        findViewById<Button>(R.id.btn_start).visibility =
            if (started) View.GONE else View.VISIBLE
        findViewById<Button>(R.id.btn_magnet).visibility =
            if (started) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.btn_confirmed).visibility =
            if (studFlow.canPlaceConfirmed) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.btn_stud_over).visibility =
            if (started) View.VISIBLE else View.GONE
        val honest = findViewById<TextView>(R.id.stud_honest)
        honest.visibility = if (started) View.VISIBLE else View.GONE
        if (started) honest.text = StudFlowState.HONEST_LABEL
        val wide = findViewById<Switch>(R.id.switch_wide)
        wide.setOnCheckedChangeListener(null)
        wide.isChecked = studFlow.wideSpacing
        wide.setOnCheckedChangeListener { _, checked ->
            studFlow = studFlow.withWideSpacing(checked)
            if (refOrigin != null) recomputePositions()
        }
    }

    private fun refreshMeasureUi() {
        val done = measureFlow.step == MeasureStep.DONE
        findViewById<Button>(R.id.btn_tap).visibility =
            if (done) View.GONE else View.VISIBLE
        findViewById<Button>(R.id.btn_again).visibility =
            if (done) View.VISIBLE else View.GONE
        val box = findViewById<View>(R.id.measure_result_box)
        val distance = measureFlow.distanceCm
        if (done && distance != null) {
            box.visibility = View.VISIBLE
            findViewById<TextView>(R.id.measure_result_big).text =
                MeasureMath.formatCm(distance)
            findViewById<TextView>(R.id.measure_result_small).text =
                MeasureMath.formatFeetInches(distance)
        } else {
            box.visibility = View.GONE
        }
    }

    private fun resetStuds() {
        renderer.scene.studAnchor?.detach()
        renderer.scene.studAnchor = null
        renderer.scene.studAxisH = null
        renderer.scene.studLines = emptyList()
        refOrigin = null
        positionsCm = emptyList()
        confirmedCm.clear()
        studFlow = studFlow.onStartOver()
        refreshStudUi()
        refreshCoach()
    }

    // ------------------------------------------------------------ lifecycle
    override fun onResume() {
        super.onResume()
        renderer.displayRotation = windowManager.defaultDisplay.rotation
        if (arUnavailableReason == null) {
            ensureSession()
        }
        glView.onResume()
        startLightWatch()
    }

    override fun onPause() {
        stopLightWatch()
        mainHandler.removeCallbacks(sessionRetry)
        renderer.disarmFrameWatchdog()
        glView.onPause()
        try {
            session?.pause()
        } catch (e: Exception) {
            // Session already closed; nothing to pause.
        }
        super.onPause()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(sessionRetry)
        try {
            session?.close()
        } catch (e: Exception) {
            // Already closed.
        }
        session = null
        super.onDestroy()
    }

    private fun ensureSession() {
        if (session != null) {
            try {
                session?.resume()
                renderer.session = session
                cameraRetryCount = 0
                renderer.armFrameWatchdog()
            } catch (e: CameraNotAvailableException) {
                session?.close()
                session = null
                onCameraBusy()
            }
            return
        }
        when (ArCoreApk.getInstance().checkAvailability(this)) {
            ArCoreApk.Availability.SUPPORTED_INSTALLED -> createSession()
            ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED,
            ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD,
            -> {
                try {
                    when (ArCoreApk.getInstance().requestInstall(this, userRequestedInstall)) {
                        ArCoreApk.InstallStatus.INSTALLED -> createSession()
                        ArCoreApk.InstallStatus.INSTALL_REQUESTED -> {
                            userRequestedInstall = false
                            statusView.text = "Installing Google Play Services for AR… reopen this screen when it finishes."
                        }
                    }
                } catch (e: UnavailableException) {
                    arUnavailable("ARCore could not be installed on this device")
                }
            }
            else -> arUnavailable("ARCore isn't supported on this device — the camera level, bubble, hanging guide and jobs still work")
        }
    }

    private fun createSession() {
        var created: Session? = null
        try {
            val s = Session(this)
            created = s
            val config = Config(s)
            config.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
            config.depthMode = if (s.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                Config.DepthMode.AUTOMATIC
            } else {
                Config.DepthMode.DISABLED
            }
            config.focusMode = Config.FocusMode.AUTO
            config.updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
            config.lightEstimationMode = Config.LightEstimationMode.DISABLED
            s.configure(config)
            s.resume()
            session = s
            renderer.session = s
            cameraRetryCount = 0
            renderer.armFrameWatchdog()
            statusView.text = "AR starting… move the phone slowly so it can find the wall"
        } catch (e: UnavailableException) {
            arUnavailable("ARCore isn't available on this device — the other tools still work")
        } catch (e: CameraNotAvailableException) {
            // Almost always the camera level's CameraX binding still
            // letting go of the camera — retry before giving up.
            try {
                created?.close()
            } catch (ignored: Exception) {
                // Never became usable; nothing to release.
            }
            onCameraBusy()
        }
    }

    /**
     * The camera was still held by the previous screen. Retry a few
     * times over ~2.5 s; only then latch the busy message.
     */
    private fun onCameraBusy() {
        if (cameraRetryCount < MAX_CAMERA_RETRIES) {
            cameraRetryCount++
            statusView.text = "Camera is busy — retrying…"
            mainHandler.postDelayed(sessionRetry, CAMERA_RETRY_DELAY_MS)
        } else {
            arUnavailable("The camera is busy — close other camera apps and try again")
        }
    }

    private fun arUnavailable(reason: String) {
        arUnavailableReason = reason
        statusView.text = reason
        showHint(reason)
    }

    // ------------------------------------------------------- renderer events
    override fun onHitResult(action: ArAction, hit: HitData?, anchor: Anchor?) {
        runOnUiThread {
            if (hit == null || anchor == null) {
                showHint("No wall surface found yet — move the phone slowly side to side, or use Hold on the Level screen instead")
                return@runOnUiThread
            }
            hideHint()
            when (action) {
                ArAction.ANCHOR_LINE -> anchorLine(hit, anchor)
                ArAction.SET_REFERENCE -> setReference(hit, anchor)
                ArAction.PLACE_CONFIRMED -> placeConfirmed(hit)
                ArAction.MEASURE_TAP -> measureTap(hit)
            }
        }
    }

    override fun onTrackingChanged(state: TrackingState) {
        runOnUiThread {
            when (state) {
                TrackingState.TRACKING -> {
                    statusView.text = "AR tracking: solid"
                    statusView.setTextColor(0xFF7CFC98.toInt())
                }
                TrackingState.PAUSED -> {
                    statusView.text = "AR tracking: limited — lines shown amber, don't trust them yet"
                    statusView.setTextColor(0xFFFFC107.toInt())
                }
                TrackingState.STOPPED -> {
                    statusView.text = "AR tracking: lost — move the phone slowly to recover"
                    statusView.setTextColor(0xFFEF9A9A.toInt())
                }
            }
        }
    }

    override fun onLabels(labels: List<ScreenLabel>) {
        labelView.labels = labels
    }

    override fun onSessionError(message: String) {
        runOnUiThread { showHint(message) }
    }

    override fun onNoCameraFrame() {
        runOnUiThread {
            noFrameHintShown = true
            showHint("Camera isn't starting for AR — try again, or use Hold on the Level screen")
        }
    }

    override fun onCameraFlowing() {
        runOnUiThread {
            if (noFrameHintShown) {
                noFrameHintShown = false
                hideHint()
            }
        }
    }

    // --------------------------------------------------------------- actions
    /** World-space horizontal direction in the hit plane. */
    private fun lineDirection(hit: HitData): Vec3 {
        val down = Vec3(0.0, -1.0, 0.0)
        val normal = hit.normal ?: run {
            val toCam = hit.cameraPosition - hit.position
            Vec3(toCam.x, 0.0, toCam.z)
        }
        return LevelMath.anchoredLineDirection(down, normal)
            ?: LevelMath.horizontalFallbackDirection(down, normal, Vec3(1.0, 0.0, 0.0))
            ?: Vec3(1.0, 0.0, 0.0)
    }

    private fun anchorLine(hit: HitData, anchor: Anchor) {
        renderer.scene.lineAnchor?.detach()
        renderer.scene.lineAnchor = anchor
        renderer.scene.lineDir = lineDirection(hit)
        toast("Line anchored — walk up to the wall and mark along it")
    }

    private fun releaseLineAnchor() {
        renderer.scene.lineAnchor?.detach()
        renderer.scene.lineAnchor = null
        renderer.scene.lineDir = null
        toast("Anchor released")
    }

    private fun setReference(hit: HitData, anchor: Anchor) {
        renderer.scene.studAnchor?.detach()
        renderer.scene.studAnchor = anchor
        renderer.scene.studAxisH = lineDirection(hit)
        refOrigin = hit.position
        confirmedCm.clear()
        recomputePositions()
        studFlow = studFlow.onReferenceSet()
        refreshStudUi()
        refreshCoach()
        toast("Reference set — predicted studs projected on the wall")
    }

    private fun recomputePositions() {
        // The Start tap is treated as a wall edge/corner, so the
        // layout grid starts one half stud-width in from it.
        val effective = StudMath.effectiveReferenceCm(0.0, isCorner = true)
        positionsCm = StudMath.studPositionsCm(
            effective, studFlow.spacingCm(), STUD_RANGE_MIN_CM, STUD_RANGE_MAX_CM,
        )
        publishStudLines()
    }

    private fun publishStudLines() {
        renderer.scene.studLines = positionsCm.map {
            StudLineRender(it, confirmed = key(it) in confirmedCm, isEdge = false)
        }
    }

    private fun key(cm: Double): Long = cm.roundToLong()

    private fun offsetAlongWall(point: Vec3): Double? {
        val origin = refOrigin ?: return null
        val axis = renderer.scene.studAxisH ?: return null
        return (point - origin).dot(axis) * 100.0
    }

    private fun placeConfirmed(hit: HitData) {
        val offset = offsetAlongWall(hit.position) ?: return
        val snapped = StudMath.snapToNearestCm(offset, positionsCm, toleranceCm = 10.0)
        if (snapped != null) {
            confirmedCm += key(snapped)
            toast("Confirmed stud at ${StudMath.distanceLabelCm(abs(snapped))} from the reference")
        } else {
            positionsCm = (positionsCm + offset).sorted()
            confirmedCm += key(offset)
            toast("New confirmed stud line added")
        }
        publishStudLines()
    }

    private fun measureTap(hit: HitData) {
        if (measureFlow.step == MeasureStep.DONE) {
            toast("Tap Again to measure something else")
            return
        }
        measureFlow = measureFlow.onTap(hit.position)
        renderer.scene.measurePoints = measureFlow.points
        refreshMeasureUi()
        refreshCoach()
    }

    // ----------------------------------------------------------------- misc
    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun showHint(msg: String) {
        hintView.text = msg
        hintView.visibility = View.VISIBLE
    }

    private fun hideHint() {
        hintView.visibility = View.GONE
    }

    // -------------------------------------------------------- low light hint
    private val lightListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val lux = event.values.firstOrNull() ?: return
            if (lux < LOW_LIGHT_LUX) {
                runOnUiThread { showHint("Low light — AR may drift") }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun startLightWatch() {
        val sm = getSystemService(SENSOR_SERVICE) as SensorManager
        sm.getDefaultSensor(Sensor.TYPE_LIGHT)?.let {
            sm.registerListener(lightListener, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    private fun stopLightWatch() {
        val sm = getSystemService(SENSOR_SERVICE) as SensorManager
        sm.unregisterListener(lightListener)
    }

    companion object {
        const val EXTRA_MODE = "ca.seansarrasin.level.extra.AR_MODE"
        private const val LOW_LIGHT_LUX = 8f
        private const val MAX_CAMERA_RETRIES = 10
        private const val CAMERA_RETRY_DELAY_MS = 250L
        private const val STUD_RANGE_MIN_CM = -400.0
        private const val STUD_RANGE_MAX_CM = 400.0
    }
}
