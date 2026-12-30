package de.andreasgiemza.turnus.reminder

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.content.edit
import de.andreasgiemza.turnus.ActionReceiver
import de.andreasgiemza.turnus.R
import de.andreasgiemza.turnus.data.Store
import de.andreasgiemza.turnus.data.Task
import de.andreasgiemza.turnus.launchIntent
import de.andreasgiemza.turnus.ui.statusText
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Reasons why reminders might not reach the user. */
enum class ReminderProblem { NOTIFICATIONS_OFF, BACKGROUND_RESTRICTED, MAY_BE_PAUSED }

/**
 * Daily reminders for tasks that need them.
 *
 * An app cannot just keep running until the next reminder. Instead we set an alarm. When it goes
 * off, Android starts the app if necessary and calls [ActionReceiver].
 */
object Reminders {
    private const val CHANNEL = "reminders"
    private const val LAST_REMINDER = "lastReminder"
    private const val PAUSE_HINT_HIDDEN = "pauseHintHidden"
    private const val TEN_MINUTES = 10 * 60 * 1000L

    /** Sets the next alarms and removes outdated notifications. Can be called at any time. */
    fun update(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val notifications = context.getSystemService(NotificationManager::class.java)
        val today = LocalDate.now()

        // Every notification belongs to a channel, which the user can configure in the settings.
        val name = context.getString(R.string.reminders)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_DEFAULT)
        )

        // If a reminder was missed, for example because the phone was switched off, this time is in
        // the past. The alarms then go off right away.
        val next = if (isReminderMissing(context)) todaysReminder() else todaysReminder().plusDays(1)

        // Exact alarms need a special permission, so we set two others. The first one is at most
        // ten minutes late, but has to wait while the phone is in deep sleep. The second one works
        // even then, but may be up to an hour late. The first to arrive shows the notifications.
        alarms.setWindow(
            AlarmManager.RTC_WAKEUP, next.toMillis(), TEN_MINUTES,
            ActionReceiver.later(context, ActionReceiver.REMIND),
        )
        alarms.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, next.toMillis(),
            ActionReceiver.later(context, ActionReceiver.REMIND_WHILE_IDLE),
        )
        // The texts in the widget change every day. This alarm does not wake the phone up, it waits
        // until somebody uses it.
        alarms.set(
            AlarmManager.RTC, today.plusDays(1).atStartOfDay().toMillis(),
            ActionReceiver.later(context, ActionReceiver.NEW_DAY),
        )

        val needed = Store.data.value.tasks.filter { it.needsReminder(today) }.map { it.id }
        notifications.activeNotifications.filter { it.id !in needed }.forEach { notifications.cancel(it.id) }
    }

    /** Shows one notification for each task that needs a reminder today. */
    fun show(context: Context) {
        if (!isReminderMissing(context)) return // the other alarm was faster
        preferences(context).edit { putLong(LAST_REMINDER, System.currentTimeMillis()) }

        val notifications = context.getSystemService(NotificationManager::class.java)
        val openApp = PendingIntent.getActivity(context, 0, launchIntent(context), PendingIntent.FLAG_IMMUTABLE)
        val today = LocalDate.now()
        for (task in Store.data.value.tasks.filter { it.needsReminder(today) }) {
            val notification = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentTitle(task.name)
                .setContentText(task.statusText(context.resources, today))
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .addAction(button(context, task, R.string.done, ActionReceiver.DONE))
                .addAction(button(context, task, R.string.snooze_3_days, ActionReceiver.SNOOZE_3_DAYS))
                .addAction(button(context, task, R.string.snooze_1_week, ActionReceiver.SNOOZE_1_WEEK))
                .build()
            notifications.notify(task.id, notification)
        }
    }

    private fun button(context: Context, task: Task, text: Int, action: String): Notification.Action {
        val whenTapped = ActionReceiver.later(context, action, task.id)
        return Notification.Action.Builder(null, context.getString(text), whenTapped).build()
    }

    /** Checks whether Android would keep our reminders from the user. */
    fun findProblem(context: Context): ReminderProblem? {
        val notifications = context.getSystemService(NotificationManager::class.java)
        val channel = notifications.getNotificationChannel(CHANNEL)
        val activities = context.getSystemService(ActivityManager::class.java)
        return when {
            !notifications.areNotificationsEnabled() || channel?.importance == NotificationManager.IMPORTANCE_NONE ->
                ReminderProblem.NOTIFICATIONS_OFF
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && activities.isBackgroundRestricted ->
                ReminderProblem.BACKGROUND_RESTRICTED
            // Android 11 and newer put apps to sleep that have not been used for some months.
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !context.packageManager.isAutoRevokeWhitelisted &&
                !preferences(context).getBoolean(PAUSE_HINT_HIDDEN, false) -> ReminderProblem.MAY_BE_PAUSED
            else -> null
        }
    }

    fun hidePauseHint(context: Context) = preferences(context).edit { putBoolean(PAUSE_HINT_HIDDEN, true) }

    private fun todaysReminder(): LocalDateTime = LocalDate.now().atTime(Store.data.value.reminderTime)

    /** True until today's reminder has been shown. */
    private fun isReminderMissing(context: Context): Boolean {
        val lastReminder = preferences(context).getLong(LAST_REMINDER, 0)
        // A time in the future means that the clock was wrong and has been corrected. Ignore it.
        return lastReminder < todaysReminder().toMillis() || lastReminder > System.currentTimeMillis()
    }

    // A few things belong to this phone and not to the data of the user. They are kept in the small
    // key-value storage of Android and are not part of an export.
    private fun preferences(context: Context) =
        context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    private fun LocalDateTime.toMillis() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}
