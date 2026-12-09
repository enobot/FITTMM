package com.fittmm.app.ui.settings

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import com.fittmm.app.FittmmApp
import com.fittmm.app.R
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.data.UserProfile
import com.fittmm.app.data.WeightEntry
import com.fittmm.app.databinding.ActivitySettingsBinding
import com.fittmm.app.logic.AccountRules
import com.fittmm.app.logic.WeightUnits
import com.fittmm.app.ui.Units
import com.fittmm.app.ui.auth.LoginActivity
import com.fittmm.app.ui.auth.openClearingTask
import com.fittmm.app.ui.dp
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.wireBack
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Profile, body weight, the signed-in account, theme, and your data. */
class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private val repo = FittmmRepository()
    private var profile: UserProfile? = null
    private var metric = false
    private var birthdayIso = ""
    private var logDate = ""
    private var weightEdited = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!requireSignedIn(repo)) return
        binding.backBar.screenTitle.text = "Settings"
        wireBack(binding.backBar.backButton)
        if (intent.getBooleanExtra(WELCOME, false)) {
            binding.welcomeText.visibility = View.VISIBLE
        }

        binding.genderSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, GENDER_LABELS)
        binding.birthdayButton.setOnClickListener { pickBirthday() }
        binding.unitsToggle.addOnButtonCheckedListener { _, id, checked ->
            if (checked) switchUnits(id == binding.metricButton.id)
        }
        binding.weightInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) {
                if (binding.weightInput.hasFocus()) weightEdited = true
            }
        })
        binding.saveProfileButton.setOnClickListener { saveProfile() }
        binding.logDateButton.setOnClickListener { pickLogDate() }
        binding.logWeightButton.setOnClickListener { logWeight() }
        binding.themeButton.setOnClickListener { toggleTheme() }
        binding.wipeButton.setOnClickListener { confirmWipe() }
        binding.deleteAccountButton.setOnClickListener { confirmDelete() }
        binding.logoutButton.setOnClickListener {
            repo.signOut()
            openClearingTask(LoginActivity::class.java)
        }
        refreshThemeLabel()
        bindAccount()
        loadProfile()
    }

    // ---------- Profile ----------

    private fun loadProfile() {
        repo.loadProfile(object : FittmmRepository.ValueCallback<UserProfile> {
            override fun onSuccess(value: UserProfile?) {
                if (isDestroyed || value == null) return
                profile = value
                bindProfile(value)
                loadWeights()
            }

            override fun onError(message: String) {
                if (!isDestroyed) note(binding.profileMessage, message, ok = false)
            }
        })
    }

    private fun bindProfile(p: UserProfile) {
        metric = p.metric()
        binding.ageText.text = p.age?.toString() ?: "—"
        binding.heightText.text = Units.heightText(p.height, metric)
        binding.bmiText.text = p.bmi?.toString() ?: "—"
        binding.bmiCategoryText.text = p.bmiCategory
        binding.firstNameInput.setText(p.fname)
        binding.lastNameInput.setText(p.lname)
        birthdayIso = p.dateOfBirth
        binding.birthdayButton.text = if (birthdayIso.isEmpty()) "Birthday" else "Birthday: $birthdayIso"
        binding.genderSpinner.setSelection(GENDER_VALUES.indexOf(p.gender.lowercase()).coerceAtLeast(0))
        binding.unitsToggle.check(if (metric) binding.metricButton.id else binding.imperialButton.id)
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
        binding.weightSummary.text = "Current ${Units.weightText(p.weight, metric)}" +
            "\nPrevious ${Units.weightText(p.previousWeight, metric)}$change" +
            "\nGoal ${Units.weightText(p.goalWeight, metric)}"
        binding.logWeightLayout.hint = "Weight ($unit)"
    }

    private fun fillMeasurements(heightIn: Double, weightLb: Double, goalLb: Double?) {
        if (metric) {
            binding.heightOneLayout.hint = "Height (cm)"
            binding.heightTwoLayout.visibility = View.GONE
            binding.heightOneInput.setText(if (heightIn > 0) Units.cmFromInches(heightIn).toString() else "")
        } else {
            binding.heightOneLayout.hint = "Feet"
            binding.heightTwoLayout.visibility = View.VISIBLE
            val total = heightIn.roundToInt()
            binding.heightOneInput.setText(if (heightIn > 0) (total / 12).toString() else "")
            binding.heightTwoInput.setText(if (heightIn > 0) (total % 12).toString() else "")
        }
        val unit = Units.weightUnit(metric)
        binding.weightLayout.hint = "Current weight ($unit)"
        binding.goalLayout.hint = "Goal ($unit, optional)"
        binding.weightInput.setText(Units.weightValue(weightLb, metric)?.let { WeightUnits.format(it) } ?: "")
        binding.goalInput.setText(Units.weightValue(goalLb, metric)?.let { WeightUnits.format(it) } ?: "")
    }

    /** Converts what's typed so far into the other unit system. */
    private fun switchUnits(toMetric: Boolean) {
        if (toMetric == metric) return
        val height = readHeightInches()
        val weight = readNumber(binding.weightInput)?.let { Units.toPounds(it, metric) }
        val goal = readNumber(binding.goalInput)?.let { Units.toPounds(it, metric) }
        val edited = weightEdited
        metric = toMetric
        fillMeasurements(height ?: 0.0, weight ?: 0.0, goal)
        weightEdited = edited
    }

    private fun readNumber(input: TextInputEditText): Double? =
        input.text?.toString()?.trim()?.toDoubleOrNull()

    private fun readHeightInches(): Double? {
        if (metric) return readNumber(binding.heightOneInput)?.let { Units.inchesFromCm(it) }
        val feet = readNumber(binding.heightOneInput)
        val inches = readNumber(binding.heightTwoInput)
        if (feet == null && inches == null) return null
        return (feet ?: 0.0) * 12 + (inches ?: 0.0)
    }

    private fun pickBirthday() {
        val now = Calendar.getInstance()
        DatePickerDialog(this, { _, y, m, d ->
            birthdayIso = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
            binding.birthdayButton.text = "Birthday: $birthdayIso"
        }, now.get(Calendar.YEAR) - 20, now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))
            .apply { datePicker.maxDate = System.currentTimeMillis() }
            .show()
    }

    private fun saveProfile() {
        val first = binding.firstNameInput.text?.toString()?.trim().orEmpty()
        if (first.isEmpty()) return note(binding.profileMessage, "Enter your first name.", ok = false)
        if (birthdayIso.isNotEmpty()) {
            val age = AccountRules.ageOn(birthdayIso, Calendar.getInstance())
            if (age == null || age < AccountRules.MINIMUM_AGE || age > 120) {
                return note(binding.profileMessage, "Enter a real birthday. You must be 13 or older.", ok = false)
            }
        }
        val height = readHeightInches()
        if (height != null && height !in 20.0..108.0) {
            return note(binding.profileMessage, "Height looks off. Check the numbers and units.", ok = false)
        }
        val weight = readNumber(binding.weightInput)?.let { Units.toPounds(it, metric) }
        val goal = readNumber(binding.goalInput)?.let { Units.toPounds(it, metric) }
        if (listOfNotNull(weight, goal).any { it !in 20.0..1000.0 }) {
            return note(binding.profileMessage, "Weight looks off. Check the numbers and units.", ok = false)
        }
        val changes = JSONObject()
            .put("fname", first)
            .put("lname", binding.lastNameInput.text?.toString()?.trim().orEmpty())
            .put("unit_system", if (metric) "metric" else "imperial")
            .put("gender", GENDER_VALUES[binding.genderSpinner.selectedItemPosition].ifEmpty { JSONObject.NULL })
            .put("goal_weight", goal ?: JSONObject.NULL)
        if (birthdayIso.isNotEmpty()) changes.put("date_of_birth", birthdayIso)
        if (height != null) changes.put("height", height)
        // Only log a weigh-in when the weight was actually edited
        if (weight != null && (weightEdited || (profile?.weight ?: 0.0) <= 0)) {
            changes.put("weight", weight)
            // I send my own calendar day so a late-night weigh-in isn't filed under
            // tomorrow by the server's clock, same as the website does
            changes.put("recorded_on", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
        }

        binding.saveProfileButton.isEnabled = false
        repo.updateProfile(changes, object : FittmmRepository.ValueCallback<UserProfile> {
            override fun onSuccess(value: UserProfile?) {
                if (isDestroyed) return
                binding.saveProfileButton.isEnabled = true
                if (value != null) {
                    profile = value
                    bindProfile(value)
                    loadWeights()
                }
                note(binding.profileMessage, "Profile saved.", ok = true)
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                binding.saveProfileButton.isEnabled = true
                note(binding.profileMessage, message, ok = false)
            }
        })
    }

    // ---------- Body weight ----------

    private fun loadWeights() {
        repo.loadWeights(object : FittmmRepository.ValueCallback<List<WeightEntry>> {
            override fun onSuccess(value: List<WeightEntry>?) {
                if (!isDestroyed) bindWeights(value.orEmpty())
            }

            override fun onError(message: String) = Unit
        })
    }

    private fun bindWeights(entries: List<WeightEntry>) {
        binding.weightHistory.removeAllViews()
        if (entries.isEmpty()) {
            binding.weightHistory.addView(TextView(this).apply {
                text = "No weigh-ins yet. Log one above to start your history."
                setTextColor(ContextCompat.getColor(context, R.color.textSecondary))
            })
            return
        }
        for (entry in entries) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, dp(4))
            }
            row.addView(TextView(this).apply {
                text = "${entry.recordedOn}    ${Units.weightText(entry.weight, metric)}"
                setTextColor(ContextCompat.getColor(context, R.color.text))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "Delete"
                contentDescription = "Delete ${entry.recordedOn} weigh-in"
                setOnClickListener { deleteWeight(entry) }
            })
            binding.weightHistory.addView(row)
        }
    }

    private fun pickLogDate() {
        val now = Calendar.getInstance()
        DatePickerDialog(this, { _, y, m, d ->
            logDate = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
            binding.logDateButton.text = logDate
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))
            .apply { datePicker.maxDate = System.currentTimeMillis() }
            .show()
    }

    private fun logWeight() {
        val value = readNumber(binding.logWeightInput)
        val pounds = value?.let { Units.toPounds(it, metric) }
        if (pounds == null || pounds !in 20.0..1000.0) {
            return note(binding.weightMessage, "Enter your weight in ${Units.weightUnit(metric)}.", ok = false)
        }
        val date = logDate.ifEmpty { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
        binding.logWeightButton.isEnabled = false
        repo.addWeight(pounds, date, object : FittmmRepository.Done {
            override fun onSuccess() {
                if (isDestroyed) return
                binding.logWeightButton.isEnabled = true
                binding.logWeightInput.setText("")
                note(binding.weightMessage, "Logged ${Units.weightText(pounds, metric)} for $date.", ok = true)
                loadProfile()
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                binding.logWeightButton.isEnabled = true
                note(binding.weightMessage, message, ok = false)
            }
        })
    }

    private fun deleteWeight(entry: WeightEntry) {
        repo.deleteWeight(entry.id, object : FittmmRepository.Done {
            override fun onSuccess() {
                if (!isDestroyed) loadProfile()
            }

            override fun onError(message: String) {
                if (!isDestroyed) note(binding.weightMessage, message, ok = false)
            }
        })
    }

    // ---------- Account ----------

    private fun bindAccount() {
        binding.emailText.text = "Signed in with Google as ${repo.currentEmail()}"
    }

    // ---------- Appearance and data ----------

    private fun refreshThemeLabel() {
        val night = getSharedPreferences(FittmmApp.PREFS, MODE_PRIVATE).getBoolean(FittmmApp.NIGHT, false)
        binding.themeButton.text = if (night) "Use light theme" else "Use dark theme"
    }

    private fun toggleTheme() {
        val prefs = getSharedPreferences(FittmmApp.PREFS, MODE_PRIVATE)
        val night = prefs.getBoolean(FittmmApp.NIGHT, false)
        prefs.edit().putBoolean(FittmmApp.NIGHT, !night).apply()
        AppCompatDelegate.setDefaultNightMode(
            if (night) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
        )
    }

    private fun confirmWipe() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Remove all data?")
            .setMessage("This can't be undone. Your plan, workout history, custom exercises and weigh-ins will be deleted.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Remove all data") { _, _ ->
                repo.wipeUserData(object : FittmmRepository.Done {
                    override fun onSuccess() {
                        if (!isDestroyed) loadProfile()
                    }

                    override fun onError(message: String) {
                        if (!isDestroyed) alert(message)
                    }
                })
            }
            .show()
    }

    /** There's no server account to re-check, so a clear warning stands in for re-entering a password. */
    private fun confirmDelete() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Delete your account?")
            .setMessage("This can't be undone. Your profile, plan, workout history, custom exercises and " +
                "weigh-ins will be erased from this phone.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete account") { _, _ ->
                repo.deleteAccount(object : FittmmRepository.Done {
                    override fun onSuccess() {
                        if (!isDestroyed) openClearingTask(LoginActivity::class.java)
                    }

                    override fun onError(message: String) {
                        if (!isDestroyed) alert(message)
                    }
                })
            }
            .show()
    }

    private fun alert(message: String) {
        MaterialAlertDialogBuilder(this).setMessage(message).setPositiveButton("OK", null).show()
    }

    private fun note(view: TextView, message: String, ok: Boolean) {
        view.text = message
        view.setTextColor(ContextCompat.getColor(this, if (ok) R.color.good else R.color.error))
        view.visibility = if (message.isEmpty()) View.GONE else View.VISIBLE
    }

    companion object {
        const val WELCOME = "welcome"
        private val GENDER_LABELS = arrayOf("Gender: not set", "Female", "Male", "Non-binary", "Prefer not to say")
        private val GENDER_VALUES = listOf("", "female", "male", "non-binary", "prefer not to say")

    }
}
