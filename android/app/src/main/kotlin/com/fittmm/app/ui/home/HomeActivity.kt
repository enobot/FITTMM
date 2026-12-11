package com.fittmm.app.ui.home

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.fittmm.app.R
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.data.Nav
import com.fittmm.app.data.UserProfile
import com.fittmm.app.data.VolumeSummary
import com.fittmm.app.data.Week
import com.fittmm.app.data.WeightEntry
import com.fittmm.app.data.WorkoutPlan
import com.fittmm.app.data.WorkoutSession
import com.fittmm.app.logic.BodyTrend
import com.fittmm.app.logic.DaySession
import com.fittmm.app.logic.ProgressSeries
import com.fittmm.app.logic.WeightUnits
import com.fittmm.app.ui.Card
import com.fittmm.app.ui.Label
import com.fittmm.app.ui.Note
import com.fittmm.app.ui.NoteText
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.Units
import com.fittmm.app.ui.library.ExerciseLibraryActivity
import com.fittmm.app.ui.plan.ExerciseListActivity
import com.fittmm.app.ui.plan.PlanActivity
import com.fittmm.app.ui.progress.ProgressActivity
import com.fittmm.app.ui.recommend.RecommendActivity
import com.fittmm.app.ui.record.RecordActivity
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.settings.SettingsActivity
import com.fittmm.app.ui.theme.FittmmTheme
import com.fittmm.app.ui.tools.BmiActivity
import com.fittmm.app.ui.tools.PlateActivity
import com.fittmm.app.ui.volume.VolumeActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/** The home screen: today's session, the week, volume, progress and body cards. */
class HomeActivity : AppCompatActivity() {
    private val repo = FittmmRepository()
    private var selectedDay by mutableStateOf(Week.today())
    private var currentPlan by mutableStateOf<WorkoutPlan?>(null)
    private var metric by mutableStateOf(false)
    private var networkRetries = 0
    private var planLoaded by mutableStateOf(false)
    private var planProblem by mutableStateOf<String?>(null)
    private var profile by mutableStateOf<UserProfile?>(null)
    // Null until the first load finishes, so the cards can say they're loading
    private var sessions by mutableStateOf<List<WorkoutSession>?>(null)
    private var sessionsProblem by mutableStateOf<String?>(null)
    private var weights by mutableStateOf<List<WeightEntry>>(emptyList())
    private var greeting by mutableStateOf("Hi")
    private var volumeText by mutableStateOf("—")
    private var volumeDelta by mutableStateOf("Log a workout to start loading the bar.")
    private var bodyNote by mutableStateOf<Note?>(null)
    private var logging by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedDay = savedInstanceState?.getString(Nav.DAY) ?: Week.today()
        setContent {
            FittmmTheme {
                HomeScreen()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(Nav.DAY, selectedDay)
    }

    override fun onResume() {
        super.onResume()
        if (!requireSignedIn(repo)) {
            return
        }
        load()
    }

    private fun open(target: Class<*>) = startActivity(Intent(this, target))

    // ---------- Screen ----------

    @Composable
    private fun HomeScreen() {
        val full = Modifier.fillMaxWidth()
        var progressDays by rememberSaveable { mutableIntStateOf(10) }
        ScreenColumn {
            Row(full, verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(Week.longDate(), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        greeting, style = MaterialTheme.typography.displayMedium.copy(fontSize = 40.sp),
                        color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                IconButton({ open(SettingsActivity::class.java) }, Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_settings), "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(full.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ open(PlanActivity::class.java) }) { Text("Create a plan") }
                OutlinedButton({ open(RecommendActivity::class.java) }) { Text("Recommend a workout") }
                OutlinedButton({ open(ExerciseLibraryActivity::class.java) }) { Text("Exercises") }
            }

            Card(full.padding(top = 16.dp).clip(RoundedCornerShape(16.dp)).clickable { open(VolumeActivity::class.java) }) {
                Label("This week's volume")
                Text(volumeText, style = MaterialTheme.typography.displayMedium.copy(fontSize = 56.sp),
                    color = MaterialTheme.colorScheme.onSurface)
                Label(volumeDelta)
            }

            TodayCard(full.padding(top = 16.dp))

            Text("Weekly", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
            WeekBoard(
                currentPlan, selectedDay,
                onDay = { selectedDay = it },
                onEdit = { startActivity(Intent(this@HomeActivity, ExerciseListActivity::class.java).putExtra(Nav.EDIT, true)) },
            )
            Row(full.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((label, target) in listOf(
                    "History" to ProgressActivity::class.java, "Volume" to VolumeActivity::class.java,
                    "BMI" to BmiActivity::class.java, "Plates" to PlateActivity::class.java,
                )) {
                    FilledTonalButton({ open(target) }, Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) {
                        Text(label, fontSize = 14.sp, maxLines = 1)
                    }
                }
            }

            ProgressCard(full.padding(top = 16.dp), progressDays) { progressDays = it }
            BodyCard(full.padding(top = 16.dp))
        }
    }

    /**
     * The picked day's session, like the website's: each planned exercise with what was
     * logged for it that day (from the phone or the website), anything extra that was
     * logged, and the day's total volume.
     */
    @Composable
    private fun TodayCard(modifier: Modifier) {
        val date = DaySession.dateThisWeek(selectedDay, Calendar.getInstance())
        val plan = currentPlan
        val logged = sessions
        val planned = plan?.days?.get(selectedDay).orEmpty()
        val rows = if (logged == null) emptyList<DaySession.Row>()
        else DaySession.rows(planned, logged, DaySession.isoDay(date), TimeZone.getDefault())
        val message = when {
            !planLoaded || logged == null -> "Loading..."
            rows.isNotEmpty() -> null
            planProblem != null -> planProblem
            plan == null || !plan.hasSelections() -> "No plan yet. Create one to get started."
            else -> "Rest day. Take a break!"
        }
        val notes = listOfNotNull(message, sessionsProblem?.let { "Couldn't load logged sets. $it" })
        val anyLogged = DaySession.anyLogged(rows)
        val unit = Units.weightUnit(metric)

        Card(modifier) {
            Label(SimpleDateFormat("EEE, MMM d", Locale.US).format(date.time))
            Text(
                if (selectedDay == Week.today()) "Today's session" else "$selectedDay's session",
                fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp),
            )
            if (notes.isNotEmpty()) Text(notes.joinToString("\n"), fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            Column(Modifier.padding(top = 4.dp)) { rows.forEach { SessionRow(it) } }
            if (anyLogged) {
                Text(
                    "Day total ${Units.volumeText(DaySession.total(rows), metric)} $unit",
                    fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
            Button(
                { startActivity(Intent(this@HomeActivity, RecordActivity::class.java).putExtra(Nav.DAY, selectedDay)) },
                Modifier.fillMaxWidth().padding(top = 12.dp),
            ) { Text(if (anyLogged) "Add sets" else "Record this day") }
        }
    }

    @Composable
    private fun SessionRow(row: DaySession.Row) {
        // "2 × 5 at 185 lb", or "3 × 10 reps" for bodyweight sets
        val lines = row.groups.map {
            if (it.weightLbs > 0) "${it.sets} × ${it.reps} at ${Units.weightText(it.weightLbs, metric)}"
            else "${it.sets} × ${it.reps} reps"
        }
        val volume = if (row.logged()) "${Units.volumeText(row.volume(), metric)} ${Units.weightUnit(metric)}" else ""
        // A screen reader hears each exercise as one sentence
        val spoken = if (row.logged()) "${row.name}: ${lines.joinToString(", ")}. $volume" else "${row.name}: not logged yet"
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) { contentDescription = spoken }) {
            Column(Modifier.weight(1f)) {
                Text(row.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (lines.isEmpty()) Text("Not logged yet", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                lines.forEach { Text(it, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (volume.isNotEmpty()) Text(volume, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
        }
    }

    /** "My progress": a line per exercise for the three with the most volume in the range. */
    @Composable
    private fun ProgressCard(modifier: Modifier, days: Int, onDays: (Int) -> Unit) {
        val list = sessions
        val chart = remember(list, days) {
            list?.let { ProgressSeries.build(it, days, Calendar.getInstance(), TimeZone.getDefault()) }
        }
        var picked by remember(list, days, metric) { mutableIntStateOf(-1) }
        Card(modifier) {
            Text("My progress", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            val ranges = listOf(10, 30, 90)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                ranges.forEachIndexed { i, n ->
                    SegmentedButton(days == n, { onDays(n) }, SegmentedButtonDefaults.itemShape(i, ranges.size)) {
                        Text("$n days", fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
            if (chart == null || !chart.hasData()) {
                Label(
                    when {
                        list == null -> "Loading progress..."
                        sessionsProblem != null -> sessionsProblem!!
                        else -> "No weighted sets in the last $days days yet."
                    },
                    Modifier.padding(top = 8.dp),
                )
                return@Card
            }
            val context = LocalContext.current
            val colors = listOf(R.color.series1, R.color.series2, R.color.series3).map { ContextCompat.getColor(context, it) }
            val parse = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val show = SimpleDateFormat("M/d", Locale.US)
            val labels = chart.days.map { day -> runCatching { show.format(parse.parse(day)!!) }.getOrDefault(day) }
            val series = chart.lines.mapIndexed { i, line ->
                LineChartView.Series(line.name, colors[i % colors.size],
                    line.values.map { if (metric) WeightUnits.poundsToKg(it) else it })
            }
            val unit = Units.weightUnit(metric)
            val totals = chart.lines.map { "${it.name}, ${Units.volumeText(it.values.sum(), metric)} $unit" }
            Chart(
                ChartData(series, labels, "Volume per day for the last $days days. ${totals.joinToString("; ")}"),
                compact = false, onSelect = { picked = it },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Label(
                labels.getOrNull(picked)?.let { day ->
                    val parts = chart.lines.map { "${it.name} ${Units.volumeText(it.values.getOrElse(picked) { 0.0 }, metric)}" }
                    "$day: ${parts.joinToString(", ")} $unit"
                } ?: "Tap or slide along the chart to see a day.",
                Modifier.padding(top = 4.dp),
            )
            // The legend doubles as the totals for the range
            Column(Modifier.padding(top = 4.dp).semantics { contentDescription = "" }) {
                totals.forEachIndexed { i, total ->
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = Color(colors[i % colors.size]))) { append("●") }
                            append("  $total")
                        },
                        fontSize = 14.sp, modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }
    }

    /** The Body card: latest weight and its change, a trend line, a quick weigh-in, the goal and BMI. */
    @Composable
    private fun BodyCard(modifier: Modifier) {
        val p = profile
        val unit = Units.weightUnit(metric)
        val current = p?.weight ?: 0.0
        val hasWeight = current > 0
        var typed by rememberSaveable { mutableStateOf("") }
        val recent = BodyTrend.recent(weights, 12)

        val previous = p?.previousWeight
        val change = if (hasWeight && previous != null && previous > 0) {
            val diff = (Units.weightValue(current, metric) ?: 0.0) - (Units.weightValue(previous, metric) ?: 0.0)
            val amount = WeightUnits.round1(abs(diff))
            // weights is newest first, so the one before the latest is second
            val since = weights.getOrNull(1)?.let { " since ${shortDate(it.recordedOn)}" }.orEmpty()
            if (amount == 0.0) "No change$since"
            else "${if (diff > 0) "Up" else "Down"} ${WeightUnits.format(amount)} $unit$since"
        } else ""

        Card(modifier) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Body", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(
                    { open(SettingsActivity::class.java) },
                    Modifier.semantics { contentDescription = "Edit your profile" },
                ) { Text("Edit") }
            }
            if (hasWeight) {
                Text(Units.weightText(current, metric), style = MaterialTheme.typography.displayMedium.copy(fontSize = 40.sp),
                    color = MaterialTheme.colorScheme.onSurface)
                if (change.isNotEmpty()) Label(change)
            } else {
                Label("Log your weight to start a trend line.")
            }
            if (recent.size >= 2) {
                val values = recent.map { Units.weightValue(it.weight, metric) ?: 0.0 }
                val first = shortDate(recent.first().recordedOn)
                val last = shortDate(recent.last().recordedOn)
                val context = LocalContext.current
                Chart(
                    ChartData(
                        listOf(LineChartView.Series("Weight", ContextCompat.getColor(context, R.color.primary), values)),
                        recent.map { shortDate(it.recordedOn) },
                        "Weight from $first to $last: ${WeightUnits.format(values.first())} to " +
                            "${WeightUnits.format(values.last())} $unit",
                    ),
                    compact = true, onSelect = {}, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }

            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    typed, { typed = it }, label = { Text("Today's weight ($unit)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { logWeight(typed) { typed = "" } }),
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton({ logWeight(typed) { typed = "" } }, Modifier.heightIn(min = 48.dp), enabled = !logging) {
                    Text(if (logging) "Logging..." else "Log")
                }
            }
            NoteText(bodyNote, Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })

            val goalWeight = p?.goalWeight
            val goal = BodyTrend.goal(current, goalWeight, recent.firstOrNull()?.weight ?: current)
            if (goal != null) {
                val pct = (goal.share * 100).roundToInt()
                Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Text("Goal ${Units.weightText(goalWeight, metric)}", fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(
                        if (goal.reached()) "Reached" else "${Units.weightText(goal.leftLbs, metric)} to go",
                        fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LinearProgressIndicator(
                    progress = { pct / 100f },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .semantics { contentDescription = "Progress toward goal weight: $pct%" },
                    gapSize = 0.dp, drawStopIndicator = {},
                )
            } else if (hasWeight) {
                Label("Set a goal weight in Settings to track progress toward it.", Modifier.padding(top = 8.dp))
            }

            val bmi = p?.bmi
            val category = p?.bmiCategory.orEmpty()
            val bmiLine = when {
                bmi != null -> "BMI ${WeightUnits.format(bmi)}" + if (category.isEmpty()) "" else ", ${category.lowercase()}"
                p != null && p.height <= 0 -> "Add your height in Settings to see your BMI."
                else -> ""
            }
            if (bmiLine.isNotEmpty()) Text(bmiLine, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp))
        }
    }

    // ---------- Loading ----------

    /** First name from the profile, else from the sign-in account, so it works offline too. */
    private fun greet(profileName: String?) {
        val fromAccount = repo.auth().displayName().trim().substringBefore(" ")
        val fromEmail = repo.currentEmail().substringBefore("@").substringBefore(".")
            .replaceFirstChar { it.uppercase() }
        val name = profileName?.trim().orEmpty().ifEmpty { fromAccount }.ifEmpty { fromEmail }
        greeting = if (name.isEmpty()) "Hi" else "Hi, $name"
    }

    /** Right after the phone wakes up the network may not be ready; try again shortly. */
    private fun retryIfOffline(message: String): Boolean {
        if (!message.startsWith("Can't reach") || networkRetries >= 3) return false
        networkRetries += 1
        window.decorView.postDelayed({ if (!isDestroyed) load() }, 3000L)
        return true
    }

    private fun load() {
        greet(null)
        repo.loadProfile(object : FittmmRepository.ValueCallback<UserProfile> {
            override fun onSuccess(value: UserProfile?) {
                if (isDestroyed) return
                networkRetries = 0
                greet(value?.fname)
                profile = value
                metric = value?.metric() == true
                loadVolume()
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                if (!retryIfOffline(message)) loadVolume()
            }
        })
        repo.loadPlan(object : FittmmRepository.ValueCallback<WorkoutPlan> {
            override fun onSuccess(value: WorkoutPlan?) {
                if (isDestroyed) return
                currentPlan = value
                planLoaded = true
                planProblem = null
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                currentPlan = null
                planLoaded = true
                planProblem = if (message.startsWith("Can't reach") && networkRetries < 3) "Connecting..." else message
            }
        })
        loadSessions()
        loadWeights()
    }

    private fun loadSessions() {
        repo.loadSessions(object : FittmmRepository.ValueCallback<List<WorkoutSession>> {
            override fun onSuccess(value: List<WorkoutSession>?) {
                if (isDestroyed) return
                sessions = value.orEmpty()
                sessionsProblem = null
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                // I keep whatever was already showing and just say what went wrong
                if (sessions == null) sessions = emptyList()
                sessionsProblem = message
            }
        })
    }

    private fun loadWeights() {
        repo.loadWeights(object : FittmmRepository.ValueCallback<List<WeightEntry>> {
            override fun onSuccess(value: List<WeightEntry>?) {
                if (!isDestroyed) weights = value.orEmpty()
            }

            // Without the history the card still shows the profile's weight, just no trend line
            override fun onError(message: String) {}
        })
    }

    private fun logWeight(text: String, cleared: () -> Unit) {
        if (logging) return
        val unit = Units.weightUnit(metric)
        val typed = text.trim().replace(',', '.').toDoubleOrNull()
        val pounds = typed?.let { Units.toPounds(it, metric) }
        if (pounds == null || pounds !in 20.0..1000.0) {
            bodyNote = Note("Enter your weight in $unit.", false)
            return
        }
        // The button stays off until the server answers, so a double tap can't log twice
        logging = true
        // My own calendar day, so a late-night weigh-in isn't filed under tomorrow
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        repo.addWeight(pounds, today, object : FittmmRepository.Done {
            override fun onSuccess() {
                if (isDestroyed) return
                logging = false
                cleared()
                bodyNote = Note("Logged ${Units.weightText(pounds, metric)} for today.", true)
                reloadBody()
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                logging = false
                bodyNote = Note(message, false)
            }
        })
    }

    private fun reloadBody() {
        repo.loadProfile(object : FittmmRepository.ValueCallback<UserProfile> {
            override fun onSuccess(value: UserProfile?) {
                if (!isDestroyed) profile = value
            }

            override fun onError(message: String) {}
        })
        loadWeights()
    }

    private fun shortDate(iso: String): String = runCatching {
        SimpleDateFormat("MMM d", Locale.US).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso)!!)
    }.getOrDefault(iso)

    private fun loadVolume() {
        repo.loadVolume(14, object : FittmmRepository.ValueCallback<VolumeSummary> {
            override fun onSuccess(value: VolumeSummary?) {
                if (isDestroyed || value == null) return
                val unit = Units.weightUnit(metric)
                volumeText = "${Units.volumeText(value.thisWeek, metric)} $unit"
                volumeDelta = when {
                    value.lastWeek > 0 -> {
                        val pct = ((value.thisWeek - value.lastWeek) / value.lastWeek * 100).roundToInt()
                        "${if (pct >= 0) "+" else "-"}${abs(pct)}% vs last week " +
                            "(${Units.volumeText(value.lastWeek, metric)} $unit)"
                    }
                    value.thisWeek > 0 -> "First logged week. This is your baseline."
                    else -> "Log a workout to start loading the bar."
                }
            }

            override fun onError(message: String) {
                if (!isDestroyed) volumeDelta = message
            }
        })
    }
}

/** What a LineChartView draws, so it is only handed over again when it really changes. */
private data class ChartData(val series: List<LineChartView.Series>, val labels: List<String>, val description: String)

@Composable
private fun Chart(data: ChartData, compact: Boolean, onSelect: (Int) -> Unit, modifier: Modifier) {
    AndroidView(
        factory = { context -> LineChartView(context).also { it.compact = compact } },
        update = { view ->
            view.onSelect = onSelect
            // setData clears the picked day, so it only runs when the data is new
            if (view.tag != data) {
                view.tag = data
                view.setData(data.series, data.labels, data.description)
            }
        },
        modifier = modifier,
    )
}
