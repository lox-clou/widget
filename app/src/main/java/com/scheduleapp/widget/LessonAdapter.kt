package com.scheduleapp.widget

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class LessonAdapter(
    private var items: List<Lesson>,
    private val onEdit: (Lesson) -> Unit,
    private val onDelete: (Lesson) -> Unit
) : RecyclerView.Adapter<LessonAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val number: TextView = view.findViewById(R.id.textNumber)
        val name: TextView = view.findViewById(R.id.textName)
        val time: TextView = view.findViewById(R.id.textTime)
        val deleteBtn: View = view.findViewById(R.id.buttonDelete)
    }

    fun submit(newItems: List<Lesson>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_lesson, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val lesson = items[position]
        holder.number.text = (position + 1).toString()
        holder.name.text = lesson.name
        holder.time.text = "${lesson.startTime} — ${lesson.endTime}"
        holder.itemView.setOnClickListener { onEdit(lesson) }
        holder.deleteBtn.setOnClickListener { onDelete(lesson) }
    }

    override fun getItemCount(): Int = items.size
}
