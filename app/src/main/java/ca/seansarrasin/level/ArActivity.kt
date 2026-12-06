package ca.seansarrasin.level

import android.Manifest
import android.app.AlertDialog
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
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import ca.seansarrasin.level.math.ArLayer
import ca.seansarrasin.level.math.ArLayerState
import ca.seansarrasin.level.math.LevelMath
import ca.seansarrasin.level.math.StudMath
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
import kotlin.math.sqrt

/**
 * AR wall tools in ONE combined camera view: the anchored level line,
 * the predicted stud map and the wall-measure readouts composite over
 * the same live feed at the same time. The Line / Studs / Measure
 * buttons are layer toggles (all on by default), not mode switches.
 * Everything degrades gracefully: if ARCore is unavailable the screen
 * explains why and the rest of the app keeps working.
 */
class ArActivity : ComponentActivity(), ArRenderer.Listener {

    private lateinit var prefs: LevelPrefs
    private lateinit var glView: GLSurfaceView
    private lateinit var labelView: ArLabelView
    private lateinit var statusView: TextView
    private lateinit var hintView: TextView
    private lateinit var renderer: ArRenderer

    private var session: Session? = null
    private var userRequestedInstall = true
    private var arUnavailableReason: String? = null

    /** Combined view layers; all on by default. */
    private var layers: ArLayerState = ArLayerState()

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
    private var refOrigin: Vec3? = null
    private var positionsCm: List<Double> = emptyList()
    private val disabledCm = mutableSetOf<Long>()
    private val confirmedCm = mutableSetOf<Long>()
    private val edgeCm = mutableSetOf<Long>()
    private var openingEdge1Cm: Double? = null
    private var wallMinCm: Double? = null
    private var wallMaxCm: Double? = null

    // ---------------------------------------------------------- measure state
    private val measureTaps = mutableListOf<Vec3>()

    private val verifyLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                toast("Spike found. Aim at that spot on the wall and tap Place confirmed.")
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

