package de.andreasgiemza.turnus.data

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * All statistics are based on one idea: every due date is a small test. Was the task done on time,
 * in the grace period, or too late?
 */

enum class Result { ON_TIME, IN_GRACE, LATE }

/** One turn of a task: it started with the previous completion [start] and ended on [end]. */
data class Turn(val start: LocalDate, val end: LocalDate, val interval: Span, val grace: Span) {
    val dueOn = start + interval
    val deadline = dueOn + grace
    val result = when {
        end <= dueOn -> Result.ON_TIME
        end <= deadline -> Result.IN_GRACE
        else -> Result.LATE
    }

    /** The day on which the result was certain. A missed deadline is a miss from that day on. */
    val decidedOn = minOf(end, deadline)
    val days = start.daysUntil(end)
}

/** All finished turns, oldest first. Each one is judged by the rule that was valid at the time. */
fun Task.finishedTurns() =
    completions.zipWithNext { previous, done -> Turn(previous.date, done.date, done.interval, done.grace) }

/** The average length of the finished turns, or null if there are none yet. */
fun Task.averageDays(): Int? = finishedTurns().ifEmpty { null }?.map { it.days }?.average()?.roundToInt()

/** The turn that is still running. */
fun Task.currentTurn(today: LocalDate) = Turn(lastDone, today, interval, grace)

/** All turns that count for the statistics, oldest first. */
fun Task.judgedTurns(today: LocalDate): List<Turn> {
    val current = currentTurn(today)
    // An overdue task counts as a miss right away. Otherwise the best numbers would go to those who
    // never tick anything off.
    val turns = if (current.result == Result.LATE) finishedTurns() + current else finishedTurns()
    // Do not blame anyone for a deadline that had passed before the task was added to Turnus.
    return turns.filterNot { wasAddedTooLateFor(it) }
}

/** True if the deadline of the [turn] had already passed when the task was added to Turnus. */
private fun Task.wasAddedTooLateFor(turn: Turn) = turn.deadline < createdOn && turn.end >= createdOn

/** The days between [start] and [today] on which this task was overdue. */
private fun Task.overdueDays(start: LocalDate, today: LocalDate): List<LocalDate> =
    (finishedTurns() + currentTurn(today)).filter { it.result == Result.LATE }.flatMap { turn ->
        // Somebody who adds a task that is already overdue has the rest of that day to catch up.
        val lastGoodDay = if (wasAddedTooLateFor(turn)) createdOn else turn.deadline
        val first = maxOf(lastGoodDay.plusDays(1), start)
        (0..first.daysUntil(minOf(turn.end, today))).map { first.plusDays(it.toLong()) }
    }

/** Counts the results of several turns. */
class Score(turns: List<Turn>) {
    private val counts = turns.groupingBy { it.result }.eachCount()
    val total = turns.size
    val inTime = total - count(Result.LATE)

    /** Share of turns that were not late, from 0 to 1. */
    val reliability = if (total == 0) 0f else inTime.toFloat() / total

    fun count(result: Result) = counts[result] ?: 0
    fun share(result: Result) = if (total == 0) 0f else count(result).toFloat() / total
}

/** The answer to the question: am I more reliable than before? */
enum class Trend { BETTER, SAME, WORSE }

/** How the reliability has changed. [points] are percentage points, for example +12. */
data class Comparison(val trend: Trend, val points: Int)

/** Everything the statistics screen shows. */
class Statistics(private val tasks: List<Task>, private val today: LocalDate) {
    private val turnsByTask = tasks.associateWith { it.judgedTurns(today) }
    private val turns = turnsByTask.values.flatten().sortedBy { it.decidedOn }
    private val completionDates = tasks.flatMap { task -> task.finishedTurns().map { it.end } }

    val recent = Score(turns.filter { it.decidedOn > today.minusDays(HALF_YEAR) })
    val allTime = Score(turns)

    val doneThisMonth = completionDates.count { YearMonth.from(it) == YearMonth.from(today) }
    val doneThisYear = completionDates.count { it.year == today.year }
    val doneInTotal = completionDates.size

    /** How many deadlines in a row were met: after each turn, now and at best. */
    private val streaks = turns.runningFold(0) { run, turn -> if (turn.result == Result.LATE) 0 else run + 1 }.drop(1)
    val streak = streaks.lastOrNull() ?: 0
    val bestStreak = streaks.maxOrNull() ?: 0

    /** All tasks that can be judged, the most reliable one first. */
    val ranking: List<Pair<Task, Score>> = turnsByTask
        .map { (task, turns) -> task to Score(turns) }
        .filter { (_, score) -> score.total > 0 }
        .sortedByDescending { (_, score) -> score.reliability }

    /** The task that needs the most attention, or null if everything went well lately. */
    val problemChild: Pair<Task, Score>? = tasks
        .map { task -> task to Score(turnsByTask.getValue(task).filter { it.decidedOn > today.minusDays(HALF_YEAR) }) }
        .filter { (_, score) -> score.total >= 3 && score.count(Result.LATE) > 0 }
        .minByOrNull { (_, score) -> score.reliability }

