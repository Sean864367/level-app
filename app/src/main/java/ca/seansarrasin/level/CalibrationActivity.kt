package ca.seansarrasin.level

import android.os.Bundle
import android.view.Surface
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import ca.seansarrasin.level.math.LevelMath
import ca.seansarrasin.level.math.Vec3

/**
 * Calibration: zero against a known-level surface/line, flip-average
 * bias cancellation, factory reset, plus the beep/vibrate settings and
 * the live raw-vs-corrected readout.
 */
class CalibrationActivity : ComponentActivity() {

    private lateinit var prefs: LevelPrefs
    private lateinit var liveReadings: TextView
    private lateinit var flipStatus: TextView
    private lateinit var flipButton: Button
    private var provider: OrientationProvider? = null

    // Latest raw (uncorrected) readings.
    private var rawRoll = 0.0
    private var rawTiltX = 0.0
    private var rawTiltY = 0.0

    // Flip-average first-step snapshot.
    private var flipFirst: Triple<Double, Double, Double>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_calibration)
        prefs = LevelPrefs(this)
        liveReadings = findViewById(R.id.live_readings)
        flipStatus = findViewById(R.id.flip_status)
        flipButton = findViewById(R.id.btn_flip)

        findViewById<Button>(R.id.btn_zero_camera).setOnClickListener {
            prefs.cameraRollOffsetDeg = -rawRoll
            Toast.makeText(this, "Camera level zeroed here", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btn_zero_bubble).setOnClickListener {
            prefs.bubbleOffsetXDeg = -rawTiltX
            prefs.bubbleOffsetYDeg = -rawTiltY
            Toast.makeText(this, "Bubble level zeroed here", Toast.LENGTH_SHORT).show()
        }
        flipButton.setOnClickListener { onFlipStep() }
        findViewById<Button>(R.id.btn_reset).setOnClickListener {
            prefs.resetCalibration()
            flipFirst = null
            flipButton.text = "Flip-average: measure (step 1 of 2)"
            flipStatus.text = ""
            Toast.makeText(this, "Calibration reset to factory zero", Toast.LENGTH_SHORT).show()
        }

        val vibrateSwitch = findViewById<Switch>(R.id.switch_vibrate)
        vibrateSwitch.isChecked = prefs.vibrateEnabled
        vibrateSwitch.setOnCheckedChangeListener { _, checked -> prefs.vibrateEnabled = checked }
        val beepSwitch = findViewById<Switch>(R.id.switch_beep)
        beepSwitch.isChecked = prefs.beepEnabled
        beepSwitch.setOnCheckedChangeListener { _, checked -> prefs.beepEnabled = checked }
    }

    override fun onResume() {
        super.onResume()
        if (provider == null) {
            provider = OrientationProvider(this) { down -> onDown(down) }
            findViewById<TextView>(R.id.sensor_name).text =
                "Sensor in use: ${provider?.sensorName}"
        }
        provider?.start()
    }

    override fun onPause() {
        provider?.stop()
        super.onPause()
    }

    private fun displayRotationDeg(): Int = when (windowManager.defaultDisplay.rotation) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> 0
    }

    private fun onDown(down: Vec3) {
        val (right, up, forward) = LevelMath.basisForDisplayRotation(displayRotationDeg())
        LevelMath.horizonAngleDeg(down, forward, right, up)?.let { rawRoll = it }
        val (tx, ty) = LevelMath.bubbleTiltsDeg(down)
        rawTiltX = tx
        rawTiltY = ty
        val cRoll = LevelMath.applyOffsetDeg(rawRoll, prefs.cameraRollOffsetDeg)
        val cX = LevelMath.applyOffsetDeg(rawTiltX, prefs.bubbleOffsetXDeg)
        val cY = LevelMath.applyOffsetDeg(rawTiltY, prefs.bubbleOffsetYDeg)
        runOnUiThread {
            liveReadings.text =
                "Camera roll — raw ${LevelMath.formatDeg(rawRoll)} · corrected ${LevelMath.formatDeg(cRoll)}\n" +
                    "Bubble X — raw ${LevelMath.formatDeg(rawTiltX)} · corrected ${LevelMath.formatDeg(cX)}\n" +
                    "Bubble Y — raw ${LevelMath.formatDeg(rawTiltY)} · corrected ${LevelMath.formatDeg(cY)}"
        }
    }

    private fun onFlipStep() {
        val first = flipFirst
        if (first == null) {
            flipFirst = Triple(rawRoll, rawTiltX, rawTiltY)
            flipButton.text = "Flip-average: measure (step 2 of 2)"
            flipStatus.text = "First reading taken. Rotate the phone 180° in place, then tap Measure again."
        } else {
            // Bias per axis = (r1 + r2) / 2; store offset = -bias.
            prefs.cameraRollOffsetDeg =
                -LevelMath.flipAverageBiasDeg(first.first, rawRoll)
            prefs.bubbleOffsetXDeg =
                -LevelMath.flipAverageBiasDeg(first.second, rawTiltX)
            prefs.bubbleOffsetYDeg =
                -LevelMath.flipAverageBiasDeg(first.third, rawTiltY)
            flipFirst = null
            flipButton.text = "Flip-average: measure (step 1 of 2)"
            flipStatus.text = "Flip-average applied. Corrected readings above now use the averaged zero."
            Toast.makeText(this, "Flip-average calibration applied", Toast.LENGTH_SHORT).show()
        }
    }
}
