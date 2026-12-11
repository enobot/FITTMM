package com.fittmm.app.ui.plan

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.fittmm.app.data.Nav
import com.fittmm.app.data.Week
import com.fittmm.app.data.WorkoutPlan
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.ErrorText
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.theme.FittmmTheme
import java.util.ArrayList

class PlanActivity : AppCompatActivity() {
    private val splitVm: SplitViewModel by viewModels()
    // SplitSetup is edited in place; this tells the screen to read it again
    private var revision by mutableIntStateOf(0)
    private var error by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FittmmTheme {
                // One flag per day, Sunday first, the same order as Week.DAYS
                var ticked by rememberSaveable { mutableStateOf(List(Week.DAYS.size) { false }) }
                var name by rememberSaveable { mutableStateOf("") }
                var notes by rememberSaveable { mutableStateOf("") }
                val days = Week.DAYS.filterIndexed { i, _ -> ticked[i] }
                ScreenColumn {
                    BackBar("Create a plan") { onBackPressedDispatcher.onBackPressed() }
                    Text(
                        "Pick the days you train. Nothing is saved until you review and confirm.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Week.DAYS.forEachIndexed { i, day ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(ticked[i], { checked -> ticked = ticked.toMutableList().also { it[i] = checked } })
                            Text(day)
                        }
                    }
                    SplitSection(splitVm.setup, days, revision) { revision++ }
                    OutlinedTextField(
                        name, { name = it }, label = { Text("Plan name") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    OutlinedTextField(
                        notes, { notes = it }, label = { Text("Notes (optional)") }, minLines = 2,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                    ErrorText(error, Modifier.padding(top = 12.dp))
                    Button({ goNext(days, name, notes) }, Modifier.fillMaxWidth().padding(top = 16.dp)) {
                        Text("Choose exercises")
                    }
                }
            }
        }
    }

    private fun goNext(days: List<String>, name: String, notes: String) {
        if (days.isEmpty()) {
            error = "Pick at least one training day."
            return
        }
        if (splitVm.setup.preview(days)?.ready == false) {
            error = "Tick at least one muscle for each day."
            return
        }
        val plan = WorkoutPlan()
        plan.description = notes.trim()
        days.forEach { plan.days[it] = ArrayList() }
        splitVm.setup.fill(plan, name)
        error = null
        startActivity(
            Intent(this, ExerciseListActivity::class.java)
                .putExtra(Nav.PLAN, plan.toJson())
        )
    }
}
