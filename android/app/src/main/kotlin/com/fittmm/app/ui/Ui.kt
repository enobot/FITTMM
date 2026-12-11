package com.fittmm.app.ui

import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.ui.auth.LoginActivity

fun AppCompatActivity.requireSignedIn(repo: FittmmRepository): Boolean {
    if (repo.isSignedIn()) {
        return true
    }
    startActivity(Intent(this, LoginActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    })
    finish()
    return false
}
