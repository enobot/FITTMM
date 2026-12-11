package com.fittmm.app.ui.progress

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.data.WorkoutSession
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.Card
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.theme.FittmmTheme

class ProgressActivity : AppCompatActivity() {
    private val repo = FittmmRepository()
    private var sessions by mutableStateOf<List<WorkoutSession>>(emptyList())
    // Shown in place of the list: the empty message, or a load error
    private var notice by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!requireSignedIn(repo)) return
        setContent {
            FittmmTheme {
                ScreenColumn(scroll = false) {
                    BackBar("Progress") { onBackPressedDispatcher.onBackPressed() }
                    Box(Modifier.fillMaxSize()) {
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(sessions) { session ->
                                Card(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                                    Text(session.title(), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        session.details(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 14.sp,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                        }
                        notice?.let {
                            Text(
                                it, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().align(Alignment.Center),
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!repo.isSignedIn()) return
        repo.loadSessions(object : FittmmRepository.ValueCallback<List<WorkoutSession>> {
            override fun onSuccess(value: List<WorkoutSession>?) {
                if (isDestroyed) return
                sessions = value.orEmpty()
                notice = if (sessions.isEmpty()) "No workouts logged yet." else null
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                notice = message
            }
        })
    }
}
