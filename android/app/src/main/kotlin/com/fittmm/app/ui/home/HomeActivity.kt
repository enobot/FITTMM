package com.fittmm.app.ui.home

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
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
import com.fittmm.app.databinding.ActivityHomeBinding
import com.fittmm.app.logic.BodyTrend
import com.fittmm.app.logic.DaySession
import com.fittmm.app.logic.ProgressSeries
import com.fittmm.app.logic.WeightUnits
import com.fittmm.app.ui.Units
import com.fittmm.app.ui.auth.VerifyEmailActivity
import com.fittmm.app.ui.auth.openClearingTask
import com.fittmm.app.ui.dp
import com.fittmm.app.ui.library.ExerciseLibraryActivity
import com.fittmm.app.ui.plan.ExerciseListActivity
import com.fittmm.app.ui.plan.PlanActivity
import com.fittmm.app.ui.progress.ProgressActivity
import com.fittmm.app.ui.record.RecordActivity
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.settings.SettingsActivity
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

class HomeActivity : AppCompatActivity() {
    private lateinit var binding: ActivityHomeBinding
    private val repo = FittmmRepository()
    private var selectedDay = Week.today()
    private var currentPlan: WorkoutPlan? = null
    private var metric = false
    private var networkRetries = 0
    private var planLoaded = false
    private var planProblem: String? = null
    private var profile: UserProfile? = null
    // Null until the first load finishes, so the cards can say they're loading
    private var sessions: List<WorkoutSession>? = null
    private var sessionsProblem: String? = null
    private var weights: List<WeightEntry> = emptyList()
    private var progressDays = 10
    private var progressLabels: List<String> = emptyList()
    private var progressLines: List<ProgressSeries.Line> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHomeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        selectedDay = savedInstanceState?.getString(Nav.DAY) ?: Week.today()
        binding.dateText.text = Week.longDate()
        binding.createPlanButton.setOnClickListener {
            startActivity(Intent(this, PlanActivity::class.java))
        }
        binding.recordButton.setOnClickListener {
            startActivity(Intent(this, RecordActivity::class.java).putExtra(Nav.DAY, selectedDay))
        }
        binding.progressButton.setOnClickListener {
            startActivity(Intent(this, ProgressActivity::class.java))
        }
        binding.bmiButton.setOnClickListener {
            startActivity(Intent(this, BmiActivity::class.java))
        }
        binding.plateButton.setOnClickListener {
            startActivity(Intent(this, PlateActivity::class.java))
        }
        binding.libraryButton.setOnClickListener {
            startActivity(Intent(this, ExerciseLibraryActivity::class.java))
        }
        binding.settingsButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        val openVolume = { _: android.view.View -> startActivity(Intent(this, VolumeActivity::class.java)) }
        binding.volumeCard.setOnClickListener(openVolume)
        binding.volumeButton.setOnClickListener(openVolume)

