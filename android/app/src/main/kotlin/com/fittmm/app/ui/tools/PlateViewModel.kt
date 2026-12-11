package com.fittmm.app.ui.tools

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

/** Observable state, so the Compose screen redraws when plates or the unit change. */
class PlateViewModel : ViewModel() {
    val plates = mutableStateListOf<Double>()
    var pounds by mutableStateOf(true)
}
