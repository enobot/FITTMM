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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
                LoginScreen(
                    busy = busy,
                    error = error,
                    onGoogle = {
                        error = null
                        busy = true
                        continueWithGoogle(repo,
                            onDone = { if (!isDestroyed) routeAfterSignIn(repo) },
                            onError = { message ->
                                if (!isDestroyed) {
                                    busy = false
                                    error = message
                                }
                            })
                    },
                    onSignup = { startActivity(Intent(this, SignupActivity::class.java)) },
                )
            }
        }
    }
}

@Composable
fun LoginScreen(busy: Boolean, error: String?, onGoogle: () -> Unit, onSignup: () -> Unit) {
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
            OutlinedButton(onClick = onGoogle, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(if (busy) "Signing in..." else "Continue with Google", color = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                "Your plan, workouts and weigh-ins are saved on this phone only. " +
                    "FITTMM keeps just your Google name and email to tell accounts apart.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 16.dp),
            )
            ErrorText(error, Modifier.padding(top = 4.dp))
            TextButton(onClick = onSignup, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) {
                Text("New to FITTMM? Create an account")
            }
        }
    }
}
