package de.andreasgiemza.turnus.ui

import android.content.Context
import android.content.res.Resources
import android.text.format.DateFormat
import de.andreasgiemza.turnus.R
import de.andreasgiemza.turnus.data.Action
import de.andreasgiemza.turnus.data.LogEntry
import de.andreasgiemza.turnus.data.Span
import de.andreasgiemza.turnus.data.SpanUnit
import de.andreasgiemza.turnus.data.Task
import de.andreasgiemza.turnus.data.daysUntil
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/*
 * Turns our data into text in the language of the phone. The app, the notifications and the widget
 * all use these functions. The texts themselves are in res/values/strings.xml, "Resources" gives
 * access to them. "R.string.save" is the number under which Android knows the text named "save".
 */

/** For example "Dec 25, 2026". */
fun LocalDate.text(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** For example "18:00" or "6:00 PM", as the user has set it in Android. */
fun LocalTime.text(context: Context): String =
    format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"))

/** 0.9 becomes "90 %". */
fun Float.percentText(): String = NumberFormat.getPercentInstance().format(this)

/** For example "every 2 weeks". */
fun Span.everyText(res: Resources): String {
    val id = when (unit) {
        SpanUnit.DAYS -> R.plurals.every_days
        SpanUnit.WEEKS -> R.plurals.every_weeks
        SpanUnit.MONTHS -> R.plurals.every_months
        SpanUnit.YEARS -> R.plurals.every_years
    }
    return res.getQuantityString(id, amount, amount)
}

/** For example "Due in 12 days". */
fun Task.statusText(res: Resources, today: LocalDate): String {
    val untilDue = today.daysUntil(dueOn)
    val untilDeadline = today.daysUntil(deadline)
    return when {
        untilDue > 1 -> res.getQuantityString(R.plurals.due_in, untilDue, untilDue)
        untilDue == 1 -> res.getString(R.string.due_tomorrow)
        untilDue == 0 -> res.getString(R.string.due_today)
        untilDeadline > 0 -> res.getQuantityString(R.plurals.grace_left, untilDeadline, untilDeadline)
        untilDeadline == 0 -> res.getString(R.string.grace_last_day)
        else -> res.getQuantityString(R.plurals.overdue, -untilDeadline, -untilDeadline)
    }
}

/** For example "Done: Change toothbrush". */
fun LogEntry.text(res: Resources): String {
    val id = when (action) {
        Action.CREATED -> R.string.log_created
        Action.EDITED -> R.string.log_edited
        Action.DELETED -> R.string.log_deleted
        Action.DONE -> if (date == time.toLocalDate()) R.string.log_done else R.string.log_done_on
        Action.HISTORY_CHANGED -> R.string.log_history_changed
        Action.HISTORY_REMOVED -> R.string.log_history_removed
        Action.SNOOZED -> R.string.log_snoozed
        Action.UNDONE -> if (taskName == null) R.string.log_import_undone else R.string.log_undone
        Action.IMPORTED -> R.string.log_imported
        Action.EXPORTED -> R.string.log_exported
        Action.REMINDER_TIME_CHANGED -> R.string.log_reminder_time
    }
    return res.getString(id, taskName, date?.text())
}
