package de.andreasgiemza.turnus

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.andreasgiemza.turnus.data.Store
import de.andreasgiemza.turnus.reminder.Reminders
import java.time.LocalDate

/**
 * Receives everything that happens outside of the app: alarms, buttons in notifications, taps on
 * the widget, and the system events that are listed in AndroidManifest.xml. Android starts the app
 * in the background for this if necessary.
 */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getIntExtra(TASK_ID, 0)
        when (intent.action) {
            REMIND, REMIND_WHILE_IDLE -> Reminders.show(context)
            DONE -> Store.complete(taskId)
            SNOOZE_3_DAYS -> snooze(taskId, 3)
            SNOOZE_1_WEEK -> snooze(taskId, 7)
            OPEN_APP -> context.startActivity(launchIntent(context))
        }
        refresh(context)
    }

    /**
     * In the app, every tap adds more days. But a notification disappears with the first tap, so a
     * second one can only be an accident.
     */
    private fun snooze(taskId: Int, days: Int) {
        val today = LocalDate.now()
        if (Store.data.value.tasks.any { it.id == taskId && it.needsReminder(today) }) Store.snooze(taskId, days)
    }

    companion object {
        const val REMIND = "remind"
        const val REMIND_WHILE_IDLE = "remindWhileIdle"
        const val NEW_DAY = "newDay"
        const val DONE = "done"
        const val SNOOZE_3_DAYS = "snooze3Days"
        const val SNOOZE_1_WEEK = "snooze1Week"
        const val OPEN_APP = "openApp"

        private const val TASK_ID = "taskId"

        /** What should happen, and with which task. */
        fun intent(action: String, taskId: Int = 0): Intent = Intent(action).putExtra(TASK_ID, taskId)

        /**
         * A PendingIntent allows Android to do something in our name later, here: to call this
         * receiver. Two of them are only different if their action or their [taskId] is different.
         */
        fun later(context: Context, action: String, taskId: Int = 0): PendingIntent {
            val intent = intent(action, taskId)
                .setClass(context, ActionReceiver::class.java)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND) // do not wait, somebody may be watching
            return PendingIntent.getBroadcast(
                context, taskId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}

/** Opens the app, just like a tap on its icon. */
fun launchIntent(context: Context): Intent =
    context.packageManager.getLaunchIntentForPackage(context.packageName)!!
