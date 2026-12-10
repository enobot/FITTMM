package com.fittmm.app.ui.recommend

import androidx.lifecycle.ViewModel
import com.fittmm.app.logic.Recommender

class RecommendViewModel : ViewModel() {
    var goal = Recommender.GROWTH
    var split = "full"
    var days = 3
    val focus = mutableListOf<String>()
    var plan: Recommender.Plan? = null
    /** The goal the shown plan was made for; the form may have changed since. */
    var planGoal = Recommender.GROWTH
    var planSplit = "full"
    var planFocus = emptyList<String>()
}
