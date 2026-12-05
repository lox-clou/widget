package com.scheduleapp.widget

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * day: 1=Понедельник ... 7=Воскресенье (ISO, как Calendar.MONDAY=2 на единицу больше)
 */
data class Lesson(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    var startTime: String, // "HH:mm"
    var endTime: String,   // "HH:mm"
    var day: Int
) {
    fun startMinutes(): Int = timeToMinutes(startTime)
    fun endMinutes(): Int = timeToMinutes(endTime)

    companion object {
        fun timeToMinutes(hhmm: String): Int {
            val parts = hhmm.split(":")
            return try {
                parts[0].trim().toInt() * 60 + parts[1].trim().toInt()
            } catch (e: Exception) {
                0
            }
        }
    }
}

object ScheduleRepository {
    private const val PREFS_NAME = "schedule_prefs"
    private const val KEY_LESSONS = "lessons_json"

    fun loadAll(context: android.content.Context): MutableList<Lesson> {
        val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_LESSONS, null) ?: return mutableListOf()
        val result = mutableListOf<Lesson>()
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                result.add(
                    Lesson(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        name = o.optString("name", ""),
                        startTime = o.optString("start", "00:00"),
                        endTime = o.optString("end", "00:00"),
                        day = o.optInt("day", 1)
                    )
                )
            }
        } catch (e: Exception) {
            // ignore corrupt data
        }
        return result
    }

    fun saveAll(context: android.content.Context, lessons: List<Lesson>) {
        val arr = JSONArray()
        for (l in lessons) {
            val o = JSONObject()
            o.put("id", l.id)
            o.put("name", l.name)
            o.put("start", l.startTime)
            o.put("end", l.endTime)
            o.put("day", l.day)
            arr.put(o)
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LESSONS, arr.toString()).apply()
    }

    fun forDay(context: android.content.Context, day: Int): List<Lesson> {
        return loadAll(context).filter { it.day == day }.sortedBy { it.startMinutes() }
    }

    fun add(context: android.content.Context, lesson: Lesson) {
        val all = loadAll(context)
        all.add(lesson)
        saveAll(context, all)
    }

    fun update(context: android.content.Context, lesson: Lesson) {
        val all = loadAll(context)
        val idx = all.indexOfFirst { it.id == lesson.id }
        if (idx >= 0) {
            all[idx] = lesson
        }
        saveAll(context, all)
    }

    fun delete(context: android.content.Context, lessonId: String) {
        val all = loadAll(context)
        all.removeAll { it.id == lessonId }
        saveAll(context, all)
    }

    /** Текущий день недели в формате 1=Пн..7=Вс */
    fun todayIsoDay(): Int {
        val cal = java.util.Calendar.getInstance()
        // Calendar.DAY_OF_WEEK: Sunday=1 .. Saturday=7
        val c = cal.get(java.util.Calendar.DAY_OF_WEEK)
        return if (c == java.util.Calendar.SUNDAY) 7 else c - 1
    }

    val dayNames = arrayOf(
        "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье"
    )

    fun dayName(day: Int): String = dayNames.getOrElse(day - 1) { "" }
}
