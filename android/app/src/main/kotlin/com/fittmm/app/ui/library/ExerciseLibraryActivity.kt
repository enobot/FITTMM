package com.fittmm.app.ui.library

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fittmm.app.data.Catalog
import com.fittmm.app.data.Exercise
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.logic.LibraryFilter
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.Dropdown
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.theme.FittmmTheme
import com.fittmm.app.ui.theme.fittmm

/** Every exercise with a photo; tap one for steps, form pointers and videos. */
class ExerciseLibraryActivity : AppCompatActivity() {
    private val repo = FittmmRepository()
    private var all by mutableStateOf<List<Exercise>>(emptyList())
    // Loading and errors are shown in the count line, so the filters can't cover them up
    private var loading by mutableStateOf(true)
    private var problem by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!requireSignedIn(repo)) return
        setContent { FittmmTheme { Screen() } }
        load()
    }

    @androidx.compose.runtime.Composable
    private fun Screen() {
        var query by rememberSaveable { mutableStateOf("") }
        var part by rememberSaveable { mutableStateOf("") }
        var equipmentIndex by rememberSaveable { mutableIntStateOf(0) }
        var levelIndex by rememberSaveable { mutableIntStateOf(0) }
        // The equipment choices come from the exercises themselves
        val equipmentOptions = remember(all) { LibraryFilter.equipmentOptions(all) }
        val equipment = equipmentOptions.getOrNull(equipmentIndex - 1).orEmpty()
        val level = LibraryFilter.LEVELS.toList().getOrNull(levelIndex - 1).orEmpty()
        val visible = remember(all, query, part, equipment, level) {
            LibraryFilter.filter(all, query.trim().lowercase(), part, equipment, level)
        }
        val filtersOn = query.isNotBlank() || part.isNotEmpty() || equipment.isNotEmpty() || level.isNotEmpty()
        val count = when {
            problem != null -> problem
            loading -> "Loading exercises..."
            all.isEmpty() -> "No exercises yet."
            visible.isEmpty() -> "Nothing matches. Try a shorter search or fewer filters."
            visible.size == 1 -> "1 exercise"
            else -> "${visible.size} exercises with photos and how-to videos"
        }

        ScreenColumn(scroll = false) {
            BackBar("Exercises") { onBackPressedDispatcher.onBackPressed() }
            OutlinedTextField(
                query, { query = it }, label = { Text("Search exercises") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dropdown(
                    "Equipment", listOf("Any equipment") + equipmentOptions.map { Catalog.label(it) },
                    equipmentIndex, { equipmentIndex = it }, Modifier.weight(1f),
                )
                Dropdown(
                    "Level", listOf("Any level") + LibraryFilter.LEVELS.map { Catalog.label(it) },
                    levelIndex, { levelIndex = it }, Modifier.weight(1f),
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf("" to "All") + Catalog.BODY_PARTS.map { it to Catalog.label(it) }).forEach { (value, label) ->
                    FilterChip(part == value, { part = value }, label = { Text(label) })
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    count.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                )
                if (filtersOn) {
                    TextButton({ query = ""; part = ""; equipmentIndex = 0; levelIndex = 0 }) { Text("Clear filters") }
                }
            }
            LazyVerticalGrid(
                GridCells.Fixed(2), Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(visible) { exercise ->
                    ExerciseCard(exercise) {
                        startActivity(Intent(this@ExerciseLibraryActivity, ExerciseDetailActivity::class.java)
                            .putExtra(ExerciseDetailActivity.ID, exercise.apiId()))
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun ExerciseCard(exercise: Exercise, onOpen: () -> Unit) {
        val tags = listOf(Catalog.label(exercise.bodyPart), Catalog.label(exercise.equipment))
            .filter { it.isNotEmpty() }
            .plus(if (exercise.custom) listOf("Yours") else emptyList())
            .joinToString(", ")
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.fittmm.surface)
                .clickable(onClick = onOpen),
        ) {
            AsyncImage(
                exercise.image.ifEmpty { null }, null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(112.dp).background(Color.White),
            )
            Text(
                exercise.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
            )
            Text(
                tags, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
            )
        }
    }

    private fun load() {
        repo.loadExercises(object : FittmmRepository.ValueCallback<List<Exercise>> {
            override fun onSuccess(value: List<Exercise>?) {
                if (isDestroyed) return
                loading = false
                all = value.orEmpty()
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                loading = false
                problem = message
            }
        })
    }
}
