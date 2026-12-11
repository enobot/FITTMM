package com.fittmm.app.ui.recommend

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.fittmm.app.data.Week
import com.fittmm.app.logic.Recommender
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.Card
import com.fittmm.app.ui.Dropdown
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.plan.ReviewActivity
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.theme.FittmmTheme

/** The website's "Recommend a workout" page: choose, read why, adjust, then review and save. */
class RecommendActivity : AppCompatActivity() {
    private val vm: RecommendViewModel by viewModels()
    private val repo = FittmmRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!requireSignedIn(repo)) {
            return
        }
        setContent { FittmmTheme { Screen() } }
    }

    @Composable
    private fun Screen() {
        ScreenColumn {
            BackBar("Recommend a workout") { onBackPressedDispatcher.onBackPressed() }
            Label("Goal")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Recommender.GOALS.forEach { (id, label) ->
                    FilterChip(id == vm.goal, { vm.goal = id }, label = { Text(label) })
                }
            }
            Label("Focus muscles (up to 3, optional)", top = 12)
            Recommender.MUSCLES.entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth()) {
                    pair.forEach { (id, label) ->
                        val on = id in vm.focus
                        Row(Modifier.weight(1f).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                on, { if (it) vm.focus.add(id) else vm.focus.remove(id) },
                                enabled = on || vm.focus.size < Recommender.MAX_FOCUS,
                            )
                            Text(label)
                        }
                    }
                }
            }
            Label("Workout split", top = 12)
            val ids = Recommender.SPLITS.keys.toList()
            Dropdown("Workout split", Recommender.SPLITS.values.toList(), ids.indexOf(vm.split).coerceAtLeast(0), {
                if (ids[it] != vm.split) {
                    vm.split = ids[it]
                    // Keep the day count if the new split allows it, else take the closest
                    vm.days = Recommender.daysFor(vm.split).minByOrNull { n -> Math.abs(n - vm.days) } ?: vm.days
                }
            })
            Label("Days per week")
            val counts = Recommender.daysFor(vm.split).toList()
            Dropdown("Days per week", counts.map { it.toString() }, counts.indexOf(vm.days).coerceAtLeast(0), {
                vm.days = counts[it]
            })
            Button({
                vm.plan = Recommender.recommend(vm.goal, vm.split, vm.days, vm.focus.toList())
                vm.planGoal = vm.goal
                vm.planSplit = vm.split
                vm.planFocus = vm.focus.toList()
            }, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(if (vm.plan == null) "Suggest a plan" else "Suggest again")
            }
            vm.plan?.let { PlanResult(it) }
        }
    }

    @Composable
    private fun Label(text: String, top: Int = 0) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(top = top.dp, bottom = 4.dp))
    }

    @Composable
    private fun PlanResult(plan: Recommender.Plan) {
        vm.edits.let {}
        val secondary = MaterialTheme.colorScheme.onSurfaceVariant
        val goal = Recommender.GOALS.getValue(vm.planGoal).lowercase()
        Text("Why this plan fits $goal", fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp))
        Recommender.reasons(vm.planGoal).forEach { reason ->
            Text("• ${reason.text}", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            Text(
                reason.sourceLabel, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp,
                modifier = Modifier.heightIn(min = 40.dp).clickable { open(reason.sourceUrl) },
            )
        }
        Text(
            "Rest times and exercise choices are practical starting points. This is general " +
                "guidance for healthy adults, not medical advice.",
            color = secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp),
        )
        plan.notes.forEach { Text(it, color = Color(0xFFF2B705), fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
        val totals = Recommender.weeklySets(plan).map { (muscle, sets) -> "${Recommender.MUSCLES[muscle]} $sets" }
        Text("Weekly sets: ${totals.joinToString(" · ")}", fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))

        plan.days.forEach { SessionCard(plan, it) }

        Text(
            "Next you can review the week, then save. Saving replaces your current weekly schedule.",
            color = secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp),
        )
        Button({ review() }) { Text("Review and save") }
    }

    @Composable
    private fun SessionCard(plan: Recommender.Plan, session: Recommender.Session) {
        Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Text(session.title, fontSize = 18.sp)
            Dropdown("Weekday for ${session.title}", Week.DAYS.toList(), Week.indexOf(session.day), { position ->
                val picked = Week.DAYS[position]
                if (picked != session.day) {
                    // A day that's already taken trades places with this one
                    plan.days.firstOrNull { it.day == picked }?.day = session.day
                    session.day = picked
                    vm.edits++
                }
            })
            session.exercises.forEach { ExerciseBlock(session, it) }
        }
    }

    @Composable
    private fun ExerciseBlock(session: Recommender.Session, item: Recommender.Item) {
        var picked by remember(item) { mutableStateOf(item.picked) }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                picked, { picked = it; item.picked = it; vm.edits++ },
                modifier = Modifier.semantics { contentDescription = "Keep ${item.name} on ${session.day}" },
            )
            // Other moves for the same muscle that aren't already on this day
            val options = Recommender.pool(item.muscle).map { it.name }
                .filter { it == item.name || !Recommender.has(session, it) }
            Dropdown("Swap ${item.name} on ${session.day}", options, options.indexOf(item.name).coerceAtLeast(0), {
                if (options[it] != item.name) {
                    Recommender.swap(vm.planGoal, item, options[it])
                    vm.edits++
                }
            }, Modifier.weight(1f))
        }
        val target = item.target
        // Typing goes through local state; the target is keyed on the exercise so a swap refills the boxes
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NumberField("Sets", item.name, target.sets) { target.sets = it; vm.edits++ }
            NumberField("Min reps", item.name, target.reps) { target.reps = it }
            NumberField("Max reps", item.name, target.repsMax) { target.repsMax = it }
            NumberField("Rest (s)", item.name, target.restSeconds) { target.restSeconds = it }
        }
        Text(target.progression.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
    }

    @Composable
    private fun androidx.compose.foundation.layout.RowScope.NumberField(
        label: String, key: Any, value: Int?, onChange: (Int?) -> Unit,
    ) {
        var text by remember(key) { mutableStateOf(value?.toString().orEmpty()) }
        OutlinedTextField(
            text, { text = it.filter(Char::isDigit); onChange(text.toIntOrNull()) },
            label = { Text(label, maxLines = 1, fontSize = 11.sp) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
        )
    }

    private fun open(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    private fun review() {
        val plan = vm.plan ?: return
        val week = Recommender.toWeek(plan, vm.planGoal, vm.planSplit, vm.planFocus)
        if (!week.hasSelections()) {
            Toast.makeText(this, "Keep at least one exercise.", Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(
            Intent(this, ReviewActivity::class.java)
                .putExtra(Nav.PLAN, week.toJson())
                .putExtra(Nav.REPLACES, true)
        )
    }
}
