package com.fittmm.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fittmm.app.data.Week
import com.fittmm.app.data.WorkoutPlan
import com.fittmm.app.ui.Card

/** The seven days and an Edit card, four to a row. */
@Composable
fun WeekBoard(plan: WorkoutPlan?, selectedDay: String, onDay: (String) -> Unit, onEdit: () -> Unit) {
    val hasAny = plan?.hasSelections() == true
    val cards = Week.DAYS.map { day ->
        val names = plan?.days?.get(day) ?: emptyList()
        val body = when {
            !hasAny -> ""
            names.isEmpty() -> "REST"
            else -> names.take(4).joinToString("\n") + if (names.size > 4) "\n+${names.size - 4}" else ""
        }
        Triple(day.take(3) + if (day == Week.today()) " •" else "", body, day)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in (cards + Triple("Edit", "Workouts", "")).chunked(4)) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((title, body, day) in row) {
                    val isEdit = day.isEmpty()
                    DayCard(title, body, day == selectedDay && !isEdit, Modifier.weight(1f).fillMaxHeight()) {
                        if (isEdit) onEdit() else onDay(day)
                    }
                }
                // A short last row keeps its cards the same width as the others
                repeat(4 - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayCard(title: String, body: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Card(
        modifier.heightIn(min = 96.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        selected = selected,
    ) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text(
            body, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 5, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}
