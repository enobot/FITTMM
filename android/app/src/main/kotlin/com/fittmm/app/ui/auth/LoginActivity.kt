package com.fittmm.app.ui.auth

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.ui.BrandHeader
import com.fittmm.app.ui.ErrorText
import com.fittmm.app.ui.home.HomeActivity
import com.fittmm.app.ui.theme.FittmmTheme
import com.fittmm.app.ui.theme.fittmm

class LoginActivity : AppCompatActivity() {
    private val repo = FittmmRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // People stay signed in on this phone between launches
        if (repo.isSignedIn()) {
            openClearingTask(HomeActivity::class.java)
            return
        }

        setContent {
            FittmmTheme {
                var busy by rememberSaveable { mutableStateOf(false) }
                var error by rememberSaveable { mutableStateOf<String?>(null) }
                var notice by rememberSaveable { mutableStateOf<String?>(null) }
                var email by rememberSaveable { mutableStateOf("") }
                // Not saved across process death on purpose
                var password by remember { mutableStateOf("") }
                val failed = { message: String ->
                    if (!isDestroyed) {
                        busy = false
                        error = message
                    }
                }
                LoginScreen(
                    email = email, onEmail = { email = it },
                    password = password, onPassword = { password = it },
                    busy = busy,
                    error = error,
                    notice = notice,
                    onLogin = {
                        error = null
                        notice = null
                        busy = true
                        emailLogin(repo, email, password,
                            onDone = { if (!isDestroyed) routeAfterSignIn(repo) },
                            onError = failed)
                    },
                    onForgot = {
                        error = null
                        notice = null
                        busy = true
                        sendPasswordReset(email,
                            onDone = {
                                busy = false
                                notice = "If that email has an account, a reset link is on its way."
                            },
                            onError = failed)
                    },
                    onGoogle = {
                        error = null
                        busy = true
                        continueWithGoogle(repo,
                            onDone = { if (!isDestroyed) routeAfterSignIn(repo) },
                            onError = failed)
                    },
                    onSignup = { startActivity(Intent(this, SignupActivity::class.java)) },
                )
            }
        }
    }
}

@Composable
fun LoginScreen(
    email: String, onEmail: (String) -> Unit,
    password: String, onPassword: (String) -> Unit,
    busy: Boolean, error: String?, notice: String?,
    onLogin: () -> Unit, onForgot: () -> Unit, onGoogle: () -> Unit, onSignup: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.fittmm.background)
            .verticalScroll(rememberScrollState()),
    ) {
        BrandHeader()
        Column(Modifier.padding(24.dp)) {
            Text("Log in", style = MaterialTheme.typography.displayMedium)
            Text(
                "Welcome back. Your week is waiting.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
            )
            OutlinedTextField(
                email, onEmail, label = { Text("Email") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                password, onPassword, label = { Text("Password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            ErrorText(error, Modifier.padding(top = 8.dp))
            if (notice != null) {
                Text(notice, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
            Button(onClick = onLogin, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp).padding(top = 8.dp)) {
                Text(if (busy) "Please wait..." else "Log in")
            }
            TextButton(onClick = onForgot, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Forgot password?")
            }
            OutlinedButton(onClick = onGoogle, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp).padding(top = 8.dp)) {
                Text("Continue with Google", color = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                "Your plan, workouts and weigh-ins are saved on this phone only. " +
                    "Firebase, Google's sign-in service, checks your email and password or Google account " +
                    "so only you can log in. FITTMM keeps your name and email on this phone to tell accounts apart.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 16.dp),
            )
            TextButton(onClick = onSignup, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) {
                Text("New to FITTMM? Create an account")
            }
        }
    }
}
