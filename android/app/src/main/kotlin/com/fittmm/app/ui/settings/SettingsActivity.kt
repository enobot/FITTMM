package com.fittmm.app.ui.settings

import android.app.DatePickerDialog
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fittmm.app.FittmmApp
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.data.WeightEntry
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.Dropdown
import com.fittmm.app.ui.Label
import com.fittmm.app.ui.NoteText
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.SectionTitle
import com.fittmm.app.ui.Units
import com.fittmm.app.ui.auth.LoginActivity
import com.fittmm.app.ui.auth.openClearingTask
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.theme.FittmmTheme
import java.util.Calendar
import java.util.Locale

/** Profile, body weight, the signed-in account, theme, and your data. */
class SettingsActivity : AppCompatActivity() {
    private val repo = FittmmRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!requireSignedIn(repo)) return
        // Only made once I know someone is signed in, since it loads their profile
        val vm: SettingsViewModel by viewModels()
        val welcome = intent.getBooleanExtra(WELCOME, false)
        setContent {
            FittmmTheme {
                SettingsScreen(vm, welcome)
            }
        }
    }

    @Composable
    private fun SettingsScreen(vm: SettingsViewModel, welcome: Boolean) {
        var confirm by rememberSaveable { mutableStateOf("") }  // "", "wipe" or "delete"
        val numeric = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        val full = Modifier.fillMaxWidth()
        val error = MaterialTheme.colorScheme.error

        ScreenColumn {
            BackBar("Settings") { onBackPressedDispatcher.onBackPressed() }
            if (welcome) {
                Text(
                    "Welcome! A few numbers let FITTMM show your BMI and track your weight. You can skip this and come back anytime.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }

            // ===== Profile =====
            SectionTitle("Profile")
            Row(full.padding(vertical = 12.dp)) {
                Stat("Age", vm.ageText, Modifier.weight(1f))
                Stat("Height", vm.heightText, Modifier.weight(1f))
                Stat("BMI", vm.bmiText, Modifier.weight(1f), vm.bmiCategory)
            }
            Label(
                "BMI is weight relative to height. It doesn't account for muscle, so lifters often read high.",
                Modifier.padding(bottom = 12.dp),
            )
            OutlinedTextField(vm.first, { vm.first = it }, label = { Text("First name") }, singleLine = true, modifier = full)
            OutlinedTextField(vm.last, { vm.last = it }, label = { Text("Last name") }, singleLine = true,
                modifier = full.padding(top = 8.dp))
            OutlinedButton({ pickBirthday(vm) }, full.padding(top = 8.dp).heightIn(min = 48.dp)) {
                Text(if (vm.birthdayIso.isEmpty()) "Birthday" else "Birthday: ${vm.birthdayIso}")
            }
            Dropdown("Gender", SettingsViewModel.GENDER_LABELS, vm.gender, { vm.gender = it }, full.padding(top = 8.dp))
            SingleChoiceSegmentedButtonRow(full.padding(top = 8.dp)) {
                SegmentedButton(!vm.metric, { vm.switchUnits(false) }, SegmentedButtonShape(0, 2)) { Text("lb, ft/in") }
                SegmentedButton(vm.metric, { vm.switchUnits(true) }, SegmentedButtonShape(1, 2)) { Text("kg, cm") }
            }
            Row(full.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(vm.heightOne, { vm.heightOne = it },
                    label = { Text(if (vm.metric) "Height (cm)" else "Feet") }, singleLine = true,
                    keyboardOptions = numeric, modifier = Modifier.weight(1f))
                if (!vm.metric) {
                    OutlinedTextField(vm.heightTwo, { vm.heightTwo = it }, label = { Text("Inches") }, singleLine = true,
                        keyboardOptions = numeric, modifier = Modifier.weight(1f))
                }
            }
            val unit = Units.weightUnit(vm.metric)
            Row(full.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(vm.weight, { vm.editWeight(it) }, label = { Text("Current weight ($unit)") },
                    singleLine = true, keyboardOptions = numeric, modifier = Modifier.weight(1f))
                OutlinedTextField(vm.goal, { vm.goal = it }, label = { Text("Goal ($unit, optional)") },
                    singleLine = true, keyboardOptions = numeric, modifier = Modifier.weight(1f))
            }
            NoteText(vm.profileNote, Modifier.padding(top = 8.dp))
            Button({ vm.saveProfile() }, full.padding(top = 8.dp).heightIn(min = 56.dp), enabled = !vm.saving) {
                Text("Save changes")
            }

            // ===== Body weight =====
            SectionTitle("Body weight", Modifier.padding(top = 32.dp))
            Text(vm.weightSummary, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            Row(full.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(vm.logWeight, { vm.logWeight = it }, label = { Text("Weight ($unit)") },
                    singleLine = true, keyboardOptions = numeric, modifier = Modifier.weight(1f))
                OutlinedButton({ pickLogDate(vm) }, Modifier.heightIn(min = 48.dp)) {
                    Text(vm.logDate.ifEmpty { "Today" })
                }
            }
            Button({ vm.logWeight() }, full.padding(top = 8.dp).heightIn(min = 48.dp), enabled = !vm.logging) {
                Text("Log weight")
            }
            NoteText(vm.weightNote, Modifier.padding(top = 8.dp))
            Column(full.padding(top = 8.dp)) {
                if (vm.entries.isEmpty()) {
                    Text("No weigh-ins yet. Log one above to start your history.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                for (entry in vm.entries) WeightRow(entry, vm.metric) { vm.deleteWeight(entry) }
            }

            // ===== Account =====
            SectionTitle("Account", Modifier.padding(top = 32.dp))
            Text("Signed in${vm.providerLabel} as ${vm.email}", fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            Label(
                "Your sign-in is checked by Firebase, Google's sign-in service, which holds your email and password or Google identity. Everything you save in FITTMM (plan, workouts, weigh-ins) stays on this phone. It isn't backed up or sent to a server, so uninstalling the app or deleting your account erases it.",
                Modifier.padding(top = 4.dp),
            )

            // ===== Appearance and data =====
            SectionTitle("Appearance", Modifier.padding(top = 32.dp))
            val night = getSharedPreferences(FittmmApp.PREFS, MODE_PRIVATE).getBoolean(FittmmApp.NIGHT, false)
            OutlinedButton({ toggleTheme(night) }, full.padding(top = 8.dp).heightIn(min = 48.dp)) {
                Text(if (night) "Use light theme" else "Use dark theme")
            }
            SectionTitle("Your data", Modifier.padding(top = 32.dp))
            Label(
                "Remove all data deletes your plan, logged workouts, custom exercises and weight history from this phone. Your account stays.",
                Modifier.padding(top = 8.dp),
            )
            val red = ButtonDefaults.outlinedButtonColors(contentColor = error)
            OutlinedButton({ confirm = "wipe" }, full.padding(top = 8.dp).heightIn(min = 48.dp), colors = red) {
                Text("Remove all data")
            }
            OutlinedButton({ confirm = "delete" }, full.padding(top = 8.dp).heightIn(min = 48.dp), colors = red) {
                Text("Delete account")
            }
            Button({
                vm.signOut()
                openClearingTask(LoginActivity::class.java)
            }, full.padding(top = 24.dp).heightIn(min = 56.dp)) { Text("Log out") }
        }

        when (confirm) {
            "wipe" -> Confirm(
                "Remove all data?",
                "This can't be undone. Your plan, workout history, custom exercises and weigh-ins will be deleted.",
                "Remove all data", { confirm = "" }) { confirm = ""; vm.wipe() }
            // Firebase asks for a recent login if this one is old; that error is shown and nothing is deleted
            "delete" -> Confirm(
                "Delete your account?",
                "This can't be undone. Your sign-in will be deleted from Firebase, and your profile, plan, " +
                    "workout history, custom exercises and weigh-ins will be erased from this phone.",
                "Delete account", { confirm = "" }) {
                confirm = ""
                vm.deleteAccount { openClearingTask(LoginActivity::class.java) }
            }
        }
        vm.alert?.let { message ->
            AlertDialog(
                onDismissRequest = { vm.alert = null },
                text = { Text(message) },
                confirmButton = { TextButton({ vm.alert = null }) { Text("OK") } },
            )
        }
    }

    private fun toggleTheme(night: Boolean) {
        getSharedPreferences(FittmmApp.PREFS, MODE_PRIVATE).edit().putBoolean(FittmmApp.NIGHT, !night).apply()
        AppCompatDelegate.setDefaultNightMode(
            if (night) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
        )
    }

    private fun pickBirthday(vm: SettingsViewModel) {
        val now = Calendar.getInstance()
        DatePickerDialog(this, { _, y, m, d ->
            vm.birthdayIso = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
        }, now.get(Calendar.YEAR) - 20, now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))
            .apply { datePicker.maxDate = System.currentTimeMillis() }
            .show()
    }

    private fun pickLogDate(vm: SettingsViewModel) {
        val now = Calendar.getInstance()
        DatePickerDialog(this, { _, y, m, d ->
            vm.logDate = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
        }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))
            .apply { datePicker.maxDate = System.currentTimeMillis() }
            .show()
    }

    companion object {
        const val WELCOME = "welcome"
    }
}

@Composable
private fun SegmentedButtonShape(index: Int, count: Int) =
    androidx.compose.material3.SegmentedButtonDefaults.itemShape(index, count)

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, extra: String = "") {
    Column(modifier) {
        Label(label)
        Text(value, style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp),
            color = MaterialTheme.colorScheme.onSurface)
        if (extra.isNotEmpty()) Label(extra)
    }
}

@Composable
private fun WeightRow(entry: WeightEntry, metric: Boolean, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${entry.recordedOn}    ${Units.weightText(entry.weight, metric)}", Modifier.weight(1f))
        OutlinedButton(onDelete, Modifier.heightIn(min = 48.dp)
            .semantics { contentDescription = "Delete ${entry.recordedOn} weigh-in" }) { Text("Delete") }
    }
}

@Composable
private fun Confirm(title: String, message: String, action: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { Text(message) },
        dismissButton = { TextButton(onCancel) { Text("Cancel") } },
        confirmButton = { TextButton(onConfirm) { Text(action) } },
    )
}
