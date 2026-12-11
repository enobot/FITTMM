package com.fittmm.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ColumnScope
import com.fittmm.app.ui.theme.fittmm
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The blue FITTMM banner at the top of the sign-in screen. */
@Composable
fun BrandHeader() {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF1F4FBF))
            .statusBarsPadding()
            .padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 24.dp),
    ) {
        Text(
            "FITTMM",
            color = Color.White,
            fontFamily = Condensed,
            fontWeight = FontWeight.Bold,
            fontSize = 48.sp,
        )
        Text(
            "Plan your week, log every set, and watch your volume climb.",
            color = Color.White,
            fontSize = 16.sp,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** "‹ Back" and a screen title. onBack is the same path as the system back gesture. */
@Composable
fun BackBar(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TextButton(onClick = onBack, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
            Text("‹ Back", fontSize = 16.sp)
        }
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Shows nothing for a null or blank message. */
@Composable
fun ErrorText(message: String?, modifier: Modifier = Modifier) {
    if (message.isNullOrBlank()) return
    Text(message, color = MaterialTheme.colorScheme.error, modifier = modifier)
}

/** Condensed bold headings, as in res/values/themes.xml. */
private val Condensed = FontFamily(Typeface.create("sans-serif-condensed", Typeface.BOLD))

/** The standard scrolling screen: page background, room for the keyboard and 20dp around the content. The window already sits below the system bars, as for the XML screens. */
@Composable
fun ScreenColumn(
    modifier: Modifier = Modifier,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    var base = Modifier.fillMaxSize().background(MaterialTheme.fittmm.background).imePadding()
    if (scroll) base = base.verticalScroll(rememberScrollState())
    Column(base.then(modifier).padding(20.dp), content = content)
}

/** A rounded card on the surface colour, like res/drawable/bg_card.xml. */
@Composable
fun Card(modifier: Modifier = Modifier, selected: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val color = if (selected) MaterialTheme.fittmm.surfaceSelected else MaterialTheme.fittmm.surface
    Column(
        modifier.background(color, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).padding(16.dp),
        content = content,
    )
}

/** A button that opens a menu of choices, in place of the XML Spinner. */
@Composable
fun Dropdown(
    description: String,
    labels: List<String>,
    selected: Int,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp)
                .describedAs(description),
        ) {
            Text(labels.getOrElse(selected) { "" }, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            Text(" ▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            labels.forEachIndexed { index, label ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = { open = false; onPick(index) },
                )
            }
        }
    }
}

private fun Modifier.describedAs(description: String): Modifier =
    this.then(Modifier.semantics { contentDescription = description })

/** A condensed section heading, like TextAppearance.FITTMM.Section. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, modifier = modifier)
}

/** Small secondary text, like TextAppearance.FITTMM.Label. */
@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

/** A line of feedback under a form: green when it worked, red when it didn't. */
class Note(val text: String, val ok: Boolean)

@Composable
fun NoteText(note: Note?, modifier: Modifier = Modifier) {
    if (note == null || note.text.isEmpty()) return
    Text(note.text, color = if (note.ok) MaterialTheme.fittmm.good else MaterialTheme.colorScheme.error, modifier = modifier)
}
