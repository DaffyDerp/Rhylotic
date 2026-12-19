package com.daffyderp.rhylotic

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler

/** Home-screen quick capture: Note, Voice and Photo each open the capture screen ready to go. */
class CaptureWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_capture).apply {
            setOnClickPendingIntent(R.id.widget_note, open(context, OPEN_CAPTURE, 1))
            setOnClickPendingIntent(R.id.widget_voice, open(context, OPEN_CAPTURE_VOICE, 2))
            setOnClickPendingIntent(R.id.widget_photo, open(context, OPEN_CAPTURE_PHOTO, 3))
        }
        manager.updateAppWidget(ids, views)
    }

    companion object {
        const val OPEN_CAPTURE = "capture"
        const val OPEN_CAPTURE_VOICE = "capture-voice"
        const val OPEN_CAPTURE_PHOTO = "capture-photo"

        fun open(context: Context, what: String, code: Int): PendingIntent = PendingIntent.getActivity(
            context, code,
            Intent(context, MainActivity::class.java).putExtra(ReminderScheduler.EXTRA_OPEN, what).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
