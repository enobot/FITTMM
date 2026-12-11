package com.fittmm.app.ui.record

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.data.Nav
import com.fittmm.app.data.SessionEntry
import com.fittmm.app.data.Week
import com.fittmm.app.data.WorkoutPlan
import com.fittmm.app.data.WorkoutSession
import com.fittmm.app.logic.WeightUnits
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.Card
import com.fittmm.app.ui.Dropdown
import com.fittmm.app.ui.ErrorText
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.theme.FittmmTheme

class RecordActivity : AppCompatActivity() {
    private val vm: RecordViewModel by viewModels()
    private val repo = FittmmRepository()
    private var error by mutableStateOf<String?>(null)
    private var saving by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!requireSignedIn(repo)) {
            return
        }
        if (!vm.loaded) {
            if (vm.day.isEmpty()) {
                vm.day = intent.getStringExtra(Nav.DAY) ?: Week.today()
            }
            repo.loadPlan(object : FittmmRepository.ValueCallback<WorkoutPlan> {
                override fun onSuccess(value: WorkoutPlan?) {
                    vm.plan = value
                    vm.loaded = true
                }

                override fun onError(message: String) {
                    vm.loaded = true
                    if (isDestroyed) return
                    error = message
                }
            })
        }
        setContent {
            FittmmTheme {
                ScreenColumn(scroll = false) {
                    BackBar("Record workout") { onBackPressedDispatcher.onBackPressed() }
                    Dropdown("Day", Week.DAYS.toList(), Week.indexOf(vm.day).coerceAtLeast(0), { vm.day = Week.DAYS[it] })
                    val names = vm.plan?.days?.get(vm.day) ?: emptyList()
                    Column(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp).verticalScroll(rememberScrollState())) {
                        if (names.isEmpty()) {
                            Text(
                                "Rest day. Pick another day, or add exercises to this plan.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        names.forEach { name ->
                            ExerciseCard(name, vm.drafts.getOrPut(name) { RecordDraft() })
                        }
                    }
                    ErrorText(error)
                    Button({ save() }, enabled = !saving, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        Text(if (saving) "Saving..." else "Save workout")
                    }
                }
            }
        }
    }

    @Composable
    private fun ExerciseCard(name: String, draft: RecordDraft) {
        val target = vm.plan?.target(vm.day, name)
        val summary = target?.summary().orEmpty()
        val lines = listOfNotNull(
            if (summary.isEmpty()) null else "Target: $summary",
            target?.progression?.takeIf { it.isNotEmpty() },
        )
        Card(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Text(name, fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            if (lines.isNotEmpty()) {
                Text(lines.joinToString("\n"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    draft.sets, { draft.sets = it }, label = { Text("Sets") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    draft.reps, { draft.reps = it }, label = { Text("Reps") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    draft.weight, { draft.weight = it }, label = { Text("Weight") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1.2f),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton({
                    val next = if (draft.unit == "lbs") "kg" else "lbs"
                    val current = draft.weight.toDoubleOrNull()
                    if (current != null) {
                        val converted = if (next == "kg") WeightUnits.poundsToKg(current) else WeightUnits.kgToPounds(current)
                        draft.weight = WeightUnits.format(converted)
                    }
                    draft.unit = next
                }) { Text(draft.unit) }
                Row(Modifier.padding(start = 12.dp)) {
                    for (value in 1..5) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .heightIn(min = 48.dp).widthIn(min = 36.dp)
                                .clickable { draft.rating = if (draft.rating == value) 0 else value }
                                .padding(horizontal = 6.dp)
                                .semantics { contentDescription = "$value star${if (value > 1) "s" else ""}" },
                        ) {
                            Text(
                                "★", fontSize = 22.sp,
                                color = if (value <= draft.rating) Color(0xFFF2B705) else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun save() {
        val names = vm.plan?.days?.get(vm.day) ?: emptyList()
        if (names.isEmpty()) {
            error = "This day has no exercises to log."
            return
        }
        val session = WorkoutSession()
        session.day = vm.day
        session.loggedAt = System.currentTimeMillis()
        for (name in names) {
            val draft = vm.drafts[name] ?: continue
            val setsText = draft.sets.trim()
            val repsText = draft.reps.trim()
            val weightText = draft.weight.trim()
            if (setsText.isEmpty() && repsText.isEmpty() && weightText.isEmpty()) {
                continue
            }
            val sets = if (setsText.isEmpty()) 1 else setsText.toIntOrNull()
            val reps = repsText.toIntOrNull()
            val weight = weightText.toDoubleOrNull()
            if (sets == null || sets <= 0 || reps == null || reps <= 0 || weight == null || weight < 0) {
                error = "Enter sets, reps, and weight for $name."
                return
            }
            val entry = SessionEntry()
            entry.name = name
            entry.sets = sets
            entry.reps = reps
            entry.weightLbs = if (draft.unit == "kg") WeightUnits.kgToPounds(weight) else weight
            entry.rating = draft.rating
            session.entries.add(entry)
        }
        if (session.entries.isEmpty()) {
            error = "Log at least one exercise."
            return
        }
        error = null
        saving = true
        repo.saveSession(session, object : FittmmRepository.Done {
            override fun onSuccess() {
                if (isDestroyed) return
                finish()
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                saving = false
                error = message
            }
        })
    }
}
