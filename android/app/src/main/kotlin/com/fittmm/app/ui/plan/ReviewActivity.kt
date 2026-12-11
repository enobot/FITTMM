package com.fittmm.app.ui.plan

import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.data.Nav
import com.fittmm.app.data.Week
import com.fittmm.app.data.WorkoutPlan
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.ErrorText
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.theme.FittmmTheme
import java.util.ArrayList

class ReviewActivity : AppCompatActivity() {
    private val vm: ReviewViewModel by viewModels()
    private val repo = FittmmRepository()
    // The plan is edited in place, so this tells the screen when to read it again
    private var edits by mutableIntStateOf(0)
    private var error by mutableStateOf<String?>(null)
    private var saving by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!requireSignedIn(repo)) {
            return
        }
        if (vm.plan == null) {
            vm.plan = WorkoutPlan.fromJson(intent.getStringExtra(Nav.PLAN))
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                returnPlan()
            }
        })
        setContent {
            FittmmTheme {
                ScreenColumn(scroll = false) {
                    BackBar("Review") { onBackPressedDispatcher.onBackPressed() }
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        edits.let { vm.plan?.let { plan -> PlanSummary(plan) } }
                    }
                    ErrorText(error)
                    Button(
                        { save() }, enabled = !saving,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) { Text(if (saving) "Saving..." else "Looks good") }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun PlanSummary(plan: WorkoutPlan) {
        val secondary = MaterialTheme.colorScheme.onSurfaceVariant
        Text(plan.name.ifBlank { "My plan" }, fontSize = 22.sp)
        if (plan.description.isNotBlank()) {
            Text(plan.description, color = secondary, modifier = Modifier.padding(vertical = 8.dp))
        }
        if (intent.getBooleanExtra(Nav.REPLACES, false)) {
            Text(
                "Saving replaces your current weekly schedule.", color = Color(0xFFF2B705),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        for (day in Week.DAYS) {
            if (!plan.days.containsKey(day)) continue
            Text(
                day, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
            )
            val names = plan.days[day] ?: emptyList()
            if (names.isEmpty()) {
                Text("REST", color = secondary)
                continue
            }
            for (name in names.toList()) {
                val summary = plan.target(day, name)?.summary().orEmpty()
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(if (summary.isEmpty()) name else "$name\n$summary", modifier = Modifier.weight(1f))
                    OutlinedButton({
                        val current = ArrayList(plan.days[day] ?: emptyList())
                        current.removeAll { it.equals(name, true) }
                        plan.days[day] = current
                        edits++
                    }) { Text("Remove") }
                }
            }
        }
    }

    private fun save() {
        val plan = vm.plan ?: return
        if (!plan.hasSelections()) {
            error = "Add at least one exercise."
            return
        }
        error = null
        saving = true
        repo.savePlan(plan, object : FittmmRepository.Done {
            override fun onSuccess() {
                if (isDestroyed) return
                startActivity(Intent(this@ReviewActivity, DoneActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                })
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                saving = false
                error = message
            }
        })
    }

    private fun returnPlan() {
        setResult(RESULT_OK, Intent().putExtra(Nav.PLAN, vm.plan?.toJson()))
        finish()
    }
}
