package com.fittmm.app.ui.plan

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.fittmm.app.data.Nav
import com.fittmm.app.data.Week
import com.fittmm.app.data.WorkoutPlan
import com.fittmm.app.databinding.ActivityPlanBinding
import com.fittmm.app.ui.showError
import com.fittmm.app.ui.wireBack
import java.util.ArrayList

class PlanActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPlanBinding
    private lateinit var splitSection: SplitSection
    private val splitVm: SplitViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlanBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.backBar.screenTitle.text = "Create a plan"
        wireBack(binding.backBar.backButton)
        binding.continueButton.setOnClickListener { goNext() }
        splitSection = SplitSection(this, binding.splitSection, splitVm.setup, ::tickedDays)
        dayBoxes().forEach { box -> box.setOnCheckedChangeListener { _, _ -> splitSection.renderSuggestion() } }
        splitSection.render()
    }

    override fun onResume() {
        super.onResume()
        // The ticked days are restored after onCreate
        splitSection.renderSuggestion()
    }

    /** Sunday first, the same order as Week.DAYS. */
    private fun dayBoxes() = listOf(
        binding.daySunday, binding.dayMonday, binding.dayTuesday, binding.dayWednesday,
        binding.dayThursday, binding.dayFriday, binding.daySaturday
    )

    private fun tickedDays(): List<String> =
        dayBoxes().mapIndexedNotNull { index, box -> Week.DAYS[index].takeIf { box.isChecked } }

    private fun goNext() {
        val days = tickedDays()
        if (days.isEmpty()) {
            binding.errorText.showError("Pick at least one training day.")
            return
        }
        if (splitVm.setup.preview(days)?.ready == false) {
            binding.errorText.showError("Tick at least one muscle for each day.")
            return
        }
        val plan = WorkoutPlan()
        plan.description = binding.planNotesInput.text?.toString()?.trim().orEmpty()
        days.forEach { plan.days[it] = ArrayList() }
        splitVm.setup.fill(plan, binding.planNameInput.text?.toString().orEmpty())
        binding.errorText.showError(null)
        startActivity(
            Intent(this, ExerciseListActivity::class.java)
                .putExtra(Nav.PLAN, plan.toJson())
        )
    }
}
