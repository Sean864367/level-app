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
import ca.seansarrasin.level.math.LevelMath
import ca.seansarrasin.level.math.Vec3

/**
 * Camera level (home screen): live back-camera preview with a
 * gravity-locked level line. HOLD freezes the frame and the line angle
 * and switches the overlay to the marking display.
 */
class MainActivity : ComponentActivity() {

    private lateinit var prefs: LevelPrefs
    private lateinit var feedback: LevelFeedback
    private lateinit var previewView: PreviewView
    private lateinit var frozenView: ImageView
    private lateinit var overlay: LevelOverlayView
    private lateinit var readout: TextView
    private lateinit var holdButton: Button
    private lateinit var plumbButton: Button

    private var provider: OrientationProvider? = null
    private var locked = false
    private var lockedAngleDeg = 0.0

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
        readout = findViewById(R.id.readout)
        holdButton = findViewById(R.id.btn_hold)
        plumbButton = findViewById(R.id.btn_plumb)

        holdButton.setOnClickListener { toggleHold() }
        plumbButton.setOnClickListener {
            overlay.showPlumb = !overlay.showPlumb
            plumbButton.text = if (overlay.showPlumb) "Plumb: on" else "Plumb: off"
        }
        findViewById<Button>(R.id.btn_bubble).setOnClickListener {
            startActivity(Intent(this, BubbleActivity::class.java))
        }
        findViewById<Button>(R.id.btn_placement).setOnClickListener {
            startActivity(Intent(this, PlacementActivity::class.java))
        }
        findViewById<Button>(R.id.btn_ar).setOnClickListener {
            startActivity(Intent(this, ArActivity::class.java))
        }
        findViewById<Button>(R.id.btn_guides).setOnClickListener {
            startActivity(Intent(this, GuidesActivity::class.java))
        }
        findViewById<Button>(R.id.btn_calibrate).setOnClickListener {
            startActivity(Intent(this, CalibrationActivity::class.java))
        }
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
            provider = OrientationProvider(this) { down -> onDown(down) }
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
        val level = LevelMath.isLevel(corrected)
        runOnUiThread {
            if (locked) return@runOnUiThread
            overlay.angleDeg = corrected
            overlay.isLevelNow = level
            readout.text = "Line deviation: ${LevelMath.formatDeg(corrected)}"
            readout.setTextColor(
                if (level) 0xFF00E676.toInt() else 0xFFFFFFFF.toInt(),
            )
        }
        feedback.onLevelState(level)
    }

    private fun toggleHold() {
        if (!locked) {
            val bmp = previewView.bitmap
            if (bmp != null) {
                frozenView.setImageBitmap(bmp)
                frozenView.visibility = View.VISIBLE
            }
            lockedAngleDeg = overlay.angleDeg
            locked = true
            overlay.locked = true
            overlay.isLevelNow = false
            holdButton.text = "Release"
            readout.text = "LOCKED — mark along the line"
            readout.setTextColor(0xFFFFC107.toInt())
        } else {
            locked = false
            overlay.locked = false
            frozenView.visibility = View.GONE
            holdButton.text = "Hold"
        }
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
