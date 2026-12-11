package com.fittmm.app.ui.auth

import android.app.DatePickerDialog
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.logic.AccountRules
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.ErrorText
import com.fittmm.app.ui.theme.FittmmTheme
import com.fittmm.app.ui.theme.fittmm
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

class SignupActivity : AppCompatActivity() {
    private val repo = FittmmRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FittmmTheme {
                var first by rememberSaveable { mutableStateOf("") }
                var last by rememberSaveable { mutableStateOf("") }
                var birthday by rememberSaveable { mutableStateOf("") }
                var gender by rememberSaveable { mutableStateOf(GENDERS[0]) }
                var weightText by rememberSaveable { mutableStateOf("") }
                var heightText by rememberSaveable { mutableStateOf("") }
                var busy by rememberSaveable { mutableStateOf(false) }
                var error by rememberSaveable { mutableStateOf<String?>(null) }

                SignupScreen(
                    first, { first = it }, last, { last = it },
                    birthday, { pickBirthday { birthday = it } },
                    gender, { gender = it },
                    weightText, { weightText = it }, heightText, { heightText = it },
                    busy, error,
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                    onSubmit = {
                        val details = validate(first.trim(), last.trim(), birthday, gender, weightText, heightText) {
                            error = it
                        }
                        if (details != null) {
                            error = null
                            busy = true
                            signUp(details, onFail = { busy = false; error = it })
                        }
                    },
                )
            }
        }
    }

    private fun pickBirthday(onPicked: (String) -> Unit) {
        val calendar = Calendar.getInstance()
        DatePickerDialog(
            this,
            { _, year, month, day -> onPicked(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)) },
            calendar.get(Calendar.YEAR) - 20,
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
    }

    /** Returns the profile to save, or null after reporting the first problem through fail. */
    private fun validate(
        first: String, last: String, birthday: String, gender: String,
        weightText: String, heightText: String, fail: (String) -> Unit,
    ): JSONObject? {
        if (first.isEmpty() || last.isEmpty()) return fail("Please enter your first and last name.").let { null }
        if (birthday.isEmpty()) return fail("Please select your birthday.").let { null }
        val age = AccountRules.ageOn(birthday, Calendar.getInstance())
        if (age == null || age < AccountRules.MINIMUM_AGE) {
            return fail("You need to be at least 13 to use FITTMM.").let { null }
        }
        val weight = readNumber(weightText)?.takeIf { it == 0.0 || it in 20.0..1000.0 }
            ?: return fail("Enter your weight in pounds, or leave it blank.").let { null }
        val height = readNumber(heightText)?.takeIf { it == 0.0 || it in 20.0..108.0 }
            ?: return fail("Enter your height in inches, or leave it blank.").let { null }
        val details = JSONObject().put("fname", first).put("lname", last).put("date_of_birth", birthday)
        if (!gender.startsWith("Gender")) details.put("gender", gender.lowercase())
        if (weight > 0) details.put("weight", weight)
        if (height > 0) details.put("height", height)
        return details
    }

    private fun signUp(details: JSONObject, onFail: (String) -> Unit) {
        continueWithGoogle(repo,
            onDone = { isNew ->
                if (isDestroyed) return@continueWithGoogle
                if (isNew) {
                    routeAfterSignIn(repo, details)
                } else {
                    // This Google account already has data on this phone; I keep it rather than overwrite it
                    Toast.makeText(this, "Welcome back. This Google account already has an account on this phone.",
                        Toast.LENGTH_LONG).show()
                    routeAfterSignIn(repo)
                }
            },
            onError = { message -> if (!isDestroyed) onFail(message) })
    }

    /** Blank is allowed (0); anything else must be a positive number. Null means invalid. */
    private fun readNumber(raw: String?): Double? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return 0.0
        val value = text.toDoubleOrNull() ?: return null
        return if (value < 0) null else value
    }

    companion object {
        private val GENDERS = listOf("Gender (optional)", "Female", "Male", "Non-binary", "Prefer not to say")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignupScreen(
    first: String, onFirst: (String) -> Unit, last: String, onLast: (String) -> Unit,
    birthday: String, onBirthday: () -> Unit,
    gender: String, onGender: (String) -> Unit,
    weight: String, onWeight: (String) -> Unit, height: String, onHeight: (String) -> Unit,
    busy: Boolean, error: String?, onBack: () -> Unit, onSubmit: () -> Unit,
) {
    val genders = listOf("Gender (optional)", "Female", "Male", "Non-binary", "Prefer not to say")
    var menuOpen by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.fittmm.background)
            .verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        BackBar("Sign up", onBack)
        Text("Create your account", style = MaterialTheme.typography.displayMedium, modifier = Modifier.padding(top = 8.dp))
        Text(
            "Tell us a little about you, then pick your Google account. Everything you save stays on this phone.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp),
        )
        val names = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
        OutlinedTextField(first, onFirst, label = { Text("First name") }, singleLine = true,
            keyboardOptions = names, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(last, onLast, label = { Text("Last name") }, singleLine = true,
            keyboardOptions = names, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        OutlinedButton(onClick = onBirthday, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Text(birthday.ifEmpty { "Birthday" })
        }
        ExposedDropdownMenuBox(menuOpen, { menuOpen = it }, Modifier.fillMaxWidth().padding(top = 8.dp)) {
            OutlinedTextField(
                gender, {}, readOnly = true, singleLine = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menuOpen) },
                modifier = Modifier.fillMaxWidth().menuAnchor(),
            )
            ExposedDropdownMenu(menuOpen, { menuOpen = false }) {
                genders.forEach { option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = { onGender(option); menuOpen = false })
                }
            }
        }
        val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        OutlinedTextField(weight, onWeight, label = { Text("Weight lb (optional)") }, singleLine = true,
            keyboardOptions = decimal, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        OutlinedTextField(height, onHeight, label = { Text("Height inches (optional)") }, singleLine = true,
            keyboardOptions = decimal, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        ErrorText(error, Modifier.padding(top = 12.dp))
        Button(onClick = onSubmit, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Text(if (busy) "Creating your account..." else "Sign up with Google")
        }
    }
}
