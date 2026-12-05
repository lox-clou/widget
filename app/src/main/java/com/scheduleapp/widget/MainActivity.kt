package com.scheduleapp.widget

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {

    private lateinit var daySpinner: Spinner
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: LessonAdapter
    private var selectedDay: Int = ScheduleRepository.todayIsoDay()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        daySpinner = findViewById(R.id.spinnerDay)
        recyclerView = findViewById(R.id.recyclerLessons)
        recyclerView.layoutManager = LinearLayoutManager(this)

        val dayAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, ScheduleRepository.dayNames)
        dayAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        daySpinner.adapter = dayAdapter
        daySpinner.setSelection(selectedDay - 1)

        adapter = LessonAdapter(
            emptyList(),
            onEdit = { lesson -> showEditDialog(lesson) },
            onDelete = { lesson ->
                ScheduleRepository.delete(this, lesson.id)
                refreshList()
                notifyWidgets()
            }
        )
        recyclerView.adapter = adapter

        daySpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                selectedDay = position + 1
                refreshList()
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }

        findViewById<android.view.View>(R.id.buttonAdd).setOnClickListener {
            showEditDialog(null)
        }

        refreshList()
    }

    override fun onResume() {
        super.onResume()
        refreshList()
    }

    private fun refreshList() {
        adapter.submit(ScheduleRepository.forDay(this, selectedDay))
    }

    private fun showEditDialog(existing: Lesson?) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_edit_lesson, null)
        val nameField = view.findViewById<EditText>(R.id.editName)
        val startField = view.findViewById<TextView>(R.id.textStart)
        val endField = view.findViewById<TextView>(R.id.textEnd)

        var startTime = existing?.startTime ?: "08:30"
        var endTime = existing?.endTime ?: "09:15"
        nameField.setText(existing?.name ?: "")
        startField.text = startTime
        endField.text = endTime

        startField.setOnClickListener {
            pickTime(startTime) { picked ->
                startTime = picked
                startField.text = picked
            }
        }
        endField.setOnClickListener {
            pickTime(endTime) { picked ->
                endTime = picked
                endField.text = picked
            }
        }

        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Новый урок" else "Изменить урок")
            .setView(view)
            .setPositiveButton("Сохранить") { _, _ ->
                val name = nameField.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(this, "Введите название", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (existing == null) {
                    ScheduleRepository.add(this, Lesson(name = name, startTime = startTime, endTime = endTime, day = selectedDay))
                } else {
                    existing.name = name
                    existing.startTime = startTime
                    existing.endTime = endTime
                    ScheduleRepository.update(this, existing)
                }
                refreshList()
                notifyWidgets()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun pickTime(current: String, onPicked: (String) -> Unit) {
        val parts = current.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 8
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
        TimePickerDialog(this, { _, h, m ->
            onPicked(String.format("%02d:%02d", h, m))
        }, hour, minute, true).show()
    }

    private fun notifyWidgets() {
        val mgr = AppWidgetManager.getInstance(this)
        val ids = mgr.getAppWidgetIds(ComponentName(this, ScheduleWidgetProvider::class.java))
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.widgetListView)
        ScheduleWidgetProvider.updateAllWidgets(this)
    }
}
