package ca.seansarrasin.level

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import ca.seansarrasin.level.math.LowPassFilter
import ca.seansarrasin.level.math.MagMath

/**
 * Magnetometer stud verification: baseline away from the wall, then a
 * slow sweep along a predicted stud. A sharp field spike suggests a
 * nail/screw head; Sean can then confirm the stud back in AR.
 */
class StudVerifyActivity : ComponentActivity(), SensorEventListener {

    private lateinit var prefs: LevelPrefs
    private lateinit var feedback: LevelFeedback
    private lateinit var graph: MagGraphView
    private lateinit var readout: TextView
    private lateinit var status: TextView
    private lateinit var markButton: Button
    private lateinit var flash: View

    private var sensorManager: SensorManager? = null
    private var magSensor: Sensor? = null

    private var calibrating = false
    private val calibrationSamples = mutableListOf<Double>()
    private var baseline: Double? = null
    private var wasAbove = false
    private var spikeSeen = false
    private val filter = LowPassFilter(0.35)
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_verify)
        prefs = LevelPrefs(this)
        feedback = LevelFeedback(this, prefs)
        graph = findViewById(R.id.mag_graph)
        readout = findViewById(R.id.mag_readout)
        status = findViewById(R.id.mag_status)
        markButton = findViewById(R.id.btn_mark)
        flash = findViewById(R.id.flash)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        magSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        if (magSensor == null) {
            status.text = "This phone has no magnetometer — verification isn't available."
            findViewById<Button>(R.id.btn_baseline).isEnabled = false
        }

        findViewById<Button>(R.id.btn_baseline).setOnClickListener {
            calibrating = true
            calibrationSamples.clear()
            baseline = null
            spikeSeen = false
            markButton.isEnabled = false
            status.text = "Calibrating… keep the phone still, away from the wall."
        }
        markButton.setOnClickListener {
            setResult(RESULT_OK)
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        magSensor?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onPause() {
        sensorManager?.unregisterListener(this)
        super.onPause()
    }

    override fun onDestroy() {
        feedback.release()
        super.onDestroy()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val raw = MagMath.magnitudeUt(
            event.values[0].toDouble(),
            event.values[1].toDouble(),
            event.values[2].toDouble(),
        )
        val mag = filter.next(raw)
        graph.addSample(mag)

        if (calibrating) {
            calibrationSamples += mag
            if (calibrationSamples.size >= CALIBRATION_SAMPLE_COUNT) {
                calibrating = false
                baseline = MagMath.baselineUt(calibrationSamples)
                graph.baselineUt = baseline
                status.text = "Baseline set (${String.format("%.0f", baseline)} µT). " +
                    "Now sweep slowly along the wall at the predicted stud."
                Toast.makeText(this, "Baseline set — start sweeping", Toast.LENGTH_SHORT).show()
            }
            return
        }

        val base = baseline
        readout.text = if (base != null) {
            "Field: ${String.format("%.0f", mag)} µT (baseline ${String.format("%.0f", base)} µT)"
        } else {
            "Field: ${String.format("%.0f", mag)} µT — calibrate the baseline first"
        }
        if (base == null) return

        val above = MagMath.isSpike(mag, base, MagMath.DEFAULT_SPIKE_THRESHOLD_UT)
        if (above && !wasAbove) {
            spikeSeen = true
            markButton.isEnabled = true
            status.text = "Spike! A nail or screw head is likely right here. Tap Mark confirmed stud, then place it in AR."
            feedback.beep()
            feedback.buzz(90)
            flash.setBackgroundColor(0x66FFC107)
            handler.postDelayed({ flash.setBackgroundColor(0x00000000) }, 180)
        }
        wasAbove = above
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        // ~1.5 s of samples at SENSOR_DELAY_UI rates.
        private const val CALIBRATION_SAMPLE_COUNT = 30
    }
}
