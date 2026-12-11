package com.fittmm.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.data.UserProfile
import com.fittmm.app.data.WeightEntry
import com.fittmm.app.logic.AccountRules
import com.fittmm.app.logic.WeightUnits
import com.fittmm.app.ui.Note
import com.fittmm.app.ui.Units
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Everything the settings screen shows and edits. Compose state, so it follows the screen and survives rotation. */
class SettingsViewModel : ViewModel() {
    private val repo = FittmmRepository()
    private var profile: UserProfile? = null
    private var weightEdited = false
    private var closed = false

    var metric by mutableStateOf(false)
        private set
    var ageText by mutableStateOf("—")
    var heightText by mutableStateOf("—")
    var bmiText by mutableStateOf("—")
    var bmiCategory by mutableStateOf("")
    var first by mutableStateOf("")
    var last by mutableStateOf("")
    var birthdayIso by mutableStateOf("")
    var gender by mutableStateOf(0)
    var heightOne by mutableStateOf("")
    var heightTwo by mutableStateOf("")
    var weight by mutableStateOf("")
        private set
    var goal by mutableStateOf("")
    var weightSummary by mutableStateOf("")
    var profileNote by mutableStateOf<Note?>(null)
    var saving by mutableStateOf(false)

    var logWeight by mutableStateOf("")
    var logDate by mutableStateOf("")
    var weightNote by mutableStateOf<Note?>(null)
    var logging by mutableStateOf(false)
    var entries by mutableStateOf<List<WeightEntry>>(emptyList())
    var alert by mutableStateOf<String?>(null)

    val email: String get() = repo.currentEmail()
    val providerLabel: String get() = when (repo.auth().providerLabel()) {
        "google.com" -> " with Google"
        "password" -> " with email"
        else -> ""
    }

    init {
        loadProfile()
    }

    override fun onCleared() {
        closed = true
    }

    fun editWeight(value: String) {
        weight = value
        weightEdited = true
    }

    // ---------- Profile ----------

    private fun loadProfile() {
        repo.loadProfile(object : FittmmRepository.ValueCallback<UserProfile> {
            override fun onSuccess(value: UserProfile?) {
                if (closed || value == null) return
                profile = value
                bindProfile(value)
                loadWeights()
            }

            override fun onError(message: String) {
                if (!closed) profileNote = Note(message, false)
            }
        })
    }

    private fun bindProfile(p: UserProfile) {
        metric = p.metric()
        ageText = p.age?.toString() ?: "—"
        heightText = Units.heightText(p.height, metric)
        bmiText = p.bmi?.toString() ?: "—"
        bmiCategory = p.bmiCategory ?: ""
        first = p.fname ?: ""
        last = p.lname ?: ""
        birthdayIso = p.dateOfBirth ?: ""
        gender = GENDER_VALUES.indexOf(p.gender.lowercase()).coerceAtLeast(0)
        fillMeasurements(p.height, p.weight, p.goalWeight)
        weightEdited = false

        val unit = Units.weightUnit(metric)
        val change = if (p.weight > 0 && p.previousWeight != null) {
            val diff = (Units.weightValue(p.weight, metric) ?: 0.0) - (Units.weightValue(p.previousWeight, metric) ?: 0.0)
            when {
                diff == 0.0 -> ", no change"
                diff > 0 -> ", up ${WeightUnits.format(diff)} $unit"
                else -> ", down ${WeightUnits.format(-diff)} $unit"
            }
        } else ""
        weightSummary = "Current ${Units.weightText(p.weight, metric)}" +
            "\nPrevious ${Units.weightText(p.previousWeight, metric)}$change" +
            "\nGoal ${Units.weightText(p.goalWeight, metric)}"
    }

    private fun fillMeasurements(heightIn: Double, weightLb: Double, goalLb: Double?) {
        if (metric) {
            heightOne = if (heightIn > 0) Units.cmFromInches(heightIn).toString() else ""
            heightTwo = ""
        } else {
            val total = heightIn.roundToInt()
            heightOne = if (heightIn > 0) (total / 12).toString() else ""
            heightTwo = if (heightIn > 0) (total % 12).toString() else ""
        }
        weight = Units.weightValue(weightLb, metric)?.let { WeightUnits.format(it) } ?: ""
        goal = Units.weightValue(goalLb, metric)?.let { WeightUnits.format(it) } ?: ""
    }

    /** Converts what's typed so far into the other unit system. */
    fun switchUnits(toMetric: Boolean) {
        if (toMetric == metric) return
        val height = readHeightInches()
        val w = number(weight)?.let { Units.toPounds(it, metric) }
        val g = number(goal)?.let { Units.toPounds(it, metric) }
        val edited = weightEdited
        metric = toMetric
        fillMeasurements(height ?: 0.0, w ?: 0.0, g)
        weightEdited = edited
    }