    /** The last twelve months, the current one is the last. */
    val months = (11L downTo 0L).map { YearMonth.from(today).minusMonths(it) }

    /**
     * The score at the end of each of the [months], always over the half year before. A single month
     * has too few completions, the curve would jump up and down by chance.
     */
    val scoreByMonth = months.map { month ->
        val end = minOf(month.atEndOfMonth(), today)
        month to Score(turns.filter { it.decidedOn > end.minusDays(HALF_YEAR) && it.decidedOn <= end })
    }.filter { (_, score) -> score.total > 0 }

    private val twoYearsAgo = today.minusYears(2)

    /** How many tasks were overdue on each day of the last two years. Days without any are missing. */
    val overdueByDay: Map<LocalDate, Int> =
        tasks.flatMap { it.overdueDays(twoYearsAgo, today) }.groupingBy { it }.eachCount()

    /** Turnus knows nothing about the days before the first task was added. */
    val firstDay: LocalDate = tasks.minOfOrNull { it.createdOn } ?: today

    val comparison: Comparison? = compareWithThePast()
    private val improvement = if (comparison?.trend == Trend.BETTER) comparison.points else 0

    /** For each kind of badge: how the value that has to reach the goals has developed over time. */
    private val badgeValues: Map<BadgeKind, List<Pair<LocalDate, Int>>> = mapOf(
        BadgeKind.STREAK to turns.map { it.decidedOn }.zip(streaks),
        BadgeKind.TOTAL to turns.filter { it.result != Result.LATE }.mapIndexed { i, turn -> turn.decidedOn to i + 1 },
        BadgeKind.CALM to countCalmDays(),
        BadgeKind.IMPROVEMENT to listOf(today to improvement),
    )

    /** How far the user has come on the way to the next badge. */
    fun badgeValue(kind: BadgeKind) = badgeValues.getValue(kind).lastOrNull()?.second ?: 0

    /** All badges that can be awarded, each with the first day on which its goal was reached. */
    val badges: List<Badge> = BadgeKind.entries.flatMap { kind ->
        Level.entries.mapNotNull { level ->
            val reached = badgeValues.getValue(kind).find { (_, value) -> value >= kind.goals[level.ordinal] }
            reached?.let { (day, _) -> Badge(kind, level, day) }
        }
    }

    /** Each day of the last two years, and for how many days in a row no task was overdue. */
    private fun countCalmDays(): List<Pair<LocalDate, Int>> {
        // Before the first tick there was nothing to do, so it is no achievement that nothing was overdue.
        val firstTick = completionDates.minOrNull() ?: return emptyList()
        return generateSequence(maxOf(firstTick, firstDay, twoYearsAgo)) { it.plusDays(1) }
            .takeWhile { it <= today }
            .runningFold(today to 0) { (_, days), day -> day to if (day in overdueByDay) 0 else days + 1 }
            .drop(1) // the start value
            .toList()
    }

    /**
     * Has the user become more reliable? Compares the last half year with everything before it.
     *
     * Simply comparing both percentages would be misleading: adding one easy daily task is enough to
     * raise the overall percentage, although nobody has improved. So each task is only compared with
     * itself, and the average of these changes counts. Tasks with more turns have more weight.
     *
     * Small differences are often just luck. That is why we also calculate how much the result would
     * typically vary by chance, and only report a change that is clearly larger than that.
     */
    private fun compareWithThePast(): Comparison? {
        val history = turns.firstOrNull()?.decidedOn?.daysUntil(today) ?: return null
        if (history < MIN_HISTORY) return null
        // While there is less than a year of history, compare its second half with the first one.
        val split = today.minusDays(minOf(HALF_YEAR, history / 2L))

        var change = 0.0
        var chance = 0.0
        var totalWeight = 0.0
        for (turnsOfTask in turnsByTask.values) {
            val (before, now) = turnsOfTask.partition { it.decidedOn <= split }.let { (a, b) -> Score(a) to Score(b) }
            if (before.total == 0 || now.total == 0) continue
            val weight = before.total * now.total / (before.total + now.total).toDouble()
            // The +1 and +2 keep the estimate sensible if there are only very few turns.
            val average = (before.inTime + now.inTime + 1) / (before.total + now.total + 2.0)
            change += weight * (now.reliability - before.reliability)
            chance += weight * average * (1 - average)
            totalWeight += weight
        }
        if (totalWeight == 0.0) return null

        val points = 100 * change / totalWeight
        val typicalLuck = 100 * sqrt(chance) / totalWeight
        val trend = when {
            abs(points) < 1.5 * typicalLuck -> Trend.SAME
            points > 0 -> Trend.BETTER
            else -> Trend.WORSE
        }
        return Comparison(trend, points.roundToInt())
    }

    companion object {
        const val HALF_YEAR = 182L
        /** Days of history that are needed before a comparison makes sense. */
        const val MIN_HISTORY = 90
    }
}
