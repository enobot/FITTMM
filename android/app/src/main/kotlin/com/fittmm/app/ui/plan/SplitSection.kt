package com.fittmm.app.ui.plan

import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModel
import com.fittmm.app.R
import com.fittmm.app.logic.SplitPlans
import com.fittmm.app.logic.SplitSetup
import com.fittmm.app.ui.dp
import com.google.android.material.button.MaterialButton
import com.google.android.material.checkbox.MaterialCheckBox

class SplitViewModel : ViewModel() {
    val setup = SplitSetup()
}

/**
 * The optional "start from a split" part of Create a plan, like the website's SplitPicker.
 * The choices live in [setup]; this only draws them. Typing and ticking redraw just the
 * suggestion, so the keyboard and focus stay where they are.
 */
class SplitSection(
    private val activity: AppCompatActivity,
    private val root: LinearLayout,
    private val setup: SplitSetup,
    private val weekdays: () -> List<String>
) {
    private val suggestion = column()
    private val nameInputs = mutableListOf<EditText>()
    private var announced = ""

    fun render() {
        root.removeAllViews()
        nameInputs.clear()

        val splitIds = listOf(SplitSetup.NONE) + SplitPlans.SPLITS.keys + SplitSetup.CUSTOM
        val splitNames = listOf("Build it myself") + SplitPlans.SPLITS.values.map { it.label } + "Custom"
        addPicker(root, "Split (optional)", splitNames, splitIds.indexOf(setup.splitId)) {
            if (splitIds[it] != setup.splitId) {
                setup.changeSplit(splitIds[it])
                render()
            }
        }

        if (setup.splitId != SplitSetup.NONE) {
            val ids = SplitPlans.EQUIPMENT.keys.toList()
            addPicker(root, "Equipment", SplitPlans.EQUIPMENT.values.toList(), ids.indexOf(setup.equipment)) {
                if (ids[it] != setup.equipment) {
                    setup.equipment = ids[it]
                    renderSuggestion()
                }
            }
        }

        if (setup.splitId == SplitSetup.CUSTOM) {
            setup.customDays.indices.forEach { root.addView(customDayCard(it)) }
            root.addView(textButton("Add day") {
                setup.addDay()
                render()
                nameInputs.lastOrNull()?.requestFocus()
            }.apply { isEnabled = setup.customDays.size < SplitSetup.MAX_CUSTOM_DAYS })
        }

        root.addView(suggestion)
        renderSuggestion()
    }

    fun renderSuggestion() {
        suggestion.removeAllViews()
        val preview = setup.preview(weekdays())
        if (preview == null) {
            announced = ""
            return
        }
        if (!preview.ready) {
            suggestion.addView(text("Tick at least one muscle for each day.", 14f, R.color.error, top = 8))
        }
        if (preview.assignment.isEmpty()) {
            suggestion.addView(
                text("Tick your training days to see the suggestion.", 14f, R.color.textSecondary, top = 8)
            )
            return
        }
        val labels = preview.days.indices.map { setup.optionLabel(preview, it) }
        preview.assignment.forEach { (weekday, dayIndex) ->
            val card = card()
            addPicker(card, weekday, labels, dayIndex) {
                if (it != dayIndex) {
                    setup.overrides[weekday] = it
                    renderSuggestion()
                    // The list that was used has been redrawn, so focus goes to its new one
                    suggestion.findViewWithTag<View>(weekday)?.requestFocus()
                }
            }.tag = weekday
            preview.selectedByDay.getValue(weekday).forEach { name ->
                card.addView(pair(name, "${SplitPlans.SETS} × ${SplitPlans.REPS}"))
            }
            suggestion.addView(card)
        }
        if (preview.weeklySets.isNotEmpty()) {
            val card = card()
            card.addView(text("Weekly sets", 18f, R.color.text))
            preview.weeklySets.forEach { (muscle, sets) ->
                card.addView(pair(muscle, SplitPlans.formatSets(sets)))
            }
            card.addView(
                text(
                    "A set counts as half for a helper muscle. Sets and reps are a starting " +
                        "point and aren't saved with the plan.",
                    13f, R.color.textSecondary, top = 8
                )
            )
            suggestion.addView(card)
        }
        if (preview.unscheduled.isNotEmpty()) {
            suggestion.addView(
                text("Not on any day: ${preview.unscheduled.joinToString(", ")}", 13f, R.color.textSecondary, top = 8)
            )
        }
        announce(preview)
    }

    /** Tells a screen reader what changed, without reading every exercise. */
    private fun announce(preview: SplitSetup.Preview) {
        val days = preview.assignment.entries.joinToString(" ") { (weekday, index) ->
            "$weekday: ${preview.days[index].name}, ${preview.selectedByDay.getValue(weekday).size} exercises."
        }
        val message = "Suggested for ${SplitPlans.EQUIPMENT.getValue(setup.equipment).lowercase()}. $days"
        if (message != announced) {
            announced = message
            root.announceForAccessibility(message)
        }
    }

    private fun customDayCard(index: Int): View {
        val day = setup.customDays[index]
        val card = card()

        val head = LinearLayout(activity)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val name = EditText(activity)
        name.hint = "Day ${index + 1} name"
        name.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        name.filters = arrayOf(InputFilter.LengthFilter(30))
        name.isSaveEnabled = false   // the view model holds the values
        name.setTextColor(activity.getColor(R.color.text))
        name.setText(day.name)
        name.doAfterTextChanged {
            day.name = it?.toString().orEmpty()
            renderSuggestion()
        }
        name.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        nameInputs.add(name)
        head.addView(name)
        head.addView(textButton("Remove") {
            setup.removeDay(index)
            render()
            // The button went with its day, so focus moves to a day that's left
            nameInputs.getOrNull(maxOf(0, index - 1))?.requestFocus()
        }.apply {
            contentDescription = "Remove day ${index + 1}"
            isEnabled = setup.customDays.size > 1
        })
        card.addView(head)

        val grid = GridLayout(activity)
        grid.columnCount = 2
        SplitPlans.CUSTOM_GROUPS.keys.forEach { group ->
            val box = MaterialCheckBox(activity)
            box.text = group
            box.setTextColor(activity.getColor(R.color.text))
            box.minHeight = activity.dp(48)
            box.isSaveEnabled = false
            box.isChecked = group in day.groups
            box.contentDescription = "$group on day ${index + 1}"
            box.layoutParams = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)
            ).apply { width = 0 }
            box.setOnClickListener {
                setup.toggleGroup(index, group)
                renderSuggestion()
            }
            grid.addView(box)
        }
        card.addView(grid)
        return card
    }

    private fun addPicker(
        parent: LinearLayout,
        label: String,
        options: List<String>,
        selected: Int,
        onPick: (Int) -> Unit
    ): Spinner {
        val spinner = Spinner(activity)
        spinner.id = View.generateViewId()
        spinner.isSaveEnabled = false
        spinner.minimumHeight = activity.dp(48)
        spinner.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, options)
        spinner.setSelection(selected.coerceAtLeast(0), false)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(adapter: AdapterView<*>?, view: View?, position: Int, id: Long) {
                onPick(position)
            }

            override fun onNothingSelected(adapter: AdapterView<*>?) = Unit
        }
        parent.addView(text(label, 14f, R.color.textSecondary, top = 8).apply { labelFor = spinner.id })
        parent.addView(spinner)
        return spinner
    }

    private fun column() = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    private fun card(): LinearLayout {
        val card = column()
        card.setBackgroundResource(R.drawable.bg_card)
        card.setPadding(activity.dp(14), activity.dp(14), activity.dp(14), activity.dp(14))
        card.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = activity.dp(12) }
        return card
    }

    private fun pair(left: String, right: String): View {
        val row = LinearLayout(activity)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(text(left, 14f, R.color.text, top = 6).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(text(right, 14f, R.color.textSecondary, top = 6).apply { setPadding(activity.dp(8), paddingTop, 0, 0) })
        return row
    }

    private fun textButton(label: String, onClick: () -> Unit) =
        MaterialButton(activity, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
            text = label
            setOnClickListener { onClick() }
        }

    private fun text(value: String, size: Float, color: Int, top: Int = 0) = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(activity.getColor(color))
        setPadding(0, activity.dp(top), 0, 0)
    }
}
