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

        findViewById<android.view.View>(R.id.buttonPinWidget).setOnClickListener {
            pinWidget()
        }

        findViewById<android.view.View>(R.id.buttonScanPhoto).setOnClickListener {
            pickPhotoLauncher.launch(
                androidx.activity.result.PickVisualMediaRequest.Builder()
                    .setMediaType(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)
                    .build()
            )
        }

        refreshList()
    }

    private fun pinWidget() {
        val appWidgetManager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, ScheduleWidgetProvider::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (appWidgetManager.isRequestPinAppWidgetSupported) {
                appWidgetManager.requestPinAppWidget(provider, null, null)
            } else {
                Toast.makeText(
                    this,
                    "Лаунчер не поддерживает быстрое добавление. Добавьте виджет вручную: зажмите рабочий стол → Виджеты → Расписание",
                    Toast.LENGTH_LONG
                ).show()
            }
        } else {
            Toast.makeText(
                this,
                "Добавьте виджет вручную: зажмите рабочий стол → Виджеты → Расписание",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val pickPhotoLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scanScheduleFromPhoto(uri)
        }
    }

    private fun scanScheduleFromPhoto(uri: android.net.Uri) {
        Toast.makeText(this, "Распознаю расписание…", Toast.LENGTH_SHORT).show()
        try {
            val bitmap = decodeSampledBitmap(uri, 1600)
            if (bitmap == null) {
                Toast.makeText(this, "Не удалось открыть фото", Toast.LENGTH_SHORT).show()
                return
            }
            val image = com.google.mlkit.vision.common.InputImage.fromBitmap(bitmap, 0)
            val recognizer = com.google.mlkit.vision.text.TextRecognition.getClient(
                com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS
            )
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val lessons = OcrScheduleParser.parse(visionText)
                    if (lessons.isEmpty()) {
                        Toast.makeText(
                            this,
                            "Не удалось распознать таблицу. Попробуйте более чёткое фото, снятое прямо (без наклона).",
                            Toast.LENGTH_LONG
                        ).show()
                        return@addOnSuccessListener
                    }
                    for (l in lessons) {
                        ScheduleRepository.add(this, l)
                    }
                    refreshList()
                    notifyWidgets()
                    Toast.makeText(
                        this,
                        "Распознано уроков: ${lessons.size}. Проверьте и поправьте при необходимости.",
                        Toast.LENGTH_LONG
                    ).show()
                }
                .addOnFailureListener {
                    Toast.makeText(this, "Ошибка распознавания: ${it.message}", Toast.LENGTH_LONG).show()
                }
        } catch (e: Exception) {
            Toast.makeText(this, "Ошибка: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun decodeSampledBitmap(uri: android.net.Uri, maxDimension: Int): android.graphics.Bitmap? {
        val input1 = contentResolver.openInputStream(uri) ?: return null
        val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeStream(input1, null, options)
        input1.close()

        var sampleSize = 1
        val halfWidth = options.outWidth / 2
        val halfHeight = options.outHeight / 2
        while ((halfWidth / sampleSize) >= maxDimension || (halfHeight / sampleSize) >= maxDimension) {
            sampleSize *= 2
        }

        val input2 = contentResolver.openInputStream(uri) ?: return null
        val decodeOptions = android.graphics.BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = android.graphics.BitmapFactory.decodeStream(input2, null, decodeOptions)
        input2.close()
        return bitmap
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
