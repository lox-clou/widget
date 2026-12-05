package com.scheduleapp.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, id)
        }
        scheduleNextRefresh(context)
    }

    override fun onEnabled(context: Context) {
        scheduleNextRefresh(context)
    }

    override fun onDisabled(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(refreshPendingIntent(context))
    }

    companion object {
        private const val ACTION_REFRESH = "com.scheduleapp.widget.ACTION_REFRESH"

        fun updateAllWidgets(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ScheduleWidgetProvider::class.java))
            for (id in ids) {
                updateAppWidget(context, mgr, id)
            }
        }

        fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_schedule)

            val today = ScheduleRepository.todayIsoDay()
            views.setTextViewText(R.id.widgetDayTitle, ScheduleRepository.dayName(today).uppercase(Locale.getDefault()))

            val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
            views.setTextViewText(R.id.widgetCurrentTime, timeFormat.format(Calendar.getInstance().time))

            val lessonsToday = ScheduleRepository.forDay(context, today)
            val endOfDay = lessonsToday.maxByOrNull { it.endMinutes() }?.endTime ?: "—"
            views.setTextViewText(R.id.widgetEndOfDay, endOfDay)

            // Подключаем адаптер списка через RemoteViewsService
            val serviceIntent = Intent(context, ScheduleRemoteViewsService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = android.net.Uri.parse("scheduleapp://widget/$appWidgetId")
            }
            views.setRemoteAdapter(R.id.widgetListView, serviceIntent)
            views.setEmptyView(R.id.widgetListView, R.id.widgetEmptyView)

            // Открыть приложение по тапу на заголовок
            val openAppIntent = Intent(context, MainActivity::class.java)
            val openAppPending = PendingIntent.getActivity(
                context, 0, openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widgetDayTitle, openAppPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
            appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.widgetListView)
        }

        private fun refreshPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, WidgetUpdateReceiver::class.java).apply {
                action = ACTION_REFRESH
            }
            return PendingIntent.getBroadcast(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        /** Планирует обновление виджета каждую минуту, чтобы текущее время и подсветка урока были актуальны */
        fun scheduleNextRefresh(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pendingIntent = refreshPendingIntent(context)
            val triggerAt = SystemClock.elapsedRealtime() + 60_000L
            try {
                alarmManager.setRepeating(
                    AlarmManager.ELAPSED_REALTIME,
                    triggerAt,
                    60_000L,
                    pendingIntent
                )
            } catch (e: SecurityException) {
                // на некоторых устройствах точные повторяющиеся будильники могут быть ограничены - игнорируем
            }
        }
    }
}
