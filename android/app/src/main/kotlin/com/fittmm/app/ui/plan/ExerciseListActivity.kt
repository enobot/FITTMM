package com.fittmm.app.ui.plan

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fittmm.app.data.Catalog
import com.fittmm.app.data.Exercise
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.data.Nav
import com.fittmm.app.data.Week
import com.fittmm.app.data.WorkoutPlan
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.Card
import com.fittmm.app.ui.ErrorText
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.theme.FittmmTheme
import kotlinx.coroutines.launch
import java.util.ArrayList

class ExerciseListActivity : AppCompatActivity() {
    private val vm: DraftViewModel by viewModels()
    private val repo = FittmmRepository()
    private var loadError by mutableStateOf<String?>(null)
    private val reviewLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val json = result.data?.getStringExtra(Nav.PLAN)
            if (json != null) {
                vm.plan = WorkoutPlan.fromJson(json)
            }
            vm.edits++
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!requireSignedIn(repo)) {
            return
        }
        setContent { FittmmTheme { Screen() } }
        ensurePlan()
    }

    @Composable
    private fun Screen() {
        vm.edits.let {}
        var adding by rememberSaveable { mutableStateOf(false) }
        val days = daysInPlan()
        val catalog = remember(vm.custom.size, vm.library.size) { catalog() }
        val query = vm.query.trim().lowercase()
        val visible = catalog.filter { exercise ->
            val nameOk = query.isEmpty() || exercise.name.lowercase().contains(query)
            val partOk = vm.filter == "all" || exercise.bodyPart.equals(vm.filter, true)
            nameOk && partOk
        }
        val selected = vm.plan.days[vm.day] ?: emptyList()
        val chosen = selected.map { it.lowercase() }.toSet()
        val listState = rememberLazyListState()
        val scope = rememberCoroutineScope()
        // Set when a pick should bring the top of the list back into view once it has been laid out
        var scrollToTop by remember { mutableStateOf(false) }
        LaunchedEffect(selected.size, scrollToTop) {
            if (scrollToTop) {
                listState.scrollToItem(0)
                scrollToTop = false
            }
        }

        ScreenColumn(scroll = false) {
            BackBar("Exercises") { onBackPressedDispatcher.onBackPressed() }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                days.forEach { day ->
                    FilterChip(day == vm.day, {
                        vm.day = day
                        scope.launch { listState.scrollToItem(0) }
                    }, label = { Text(day.take(3)) })
                }
            }
            OutlinedTextField(
                vm.query, { vm.query = it }, label = { Text("Search exercises") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                (listOf("all") + Catalog.BODY_PARTS.toList()).forEach { filter ->
                    FilterChip(
                        filter == vm.filter, { vm.filter = filter },
                        label = { Text(if (filter == "all") "All" else Catalog.label(filter)) },
                    )
                }
            }
            ErrorText(loadError, Modifier.padding(top = 12.dp))
            if (visible.isEmpty()) {
                Text("No exercises match.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
            }
            // The day's picks scroll with the catalog, so a long list doesn't squeeze it
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), listState) {
                if (selected.isNotEmpty()) {
                    item(key = "picks") { Picks(selected) }
                }
                items(visible, key = { it.name.lowercase() }) { exercise ->
                    ExerciseRow(exercise, exercise.name.lowercase() in chosen) { checked ->
                        // A new row above the first one would otherwise appear out of sight
                        val atTop = !listState.canScrollBackward
                        toggle(exercise, checked)
                        if (atTop) scrollToTop = true
                    }
                }
            }
            TextButton({ adding = true }, Modifier.fillMaxWidth()) { Text("Don't see an exercise? Add your own") }
            Button({ openReview() }, Modifier.fillMaxWidth()) { Text("Review plan") }
        }
        if (adding) {
            AddExerciseDialog(repo, ::catalog, { !isDestroyed }, ::addToDay) { adding = false }
        }
    }

    @Composable
    private fun Picks(selected: List<String>) {
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Text("Selected for ${vm.day}", fontSize = 16.sp)
            selected.toList().forEach { name ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    TextButton(
                        { remove(name) },
                        modifier = Modifier.semantics { contentDescription = "Remove $name" },
                    ) { Text("Remove") }
                }
            }
        }
    }

    @Composable
    private fun ExerciseRow(exercise: Exercise, checked: Boolean, onToggle: (Boolean) -> Unit) {
        Card(Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { onToggle(!checked) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (exercise.image.isNotEmpty()) {
                    AsyncImage(
                        exercise.image, null, contentScale = ContentScale.Crop,
                        modifier = Modifier.width(64.dp).height(48.dp).background(Color.White),
                    )
                    Row(Modifier.width(12.dp)) {}
                }
                Column(Modifier.weight(1f)) {
                    Text(exercise.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(Catalog.label(exercise.bodyPart), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Checkbox(checked, onCheckedChange = null)
            }
        }
    }

    private fun ensurePlan() {
        if (vm.ready) {
            if (vm.day.isEmpty()) vm.day = defaultDay()
            loadCustom()
            return
        }
        val json = intent.getStringExtra(Nav.PLAN)
        if (json != null) {
            vm.plan = WorkoutPlan.fromJson(json)
            vm.ready = true
            vm.day = defaultDay()
            loadCustom()
            return
        }
        repo.loadPlan(object : FittmmRepository.ValueCallback<WorkoutPlan> {
            override fun onSuccess(value: WorkoutPlan?) {
                vm.plan = value ?: emptyPlan()
                vm.ready = true
                if (isDestroyed) return
                vm.day = defaultDay()
                loadCustom()
            }

            override fun onError(message: String) {
                vm.plan = emptyPlan()
                vm.ready = true
                if (isDestroyed) return
                vm.day = defaultDay()
                loadError = message
            }
        })
    }

    private fun emptyPlan(): WorkoutPlan {
        val plan = WorkoutPlan()
        for (day in Week.DAYS) {
            plan.days[day] = ArrayList()
        }
        return plan
    }

    private fun defaultDay(): String {
        val days = daysInPlan()
        val today = Week.today()
        return if (days.contains(today)) today else days.first()
    }

    private fun daysInPlan(): List<String> {
        val ordered = Week.DAYS.filter { vm.plan.days.containsKey(it) }
        return if (ordered.isEmpty()) Week.DAYS.toList() else ordered
    }

    /** The user's own exercises plus the photo library, from the API. */
    private fun loadCustom() {
        repo.loadExercises(object : FittmmRepository.ValueCallback<List<Exercise>> {
            override fun onSuccess(value: List<Exercise>?) {
                val mine = value.orEmpty().filter { it.custom }
                val library = value.orEmpty().filter { !it.custom }
                vm.custom.clear()
                vm.library.clear()
                vm.custom.addAll(mine)
                vm.library.addAll(library)
            }

            override fun onError(message: String) = Unit
        })
    }

    /** Quick picks first, then the user's own exercises, then the full library. */
    private fun catalog(): List<Exercise> {
        val byName = vm.library.associateBy { it.name.lowercase() }
        val presets = Catalog.presets().map { preset ->
            val key = preset.name.lowercase()
            val match = byName[key] ?: Catalog.PHOTO_ALIASES[key]?.let { byName[it] }
            if (match != null) preset.image = match.image
            preset
        }
        val taken = presets.map { it.name.lowercase() }.toMutableSet()
        val mine = vm.custom.filter { taken.add(it.name.lowercase()) }
        val rest = vm.library.filter { taken.add(it.name.lowercase()) }
        return presets + mine + rest
    }

    private fun setDay(names: List<String>) {
        vm.plan.days[vm.day] = ArrayList(names)
        vm.edits++
    }

    private fun toggle(exercise: Exercise, checked: Boolean) {
        val current = ArrayList(vm.plan.days[vm.day] ?: emptyList())
        if (checked) {
            if (current.none { it.equals(exercise.name, true) }) current.add(exercise.name)
        } else {
            current.removeAll { it.equals(exercise.name, true) }
        }
        setDay(current)
    }

    private fun remove(name: String) {
        val current = ArrayList(vm.plan.days[vm.day] ?: emptyList())
        current.removeAll { it.equals(name, true) }
        setDay(current)
    }

    private fun addToDay(exercise: Exercise) {
        vm.custom.add(exercise)
        val current = ArrayList(vm.plan.days[vm.day] ?: emptyList())
        current.add(exercise.name)
        setDay(current)
    }

    private fun openReview() {
        reviewLauncher.launch(
            Intent(this, ReviewActivity::class.java).putExtra(Nav.PLAN, vm.plan.toJson())
        )
    }
}
