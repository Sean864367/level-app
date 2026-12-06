package ca.seansarrasin.level

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import ca.seansarrasin.level.math.DriftHint
import ca.seansarrasin.level.math.HomeNav
import ca.seansarrasin.level.math.HomeTool
import ca.seansarrasin.level.math.LevelMath
import ca.seansarrasin.level.math.Vec3
import ca.seansarrasin.level.math.Verdict

/**
 * Home screen = the Level flow (v1.2): live back-camera preview with a
 * gravity-locked level line and a huge plain-language verdict in the
 * middle ("Level ✓" / "Tilted — right side low" + degrees). HOLD
 * freezes the frame and the line angle for marking. The bottom row is
 * the whole navigation: Level / Find studs / Measure.
 */
class MainActivity : ComponentActivity() {

    private lateinit var prefs: LevelPrefs
    private lateinit var feedback: LevelFeedback
    private lateinit var previewView: PreviewView
    private lateinit var frozenView: ImageView
    private lateinit var overlay: LevelOverlayView
    private lateinit var verdictHeadline: TextView
    private lateinit var verdictDegrees: TextView
    private lateinit var holdButton: Button
    private lateinit var driftHint: TextView

    private var provider: OrientationProvider? = null
    private var locked = false
    private var plumbMode = false
    private var lastCorrectedDeg = 0.0

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera() else {
                Toast.makeText(this, "Camera permission is needed for the camera level", Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        prefs = LevelPrefs(this)
        feedback = LevelFeedback(this, prefs)

        previewView = findViewById(R.id.preview_view)
        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        frozenView = findViewById(R.id.frozen_view)
        overlay = findViewById(R.id.overlay)
        verdictHeadline = findViewById(R.id.verdict_headline)
        verdictDegrees = findViewById(R.id.verdict_degrees)
        holdButton = findViewById(R.id.btn_hold)
        driftHint = findViewById(R.id.drift_hint)

        holdButton.setOnClickListener { toggleHold() }
        findViewById<Button>(R.id.btn_pin).setOnClickListener {
            openAr(HomeTool.LEVEL)
        }
        val plumbSwitch = findViewById<Switch>(R.id.switch_plumb)
        plumbSwitch.setOnCheckedChangeListener { _, checked ->
            plumbMode = checked
            overlay.showPlumb = checked
            showVerdict()
        }
        findViewById<Button>(R.id.btn_guide).setOnClickListener {
            startActivity(Intent(this, PlacementActivity::class.java))
        }
        findViewById<Button>(R.id.btn_fix).setOnClickListener {
            startActivity(Intent(this, FixAccuracyActivity::class.java))
        }
        findViewById<Button>(R.id.btn_bubble).setOnClickListener {
            startActivity(Intent(this, BubbleActivity::class.java))
        }
        // Bottom nav: Level is this screen; the other two open their flow.
        findViewById<Button>(R.id.nav_studs).setOnClickListener { openAr(HomeTool.FIND_STUDS) }
        findViewById<Button>(R.id.nav_measure).setOnClickListener { openAr(HomeTool.MEASURE) }
        findViewById<Button>(R.id.target_clear).setOnClickListener {
            prefs.clearTarget()
            refreshTargetBar()
        }

        // Back navigation rule: this is the root screen, so confirm
        // before leaving the app. Every other screen just goes back.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Leave Wall Level?")
                    .setPositiveButton("Leave") { _, _ -> finish() }
                    .setNegativeButton("Stay", null)
                    .show()
            }
        })

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshTargetBar()
        if (provider == null) {
            provider = OrientationProvider(
                this,
                onAccuracy = { accuracy -> onSensorAccuracy(accuracy) },
            ) { down -> onDown(down) }
        }
        provider?.start()
        startLightWatch()
    }

    override fun onPause() {
        provider?.stop()
        stopLightWatch()
        super.onPause()
    }

    override fun onDestroy() {
        feedback.release()
        super.onDestroy()
    }

    private fun openAr(tool: HomeTool) {
        val intent = Intent(this, ArActivity::class.java)
        intent.putExtra(ArActivity.EXTRA_MODE, HomeNav.arModeFor(tool))
        startActivity(intent)
    }

    /** Low/unreliable fused-sensor accuracy = drift is plausible: hint only. */
    private fun onSensorAccuracy(accuracy: Int) {
        runOnUiThread {
            driftHint.visibility =
                if (DriftHint.shouldShow(accuracy)) View.VISIBLE else View.GONE
        }
    }

    private fun refreshTargetBar() {
        val bar = findViewById<View>(R.id.target_bar)
        val text = prefs.targetText
        if (text.isNullOrBlank()) {
            bar.visibility = View.GONE
        } else {
            bar.visibility = View.VISIBLE
            findViewById<TextView>(R.id.target_text).text = "TARGET — $text"
        }
    }

    private fun displayRotationDeg(): Int = when (windowManager.defaultDisplay.rotation) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> 0
    }

    private fun onDown(down: Vec3) {
        if (locked) return // the lock is the reference; suppress updates
        val (right, up, forward) = LevelMath.basisForDisplayRotation(displayRotationDeg())
        val raw = LevelMath.horizonAngleDeg(down, forward, right, up) ?: return
        val corrected = LevelMath.applyOffsetDeg(raw, prefs.cameraRollOffsetDeg)
        lastCorrectedDeg = corrected
        val precise = LevelMath.isLevel(corrected)
        runOnUiThread {
            if (locked) return@runOnUiThread
            overlay.angleDeg = corrected
            overlay.isLevelNow = precise
            showVerdict()
        }
        feedback.onLevelState(precise)
    }

    /** Render the verdict for the latest reading (or the lock state). */
    private fun showVerdict() {
        if (locked) {
            verdictHeadline.text = "Locked"
            verdictHeadline.setTextColor(0xFFFFC107.toInt())
            verdictDegrees.text = "Mark along the line"
            verdictDegrees.setTextColor(0xFFFFC107.toInt())
            return
        }
        val verdict = Verdict.verdictFor(lastCorrectedDeg, plumb = plumbMode)
        verdictHeadline.text = verdict.headline
        verdictHeadline.setTextColor(
            if (verdict.isLevel) 0xFF00E676.toInt() else 0xFFFFFFFF.toInt(),
        )
        verdictDegrees.text = verdict.degreesText
        verdictDegrees.setTextColor(
            if (verdict.isLevel) 0xFF00E676.toInt() else 0xFFFFFFFF.toInt(),
        )
    }

    private fun toggleHold() {
        if (!locked) {
            val bmp = previewView.bitmap
            if (bmp != null) {
                frozenView.setImageBitmap(bmp)
                frozenView.visibility = View.VISIBLE
            }
            locked = true
            overlay.locked = true
            overlay.isLevelNow = false
            holdButton.text = "Release"
        } else {
            locked = false
            overlay.locked = false
            frozenView.visibility = View.GONE
            holdButton.text = "Hold"
        }
        showVerdict()
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val cameraProvider = future.get()
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_BACK_CAMERA, preview,
                )
            } catch (e: Exception) {
                Toast.makeText(this, "Could not start the camera", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    // -------------------------------------------------------- low light hint
    private var lightSensor: Sensor? = null
    private val lightListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val lux = event.values.firstOrNull() ?: return
            runOnUiThread {
                findViewById<View>(R.id.light_hint).visibility =
                    if (lux < LOW_LIGHT_LUX) View.VISIBLE else View.GONE
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private fun startLightWatch() {
        val sm = getSystemService(SENSOR_SERVICE) as SensorManager
        lightSensor = sm.getDefaultSensor(Sensor.TYPE_LIGHT)
        lightSensor?.let { sm.registerListener(lightListener, it, SensorManager.SENSOR_DELAY_UI) }
    }

    private fun stopLightWatch() {
        val sm = getSystemService(SENSOR_SERVICE) as SensorManager
        sm.unregisterListener(lightListener)
    }

    companion object {
        private const val LOW_LIGHT_LUX = 8f
    }
}
