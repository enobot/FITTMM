package com.fittmm.app.ui.plan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.fittmm.app.data.Exercise
import com.fittmm.app.data.WorkoutPlan

/** The plan being built. The screen reads these as Compose state; [edits] counts changes made inside [plan]. */
class DraftViewModel : ViewModel() {
    var plan by mutableStateOf(WorkoutPlan())
    var edits by mutableIntStateOf(0)
    var ready = false
    var day by mutableStateOf("")
    var query by mutableStateOf("")
    var filter by mutableStateOf("all")
    val custom = mutableStateListOf<Exercise>()
    val library = mutableStateListOf<Exercise>()
}
