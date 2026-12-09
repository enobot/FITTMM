package com.fittmm.app.ui.auth

import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.data.UserProfile
import com.fittmm.app.ui.home.HomeActivity
import com.fittmm.app.ui.settings.SettingsActivity
import org.json.JSONObject

/**
 * Where to go after any successful sign-in: finish the profile if it's
 * incomplete, otherwise home. profileChanges (from the sign-up form) are
 * saved first.
 */
fun AppCompatActivity.routeAfterSignIn(
    repo: FittmmRepository,
    profileChanges: JSONObject? = null,
    onError: (String) -> Unit = {},
) {
    val callback = object : FittmmRepository.ValueCallback<UserProfile> {
        override fun onSuccess(value: UserProfile?) {
            if (isDestroyed) return
            if (value != null && !value.profileComplete) {
                startActivity(Intent(this@routeAfterSignIn, HomeActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
                startActivity(Intent(this@routeAfterSignIn, SettingsActivity::class.java)
                    .putExtra(SettingsActivity.WELCOME, true))
                finish()
            } else {
                openClearingTask(HomeActivity::class.java)
            }
        }

        override fun onError(message: String) {
            if (isDestroyed) return
            // The profile can be finished later; don't block sign-in on it
            onError(message)
            openClearingTask(HomeActivity::class.java)
        }
    }
    if (profileChanges != null) repo.updateProfile(profileChanges, callback) else repo.loadProfile(callback)
}

fun AppCompatActivity.openClearingTask(target: Class<*>) {
    startActivity(Intent(this, target).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    })
    finish()
}
