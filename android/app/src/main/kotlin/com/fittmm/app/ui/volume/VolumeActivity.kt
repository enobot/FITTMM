package com.fittmm.app.ui.volume

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.fittmm.app.data.Catalog
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.data.UserProfile
import com.fittmm.app.data.VolumeSummary
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.Units
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.theme.FittmmTheme
import com.fittmm.app.ui.theme.fittmm
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Totals, weekly volume, body-part split and per-exercise bests, same as the website's Volume page. */
class VolumeActivity : AppCompatActivity() {
    private val repo = FittmmRepository()
    private var metric by mutableStateOf(false)
    private var days by mutableIntStateOf(30)
    private var summary by mutableStateOf<VolumeSummary?>(null)
    private var status by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!requireSignedIn(repo)) return
        setContent {
            FittmmTheme {
                var showTable by rememberSaveable { mutableStateOf(false) }
                VolumeScreen(
                    metric, days, summary, status, showTable,
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                    onRange = { days = it; load() },
                    onToggleTable = { showTable = !showTable },
                )
            }
        }
        repo.loadProfile(object : FittmmRepository.ValueCallback<UserProfile> {
            override fun onSuccess(value: UserProfile?) {
                metric = value?.metric() == true
                if (!isDestroyed) load()
            }

            override fun onError(message: String) {
                if (!isDestroyed) load()
            }
        })
    }

    private fun load() {
        status = "Adding up your sets..."
        repo.loadVolume(days, object : FittmmRepository.ValueCallback<VolumeSummary> {
            override fun onSuccess(value: VolumeSummary?) {
                if (isDestroyed || value == null) return
                summary = value
                status = if (value.workouts == 0) "No sets logged in this range yet. Record a workout to see your volume." else ""
            }

            override fun onError(message: String) {
                if (!isDestroyed) status = message
            }
        })
    }
}

private val RANGES = listOf(7 to "7 days", 30 to "30 days", 90 to "90 days", 365 to "1 year")

@Composable
private fun VolumeScreen(
    metric: Boolean, days: Int, v: VolumeSummary?, status: String, showTable: Boolean,
    onBack: () -> Unit, onRange: (Int) -> Unit, onToggleTable: () -> Unit,
) {
    val unit = Units.weightUnit(metric)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    ScreenColumn {
        BackBar("Volume", onBack)
        Text(
            "Volume is reps × weight, added up across every set. Bodyweight sets count toward sets and reps but add no weight.",
            color = muted, fontSize = 13.sp,
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((value, label) in RANGES) {
                val modifier = Modifier.weight(1f)
                if (value == days) Button({ onRange(value) }, modifier, contentPadding = TINY) { Text(label, fontSize = 13.sp) }
                else OutlinedButton({ onRange(value) }, modifier, contentPadding = TINY) { Text(label, fontSize = 13.sp) }
            }
        }
        if (v != null) {
            val rangeLabel = if (days == 365) "year" else "$days days"
            Text("Total volume, last $rangeLabel ($unit)", color = muted, fontSize = 13.sp, modifier = Modifier.padding(top = 16.dp))
            Text(Units.volumeText(v.totalVolume, metric), style = MaterialTheme.typography.displayMedium, fontSize = 56.sp)
            val change = if (v.lastWeek > 0) {
                val pct = ((v.thisWeek - v.lastWeek) / v.lastWeek * 100).roundToInt()
                "${if (pct >= 0) "up" else "down"} ${abs(pct)}% from last week"
            } else if (v.thisWeek > 0) "nothing logged last week" else ""
            Text(
                "This week ${Units.volumeText(v.thisWeek, metric)} $unit" +
                    (if (change.isNotEmpty()) ", $change" else "") +
                    "\n${v.workouts} workouts, ${v.sets} sets, ${v.reps} reps",
                fontSize = 15.sp,
            )
        }
        if (status.isNotEmpty()) Text(status, color = muted, modifier = Modifier.padding(top = 8.dp))
        if (v != null && v.workouts > 0) VolumeDetails(v, metric, unit, showTable, onToggleTable)
    }
}

private val TINY = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 8.dp)

