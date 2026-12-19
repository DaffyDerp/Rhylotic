package com.daffyderp.rhylotic

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.daffyderp.rhylotic.core.database.WidgetRow
import com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** The "Notes" home-screen widget: pinned notes, then recent ones; a tap opens one, the pencil starts one. */
class NotesWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val locked = isAppLocked(context)
        for (id in ids) {
            val views = RemoteViews(context.packageName, R.layout.widget_notes).apply {
                setOnClickPendingIntent(R.id.widget_new, CaptureWidget.open(context, CaptureWidget.OPEN_CAPTURE, 11))
                setOnClickPendingIntent(R.id.widget_title, CaptureWidget.open(context, "", 12))
                if (locked) {
                    // With "Lock Rhylotic" on, the home screen shows no titles at all.
                    setViewVisibility(R.id.widget_list, View.GONE)
                    setViewVisibility(R.id.widget_empty, View.VISIBLE)
                    setTextViewText(R.id.widget_empty, context.getString(R.string.widget_notes_locked))
                } else {
                    val service = Intent(context, NotesWidgetService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    service.data = Uri.parse(service.toUri(Intent.URI_INTENT_SCHEME))
                    setRemoteAdapter(R.id.widget_list, service)
                    setEmptyView(R.id.widget_list, R.id.widget_empty)
                    setViewVisibility(R.id.widget_list, View.VISIBLE)
                    setTextViewText(R.id.widget_empty, context.getString(R.string.widget_notes_empty))
                    // Each row fills in its note id; this template opens the app with it.
                    setPendingIntentTemplate(R.id.widget_list, PendingIntent.getActivity(
                        context, 13, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ))
                }
            }
            manager.updateAppWidget(id, views)
            if (!locked) manager.notifyAppWidgetViewDataChanged(id, R.id.widget_list)
        }
    }

    companion object {
        const val EXTRA_OPEN_NOTE = "rhylotic.openNote"
        /** How many notes the list holds: enough to scroll a little, small enough to load at once. */
        const val ROWS = 20

        fun isAppLocked(context: Context): Boolean = runCatching {
            val app = context.applicationContext as RhyloticApplication
            runBlocking { app.data.settings.settings.first().appLock } && app.data.locks.isSetUp
        }.getOrDefault(false)

        /** Redraws every Notes widget (after notes change, or the lock setting does). */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NotesWidget::class.java))
            if (ids.isNotEmpty()) NotesWidget().onUpdate(context, manager, ids)
        }

        fun rowTitle(r: WidgetRow) = (if (r.pinned) "📌 " else "") + r.title.ifBlank { "Untitled" }
    }
}

class NotesWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val context: Context) : RemoteViewsFactory {
        private var rows: List<WidgetRow> = emptyList()
        override fun onCreate() {}
        override fun onDataSetChanged() {
            rows = if (NotesWidget.isAppLocked(context)) emptyList()
            else runCatching { runBlocking { (context.applicationContext as RhyloticApplication).data.notes.widgetRows(NotesWidget.ROWS) } }.getOrDefault(emptyList())
        }
        override fun onDestroy() { rows = emptyList() }
        override fun getCount() = rows.size
        override fun getViewAt(position: Int): RemoteViews {
            val r = rows.getOrNull(position) ?: return getLoadingView()
            return RemoteViews(context.packageName, R.layout.widget_note_item).apply {
                setTextViewText(R.id.widget_item_title, NotesWidget.rowTitle(r))
                setTextViewText(R.id.widget_item_preview, r.preview.ifBlank { " " })
                setOnClickFillInIntent(R.id.widget_item, Intent().putExtra(NotesWidget.EXTRA_OPEN_NOTE, r.id))
            }
        }
        override fun getLoadingView(): RemoteViews = RemoteViews(context.packageName, R.layout.widget_note_item)
        override fun getViewTypeCount() = 1
        override fun getItemId(position: Int) = rows.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()
        override fun hasStableIds() = true
    }
}
