package com.fittmm.app.ui.recommend

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.fittmm.app.logic.Recommender

/** The form and the suggested plan. They're Compose state; [edits] counts changes made inside [plan]. */
class RecommendViewModel : ViewModel() {
    var goal by mutableStateOf(Recommender.GROWTH)
    var split by mutableStateOf("full")
    var days by mutableIntStateOf(3)
    val focus = mutableStateListOf<String>()
    var plan by mutableStateOf<Recommender.Plan?>(null)
    var edits by mutableIntStateOf(0)
    /** The goal the shown plan was made for; the form may have changed since. */
    var planGoal = Recommender.GROWTH
    var planSplit = "full"
    var planFocus = emptyList<String>()
}
