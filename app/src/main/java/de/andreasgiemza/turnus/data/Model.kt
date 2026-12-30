// All dates and times in this file are saved as text, see Serializers.kt.
@file:UseSerializers(DateSerializer::class, DateTimeSerializer::class, TimeSerializer::class)

package de.andreasgiemza.turnus.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/*
 * The data model: what a task is and when it is due.
 *
 * New to Kotlin? This is what you need to know to read the code:
 * - "val" is a value that never changes, "var" can be changed. All data in this file is "val", so
 *   nothing changes by surprise.
 * - A "data class" just holds values. task.copy(name = "New") returns a copy with another name.
 * - A "?" after a type means that the value may be missing (null). "a ?: b" means: a, or b if a is
 *   missing. "a?.b" only continues with b if a is not missing.
 * - { ... } after a function name is code that we hand over to that function. "it" is the value the
 *   code gets, so tasks.filter { it.id == 5 } keeps all tasks with the id 5.
 * - A short function can be written as "fun name() = result".
 * - "fun Task.name()" adds a function to the class Task from the outside.
 * - "init" runs whenever an object is created, also while a file is being read. "require" throws an
 *   exception if its condition is false. That is how broken files are rejected: a task with
 *   impossible values cannot exist.
 * - @Serializable lets the library kotlinx.serialization turn the object into JSON text and back.
 */

/** The units the user can choose from. */
enum class SpanUnit(val chronoUnit: ChronoUnit) {
    DAYS(ChronoUnit.DAYS),
    WEEKS(ChronoUnit.WEEKS),
    MONTHS(ChronoUnit.MONTHS),
    YEARS(ChronoUnit.YEARS),
}

/** A length of time, for example "2 weeks". */
@Serializable(SpanSerializer::class)
data class Span(val amount: Int, val unit: SpanUnit) {
    init {
        require(amount in 0..MAX_AMOUNT)
    }

    override fun toString() = "$amount $unit"

    companion object {
        const val MAX_AMOUNT = 999
        val NONE = Span(0, SpanUnit.DAYS)

        /** The opposite of toString(). */
        fun parse(text: String): Span {
            val (amount, unit) = text.split(" ")
            return Span(amount.toInt(), SpanUnit.valueOf(unit))
        }
    }
}

/** Lets us write "date + span". The calendar is respected: January 31 + 1 month = February 28. */
operator fun LocalDate.plus(span: Span): LocalDate = plus(span.amount.toLong(), span.unit.chronoUnit)

/** The number of days between two dates. Negative if [other] is the earlier one. */
fun LocalDate.daysUntil(other: LocalDate): Int = ChronoUnit.DAYS.between(this, other).toInt()

/**
 * One entry in the history of a task.
 *
 * It remembers the interval and grace period of that time. If the task is changed later, old
 * entries are still judged by the rule that was valid back then.
 */
@Serializable
data class Completion(val date: LocalDate, val interval: Span, val grace: Span) {
    init {
        require(date in SANE_DATES)
        require(interval.amount > 0)
    }
}

/** The traffic light: green, orange and red. */
enum class Status { WAITING, DUE, OVERDUE }

