package com.fittmm.app.ui.library

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.fittmm.app.R
import com.fittmm.app.data.Catalog
import com.fittmm.app.data.Exercise
import com.fittmm.app.data.FittmmRepository
import com.fittmm.app.databinding.ActivityLibraryBinding
import com.fittmm.app.logic.LibraryFilter
import com.fittmm.app.ui.requireSignedIn
import com.fittmm.app.ui.wireBack
import com.google.android.material.chip.Chip

/** Every exercise with a photo; tap one for steps, form pointers and videos. */
class ExerciseLibraryActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLibraryBinding
    private val repo = FittmmRepository()
    private var all: List<Exercise> = emptyList()
    private var part = ""
    private var query = ""
    private var equipment = ""
    private var level = ""
    // What each dropdown row stands for; row 0 is "Any" (an empty filter)
    private var equipmentValues = listOf("")
    private val levelValues = listOf("") + LibraryFilter.LEVELS
    private var allChip: Chip? = null
    // The dropdowns report their first row as soon as they're laid out, so render()
    // has to know about loading and errors or it would cover them up
    private var loading = true
    private var problem: String? = null
    private val adapter = LibraryAdapter { exercise ->
        startActivity(Intent(this, ExerciseDetailActivity::class.java)
            .putExtra(ExerciseDetailActivity.ID, exercise.apiId()))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLibraryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (!requireSignedIn(repo)) return
        binding.backBar.screenTitle.text = "Exercises"
        wireBack(binding.backBar.backButton)
        binding.grid.layoutManager = GridLayoutManager(this, 2)
        binding.grid.adapter = adapter
        binding.searchInput.doAfterTextChanged {
            query = it?.toString()?.trim()?.lowercase().orEmpty()
            render()
        }
        addChip("All", "")
        Catalog.BODY_PARTS.forEach { addChip(Catalog.label(it), it) }
        fillDropdown(binding.levelSpinner, "Any level", LibraryFilter.LEVELS.toList()) { level = levelValues[it] }
        fillEquipment()
        binding.clearFiltersButton.setOnClickListener { clearFilters() }
        load()
    }

    // The equipment choices come from the exercises themselves, so I refill them after loading
    private fun fillEquipment() {
        val options = LibraryFilter.equipmentOptions(all)
        equipmentValues = listOf("") + options
        fillDropdown(binding.equipmentSpinner, "Any equipment", options) { equipment = equipmentValues[it] }
    }

    private fun fillDropdown(spinner: Spinner, anyLabel: String, values: List<String>, onPick: (Int) -> Unit) {
        val labels = listOf(anyLabel) + values.map { Catalog.label(it) }
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                onPick(position)
                render()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun clearFilters() {
        binding.searchInput.setText("")
        binding.equipmentSpinner.setSelection(0)
        binding.levelSpinner.setSelection(0)
        allChip?.isChecked = true
        query = ""
        part = ""
        equipment = ""
        level = ""
        render()
    }

    private fun addChip(label: String, value: String) {
        val chip = Chip(this).apply {
            text = label
            isCheckable = true
            isChecked = value == part
            setOnClickListener {
                part = value
                render()
            }
        }
        binding.partChips.addView(chip)
        if (value.isEmpty()) allChip = chip
    }

    private fun load() {
        loading = true
        problem = null
        render()
        repo.loadExercises(object : FittmmRepository.ValueCallback<List<Exercise>> {
            override fun onSuccess(value: List<Exercise>?) {
                if (isDestroyed) return
                loading = false
                all = value.orEmpty()
                fillEquipment()
                render()
            }

            override fun onError(message: String) {
                if (isDestroyed) return
                loading = false
                problem = message
                render()
            }
        })
    }

    private fun render() {
        val visible = LibraryFilter.filter(all, query, part, equipment, level)
        adapter.submit(visible)
        binding.countText.text = when {
            problem != null -> problem
            loading -> "Loading exercises..."
            all.isEmpty() -> "No exercises yet."
            visible.isEmpty() -> "Nothing matches. Try a shorter search or fewer filters."
            visible.size == 1 -> "1 exercise"
            else -> "${visible.size} exercises with photos and how-to videos"
        }
        val filtersOn = query.isNotEmpty() || part.isNotEmpty() || equipment.isNotEmpty() || level.isNotEmpty()
        binding.clearFiltersButton.visibility = if (filtersOn) View.VISIBLE else View.GONE
    }
}

private class LibraryAdapter(private val onOpen: (Exercise) -> Unit) :
    RecyclerView.Adapter<LibraryAdapter.Holder>() {
    private var items: List<Exercise> = emptyList()

    fun submit(list: List<Exercise>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_library, parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val exercise = items[position]
        holder.name.text = exercise.name
        holder.tags.text = listOf(Catalog.label(exercise.bodyPart), Catalog.label(exercise.equipment))
            .filter { it.isNotEmpty() }
            .plus(if (exercise.custom) listOf("Yours") else emptyList())
            .joinToString(", ")
        if (exercise.image.isNotEmpty()) {
            holder.photo.load(exercise.image) { crossfade(true) }
        } else {
            holder.photo.setImageDrawable(null)
        }
        holder.itemView.contentDescription = exercise.name
        holder.itemView.setOnClickListener { onOpen(exercise) }
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val photo: ImageView = view.findViewById(R.id.photo)
        val name: TextView = view.findViewById(R.id.name)
        val tags: TextView = view.findViewById(R.id.tags)
    }
}