        findViewById<Spinner>(R.id.ref_spinner).adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            REFERENCE_TYPES.map { it.first },
        )
        findViewById<Spinner>(R.id.spacing_spinner).adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("16 in on-centre", "24 in on-centre"),
        )

        findViewById<Button>(R.id.mode_line).setOnClickListener { toggleLayer(ArLayer.LINE) }
        findViewById<Button>(R.id.mode_stud).setOnClickListener { toggleLayer(ArLayer.STUDS) }
        findViewById<Button>(R.id.mode_measure).setOnClickListener { toggleLayer(ArLayer.MEASURE) }

        findViewById<Button>(R.id.btn_anchor).setOnClickListener {
            hideHint()
            renderer.queueAction(ArAction.ANCHOR_LINE)
        }
        findViewById<Button>(R.id.btn_release).setOnClickListener { releaseLineAnchor() }
        findViewById<Button>(R.id.btn_set_ref).setOnClickListener {
            hideHint()
            renderer.queueAction(ArAction.SET_REFERENCE)
        }
        findViewById<Button>(R.id.btn_opening).setOnClickListener {
            if (refOrigin == null) {
                toast("Set a reference first")
                return@setOnClickListener
            }
            hideHint()
            renderer.queueAction(ArAction.MARK_OPENING_EDGE)
        }
        findViewById<Button>(R.id.btn_lines).setOnClickListener { showLinesDialog() }
        findViewById<Button>(R.id.btn_verify).setOnClickListener {
            verifyLauncher.launch(Intent(this, StudVerifyActivity::class.java))
        }
        findViewById<Button>(R.id.btn_confirmed).setOnClickListener {
            if (refOrigin == null) {
                toast("Set a reference first")
                return@setOnClickListener
            }
            hideHint()
            renderer.queueAction(ArAction.PLACE_CONFIRMED)
        }
        findViewById<Button>(R.id.btn_measure_tap).setOnClickListener {
            hideHint()
            renderer.queueAction(ArAction.MEASURE_TAP)
        }
        findViewById<Button>(R.id.btn_measure_reset).setOnClickListener {
            measureTaps.clear()
            renderer.scene.measurePoints = emptyList()
            findViewById<TextView>(R.id.measure_status).text =
                "Tap the wall's bottom-left corner, then bottom-right, then the top above the first corner."
        }

        // Guide deep links name the layer they need; layers are all on
        // by default, so this just guarantees it.
        layers = when (intent.getStringExtra(EXTRA_MODE)) {
            "STUD" -> layers.withOn(ArLayer.STUDS)
            "MEASURE" -> layers.withOn(ArLayer.MEASURE)
            else -> layers
        }
        renderer.scene.layers = layers
        refreshLayerUi()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun toggleLayer(layer: ArLayer) {
        layers = layers.toggled(layer)
        renderer.scene.layers = layers
        refreshLayerUi()
    }

    /** Toggle buttons show their layer's state; panels follow their layer. */
    private fun refreshLayerUi() {
        bindLayerButton(R.id.mode_line, ArLayer.LINE, "Line")
        bindLayerButton(R.id.mode_stud, ArLayer.STUDS, "Studs")
        bindLayerButton(R.id.mode_measure, ArLayer.MEASURE, "Measure")
        findViewById<View>(R.id.panel_line).visibility =
            if (layers.isOn(ArLayer.LINE)) View.VISIBLE else View.GONE
        findViewById<View>(R.id.panel_stud).visibility =
            if (layers.isOn(ArLayer.STUDS)) View.VISIBLE else View.GONE
        findViewById<View>(R.id.panel_measure).visibility =
            if (layers.isOn(ArLayer.MEASURE)) View.VISIBLE else View.GONE
    }

    private fun bindLayerButton(id: Int, layer: ArLayer, label: String) {
        val button = findViewById<Button>(id)
        val on = layers.isOn(layer)
        button.text = if (on) "$label ✓" else label
        button.alpha = if (on) 1f else 0.45f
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
            else -> arUnavailable("ARCore isn't supported on this device — the camera level, bubble, placement and guides still work")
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
                showHint("No wall surface found yet — move the phone slowly side to side, or use Lock instead")
                return@runOnUiThread
            }
            hideHint()
            when (action) {
                ArAction.ANCHOR_LINE -> anchorLine(hit, anchor)
                ArAction.SET_REFERENCE -> setReference(hit, anchor)
                ArAction.MARK_OPENING_EDGE -> markOpeningEdge(hit)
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
            showHint("Camera isn't starting for AR — try again, or use Lock mode")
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
        disabledCm.clear()
        edgeCm.clear()
        openingEdge1Cm = null
        recomputePositions()
        toast("Reference set — predicted studs projected on the wall")
    }

    private fun selectedSpacingCm(): Double {
        val idx = findViewById<Spinner>(R.id.spacing_spinner).selectedItemPosition
        return StudMath.spacingCm(if (idx == 1) 24 else 16)
    }

    private fun isCornerSelected(): Boolean =
        REFERENCE_TYPES[findViewById<Spinner>(R.id.ref_spinner).selectedItemPosition].second

    private fun recomputePositions() {
        val effective = StudMath.effectiveReferenceCm(0.0, isCornerSelected())
        val min = wallMinCm ?: -400.0
        val max = wallMaxCm ?: 400.0
        var pos = StudMath.studPositionsCm(effective, selectedSpacingCm(), min, max)
        // Re-apply a marked opening if both edges are known.
        if (edgeCm.size == 2) {
            val edges = edgeCm.map { it.toDouble() }.sorted()
            pos = StudMath.applyOpeningCm(pos, edges[0], edges[1])
        }
        positionsCm = pos
        publishStudLines()
    }

    private fun publishStudLines() {
        renderer.scene.studLines = positionsCm
            .filter { key(it) !in disabledCm }
            .map { StudLineRender(it, confirmed = key(it) in confirmedCm, isEdge = key(it) in edgeCm) }
    }

    private fun key(cm: Double): Long = cm.roundToLong()

    private fun offsetAlongWall(point: Vec3): Double? {
        val origin = refOrigin ?: return null
        val axis = renderer.scene.studAxisH ?: return null
        return (point - origin).dot(axis) * 100.0
    }

    private fun markOpeningEdge(hit: HitData) {
        val offset = offsetAlongWall(hit.position) ?: return
        val first = openingEdge1Cm
        if (first == null) {
            openingEdge1Cm = offset
            toast("First opening edge marked — aim at the other edge and tap again")
        } else {
            val lo = minOf(first, offset)
            val hi = maxOf(first, offset)
            edgeCm.clear()
            edgeCm += key(lo)
            edgeCm += key(hi)
            positionsCm = StudMath.applyOpeningCm(positionsCm, lo, hi)
            openingEdge1Cm = null
            publishStudLines()
            toast("Opening marked — studs inside it suppressed, edge studs added")
        }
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

    private fun showLinesDialog() {
        if (positionsCm.isEmpty()) {
            toast("Set a reference first")
            return
        }
        val labels = positionsCm.map { pos ->
            val base = if (pos == 0.0 || abs(pos - StudMath.effectiveReferenceCm(0.0, isCornerSelected())) < 0.01) {
                "Reference line"
            } else {
                StudMath.distanceLabelCm(abs(pos)) + " from reference"
            }
            if (key(pos) in confirmedCm) "$base (confirmed)" else base
        }.toTypedArray()
        val checked = positionsCm.map { key(it) !in disabledCm }.toBooleanArray()
        AlertDialog.Builder(this)
            .setTitle("Stud lines on/off")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                val k = key(positionsCm[which])
                if (isChecked) disabledCm.remove(k) else disabledCm.add(k)
                publishStudLines()
            }
            .setPositiveButton("Done", null)
            .show()
    }

    private fun measureTap(hit: HitData) {
        if (measureTaps.size >= 3) {
            toast("Wall already measured — tap Start over to redo it")
            return
        }
        measureTaps += hit.position
        renderer.scene.measurePoints = measureTaps.toList()
        val status = findViewById<TextView>(R.id.measure_status)
        when (measureTaps.size) {
            1 -> status.text = "Bottom-left corner set. Aim at the bottom-right corner and tap."
            2 -> status.text = "Bottom-right set. Aim at the top above the first corner and tap."
            3 -> finishMeasure(status)
        }
    }

    private fun finishMeasure(status: TextView) {
        val (p1, p2, p3) = measureTaps
        val dx = p2.x - p1.x
        val dz = p2.z - p1.z
        val widthM = sqrt(dx * dx + dz * dz)
        val heightM = abs(p3.y - p1.y)
        prefs.measuredWallHeightCm = heightM * 100.0
        status.text = "Wall: ${formatM(widthM)} wide × ${formatM(heightM)} high. " +
            "Height saved for the Placement guide."
        // Bound the stud map to this wall when a reference exists.
        val axis = renderer.scene.studAxisH
        val origin = refOrigin
        if (axis != null && origin != null) {
            val o1 = (p1 - origin).dot(axis) * 100.0
            val o2 = (p2 - origin).dot(axis) * 100.0
            wallMinCm = minOf(o1, o2)
            wallMaxCm = maxOf(o1, o2)
            recomputePositions()
            toast("Stud map bounded to this wall")
        }
    }

    private fun formatM(m: Double): String = String.format("%.2f m", m)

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
        private val REFERENCE_TYPES = listOf(
            "Wall corner" to true,
            "Doorframe edge" to false,
            "Window frame edge" to false,
            "Electrical outlet" to false,
        )
    }
}
