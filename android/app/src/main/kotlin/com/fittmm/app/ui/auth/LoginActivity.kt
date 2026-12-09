package com.fittmm.app.ui.auth

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.databinding.ActivityLoginBinding
import com.fittmm.app.ui.home.HomeActivity
import com.fittmm.app.ui.showError

class LoginActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLoginBinding
    private val repo = FittmmRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // People stay signed in on this phone between launches
        if (repo.isSignedIn()) {
            openClearingTask(HomeActivity::class.java)
            return
        }

        binding.social.googleButton.setOnClickListener { signIn() }
        binding.signupLink.setOnClickListener {
            startActivity(Intent(this, SignupActivity::class.java))
        }
    }

    private fun setBusy(busy: Boolean) {
        binding.social.googleButton.isEnabled = !busy
        binding.signupLink.isEnabled = !busy
        binding.social.googleButton.text = if (busy) "Signing in..." else "Continue with Google"
    }

    private fun signIn() {
        binding.errorText.showError(null)
        setBusy(true)
        continueWithGoogle(repo,
            onDone = { if (!isDestroyed) routeAfterSignIn(repo) },
            onError = { message ->
                if (!isDestroyed) {
                    setBusy(false)
                    binding.errorText.showError(message)
                }
            })
    }
}
