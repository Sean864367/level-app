package ca.seansarrasin.level

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import ca.seansarrasin.level.math.LevelMath
import ca.seansarrasin.level.math.LowPassFilter
import ca.seansarrasin.level.math.Vec3

/**
 * Fused-orientation pipeline.
 *
 * Preference order: TYPE_ROTATION_VECTOR (fused accel/gyro/mag) ->
 * TYPE_GRAVITY -> TYPE_ACCELEROMETER. Emits the physical gravity
 * ("down") direction in device coordinates, lightly low-pass filtered
 * (one-pole per component) so the line settles in about half a second
 * without jitter. [sensorName] reports which source is live so the
 * calibration screen can show it.
 */
class OrientationProvider(
    context: Context,
    private val onAccuracy: ((Int) -> Unit)? = null,
    private val onDown: (Vec3) -> Unit,
) : SensorEventListener {

    private val sensorManager =
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    private val sensor: Sensor?
    val sensorName: String
    private val negate: Boolean

    init {
        val rotation = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val gravity = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        when {
            rotation != null -> {
                sensor = rotation
                sensorName = "Rotation vector (fused accel/gyro/mag)"
                negate = false
            }
            gravity != null -> {
                sensor = gravity
                sensorName = "Gravity sensor (fallback)"
                negate = false
            }
            accel != null -> {
                sensor = accel
                sensorName = "Accelerometer (last-resort fallback)"
                // Accelerometer reports proper acceleration (up); flip to down.
                negate = true
            }
            else -> {
                sensor = null
                sensorName = "No orientation sensor available"
                negate = false
            }
        }
    }

    private val rotationMatrix = FloatArray(16)
    private val fx = LowPassFilter(FILTER_ALPHA)
    private val fy = LowPassFilter(FILTER_ALPHA)
    private val fz = LowPassFilter(FILTER_ALPHA)

    fun start() {
        sensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        fx.reset(); fy.reset(); fz.reset()
    }

    override fun onSensorChanged(event: SensorEvent) {
        val raw: Vec3 = when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                LevelMath.downFromRotationMatrix(rotationMatrix)
            }
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                val sign = if (negate) -1.0 else 1.0
                Vec3(
                    sign * event.values[0].toDouble(),
                    sign * event.values[1].toDouble(),
                    sign * event.values[2].toDouble(),
                )
            }
            else -> return
        }
        val filtered = Vec3(fx.next(raw.x), fy.next(raw.y), fz.next(raw.z))
        onDown(filtered)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Forwarded so the home screen can suggest Fix accuracy when
        // the fused sensor reports low/unreliable accuracy (drift).
        if (sensor?.type == this.sensor?.type) onAccuracy?.invoke(accuracy)
    }

    companion object {
        // At SENSOR_DELAY_GAME (~50 Hz), alpha 0.25 settles in ~0.3-0.5 s.
        private const val FILTER_ALPHA = 0.25
    }
}