/** Something the user wants to do regularly. */
@Serializable
data class Task(
    val id: Int,
    val name: String,
    val interval: Span,
    /** Extra time after the due date. [Span.NONE] if there is no grace period. */
    val grace: Span,
    val createdOn: LocalDate,
    /** Sorted by date, never empty. The first entry is only the starting point for counting. */
    val completions: List<Completion>,
    /** No reminders before this day. */
    val snoozedUntil: LocalDate? = null,
) {
    init {
        require(name.isNotBlank() && name.length <= MAX_NAME_LENGTH)
        require(interval.amount > 0)
        require(completions.isNotEmpty())
        require(completions.zipWithNext().all { (first, second) -> first.date < second.date })
        require(createdOn in SANE_DATES)
        require(snoozedUntil == null || snoozedUntil in SANE_DATES)
    }

    // "get()" means that the value is calculated each time instead of being stored.
    val lastDone get() = completions.last().date
    val dueOn get() = lastDone + interval

    /** The last day on which the task can be done without being late. */
    val deadline get() = dueOn + grace

    fun status(today: LocalDate) = when {
        today < dueOn -> Status.WAITING
        today <= deadline -> Status.DUE
        else -> Status.OVERDUE
    }

    /** Snoozing only makes sense when reminders have started: on the last day of the grace period. */
    fun canBeSnoozed(today: LocalDate) = today >= deadline

    fun needsReminder(today: LocalDate) =
        today >= deadline && (snoozedUntil == null || today >= snoozedUntil)

    // The following functions do not change this task, they return a changed copy.

    fun completed(date: LocalDate) = withHistory(completions + Completion(date, interval, grace))

    fun withoutCompletion(date: LocalDate) =
        if (completions.size == 1) this else withHistory(completions.filter { it.date != date })

    fun withCompletionMoved(from: LocalDate, to: LocalDate) =
        withHistory(completions.map { if (it.date == from) it.copy(date = to) else it })

    /** The due date stays the same. Snoozing twice adds up. */
    fun snoozed(today: LocalDate, days: Int) =
        copy(snoozedUntil = maxOf(today, snoozedUntil ?: today).plusDays(days.toLong()).coerceIn(SANE_DATES))

    /** Sorts the history and keeps only one entry per day. Doing the task ends the snoozing. */
    private fun withHistory(entries: List<Completion>): Task {
        val history = entries.sortedBy { it.date }.distinctBy { it.date }
        return copy(
            completions = history,
            snoozedUntil = if (history.last().date == lastDone) snoozedUntil else null,
        )
    }

    companion object {
        const val MAX_NAME_LENGTH = 100
    }
}

/** The order of the list and the widget: what is due next comes first. */
fun List<Task>.byDueDate() = sortedWith(compareBy({ it.dueOn }, { it.name }))

/** Everything that gets a line in the log. */
enum class Action {
    CREATED, EDITED, DELETED, DONE, HISTORY_CHANGED, HISTORY_REMOVED, SNOOZED,
    UNDONE, IMPORTED, EXPORTED, REMINDER_TIME_CHANGED,
}

/**
 * One line in the log. It stores facts instead of finished sentences, so the log always speaks the
 * language of the phone. The task is stored by name, because it may be renamed or deleted later.
 */
@Serializable
data class LogEntry(
    val time: LocalDateTime,
    val action: Action,
    val taskName: String? = null,
    val date: LocalDate? = null,
)

/** The levels of a badge. Each one is harder to reach than the one before. */
enum class Level { BRONZE, SILVER, GOLD, DIAMOND }

/**
 * What badges are awarded for, with one goal for each [Level]. Only deadlines count, not every tick.
 * Otherwise many small tasks would be the easiest way to a badge.
 */
enum class BadgeKind(val goals: List<Int>) {
    /** Deadlines met in a row. */
    STREAK(listOf(10, 25, 50, 100)),

    /** Deadlines met in total. */
    TOTAL(listOf(25, 100, 250, 500)),

    /** Days in a row without an overdue task, counted from the first tick on. */
    CALM(listOf(7, 30, 90, 365)),

    /** Percentage points more reliable than before, see Statistics.kt. */
    IMPROVEMENT(listOf(5, 10, 20, 30)),
}

/** A badge the user has earned. It is saved, so it stays even if a task is deleted later. */
@Serializable
data class Badge(val kind: BadgeKind, val level: Level, val earnedOn: LocalDate) {
    init {
        require(earnedOn in SANE_DATES)
    }
}

/** Everything Turnus knows. This is also the content of the data file and of every export. */
@Serializable
data class AppData(
    val version: Int,
    val reminderTime: LocalTime,
    val tasks: List<Task>,
    val log: List<LogEntry>,
    /** An empty list is not written to the file. So reading a file without it needs this default value. */
    val badges: List<Badge> = emptyList(),
) {
    init {
        require(version == CURRENT_VERSION)
        require(tasks.distinctBy { it.id }.size == tasks.size)
        require(badges.distinctBy { it.kind to it.level }.size == badges.size)
    }

    companion object {
        /**
         * Raise this number if the file format changes, and convert older files in Store.read().
         * That is not necessary for new values that have a default.
         */
        const val CURRENT_VERSION = 1
        val EMPTY = AppData(CURRENT_VERSION, LocalTime.of(18, 0), tasks = emptyList(), log = emptyList())
    }
}

/** Other dates, for example in the year 999999999, would break our calculations. */
private val SANE_DATES = LocalDate.of(1970, 1, 1)..LocalDate.of(2200, 12, 31)
