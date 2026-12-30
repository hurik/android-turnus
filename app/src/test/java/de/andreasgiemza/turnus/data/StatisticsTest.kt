package de.andreasgiemza.turnus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatisticsTest {
    private val today = day("2026-12-25")

    /** A task that is repeated with the given gaps in days. The last one ends today. */
    private fun taskWithGaps(interval: Int, grace: Int, gaps: List<Int>, id: Int = 1): Task {
        val dates = gaps.asReversed().runningFold(today) { date, gap -> date.minusDays(gap.toLong()) }
        val oldestFirst = dates.asReversed().map { it.toString() }.toTypedArray()
        return task("$interval DAYS", "$grace DAYS", *oldestFirst, id = id)
    }

    @Test
    fun `turns are on time, in the grace period or late`() {
        val score = Score(taskWithGaps(10, 2, listOf(9, 10, 11, 12, 13)).judgedTurns(today))
        assertEquals(2, score.count(Result.ON_TIME))
        assertEquals(2, score.count(Result.IN_GRACE))
        assertEquals(1, score.count(Result.LATE))
        assertEquals(0.8f, score.reliability)
    }

    @Test
    fun `an open overdue task counts as a miss`() {
        val task = task("10 DAYS", "2 DAYS", "2026-12-01")
        assertEquals(0, Statistics(listOf(task), day("2026-12-13")).allTime.total)
        assertEquals(1, Statistics(listOf(task), day("2026-12-14")).allTime.count(Result.LATE))
    }

    @Test
    fun `a deadline that passed before the task was added does not count`() {
        val task = task("10 DAYS", "0 DAYS", "2026-01-01", createdOn = "2026-12-20")
        assertEquals(0, Statistics(listOf(task), today).allTime.total)
        assertEquals(0, Statistics(listOf(task.completed(today)), today).allTime.total)
    }

    @Test
    fun `changing the interval later does not rewrite history`() {
        val late = task("10 DAYS", "0 DAYS", "2026-12-01", "2026-12-21")
        val changed = late.copy(interval = span("30 DAYS"))
        assertEquals(1, Statistics(listOf(changed), today).allTime.count(Result.LATE))
    }

    @Test
    fun `numbers of completions and streaks`() {
        val statistics = Statistics(listOf(taskWithGaps(10, 0, listOf(10, 10, 15, 10, 10, 10, 330).reversed())), today)
        assertEquals(3, statistics.doneThisMonth)
        assertEquals(7, statistics.doneThisYear)
        assertEquals(7, statistics.doneInTotal)
        assertEquals(2, statistics.streak)
        assertEquals(3, statistics.bestStreak)
    }

    @Test
    fun `overdue days are counted from the day after the deadline until the task is done`() {
        val tasks = listOf(
            task("10 DAYS", "2 DAYS", "2026-12-01", "2026-12-15", id = 1), // deadline: December 13
            task("10 DAYS", "0 DAYS", "2026-12-04", id = 2), // deadline: December 14, still open
        )
        val overdue = Statistics(tasks, day("2026-12-16")).overdueByDay
        assertEquals(mapOf(day("2026-12-14") to 1, day("2026-12-15") to 2, day("2026-12-16") to 1), overdue)
    }

    @Test
    fun `getting better and worse is recognised, small changes are not`() {
        fun trend(before: Int, now: Int) =
            Statistics(listOf(taskWithGaps(7, 1, List(40) { before } + List(26) { now })), today).comparison?.trend
        assertEquals(Trend.BETTER, trend(before = 10, now = 7))
        assertEquals(Trend.WORSE, trend(before = 7, now = 10))
        assertEquals(Trend.SAME, trend(before = 7, now = 7))
    }

    @Test
    fun `a new easy task does not make you more reliable`() {
        val gaps = List(60) { if (it % 2 == 0) 7 else 10 } // every second time too late
        val oldTask = taskWithGaps(7, 1, gaps)
        val easyTask = taskWithGaps(1, 1, List(150) { 1 }, id = 2)
        val statistics = Statistics(listOf(oldTask, easyTask), today)
        assertTrue(statistics.recent.reliability > 0.9f)
        assertEquals(Trend.SAME, statistics.comparison?.trend)
    }

    @Test
    fun `no comparison without enough history, and no crash without data`() {
        assertNull(Statistics(listOf(taskWithGaps(7, 1, List(10) { 7 })), today).comparison)
        val empty = Statistics(emptyList(), today)
        assertNull(empty.comparison)
        assertEquals(0f, empty.recent.reliability)
        assertEquals(0, empty.bestStreak)
        assertTrue(empty.scoreByMonth.isEmpty())
        assertTrue(empty.badges.isEmpty())
    }

    @Test
    fun `badges are earned on the day on which the goal was reached`() {
        val firstDay = today.minusWeeks(60)
        val firstTick = firstDay.plusWeeks(1)
        val badges = Statistics(listOf(taskWithGaps(7, 0, List(60) { 7 })), today).badges // never late
        fun earnedOn(kind: BadgeKind, level: Level) = badges.find { it.kind == kind && it.level == level }?.earnedOn
        assertEquals(firstDay.plusWeeks(10), earnedOn(BadgeKind.STREAK, Level.BRONZE))
        assertEquals(firstDay.plusWeeks(50), earnedOn(BadgeKind.STREAK, Level.GOLD))
        assertNull(earnedOn(BadgeKind.STREAK, Level.DIAMOND))
        assertEquals(firstDay.plusWeeks(25), earnedOn(BadgeKind.TOTAL, Level.BRONZE))
        assertNull(earnedOn(BadgeKind.TOTAL, Level.SILVER))
        assertEquals(firstTick.plusDays(6), earnedOn(BadgeKind.CALM, Level.BRONZE))
        assertEquals(firstTick.plusDays(364), earnedOn(BadgeKind.CALM, Level.DIAMOND))
    }

    private fun calmDays(on: String, vararg tasks: Task) =
        Statistics(tasks.toList(), day(on)).badgeValue(BadgeKind.CALM)

    @Test
    fun `days without an overdue task are counted from the first tick on`() {
        assertEquals(0, calmDays(on = "2026-12-10")) // no task at all
        val task = task("10 DAYS", "2 DAYS", "2026-12-01") // deadline: December 13
        assertEquals(0, calmDays(on = "2026-12-10", task))
        assertEquals(0, calmDays(on = "2026-12-20", task))

        val inTime = task.completed(day("2026-12-12"))
        assertEquals(1, calmDays(on = "2026-12-12", inTime))
        assertEquals(7, calmDays(on = "2026-12-18", inTime))

        val tooLate = task.completed(day("2026-12-15"))
        assertEquals(0, calmDays(on = "2026-12-15", tooLate))
        assertEquals(1, calmDays(on = "2026-12-16", tooLate))
    }

    @Test
    fun `old completions that are entered later do not give calm days before the task was added`() {
        val task = task("30 DAYS", "0 DAYS", "2026-10-20", "2026-11-19", "2026-12-18", createdOn = "2026-12-20")
        assertEquals(3, calmDays(on = "2026-12-22", task))
    }

    @Test
    fun `a task that was overdue when it was added has the rest of that day to catch up`() {
        val old = task("10 DAYS", "0 DAYS", "2026-01-01", createdOn = "2026-12-20", id = 1)
        assertEquals(1, calmDays(on = "2026-12-20", old.completed(day("2026-12-20"))))

        // As long as it is open, no other task can start the counting.
        val other = task("10 DAYS", "0 DAYS", "2026-12-11", "2026-12-21", id = 2)
        assertEquals(0, calmDays(on = "2026-12-23", old, other))
        val overdue = Statistics(listOf(old, other), day("2026-12-23")).overdueByDay
        assertEquals(mapOf(day("2026-12-21") to 1, day("2026-12-22") to 1, day("2026-12-23") to 1), overdue)
        assertEquals(2, calmDays(on = "2026-12-25", old.completed(day("2026-12-23")), other))
    }

    @Test
    fun `being late starts the streak and the calm days again, but not the total`() {
        val statistics = Statistics(listOf(taskWithGaps(10, 0, List(12) { 10 } + 15 + 10 + 10)), today)
        assertEquals(2, statistics.badgeValue(BadgeKind.STREAK))
        assertEquals(14, statistics.badgeValue(BadgeKind.TOTAL))
        assertEquals(20, statistics.badgeValue(BadgeKind.CALM))
        // The badge for the first ten deadlines in a row is not lost.
        assertTrue(statistics.badges.any { it.kind == BadgeKind.STREAK && it.level == Level.BRONZE })
    }

    @Test
    fun `only a clear improvement counts for a badge`() {
        fun value(before: Int, now: Int) =
            Statistics(listOf(taskWithGaps(7, 1, List(40) { before } + List(26) { now })), today)
                .badgeValue(BadgeKind.IMPROVEMENT)
        assertTrue(value(before = 10, now = 7) > 50)
        assertEquals(0, value(before = 7, now = 10))
        assertEquals(0, value(before = 7, now = 7))
    }

    @Test
    fun `the problem child is the task that is late most often`() {
        val good = taskWithGaps(7, 1, List(10) { 7 }, id = 1)
        val bad = taskWithGaps(7, 1, List(10) { 7 + it }, id = 2)
        assertEquals(bad, Statistics(listOf(good, bad), today).problemChild?.first)
        assertNull(Statistics(listOf(good), today).problemChild)
    }
}
