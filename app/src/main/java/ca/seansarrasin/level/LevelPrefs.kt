package ca.seansarrasin.level

import android.content.Context
import android.content.SharedPreferences
import ca.seansarrasin.level.math.GuideProgress

/** All persisted state: calibration offsets, settings, placement target, guide progress. */
class LevelPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("wall_level", Context.MODE_PRIVATE)

    // ------------------------------------------------------------ calibration
    var cameraRollOffsetDeg: Double
        get() = prefs.getFloat(KEY_CAM_OFFSET, 0f).toDouble()
        set(v) = prefs.edit().putFloat(KEY_CAM_OFFSET, v.toFloat()).apply()

    var bubbleOffsetXDeg: Double
        get() = prefs.getFloat(KEY_BUBBLE_X, 0f).toDouble()
        set(v) = prefs.edit().putFloat(KEY_BUBBLE_X, v.toFloat()).apply()

    var bubbleOffsetYDeg: Double
        get() = prefs.getFloat(KEY_BUBBLE_Y, 0f).toDouble()
        set(v) = prefs.edit().putFloat(KEY_BUBBLE_Y, v.toFloat()).apply()

    fun resetCalibration() {
        prefs.edit()
            .putFloat(KEY_CAM_OFFSET, 0f)
            .putFloat(KEY_BUBBLE_X, 0f)
            .putFloat(KEY_BUBBLE_Y, 0f)
            .apply()
    }

    // --------------------------------------------------------------- settings
    var beepEnabled: Boolean
        get() = prefs.getBoolean(KEY_BEEP, false)
        set(v) = prefs.edit().putBoolean(KEY_BEEP, v).apply()

    var vibrateEnabled: Boolean
        get() = prefs.getBoolean(KEY_VIBRATE, true)
        set(v) = prefs.edit().putBoolean(KEY_VIBRATE, v).apply()

    // ------------------------------------------------------- placement target
    var targetText: String?
        get() = prefs.getString(KEY_TARGET_TEXT, null)
        set(v) = prefs.edit().putString(KEY_TARGET_TEXT, v).apply()

    fun clearTarget() = prefs.edit().remove(KEY_TARGET_TEXT).apply()

    /** Wall height measured in AR (cm), offered as a Placement prefill. */
    var measuredWallHeightCm: Double
        get() = prefs.getFloat(KEY_WALL_HEIGHT, 0f).toDouble()
        set(v) = prefs.edit().putFloat(KEY_WALL_HEIGHT, v.toFloat()).apply()

    // ---------------------------------------------------------------- guides
    fun guideCompleted(guideId: String): Set<Int> =
        GuideProgress.decode(prefs.getString(guideKey(guideId), null))

    fun setGuideCompleted(guideId: String, completed: Set<Int>) {
        prefs.edit().putString(guideKey(guideId), GuideProgress.encode(completed)).apply()
    }

    private fun guideKey(guideId: String) = "guide_$guideId"

    companion object {
        private const val KEY_CAM_OFFSET = "calib_camera_roll_offset"
        private const val KEY_BUBBLE_X = "calib_bubble_x_offset"
        private const val KEY_BUBBLE_Y = "calib_bubble_y_offset"
        private const val KEY_BEEP = "setting_beep"
        private const val KEY_VIBRATE = "setting_vibrate"
        private const val KEY_TARGET_TEXT = "target_text"
        private const val KEY_WALL_HEIGHT = "measured_wall_height_cm"
    }
}
