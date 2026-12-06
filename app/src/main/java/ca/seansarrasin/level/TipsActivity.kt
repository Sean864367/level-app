package ca.seansarrasin.level

import android.os.Bundle
import android.widget.TextView
import androidx.activity.ComponentActivity

/** "Tips & how it works" — calibration, AR on blank walls, magnetometer honesty. */
class TipsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tips)
        findViewById<TextView>(R.id.tips_text).text = TIPS
    }

    companion object {
        private val TIPS = """
            HOW THE LEVEL WORKS
            The line is locked to gravity by the phone's fused rotation sensor, so it stays truly level however you tilt the phone. The big verdict calls it level within 0.5°; the line itself turns solid green at 0.1°.

            FIX ACCURACY — WHEN AND HOW
            Fix accuracy when the level disagrees with a surface you trust, after a hard drop, or every few months. Tap Fix accuracy on the Level screen: hold the phone flat and still, then flip it 180° in exactly the same spot and hold it again. Any constant sensor bias appears in both readings and cancels out in the average. If the readings ever look off, the Level screen shows a small hint suggesting it.

            AR ON BLANK WALLS
            AR finds walls by their texture. A blank, freshly painted wall in flat light is the hardest case. Move the phone slowly side to side, get some light on the wall, and let it see edges — a doorframe, a corner, baseboards. If no surface is found, use Hold in the camera level instead: freeze the line and mark from the frozen screen.

            LOW LIGHT
            Dim rooms make AR drift. If you see the low-light hint, add light before trusting an anchored line.

            STUDS — PROBABLE, NOT DETECTED
            The stud map is standard framing math from your reference point (16 in on-centre, or 24 in with the Wider walls switch), not a scan of your wall. Real walls have extra studs, blocking, pipes and wires. Verify before drilling: use Check with magnet and knock along the line. Never drill on a prediction alone.

            MAGNETOMETER WARNINGS
            Remove magnetic phone cases, mounts and wallet covers before a verify sweep — they swamp the sensor. A spike means metal (usually a nail or screw head), which usually means a stud — indicative, not guaranteed.

            MARKING WORKFLOW
            Measure the target height up from the floor with a tape, anchor the level line at that height in AR, walk up, and mark along the line. The app never guesses heights from the camera — tape + level line is the honest workflow.
        """.trimIndent()
    }
}
