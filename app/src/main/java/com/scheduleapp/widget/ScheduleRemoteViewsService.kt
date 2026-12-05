package com.scheduleapp.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import java.util.Calendar

class ScheduleRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return ScheduleRemoteViewsFactory(applicationContext)
    }
}

class ScheduleRemoteViewsFactory(private val context: android.content.Context) :
    RemoteViewsService.RemoteViewsFactory {

    private var lessons: List<Lesson> = emptyList()

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val today = ScheduleRepository.todayIsoDay()
        lessons = ScheduleRepository.forDay(context, today)
    }

    override fun onDestroy() {}

    override fun getCount(): Int = lessons.size

    override fun getViewAt(position: Int): RemoteViews {
        val lesson = lessons[position]
        val views = RemoteViews(context.packageName, R.layout.widget_schedule_item)
        views.setTextViewText(R.id.itemNumber, (position + 1).toString())
        views.setTextViewText(R.id.itemName, lesson.name)
        views.setTextViewText(R.id.itemTime, "${lesson.startTime} - ${lesson.endTime}")

        val nowMinutes = run {
            val cal = Calendar.getInstance()
            cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        }
        val isCurrent = nowMinutes in lesson.startMinutes() until lesson.endMinutes()
        if (isCurrent) {
            views.setInt(R.id.itemRow, "setBackgroundColor", Color.parseColor("#1F6B3A"))
            views.setTextColor(R.id.itemName, Color.WHITE)
            views.setTextColor(R.id.itemTime, Color.parseColor("#B9F6CA"))
        } else {
            views.setInt(R.id.itemRow, "setBackgroundColor", Color.TRANSPARENT)
            views.setTextColor(R.id.itemName, Color.WHITE)
            views.setTextColor(R.id.itemTime, Color.parseColor("#AAAAAA"))
        }
        return views
    }

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = true
}
