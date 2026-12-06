package ca.seansarrasin.level

import android.os.Bundle
import android.widget.TextView
import androidx.activity.ComponentActivity
import ca.seansarrasin.level.math.LevelMath

/** Surface bubble level: phone laid on a surface, two-axis bubble. */
class BubbleActivity : ComponentActivity() {

    private lateinit var prefs: LevelPrefs
    private lateinit var feedback: LevelFeedback
    private lateinit var bubbleView: BubbleView
    private lateinit var readout: TextView
    private var provider: OrientationProvider? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_bubble)
        prefs = LevelPrefs(this)
        feedback = LevelFeedback(this, prefs)
        bubbleView = findViewById(R.id.bubble_view)
        readout = findViewById(R.id.bubble_readout)
    }

    override fun onResume() {
        super.onResume()
        if (provider == null) {
            provider = OrientationProvider(this) { down ->
                val (rawX, rawY) = LevelMath.bubbleTiltsDeg(down)
                val cx = LevelMath.applyOffsetDeg(rawX, prefs.bubbleOffsetXDeg)
                val cy = LevelMath.applyOffsetDeg(rawY, prefs.bubbleOffsetYDeg)
                val level = LevelMath.isLevel(cx) && LevelMath.isLevel(cy)
                runOnUiThread {
                    bubbleView.tiltXDeg = cx
                    bubbleView.tiltYDeg = cy
                    bubbleView.isLevelNow = level
                    readout.text = "X ${LevelMath.formatDeg(cx)} · Y ${LevelMath.formatDeg(cy)}"
                    readout.setTextColor(if (level) 0xFF00E676.toInt() else 0xFFFFFFFF.toInt())
                }
                feedback.onLevelState(level)
            }
        }
        provider?.start()
    }

    override fun onPause() {
        provider?.stop()
        super.onPause()
    }

    override fun onDestroy() {
        feedback.release()
        super.onDestroy()
    }
}