@Composable
private fun VolumeDetails(v: VolumeSummary, metric: Boolean, unit: String, showTable: Boolean, onToggleTable: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val parse = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val show = SimpleDateFormat("MMM d", Locale.US)
    val label = { iso: String -> runCatching { show.format(parse.parse(iso)!!) }.getOrDefault(iso) }

    Section("Volume per week ($unit)", Modifier.padding(top = 20.dp))
    Text("Tap a bar to see its total.", color = muted, fontSize = 13.sp)
    // Both charts every time, same as the website: weeks show the trend, days show the detail
    Chart(v.weekly.map { BarChartView.Bar(label(it.date), it.volume, "Week of ${label(it.date)}: ${Units.volumeText(it.volume, metric)} $unit") })
    Section("Volume per day ($unit)", Modifier.padding(top = 20.dp))
    Chart(v.daily.map { BarChartView.Bar(label(it.date), it.volume, "${label(it.date)}: ${Units.volumeText(it.volume, metric)} $unit") })

    // The weekly numbers as a table, for anyone who'd rather read than tap bars
    TextButton(onToggleTable, Modifier.padding(top = 8.dp)) {
        Text(if (showTable) "Hide weekly numbers" else "Show weekly numbers as a table")
    }
    if (showTable) {
        TableRow("Week of", "Workouts", "Volume ($unit)", header = true)
        for (week in v.weekly) {
            val spoken = "Week of ${label(week.date)}: ${week.workouts} " +
                "${if (week.workouts == 1) "workout" else "workouts"}, ${Units.volumeText(week.volume, metric)} $unit"
            TableRow(label(week.date), week.workouts.toString(), Units.volumeText(week.volume, metric), spoken = spoken)
        }
    }

    Section("By body part", Modifier.padding(top = 24.dp))
    val maxPart = v.byBodyPart.maxOfOrNull { it.volume }?.coerceAtLeast(1.0) ?: 1.0
    Column(Modifier.padding(top = 8.dp)) {
        for (part in v.byBodyPart) {
            val name = if (part.bodyPart == "other") "Other or custom" else Catalog.label(part.bodyPart)
            Text("$name: ${Units.volumeText(part.volume, metric)} $unit, ${part.sets} ${if (part.sets == 1) "set" else "sets"}",
                fontSize = 15.sp, modifier = Modifier.padding(vertical = 6.dp))
            LinearProgressIndicator(
                progress = { (part.volume / maxPart).toFloat() },
                modifier = Modifier.fillMaxWidth().height(10.dp).padding(bottom = 0.dp).clip(RoundedCornerShape(4.dp)),
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
        }
    }

    Section("By exercise", Modifier.padding(top = 24.dp))
    Column(Modifier.padding(top = 8.dp)) {
        for (e in v.byExercise) {
            val best = if (e.bestWeight > 0) "${Units.weightText(e.bestWeight, metric)} × ${e.bestSetReps}" else "${e.bestSetReps} reps"
            val oneRm = if (e.estimatedOneRepMax > 0) ", est. 1RM ${Units.weightText(e.estimatedOneRepMax, metric)}" else ""
            Column(Modifier.padding(vertical = 6.dp)) {
                Text(e.name, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("${e.sets} sets, ${Units.volumeText(e.volume, metric)} $unit, best $best$oneRm", fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun Section(title: String, modifier: Modifier = Modifier) {
    Text(title, style = MaterialTheme.typography.headlineMedium, modifier = modifier)
}

/** The existing bar chart view, hosted in Compose. */
@Composable
private fun Chart(bars: List<BarChartView.Bar>) {
    AndroidView(
        factory = { BarChartView(it) },
        update = { it.setBars(bars) },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

/** One row of the weekly table: the week, its workouts and its volume, in three columns. */
@Composable
private fun TableRow(week: String, workouts: String, volume: String, header: Boolean = false, spoken: String? = null) {
    val color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val size = if (header) 13.sp else 15.sp
    val weight = if (header) FontWeight.Bold else FontWeight.Normal
    // The row reads as one sentence to a screen reader
    val modifier = if (spoken != null) Modifier.semantics(mergeDescendants = true) { contentDescription = spoken } else Modifier
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).then(modifier)) {
        Text(week, Modifier.weight(1.2f), color = color, fontSize = size, fontWeight = weight)
        Text(workouts, Modifier.weight(1f), color = color, fontSize = size, fontWeight = weight, textAlign = TextAlign.End)
        Text(volume, Modifier.weight(1.2f), color = color, fontSize = size, fontWeight = weight, textAlign = TextAlign.End)
    }
}