        binding.progressRange.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            progressDays = when (id) {
                binding.progress30.id -> 30
                binding.progress90.id -> 90
                else -> 10
            }
            bindProgress()
        }
        binding.progressChart.onSelect = { showProgressDay(it) }

        binding.weightSpark.compact = true
        binding.goalBar.indicatorTrackGapSize = 0
        binding.goalBar.trackStopIndicatorSize = 0
        binding.bodyEditButton.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.logWeightButton.setOnClickListener { logWeight() }
        binding.weighInInput.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) {
                logWeight()
                true
            } else {
                false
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
        if (repo.needsEmailVerification()) {
            openClearingTask(VerifyEmailActivity::class.java)
            return
        }
        load()
    }

    /** First name from the profile, else from the sign-in account, so it works offline too. */
    private fun greet(profileName: String?) {
        val fromAccount = repo.auth().displayName().trim().substringBefore(" ")
        val fromEmail = repo.currentEmail().substringBefore("@").substringBefore(".")
            .replaceFirstChar { it.uppercase() }
        val name = profileName?.trim().orEmpty().ifEmpty { fromAccount }.ifEmpty { fromEmail }
        binding.greetingText.text = if (name.isEmpty()) "Hi" else "Hi, $name"
    }

    /** Right after the phone wakes up the network may not be ready; try again shortly. */
    private fun retryIfOffline(message: String): Boolean {
        if (!message.startsWith("Can't reach") || networkRetries >= 3) return false
        networkRetries += 1
        binding.root.postDelayed({ if (!isDestroyed) load() }, 3000L)
        return true
    }

    private fun load() {
        bindToday()
        greet(null)
        repo.loadProfile(object : FittmmRepository.ValueCallback<UserProfile> {
            override fun onSuccess(value: UserProfile?) {
                if (isDestroyed) return
                networkRetries = 0
                greet(value?.fname)
                profile = value
                metric = value?.metric() == true
                loadVolume()
                // The unit setting changes how every card reads
                bindToday()
                bindProgress()
                bindBody()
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
                bindToday()
                bindWeek()
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                currentPlan = null
                planLoaded = true
                planProblem = if (message.startsWith("Can't reach") && networkRetries < 3) "Connecting..." else message
                bindToday()
                bindWeek()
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
                bindToday()
                bindProgress()
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                // I keep whatever was already showing and just say what went wrong
                if (sessions == null) sessions = emptyList()
                sessionsProblem = message
                bindToday()
                bindProgress()
            }
        })
    }

    private fun loadWeights() {
        repo.loadWeights(object : FittmmRepository.ValueCallback<List<WeightEntry>> {
            override fun onSuccess(value: List<WeightEntry>?) {
                if (isDestroyed) return
                weights = value.orEmpty()
                bindBody()
            }

            // Without the history the card still shows the profile's weight, just no trend line
            override fun onError(message: String) {}
        })
    }

    /**
     * The picked day's session, like the website's: each planned exercise with what was
     * logged for it that day (from the phone or the website), anything extra that was
     * logged, and the day's total volume.
     */
    private fun bindToday() {
        val date = DaySession.dateThisWeek(selectedDay, Calendar.getInstance())
        binding.todayLabel.text = SimpleDateFormat("EEE, MMM d", Locale.US).format(date.time)
        binding.todayTitle.text = if (selectedDay == Week.today()) "Today's session" else "$selectedDay's session"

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
        binding.todayBody.text = notes.joinToString("\n")
        binding.todayBody.visibility = if (notes.isEmpty()) View.GONE else View.VISIBLE

        binding.sessionRows.removeAllViews()
        rows.forEach { binding.sessionRows.addView(sessionRow(it)) }
        binding.sessionRows.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE

        val anyLogged = DaySession.anyLogged(rows)
        binding.dayTotalText.text =
            "Day total ${Units.volumeText(DaySession.total(rows), metric)} ${Units.weightUnit(metric)}"
        binding.dayTotalText.visibility = if (anyLogged) View.VISIBLE else View.GONE
        binding.recordButton.text = if (anyLogged) "Add sets" else "Record this day"
    }

    private fun sessionRow(row: DaySession.Row): View {
        val unit = Units.weightUnit(metric)
        // "2 × 5 at 185 lb", or "3 × 10 reps" for bodyweight sets
        val lines = row.groups.map {
            if (it.weightLbs > 0) "${it.sets} × ${it.reps} at ${Units.weightText(it.weightLbs, metric)}"
            else "${it.sets} × ${it.reps} reps"
        }
        val volume = if (row.logged()) "${Units.volumeText(row.volume(), metric)} $unit" else ""
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, dp(6))
            // A screen reader hears each exercise as one sentence
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            contentDescription = if (row.logged()) "${row.name}: ${lines.joinToString(", ")}. $volume"
            else "${row.name}: not logged yet"
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(rowText(row.name, R.color.text, 16f, bold = true))
                if (lines.isEmpty()) addView(rowText("Not logged yet", R.color.textSecondary, 14f))
                lines.forEach { addView(rowText(it, R.color.textSecondary, 14f)) }
            })
            if (volume.isNotEmpty()) {
                addView(rowText(volume, R.color.text, 15f, bold = true).apply { setPadding(dp(8), 0, 0, 0) })
            }
        }
    }

    private fun rowText(value: String, color: Int, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(ContextCompat.getColor(context, color))
        if (bold) setTypeface(typeface, Typeface.BOLD)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** "My progress": a line per exercise for the three with the most volume in the range. */
    private fun bindProgress() {
        val list = sessions
        binding.progressLegend.removeAllViews()
        val chart = list?.let { ProgressSeries.build(it, progressDays, Calendar.getInstance(), TimeZone.getDefault()) }
        if (chart == null || !chart.hasData()) {
            binding.progressStatus.text = when {
                list == null -> "Loading progress..."
                sessionsProblem != null -> sessionsProblem
                else -> "No weighted sets in the last $progressDays days yet."
            }
            binding.progressStatus.visibility = View.VISIBLE
            binding.progressChart.visibility = View.GONE
            binding.progressDetail.visibility = View.GONE
            return
        }
        binding.progressStatus.visibility = View.GONE
        binding.progressChart.visibility = View.VISIBLE

        val unit = Units.weightUnit(metric)
        val colors = listOf(R.color.series1, R.color.series2, R.color.series3).map { ContextCompat.getColor(this, it) }
        val parse = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val show = SimpleDateFormat("M/d", Locale.US)
        progressLabels = chart.days.map { day -> runCatching { show.format(parse.parse(day)!!) }.getOrDefault(day) }
        progressLines = chart.lines
        val series = chart.lines.mapIndexed { i, line ->
            LineChartView.Series(line.name, colors[i % colors.size],
                line.values.map { if (metric) WeightUnits.poundsToKg(it) else it })
        }
        val totals = chart.lines.map { "${it.name}, ${Units.volumeText(it.values.sum(), metric)} $unit" }
        binding.progressChart.setData(series, progressLabels,
            "Volume per day for the last $progressDays days. ${totals.joinToString("; ")}")

        // The legend doubles as the totals for the range
        totals.forEachIndexed { i, total ->
            binding.progressLegend.addView(TextView(this).apply {
                text = SpannableString("●  $total").apply {
                    setSpan(ForegroundColorSpan(colors[i % colors.size]), 0, 1, 0)
                }
                textSize = 14f
                setTextColor(ContextCompat.getColor(context, R.color.text))
                setPadding(0, dp(2), 0, dp(2))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
        }
        binding.progressDetail.text = "Tap or slide along the chart to see a day."
        binding.progressDetail.visibility = View.VISIBLE
    }

    private fun showProgressDay(index: Int) {
        val day = progressLabels.getOrNull(index) ?: return
        val parts = progressLines.map { "${it.name} ${Units.volumeText(it.values.getOrElse(index) { 0.0 }, metric)}" }
        binding.progressDetail.text = "$day: ${parts.joinToString(", ")} ${Units.weightUnit(metric)}"
    }

    /** The Body card: latest weight and its change, a trend line, a quick weigh-in, the goal and BMI. */
    private fun bindBody() {
        val p = profile
        val unit = Units.weightUnit(metric)
        binding.weighInLayout.hint = "Today's weight ($unit)"

        val current = p?.weight ?: 0.0
        val hasWeight = current > 0
        binding.bodyWeightText.text = Units.weightText(current, metric)
        binding.bodyWeightText.visibility = if (hasWeight) View.VISIBLE else View.GONE
        binding.bodyEmptyText.visibility = if (hasWeight) View.GONE else View.VISIBLE

        val previous = p?.previousWeight
        val change = if (hasWeight && previous != null && previous > 0) {
            val diff = (Units.weightValue(current, metric) ?: 0.0) - (Units.weightValue(previous, metric) ?: 0.0)
            val amount = WeightUnits.round1(abs(diff))
            // weights is newest first, so the one before the latest is second
            val since = weights.getOrNull(1)?.let { " since ${shortDate(it.recordedOn)}" }.orEmpty()
            if (amount == 0.0) "No change$since"
            else "${if (diff > 0) "Up" else "Down"} ${WeightUnits.format(amount)} $unit$since"
        } else ""
        binding.bodyChangeText.text = change
        binding.bodyChangeText.visibility = if (change.isEmpty()) View.GONE else View.VISIBLE

        val recent = BodyTrend.recent(weights, 12)
        if (recent.size >= 2) {
            val values = recent.map { Units.weightValue(it.weight, metric) ?: 0.0 }
            val first = shortDate(recent.first().recordedOn)
            val last = shortDate(recent.last().recordedOn)
            binding.weightSpark.setData(
                listOf(LineChartView.Series("Weight", ContextCompat.getColor(this, R.color.primary), values)),
                recent.map { shortDate(it.recordedOn) },
                "Weight from $first to $last: ${WeightUnits.format(values.first())} to " +
                    "${WeightUnits.format(values.last())} $unit"
            )
            binding.weightSpark.visibility = View.VISIBLE
        } else {
            binding.weightSpark.visibility = View.GONE
        }

        val goalWeight = p?.goalWeight
        val goal = BodyTrend.goal(current, goalWeight, recent.firstOrNull()?.weight ?: current)
        binding.goalSection.visibility = if (goal != null) View.VISIBLE else View.GONE
        binding.goalHint.visibility = if (goal == null && hasWeight) View.VISIBLE else View.GONE
        if (goal != null) {
            val pct = (goal.share * 100).roundToInt()
            binding.goalLabel.text = "Goal ${Units.weightText(goalWeight, metric)}"
            binding.goalLeft.text = if (goal.reached()) "Reached" else "${Units.weightText(goal.leftLbs, metric)} to go"
            binding.goalBar.max = 100
            binding.goalBar.progress = pct
            binding.goalBar.contentDescription = "Progress toward goal weight: $pct%"
        }

        val bmi = p?.bmi
        val category = p?.bmiCategory.orEmpty()
        binding.bmiText.text = when {
            bmi != null -> "BMI ${WeightUnits.format(bmi)}" + if (category.isEmpty()) "" else ", ${category.lowercase()}"
            p != null && p.height <= 0 -> "Add your height in Settings to see your BMI."
            else -> ""
        }
        binding.bmiText.visibility = if (binding.bmiText.text.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun logWeight() {
        val unit = Units.weightUnit(metric)
        val typed = binding.weighInInput.text?.toString()?.trim()?.replace(',', '.')?.toDoubleOrNull()
        val pounds = typed?.let { Units.toPounds(it, metric) }
        if (pounds == null || pounds !in 20.0..1000.0) {
            bodyNote("Enter your weight in $unit.", ok = false)
            return
        }
        // The button stays off until the server answers, so a double tap can't log twice
        binding.logWeightButton.isEnabled = false
        binding.logWeightButton.text = "Logging..."
        // My own calendar day, so a late-night weigh-in isn't filed under tomorrow
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        repo.addWeight(pounds, today, object : FittmmRepository.Done {
            override fun onSuccess() {
                if (isDestroyed) return
                binding.logWeightButton.isEnabled = true
                binding.logWeightButton.text = "Log"
                binding.weighInInput.setText("")
                bodyNote("Logged ${Units.weightText(pounds, metric)} for today.", ok = true)
                reloadBody()
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                binding.logWeightButton.isEnabled = true
                binding.logWeightButton.text = "Log"
                bodyNote(message, ok = false)
            }
        })
    }

    private fun reloadBody() {
        repo.loadProfile(object : FittmmRepository.ValueCallback<UserProfile> {
            override fun onSuccess(value: UserProfile?) {
                if (isDestroyed) return
                profile = value
                bindBody()
            }

            override fun onError(message: String) {}
        })
        loadWeights()
    }

    private fun bodyNote(message: String, ok: Boolean) {
        binding.bodyNote.text = message
        binding.bodyNote.setTextColor(ContextCompat.getColor(this, if (ok) R.color.good else R.color.error))
        binding.bodyNote.visibility = View.VISIBLE
    }

    private fun shortDate(iso: String): String = runCatching {
        SimpleDateFormat("MMM d", Locale.US).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso)!!)
    }.getOrDefault(iso)

    private fun bindWeek() {
        fillWeekGrid(
            binding.weekGrid,
            currentPlan,
            selectedDay,
            onDay = { day ->
                selectedDay = day
                bindToday()
                bindWeek()
            },
            onEdit = {
                startActivity(Intent(this, ExerciseListActivity::class.java).putExtra(Nav.EDIT, true))
            }
        )
    }

    private fun loadVolume() {
        repo.loadVolume(14, object : FittmmRepository.ValueCallback<VolumeSummary> {
            override fun onSuccess(value: VolumeSummary?) {
                if (isDestroyed || value == null) return
                val unit = Units.weightUnit(metric)
                binding.volumeText.text = "${Units.volumeText(value.thisWeek, metric)} $unit"
                binding.volumeDelta.text = when {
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
                if (!isDestroyed) binding.volumeDelta.text = message
            }
        })
    }
}
