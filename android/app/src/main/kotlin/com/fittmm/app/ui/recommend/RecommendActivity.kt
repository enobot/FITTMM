package com.fittmm.app.ui.recommend

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.fittmm.app.R
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.data.Nav
import com.fittmm.app.data.Target
import com.fittmm.app.data.Week
import com.fittmm.app.databinding.ActivityRecommendBinding
import com.fittmm.app.logic.Recommender
import com.fittmm.app.ui.dp
import com.fittmm.app.ui.plan.ReviewActivity
import com.fittmm.app.ui.plan.choiceChip
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.wireBack
import com.google.android.material.button.MaterialButton

/** The website's "Recommend a workout" page: choose, read why, adjust, then review and save. */
class RecommendActivity : AppCompatActivity() {
    private lateinit var binding: ActivityRecommendBinding
    private val vm: RecommendViewModel by viewModels()
    private val repo = FittmmRepository()
    private var totalsText: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRecommendBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!requireSignedIn(repo)) {
            return
        }
        binding.backBar.screenTitle.text = "Recommend a workout"
        wireBack(binding.backBar.backButton)
        binding.suggestButton.setOnClickListener {
            vm.plan = Recommender.recommend(vm.goal, vm.split, vm.days, vm.focus)
            vm.planGoal = vm.goal
            vm.planSplit = vm.split
            vm.planFocus = vm.focus.toList()
            renderPlan()
        }
        renderGoals()
        renderMuscles()
        renderSplit()
        renderDays()
        renderPlan()
    }

    private fun renderGoals() {
        binding.goalBar.removeAllViews()
        Recommender.GOALS.forEach { (id, label) ->
            binding.goalBar.addView(choiceChip(label, id == vm.goal) {
                vm.goal = id
                renderGoals()
            })
        }
    }

    private fun renderMuscles() {
        binding.muscleGrid.removeAllViews()
        Recommender.MUSCLES.forEach { (id, label) ->
            val box = CheckBox(this)
            box.text = label
            box.setTextColor(getColor(R.color.text))
            box.minHeight = dp(48)
            box.isChecked = id in vm.focus
            box.isEnabled = box.isChecked || vm.focus.size < Recommender.MAX_FOCUS
            box.layoutParams = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)
            ).apply { width = 0 }
            box.setOnClickListener {
                if (box.isChecked) vm.focus.add(id) else vm.focus.remove(id)
                renderMuscles()
            }
            binding.muscleGrid.addView(box)
        }
    }

    private fun renderSplit() {
        val ids = Recommender.SPLITS.keys.toList()
        bindSpinner(binding.splitSpinner, Recommender.SPLITS.values.toList(), ids.indexOf(vm.split)) {
            if (ids[it] != vm.split) {
                vm.split = ids[it]
                // Keep the day count if the new split allows it, else take the closest
                vm.days = Recommender.daysFor(vm.split).minByOrNull { n -> Math.abs(n - vm.days) } ?: vm.days
                renderDays()
            }
        }
    }

    private fun renderDays() {
        val counts = Recommender.daysFor(vm.split).toList()
        bindSpinner(binding.daysSpinner, counts.map { it.toString() }, counts.indexOf(vm.days)) {
            vm.days = counts[it]
        }
    }

    private fun bindSpinner(spinner: Spinner, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        spinner.onItemSelectedListener = null
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        spinner.setSelection(selected.coerceAtLeast(0), false)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position < labels.size) onPick(position)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun renderPlan() {
        val list = binding.resultList
        list.removeAllViews()
        val plan = vm.plan
        binding.suggestButton.text = if (plan == null) "Suggest a plan" else "Suggest again"
        if (plan == null) return

        val goal = Recommender.GOALS.getValue(vm.planGoal).lowercase()
        list.addView(text("Why this plan fits $goal", 18f, R.color.text, top = 16))
        Recommender.reasons(vm.planGoal).forEach { reason ->
            list.addView(text("• ${reason.text}", 14f, R.color.text, top = 8))
            list.addView(text(reason.sourceLabel, 13f, R.color.primary).apply {
                minHeight = dp(40)
                setOnClickListener { open(reason.sourceUrl) }
            })
        }
        list.addView(
            text(
                "Rest times and exercise choices are practical starting points. This is general " +
                    "guidance for healthy adults, not medical advice.",
                13f, R.color.textSecondary, top = 4
            )
        )
        plan.notes.forEach { list.addView(text(it, 14f, R.color.accent, top = 8)) }
        totalsText = text("", 14f, R.color.text, top = 8).also { list.addView(it) }
        updateTotals()

        plan.days.forEach { list.addView(sessionCard(plan, it)) }

        list.addView(
            text(
                "Next you can review the week, then save. Saving replaces your current weekly schedule.",
                13f, R.color.textSecondary, top = 12
            )
        )
        val review = MaterialButton(this)
        review.text = "Review and save"
        review.setOnClickListener { review() }
        list.addView(review)
    }

    private fun updateTotals() {
        val plan = vm.plan ?: return
        val totals = Recommender.weeklySets(plan)
            .map { (muscle, sets) -> "${Recommender.MUSCLES[muscle]} $sets" }
        totalsText?.text = "Weekly sets: ${totals.joinToString(" · ")}"
    }

    private fun sessionCard(plan: Recommender.Plan, session: Recommender.Session): View {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundResource(R.drawable.bg_card)
        card.setPadding(dp(14), dp(14), dp(14), dp(14))
        card.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) }
        card.addView(text(session.title, 18f, R.color.text))

        val day = Spinner(this)
        day.contentDescription = "Weekday for ${session.title}"
        day.minimumHeight = dp(48)
        bindSpinner(day, Week.DAYS.toList(), Week.indexOf(session.day)) { position ->
            val picked = Week.DAYS[position]
            if (picked != session.day) {
                // A day that's already taken trades places with this one
                plan.days.firstOrNull { it.day == picked }?.day = session.day
                session.day = picked
                renderPlan()
            }
        }
        card.addView(day)
        session.exercises.forEach { card.addView(exerciseBlock(session, it)) }
        return card
    }

    private fun exerciseBlock(session: Recommender.Session, item: Recommender.Item): View {
        val block = LinearLayout(this)
        block.orientation = LinearLayout.VERTICAL
        block.setPadding(0, dp(10), 0, 0)

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        val keep = CheckBox(this)
        keep.isChecked = item.picked
        keep.contentDescription = "Keep ${item.name} on ${session.day}"
        keep.setOnClickListener {
            item.picked = keep.isChecked
            updateTotals()
        }
        head.addView(keep)

        // Other moves for the same muscle that aren't already on this day
        val options = Recommender.pool(item.muscle).map { it.name }
            .filter { it == item.name || !Recommender.has(session, it) }
        val swap = Spinner(this)
        swap.contentDescription = "Swap ${item.name} on ${session.day}"
        swap.minimumHeight = dp(48)
        swap.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        bindSpinner(swap, options, options.indexOf(item.name)) {
            if (options[it] != item.name) {
                Recommender.swap(vm.planGoal, item, options[it])
                renderPlan()
            }
        }
        head.addView(swap)
        block.addView(head)

        val target = item.target
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(numberField("Sets", target, target.sets) { target.sets = it; updateTotals() })
        row.addView(numberField("Reps from", target, target.reps) { target.reps = it })
        row.addView(numberField("Reps to", target, target.repsMax) { target.repsMax = it })
        row.addView(numberField("Rest (s)", target, target.restSeconds) { target.restSeconds = it })
        block.addView(row)
        block.addView(text(target.progression.orEmpty(), 13f, R.color.textSecondary))
        return block
    }

    private fun numberField(label: String, target: Target, value: Int?, onChange: (Int?) -> Unit): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            .apply { marginEnd = dp(6) }
        box.addView(text(label, 12f, R.color.textSecondary))
        val input = EditText(this)
        input.id = View.generateViewId()
        input.inputType = InputType.TYPE_CLASS_NUMBER
        input.isSaveEnabled = false   // the view model holds the values
        input.contentDescription = label
        input.setTextColor(getColor(R.color.text))
        input.setText(value?.toString().orEmpty())
        input.doAfterTextChanged { onChange(it?.toString()?.toIntOrNull()) }
        box.addView(input)
        return box
    }

    private fun text(value: String, size: Float, color: Int, top: Int = 0) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(getColor(color))
        setPadding(0, dp(top), 0, 0)
    }

    private fun open(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    private fun review() {
        val plan = vm.plan ?: return
        val week = Recommender.toWeek(plan, vm.planGoal, vm.planSplit, vm.planFocus)
        if (!week.hasSelections()) {
            android.widget.Toast.makeText(this, "Keep at least one exercise.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(
            Intent(this, ReviewActivity::class.java)
                .putExtra(Nav.PLAN, week.toJson())
                .putExtra(Nav.REPLACES, true)
        )
    }
}
