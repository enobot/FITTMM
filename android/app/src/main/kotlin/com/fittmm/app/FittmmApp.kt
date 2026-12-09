package com.fittmm.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.fittmm.app.data.PhoneData
import com.fittmm.app.data.VisitCounter

class FittmmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val night = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(NIGHT, false)
        AppCompatDelegate.setDefaultNightMode(
            if (night) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
        // Accounts and everything they save live in this app's private files
        PhoneData.init(this)
        keepContentBelowSystemBars()
        countVisits()
    }

    /** Tells the API the app was opened, at most once a day (see VisitRule). */
    private fun countVisits() {
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) = VisitCounter.record(activity)
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /** Target SDK 35 draws behind the status bar. Push each screen below it so Back can be tapped. */
    private fun keepContentBelowSystemBars() {
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                val content = activity.findViewById<View>(android.R.id.content) ?: return
                if (content.getTag(R.id.system_bars_applied) == true) {
                    return
                }
                content.setTag(R.id.system_bars_applied, true)
                ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
                    val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                    view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                    WindowInsetsCompat.Builder(insets)
                        .setInsets(WindowInsetsCompat.Type.systemBars(), androidx.core.graphics.Insets.NONE)
                        .build()
                }
                ViewCompat.requestApplyInsets(content)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    companion object {
        const val PREFS = "fittmm"
        const val NIGHT = "night"
    }
}
