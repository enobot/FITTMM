package com.fittmm.app.ui.plan

import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.fittmm.app.R
import com.google.android.material.button.MaterialButton

/**
 * One row above the catalog that lists what's picked for the day, since a pick can be far
 * down the list. It's hidden while nothing is picked.
 */
class SelectedAdapter(
    private val onRemove: (String) -> Unit
) : RecyclerView.Adapter<SelectedAdapter.Holder>() {
    private var day = ""
    private var names: List<String> = emptyList()

    fun submit(dayName: String, selected: Collection<String>) {
        val shown = names.isNotEmpty()
        day = dayName
        names = selected.toList()
        // In a ConcatAdapter, notifyDataSetChanged() would redraw the catalog too
        when {
            !shown && names.isNotEmpty() -> notifyItemInserted(0)
            shown && names.isEmpty() -> notifyItemRemoved(0)
            shown -> notifyItemChanged(0)
        }
    }

    override fun getItemCount(): Int = if (names.isEmpty()) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val column = LinearLayout(parent.context)
        column.orientation = LinearLayout.VERTICAL
        column.layoutParams = RecyclerView.LayoutParams(
            RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT
        )
        return Holder(column)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val column = holder.column
        val context = column.context
        val colour = context.getColor(R.color.text)
        column.removeAllViews()
        column.addView(TextView(context).apply {
            text = "Selected for $day"
            textSize = 16f
            setTextColor(colour)
        })
        names.forEach { name ->
            val row = LinearLayout(context)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.addView(TextView(context).apply {
                text = name
                textSize = 14f
                setTextColor(colour)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(
                MaterialButton(context, null, com.google.android.material.R.attr.borderlessButtonStyle).apply {
                    text = "Remove"
                    contentDescription = "Remove $name"
                    setOnClickListener { onRemove(name) }
                }
            )
            column.addView(row)
        }
    }

    class Holder(val column: LinearLayout) : RecyclerView.ViewHolder(column)
}
