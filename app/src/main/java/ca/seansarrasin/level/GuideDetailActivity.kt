package ca.seansarrasin.level

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import ca.seansarrasin.level.math.Guide
import ca.seansarrasin.level.math.GuideProgress
import ca.seansarrasin.level.math.GuideTarget
import ca.seansarrasin.level.math.Guides

/** One guide's checklist: current step highlighted, deep link per step, progress persisted. */
class GuideDetailActivity : ComponentActivity() {

    private lateinit var prefs: LevelPrefs
    private lateinit var guide: Guide
    private lateinit var stepList: LinearLayout
    private lateinit var progressView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_guide_detail)
        prefs = LevelPrefs(this)
        val id = intent.getStringExtra(EXTRA_GUIDE_ID) ?: Guides.HANG_PICTURE.id
        guide = Guides.byId(id) ?: Guides.HANG_PICTURE
        findViewById<TextView>(R.id.guide_title).text = guide.title
        progressView = findViewById(R.id.guide_progress)
        stepList = findViewById(R.id.step_list)
        findViewById<Button>(R.id.btn_restart).setOnClickListener {
            prefs.setGuideCompleted(guide.id, emptySet())
            render()
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        stepList.removeAllViews()
        val completed = prefs.guideCompleted(guide.id)
        val next = GuideProgress.nextStep(completed, guide.steps.size)
        progressView.text = when {
            GuideProgress.isComplete(completed, guide.steps.size) ->
                "All steps done. Nice work."
            else -> "Step ${next + 1} of ${guide.steps.size} is next."
        }
        guide.steps.forEachIndexed { index, step ->
            val isCurrent = index == next
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(16, 12, 16, 12)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                )
                lp.topMargin = 12
                layoutParams = lp
                setBackgroundColor(
                    when {
                        index in completed -> 0xFF1B3A24.toInt()
                        isCurrent -> 0xFF274E13.toInt()
                        else -> 0xFF1E323C.toInt()
                    },
                )
            }
            val check = CheckBox(this).apply {
                text = "${index + 1}. ${step.title}"
                textSize = 16f
                setTextColor(0xFFFFFFFF.toInt())
                isChecked = index in completed
                setOnCheckedChangeListener { _, _ ->
                    val now = prefs.guideCompleted(guide.id)
                    prefs.setGuideCompleted(guide.id, GuideProgress.toggle(now, index))
                    render()
                }
            }
            card.addView(check)
            card.addView(TextView(this).apply {
                text = step.detail
                setTextColor(0xFFC8D6DC.toInt())
                textSize = 14f
            })
            if (step.target != GuideTarget.NONE) {
                card.addView(Button(this).apply {
                    text = "Open this tool"
                    setOnClickListener { openTool(step.target) }
                })
            }
            stepList.addView(card)
        }
    }

    private fun openTool(target: GuideTarget) {
        when (target) {
            GuideTarget.PLACEMENT -> {
                val intent = Intent(this, PlacementActivity::class.java)
                val typeName = when (guide.id) {
                    Guides.HANG_PICTURE.id -> "PICTURE"
                    Guides.PUT_UP_SHELF.id -> "SHELF"
                    Guides.MOUNT_TV.id -> "TV"
                    Guides.HANG_CURTAIN_ROD.id -> "CURTAIN_ROD"
                    else -> null
                }
                if (typeName != null) intent.putExtra(PlacementActivity.EXTRA_TYPE, typeName)
                startActivity(intent)
            }
            GuideTarget.STUD_MAP -> startAr("STUD")
            GuideTarget.ANCHOR_LINE -> startAr("LINE")
            GuideTarget.MEASURE_WALL -> startAr("MEASURE")
            GuideTarget.CAMERA_MARK -> {
                val intent = Intent(this, MainActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                startActivity(intent)
            }
            GuideTarget.NONE -> Unit
        }
    }

    private fun startAr(mode: String) {
        val intent = Intent(this, ArActivity::class.java)
        intent.putExtra(ArActivity.EXTRA_MODE, mode)
        startActivity(intent)
    }

    companion object {
        const val EXTRA_GUIDE_ID = "ca.seansarrasin.level.extra.GUIDE_ID"
    }
}
