package ca.seansarrasin.level

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import ca.seansarrasin.level.math.PlacementMath
import ca.seansarrasin.level.math.PlacementSuggestion
import ca.seansarrasin.level.math.PlacementType
import ca.seansarrasin.level.math.placementSuggestions

/**
 * Hanging guide (the v1.1 Placement guide, renamed in v1.2): pick
 * what's being placed, enter the measurements, get rule-backed
 * suggestions; "Use this target" pins the mark to the camera screen
 * as a banner while Sean tapes + levels it. The step-by-step job
 * checklists hang off the bottom button.
 */
class PlacementActivity : ComponentActivity() {

    private lateinit var prefs: LevelPrefs
    private lateinit var spinner: Spinner
    private lateinit var suggestionsBox: LinearLayout

    private val types = listOf(
        "Picture / art" to PlacementType.PICTURE,
        "Shelf" to PlacementType.SHELF,
        "TV" to PlacementType.TV,
        "Mirror" to PlacementType.MIRROR,
        "Curtain rod" to PlacementType.CURTAIN_ROD,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_placement)
        prefs = LevelPrefs(this)
        spinner = findViewById(R.id.type_spinner)
        suggestionsBox = findViewById(R.id.suggestions)

        spinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            types.map { it.first },
        )
        spinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long,
            ) = updateFieldVisibility()

            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        }

        // Pre-fill wall height from an AR wall measurement when present.
        val measured = prefs.measuredWallHeightCm
        if (measured > 0) {
            findViewById<EditText>(R.id.input_wall).setText(measured.toInt().toString())
        }
        // Deep link from Guides: preselect the type.
        intent.getStringExtra(EXTRA_TYPE)?.let { name ->
            val idx = types.indexOfFirst { it.second.name == name }
            if (idx >= 0) spinner.setSelection(idx)
        }
        updateFieldVisibility()

        findViewById<Button>(R.id.btn_suggest).setOnClickListener { showSuggestions() }
        findViewById<Button>(R.id.btn_jobs).setOnClickListener {
            startActivity(Intent(this, GuidesActivity::class.java))
        }
    }

    private fun selectedType(): PlacementType = types[spinner.selectedItemPosition].second

    private fun updateFieldVisibility() {
        val type = selectedType()
        fun row(id: Int, visible: Boolean) {
            findViewById<View>(id).visibility = if (visible) View.VISIBLE else View.GONE
        }
        row(R.id.row_wall, type == PlacementType.PICTURE || type == PlacementType.CURTAIN_ROD)
        row(R.id.row_item, type == PlacementType.PICTURE || type == PlacementType.TV || type == PlacementType.MIRROR)
        row(R.id.row_furniture, type == PlacementType.PICTURE)
        row(R.id.row_surface, type == PlacementType.SHELF)
        row(R.id.row_frame, type == PlacementType.CURTAIN_ROD)
    }

    private fun input(id: Int): Double? =
        findViewById<EditText>(id).text.toString().trim().toDoubleOrNull()

    private fun showSuggestions() {
        suggestionsBox.removeAllViews()
        val results = placementSuggestions(
            type = selectedType(),
            wallHeightCm = input(R.id.input_wall),
            itemHeightCm = input(R.id.input_item),
            furnitureTopCm = input(R.id.input_furniture),
            surfaceHeightCm = input(R.id.input_surface),
            frameTopCm = input(R.id.input_frame),
        )
        if (results.isEmpty()) {
            val tv = TextView(this).apply {
                text = "Enter the measurements this placement needs (item height, or the window frame top)."
                setTextColor(0xFFFFC107.toInt())
                textSize = 15f
                setPadding(0, 16, 0, 0)
            }
            suggestionsBox.addView(tv)
            return
        }
        for (s in results) suggestionsBox.addView(suggestionCard(s))
    }

    private fun suggestionCard(s: PlacementSuggestion): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1B3A24.toInt())
            setPadding(20, 16, 20, 16)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            lp.topMargin = 18
            layoutParams = lp
        }
        card.addView(TextView(this).apply {
            text = s.title
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = "${s.markLabel}: ${PlacementMath.formatCm(s.markHeightCm)} from floor"
            setTextColor(0xFF7CFC98.toInt())
            textSize = 19f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = s.ruleText
            setTextColor(0xFFC8D6DC.toInt())
            textSize = 14f
        })
        card.addView(Button(this).apply {
            text = "Use this target"
            setOnClickListener {
                prefs.targetText =
                    "${s.markLabel}: ${PlacementMath.formatCm(s.markHeightCm)} from floor"
                Toast.makeText(
                    this@PlacementActivity,
                    "Target pinned to the camera screen",
                    Toast.LENGTH_SHORT,
                ).show()
                finish()
            }
        })
        return card
    }

    companion object {
        const val EXTRA_TYPE = "ca.seansarrasin.level.extra.PLACEMENT_TYPE"
    }
}
