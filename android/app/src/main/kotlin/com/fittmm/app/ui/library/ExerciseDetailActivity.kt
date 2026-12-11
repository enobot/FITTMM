package com.fittmm.app.ui.library

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fittmm.app.data.Catalog
import com.fittmm.app.data.ExerciseDetail
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.ui.BackBar
import com.fittmm.app.ui.ErrorText
import com.fittmm.app.ui.ScreenColumn
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.theme.FittmmTheme
import java.text.NumberFormat
import java.util.Locale

/** Photos, tutorial videos to pick from, steps, form pointers and muscles for one exercise. */
class ExerciseDetailActivity : AppCompatActivity() {
    private val repo = FittmmRepository()
    private var id = -1L
    private var detail by mutableStateOf<ExerciseDetail?>(null)
    private var error by mutableStateOf<String?>(null)
    private var videos by mutableStateOf<ExerciseDetail.VideoSearch?>(null)
    private var videoStatus by mutableStateOf("")
    private var query by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!requireSignedIn(repo)) return
        id = intent.getLongExtra(ID, -1)
        setContent {
            FittmmTheme {
                ScreenColumn {
                    BackBar("Exercise") { onBackPressedDispatcher.onBackPressed() }
                    detail?.let { Content(it) }
                    ErrorText(error, Modifier.padding(top = 8.dp))
                }
            }
        }
        if (id < 0) {
            error = "That exercise doesn't exist."
            return
        }
        load()
    }

    @Composable
    private fun Content(detail: ExerciseDetail) {
        val ex = detail.exercise
        val secondary = MaterialTheme.colorScheme.onSurfaceVariant
        Text(ex.name, style = MaterialTheme.typography.displayMedium)
        Text(
            listOf(ex.bodyPart, ex.equipment, ex.level, ex.category)
                .filter { it.isNotEmpty() }.joinToString(", ") { Catalog.label(it) },
            color = secondary, modifier = Modifier.padding(top = 4.dp),
        )
        val images = ex.images.ifEmpty { listOfNotNull(ex.image.takeIf { it.isNotEmpty() }) }
        if (images.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Photo(images[0], "Starting position")
                if (images.size >= 2) Photo(images[1], "Finishing position") else androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
        }

        Section("Watch how it's done")
        Text(videoStatus, color = secondary, modifier = Modifier.padding(top = 4.dp))
        val result = videos
        result?.videos?.forEach { VideoRow(it) }
        if (result?.configured == true) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    query, { query = it }, label = { Text("Search tutorial videos") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = { search() }, modifier = Modifier.padding(start = 8.dp)) { Text("Search") }
            }
        }
        if (!result?.searchUrl.isNullOrEmpty()) {
            TextButton(onClick = { open(result!!.searchUrl) }) {
                Text(if (result.configured) "See all results on YouTube" else "Search YouTube for this exercise")
            }
        }

        if (detail.instructions.isNotEmpty()) {
            Section("Step by step")
            Body(detail.instructions.mapIndexed { i, step -> "${i + 1}. $step" }.joinToString("\n\n"))
        }
        if (detail.tips.isNotEmpty()) {
            Section("Form pointers")
            Body(detail.tips.joinToString("\n\n") { "• $it" })
        }
        val muscles = buildString {
            if (ex.primaryMuscles.isNotEmpty()) append("Main: ").append(ex.primaryMuscles.joinToString(", ") { Catalog.label(it) })
            if (detail.secondaryMuscles.isNotEmpty()) {
                if (isNotEmpty()) append("\n")
                append("Also: ").append(detail.secondaryMuscles.joinToString(", ") { Catalog.label(it) })
            }
        }
        if (muscles.isNotEmpty()) {
            Section("Muscles worked")
            Body(muscles)
        }
        Text(
            "Photos and instructions from free-exercise-db, released into the public domain.",
            color = secondary, fontSize = 13.sp, modifier = Modifier.padding(top = 24.dp),
        )
    }

    @Composable
    private fun RowScope.Photo(url: String, description: String) {
        AsyncImage(
            url, description, contentScale = ContentScale.Crop,
            modifier = Modifier.weight(1f).height(140.dp).background(Color.White).clipToBounds(),
        )
    }

    @Composable
    private fun Section(title: String) {
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 24.dp))
    }

    @Composable
    private fun Body(text: String) {
        Text(text, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 4.dp))
    }

    @Composable
    private fun VideoRow(video: ExerciseDetail.Video) {
        val meta = mutableListOf(video.channel)
        if (video.durationSeconds >= 0) meta.add(duration(video.durationSeconds))
        if (video.viewCount >= 0) meta.add("${compact(video.viewCount)} views")
        Row(
            Modifier.fillMaxWidth().clickable { open(video.watchUrl()) }.padding(vertical = 8.dp)
                .semantics { contentDescription = "Play ${video.title} on YouTube" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(video.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.width(128.dp).height(72.dp))
            Text(
                "${video.title}\n${meta.joinToString(", ")}", maxLines = 4,
                modifier = Modifier.weight(1f).padding(start = 12.dp),
            )
        }
    }

    private fun load() {
        repo.loadExerciseDetail(id, object : FittmmRepository.ValueCallback<ExerciseDetail> {
            override fun onSuccess(value: ExerciseDetail?) {
                if (isDestroyed || value == null) return
                detail = value
                query = value.videoQuery
                videoStatus = "Finding tutorial videos..."
                repo.loadExerciseVideos(id, videosCallback())
            }

            override fun onError(message: String) {
                if (!isDestroyed) error = message
            }
        })
    }

    private fun search() {
        val text = query.trim()
        if (text.length < 2) return
        videoStatus = "Searching..."
        repo.searchVideos(text, videosCallback())
    }

    private fun videosCallback() = object : FittmmRepository.ValueCallback<ExerciseDetail.VideoSearch> {
        override fun onSuccess(value: ExerciseDetail.VideoSearch?) {
            if (isDestroyed || value == null) return
            videos = value
            videoStatus = when {
                !value.configured -> "How-to videos for this exercise open in YouTube."
                value.videos.isEmpty() -> value.error.ifEmpty { "No videos found. Try different words." }
                else -> value.error.ifEmpty { "Pick a video. It opens in YouTube." }
            }
        }

        override fun onError(message: String) {
            if (!isDestroyed) videoStatus = message
        }
    }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (missing: ActivityNotFoundException) {
            videoStatus = "No app on this phone can open YouTube links."
        }
    }

    private fun duration(seconds: Int): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }

    private fun compact(n: Long): String = when {
        n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
        n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1_000.0)
        else -> NumberFormat.getIntegerInstance(Locale.US).format(n)
    }

    companion object {
        const val ID = "exercise_id"
    }
}
