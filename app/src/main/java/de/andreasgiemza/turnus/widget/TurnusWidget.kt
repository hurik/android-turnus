package de.andreasgiemza.turnus.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.widget.RemoteViewsCompat
import de.andreasgiemza.turnus.ActionReceiver
import de.andreasgiemza.turnus.R
import de.andreasgiemza.turnus.data.Store
import de.andreasgiemza.turnus.data.Task
import de.andreasgiemza.turnus.data.byDueDate
import de.andreasgiemza.turnus.ui.statusText
import java.time.LocalDate

/**
 * The widget for the home screen. It lists all tasks and can tick them off.
 *
 * A widget is drawn by the home screen and not by our app, so we cannot use Compose here. We can
 * only send a description: a layout from res/layout and a list of changes to it. Android calls that
 * RemoteViews.
 */
class TurnusWidget : AppWidgetProvider() {

    /** Android calls this when a widget is added and after a restart of the phone. */
    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) =
        widgetIds.forEach { manager.updateAppWidget(it, createWidget(context, it)) }

    private fun createWidget(context: Context, widgetId: Int): RemoteViews {
        val today = LocalDate.now()
        val rows = RemoteViewsCompat.RemoteCollectionItems.Builder().setHasStableIds(true)
        for (task in Store.data.value.tasks.byDueDate().take(MAX_ROWS)) {
            rows.addItem(task.id.toLong(), createRow(context, task, today))
        }
        return RemoteViews(context.packageName, R.layout.widget).apply {
            RemoteViewsCompat.setRemoteAdapter(context, this, widgetId, R.id.widget_list, rows.build())
            setEmptyView(R.id.widget_list, R.id.widget_empty)
            setPendingIntentTemplate(R.id.widget_list, tapOnRow(context))
            setOnClickPendingIntent(R.id.widget_empty, ActionReceiver.later(context, ActionReceiver.OPEN_APP))
        }
    }

    /**
     * All rows have to share one intent. It is mutable, so that each row can add its own action and
     * task. That only works for things that are not set here.
     */
    private fun tapOnRow(context: Context): PendingIntent {
        val intent = Intent(context, ActionReceiver::class.java).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        return PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    private fun createRow(context: Context, task: Task, today: LocalDate): RemoteViews {
        val icon = if (task.lastDone == today) R.drawable.ic_check_circle else R.drawable.ic_circle
        return RemoteViews(context.packageName, R.layout.widget_row).apply {
            setTextViewText(R.id.row_name, task.name)
            setTextViewText(R.id.row_status, task.statusText(context.resources, today))
            setInt(R.id.row_color, "setImageLevel", task.status(today).ordinal)
            setImageViewResource(R.id.row_done, icon)
            setContentDescription(R.id.row_done, context.getString(R.string.mark_as_done, task.name))
            setOnClickFillInIntent(R.id.row_done, ActionReceiver.intent(ActionReceiver.DONE, task.id))
            setOnClickFillInIntent(R.id.row, ActionReceiver.intent(ActionReceiver.OPEN_APP))
        }
    }

    companion object {
        /** Android limits how much we may send to the home screen at once. */
        private const val MAX_ROWS = 100

        /** Redraws all widgets. */
        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return // some devices have no widgets
            val ids = manager.getAppWidgetIds(ComponentName(context, TurnusWidget::class.java))
            TurnusWidget().onUpdate(context, manager, ids)
        }
    }
}