    private fun number(text: String): Double? = text.trim().toDoubleOrNull()

    private fun readHeightInches(): Double? {
        if (metric) return number(heightOne)?.let { Units.inchesFromCm(it) }
        val feet = number(heightOne)
        val inches = number(heightTwo)
        if (feet == null && inches == null) return null
        return (feet ?: 0.0) * 12 + (inches ?: 0.0)
    }

    fun saveProfile() {
        val name = first.trim()
        if (name.isEmpty()) return fail("Enter your first name.")
        if (birthdayIso.isNotEmpty()) {
            val age = AccountRules.ageOn(birthdayIso, Calendar.getInstance())
            if (age == null || age < AccountRules.MINIMUM_AGE || age > 120) {
                return fail("Enter a real birthday. You must be 13 or older.")
            }
        }
        val height = readHeightInches()
        if (height != null && height !in 20.0..108.0) return fail("Height looks off. Check the numbers and units.")
        val w = number(weight)?.let { Units.toPounds(it, metric) }
        val g = number(goal)?.let { Units.toPounds(it, metric) }
        if (listOfNotNull(w, g).any { it !in 20.0..1000.0 }) return fail("Weight looks off. Check the numbers and units.")

        val changes = JSONObject()
            .put("fname", name)
            .put("lname", last.trim())
            .put("unit_system", if (metric) "metric" else "imperial")
            .put("gender", GENDER_VALUES[gender].ifEmpty { JSONObject.NULL })
            .put("goal_weight", g ?: JSONObject.NULL)
        if (birthdayIso.isNotEmpty()) changes.put("date_of_birth", birthdayIso)
        if (height != null) changes.put("height", height)
        // Only log a weigh-in when the weight was actually edited
        if (w != null && (weightEdited || (profile?.weight ?: 0.0) <= 0)) {
            changes.put("weight", w)
            // I send my own calendar day so a late-night weigh-in isn't filed under
            // tomorrow by the server's clock, same as the website does
            changes.put("recorded_on", today())
        }

        saving = true
        repo.updateProfile(changes, object : FittmmRepository.ValueCallback<UserProfile> {
            override fun onSuccess(value: UserProfile?) {
                if (closed) return
                saving = false
                if (value != null) {
                    profile = value
                    bindProfile(value)
                    loadWeights()
                }
                profileNote = Note("Profile saved.", true)
            }

            override fun onError(message: String) {
                if (closed) return
                saving = false
                profileNote = Note(message, false)
            }
        })
    }

    private fun fail(message: String) {
        profileNote = Note(message, false)
    }

    // ---------- Body weight ----------

    private fun loadWeights() {
        repo.loadWeights(object : FittmmRepository.ValueCallback<List<WeightEntry>> {
            override fun onSuccess(value: List<WeightEntry>?) {
                if (!closed) entries = value.orEmpty()
            }

            override fun onError(message: String) = Unit
        })
    }

    fun logWeight() {
        val pounds = number(logWeight)?.let { Units.toPounds(it, metric) }
        if (pounds == null || pounds !in 20.0..1000.0) {
            weightNote = Note("Enter your weight in ${Units.weightUnit(metric)}.", false)
            return
        }
        val date = logDate.ifEmpty { today() }
        logging = true
        repo.addWeight(pounds, date, object : FittmmRepository.Done {
            override fun onSuccess() {
                if (closed) return
                logging = false
                logWeight = ""
                weightNote = Note("Logged ${Units.weightText(pounds, metric)} for $date.", true)
                loadProfile()
            }

            override fun onError(message: String) {
                if (closed) return
                logging = false
                weightNote = Note(message, false)
            }
        })
    }

    fun deleteWeight(entry: WeightEntry) {
        repo.deleteWeight(entry.id, object : FittmmRepository.Done {
            override fun onSuccess() {
                if (!closed) loadProfile()
            }

            override fun onError(message: String) {
                if (!closed) weightNote = Note(message, false)
            }
        })
    }

    // ---------- Your data ----------

    fun wipe() {
        repo.wipeUserData(object : FittmmRepository.Done {
            override fun onSuccess() {
                if (!closed) loadProfile()
            }

            override fun onError(message: String) {
                if (!closed) alert = message
            }
        })
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        repo.deleteAccount(object : FittmmRepository.Done {
            override fun onSuccess() {
                if (!closed) onDeleted()
            }

            override fun onError(message: String) {
                if (!closed) alert = message
            }
        })
    }

    fun signOut() = repo.signOut()

    private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    companion object {
        val GENDER_LABELS = listOf("Gender: not set", "Female", "Male", "Non-binary", "Prefer not to say")
        val GENDER_VALUES = listOf("", "female", "male", "non-binary", "prefer not to say")
    }
}
