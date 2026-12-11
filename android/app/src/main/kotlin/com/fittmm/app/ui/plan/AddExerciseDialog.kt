package com.fittmm.app.ui.plan

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.fittmm.app.data.Catalog
import com.fittmm.app.data.Exercise
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.ui.Dropdown
import com.fittmm.app.ui.ErrorText

/** "Add your own exercise". [alive] says whether the screen is still there when the API answers. */
@Composable
fun AddExerciseDialog(
    repo: FittmmRepository,
    catalog: () -> List<Exercise>,
    alive: () -> Boolean,
    onAdded: (Exercise) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var partIndex by rememberSaveable { mutableIntStateOf(0) }
    var customPart by rememberSaveable { mutableStateOf("") }
    var error by mutableStateOf<String?>(null)
    var saving by mutableStateOf(false)
    val labels = Catalog.BODY_PARTS.map { Catalog.label(it) } + "Add a body part…"
    val custom = partIndex == labels.lastIndex
    val caps = KeyboardOptions(capitalization = KeyboardCapitalization.Words)

    fun save() {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            error = "Enter an exercise name."
            return
        }
        if (catalog().any { it.name.equals(trimmed, true) }) {
            error = "That exercise is already in the list."
            return
        }
        val bodyPart = if (custom) customPart.trim().lowercase() else Catalog.BODY_PARTS[partIndex]
        if (bodyPart.isEmpty()) {
            error = "Enter a body part."
            return
        }
        error = null
        saving = true
        repo.addCustomExercise(trimmed, bodyPart, object : FittmmRepository.ValueCallback<Exercise> {
            override fun onSuccess(value: Exercise?) {
                if (value != null && alive()) onAdded(value)
                onDismiss()
            }

            override fun onError(message: String) {
                if (!alive()) return
                saving = false
                error = message
            }
        })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add your own exercise") },
        text = {
            androidx.compose.foundation.layout.Column {
                OutlinedTextField(
                    name, { name = it }, label = { Text("Exercise name") }, singleLine = true,
                    keyboardOptions = caps, modifier = Modifier.fillMaxWidth(),
                )
                Dropdown("Body part", labels, partIndex, { partIndex = it }, Modifier.padding(top = 8.dp))
                if (custom) {
                    OutlinedTextField(
                        customPart, { customPart = it }, label = { Text("Body part") }, singleLine = true,
                        keyboardOptions = caps, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
                ErrorText(error, Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton({ save() }, enabled = !saving) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
