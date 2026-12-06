package ca.seansarrasin.level

import android.os.Bundle
import android.view.Surface
import android.view.View
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import ca.seansarrasin.level.math.FixAccuracyFlow
import ca.seansarrasin.level.math.FixStep
import ca.seansarrasin.level.math.LevelMath
import ca.seansarrasin.level.math.Vec3

/**
 * Fix accuracy (v1.2): the flip-average calibration as two plain
 * prompts — hold the phone still, flip it 180°, hold it again. The
 * pair cancels the sensor's own bias ([LevelMath.flipAverageBiasDeg])
 * for the camera roll and both bubble axes, exactly as the old
 * Calibrate screen did. Nothing is stored until the second reading
 * lands, so leaving mid-flow changes nothing. The beep/buzz switches
 * live at the bottom — the only settings left in the app.
 */
class FixAccuracyActivity : ComponentActivity() {

    private lateinit var prefs: LevelPrefs
    private lateinit var promptView: TextView
    private lateinit var readingView: TextView
    private lateinit var captureButton: Button
    private lateinit var factoryButton: Button
    private var provider: OrientationProvider? = null

    private var step: FixStep = FixStep.HOLD_STILL

    // Latest raw (uncorrected) readings.
    private var rawRoll = 0.0
    private var rawTiltX = 0.0
    private var rawTiltY = 0.0

    // First-step snapshot (roll, tiltX, tiltY).
    private var firstReading: Triple<Double, Double, Double>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_fix)
        prefs = LevelPrefs(this)
        promptView = findViewById(R.id.fix_prompt)
        readingView = findViewById(R.id.fix_reading)
        captureButton = findViewById(R.id.btn_capture)
        factoryButton = findViewById(R.id.btn_factory)

        captureButton.setOnClickListener { onCapture() }
        factoryButton.setOnClickListener {
            prefs.resetCalibration()
            firstReading = null
            step = FixStep.HOLD_STILL
            renderStep()
            Toast.makeText(this, "Back to factory zero", Toast.LENGTH_SHORT).show()
        }

        val vibrateSwitch = findViewById<Switch>(R.id.switch_vibrate)
        vibrateSwitch.isChecked = prefs.vibrateEnabled
        vibrateSwitch.setOnCheckedChangeListener { _, checked -> prefs.vibrateEnabled = checked }
        val beepSwitch = findViewById<Switch>(R.id.switch_beep)
        beepSwitch.isChecked = prefs.beepEnabled
        beepSwitch.setOnCheckedChangeListener { _, checked -> prefs.beepEnabled = checked }

        renderStep()
    }

    override fun onResume() {
        super.onResume()
        if (provider == null) {
            provider = OrientationProvider(this) { down -> onDown(down) }
        }
        provider?.start()
    }

    override fun onPause() {
        provider?.stop()
        super.onPause()
    }

    private fun renderStep() {
        promptView.text = FixAccuracyFlow.promptFor(step)
        captureButton.text = FixAccuracyFlow.buttonTextFor(step)
        factoryButton.visibility = if (step == FixStep.DONE) View.VISIBLE else View.GONE
    }

    private fun onCapture() {
        when (step) {
            FixStep.HOLD_STILL -> {
                firstReading = Triple(rawRoll, rawTiltX, rawTiltY)
                step = FixAccuracyFlow.next(step)
                renderStep()
            }
            FixStep.FLIP -> {
                val first = firstReading ?: run {
                    step = FixStep.HOLD_STILL
                    renderStep()
                    return
                }
                // Bias per axis = (r1 + r2) / 2; store offset = -bias.
                prefs.cameraRollOffsetDeg =
                    -LevelMath.flipAverageBiasDeg(first.first, rawRoll)
                prefs.bubbleOffsetXDeg =
                    -LevelMath.flipAverageBiasDeg(first.second, rawTiltX)
                prefs.bubbleOffsetYDeg =
                    -LevelMath.flipAverageBiasDeg(first.third, rawTiltY)
                firstReading = null
                step = FixAccuracyFlow.next(step)
                renderStep()
                Toast.makeText(this, "Accuracy fixed", Toast.LENGTH_SHORT).show()
            }
            FixStep.DONE -> finish()
        }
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
        val corrected = LevelMath.applyOffsetDeg(rawRoll, prefs.cameraRollOffsetDeg)
        runOnUiThread {
            readingView.text = "Now reading: ${LevelMath.formatDeg(corrected)}"
        }
    }
}
