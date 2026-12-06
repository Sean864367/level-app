package ca.seansarrasin.level

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import ca.seansarrasin.level.math.GuideProgress
import ca.seansarrasin.level.math.Guides

/** Guide catalogue with per-guide progress. */
class GuidesActivity : ComponentActivity() {

    private lateinit var prefs: LevelPrefs
    private lateinit var listBox: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_guides)
        prefs = LevelPrefs(this)
        listBox = findViewById(R.id.guide_list)
        findViewById<Button>(R.id.btn_tips).setOnClickListener {
            startActivity(Intent(this, TipsActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        listBox.removeAllViews()
        for (guide in Guides.ALL) {
            val completed = prefs.guideCompleted(guide.id)
            val pct = (GuideProgress.fraction(completed, guide.steps.size) * 100).toInt()
            val btn = Button(this).apply {
                text = if (pct == 100) {
                    "${guide.title} — done ✓"
                } else if (pct > 0) {
                    "${guide.title} — $pct% done"
                } else {
                    guide.title
                }
                setOnClickListener {
                    val intent = Intent(this@GuidesActivity, GuideDetailActivity::class.java)
                    intent.putExtra(GuideDetailActivity.EXTRA_GUIDE_ID, guide.id)
                    startActivity(intent)
                }
            }
            listBox.addView(btn)
            listBox.addView(TextView(this).apply {
                text = "${guide.steps.size} steps"
                setTextColor(0xFF9FB8C4.toInt())
                textSize = 13f
                setPadding(8, 0, 0, 10)
            })
        }
    }
}
