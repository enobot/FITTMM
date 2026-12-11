package com.fittmm.app.ui.record

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.fittmm.app.data.WorkoutPlan

/** What's typed for one exercise. Compose state, so the card follows it and it survives rotation in the view model. */
class RecordDraft {
    var sets by mutableStateOf("")
    var reps by mutableStateOf("")
    var weight by mutableStateOf("")
    var unit by mutableStateOf("lbs")
    var rating by mutableIntStateOf(0)
}

class RecordViewModel : ViewModel() {
    var plan by mutableStateOf<WorkoutPlan?>(null)
    var loaded = false
    var day by mutableStateOf("")
    val drafts = mutableMapOf<String, RecordDraft>()
}
