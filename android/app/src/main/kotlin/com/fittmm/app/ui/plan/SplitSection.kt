package com.fittmm.app.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import com.fittmm.app.logic.SplitPlans
import com.fittmm.app.logic.SplitSetup
import com.fittmm.app.ui.Card
import com.fittmm.app.ui.Dropdown

class SplitViewModel : ViewModel() {
    val setup = SplitSetup()
}

/**
 * The optional "start from a split" part of Create a plan, like the website's SplitPicker.
 * The choices live in [setup]; this only draws them. [revision] is bumped after every change
 * to it, so the pieces that read it draw again.
 */
@Composable
fun SplitSection(setup: SplitSetup, weekdays: List<String>, revision: Int, changed: () -> Unit) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    revision.let {}
    val splitIds = listOf(SplitSetup.NONE) + SplitPlans.SPLITS.keys + SplitSetup.CUSTOM
    val splitNames = listOf("Build it myself") + SplitPlans.SPLITS.values.map { it.label } + "Custom"
    Label("Split (optional)")
    Dropdown("Split", splitNames, splitIds.indexOf(setup.splitId).coerceAtLeast(0), {
        if (splitIds[it] != setup.splitId) {
            setup.changeSplit(splitIds[it])
            changed()
        }
    })

    if (setup.splitId != SplitSetup.NONE) {
        val ids = SplitPlans.EQUIPMENT.keys.toList()
        Label("Equipment")
        Dropdown("Equipment", SplitPlans.EQUIPMENT.values.toList(), ids.indexOf(setup.equipment).coerceAtLeast(0), {
            if (ids[it] != setup.equipment) {
                setup.equipment = ids[it]
                changed()
            }
        })
    }

    if (setup.splitId == SplitSetup.CUSTOM) {
        setup.customDays.forEachIndexed { index, day -> CustomDayCard(setup, index, day, changed) }
        TextButton(
            { setup.addDay(); changed() },
            enabled = setup.customDays.size < SplitSetup.MAX_CUSTOM_DAYS,
        ) { Text("Add day") }
    }

    val preview = setup.preview(weekdays) ?: return
    if (!preview.ready) {
        Text("Tick at least one muscle for each day.", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
    }
    if (preview.assignment.isEmpty()) {
        Text("Tick your training days to see the suggestion.", color = secondary, modifier = Modifier.padding(top = 8.dp))
        return
    }
    val labels = preview.days.indices.map { setup.optionLabel(preview, it) }
    preview.assignment.forEach { (weekday, dayIndex) ->
        Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Label(weekday)
            Dropdown(weekday, labels, dayIndex, {
                if (it != dayIndex) {
                    setup.overrides[weekday] = it
                    changed()
                }
            })
            preview.selectedByDay.getValue(weekday).forEach { name ->
                Pair(name, "${SplitPlans.SETS} × ${SplitPlans.REPS}")
            }
        }
    }
    if (preview.weeklySets.isNotEmpty()) {
        Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Text("Weekly sets", fontSize = 18.sp)
            preview.weeklySets.forEach { (muscle, sets) -> Pair(muscle, SplitPlans.formatSets(sets)) }
            Text(
                "A set counts as half for a helper muscle. Sets and reps are a starting " +
                    "point and aren't saved with the plan.",
                color = secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
    if (preview.unscheduled.isNotEmpty()) {
        Text(
            "Not on any day: ${preview.unscheduled.joinToString(", ")}",
            color = secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
}

@Composable
private fun Pair(left: String, right: String) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(left, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(right, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun CustomDayCard(setup: SplitSetup, index: Int, day: SplitSetup.CustomDay, changed: () -> Unit) {
    // Typing goes through local state so the cursor stays put; the setup keeps the value
    var name by remember(day) { mutableStateOf(day.name) }
    Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                name, {
                    name = it.take(30)
                    day.name = name
                    changed()
                },
                label = { Text("Day ${index + 1} name") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.weight(1f),
            )
            TextButton(
                { setup.removeDay(index); changed() },
                enabled = setup.customDays.size > 1,
                modifier = Modifier.semantics { contentDescription = "Remove day ${index + 1}" },
            ) { Text("Remove") }
        }
        SplitPlans.CUSTOM_GROUPS.keys.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { group ->
                    Row(
                        Modifier.weight(1f).semantics { contentDescription = "$group on day ${index + 1}" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(group in day.groups, { setup.toggleGroup(index, group); changed() })
                        Text(group)
                    }
                }
            }
        }
    }
}
