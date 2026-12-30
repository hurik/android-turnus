package de.andreasgiemza.turnus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTest {
    @Test
    fun `calendar months and leap years are respected`() {
        assertEquals(day("2027-02-28"), day("2027-01-31") + span("1 MONTHS"))
        assertEquals(day("2028-02-29"), day("2028-01-31") + span("1 MONTHS"))
        assertEquals(day("2029-02-28"), day("2028-02-29") + span("1 YEARS"))
        assertEquals(day("2027-01-08"), day("2026-12-25") + span("2 WEEKS"))
    }

    @Test
    fun `status changes on the right days`() {
        val task = task("10 DAYS", "3 DAYS", "2026-12-01")
        assertEquals(day("2026-12-11"), task.dueOn)
        assertEquals(Status.WAITING, task.status(day("2026-12-10")))
        assertEquals(Status.DUE, task.status(day("2026-12-11")))
        assertEquals(Status.DUE, task.status(day("2026-12-14")))
        assertEquals(Status.OVERDUE, task.status(day("2026-12-15")))
    }

    @Test
    fun `without a grace period a task is due for one day`() {
        val task = task("10 DAYS", "0 DAYS", "2026-12-01")
        assertEquals(Status.WAITING, task.status(day("2026-12-10")))
        assertEquals(Status.DUE, task.status(day("2026-12-11")))
        assertEquals(Status.OVERDUE, task.status(day("2026-12-12")))
        assertTrue(task.needsReminder(day("2026-12-11")))
    }

    @Test
    fun `reminders start on the last day of the grace period and pause while snoozed`() {
        val task = task("10 DAYS", "3 DAYS", "2026-12-01")
        assertFalse(task.needsReminder(day("2026-12-13")))
        assertTrue(task.needsReminder(day("2026-12-14")))

        val snoozed = task.snoozed(today = day("2026-12-14"), days = 3)
        assertEquals(task.dueOn, snoozed.dueOn)
        assertFalse(snoozed.needsReminder(day("2026-12-16")))
        assertTrue(snoozed.needsReminder(day("2026-12-17")))

        // Snoozing again adds up, but never counts from a day in the past.
        assertEquals(day("2026-12-24"), snoozed.snoozed(day("2026-12-14"), 7).snoozedUntil)
        assertEquals(day("2027-01-08"), snoozed.snoozed(day("2027-01-01"), 7).snoozedUntil)
    }

    @Test
    fun `doing a task ends snoozing, correcting an old entry does not`() {
        val task = task("10 DAYS", "0 DAYS", "2026-11-01", "2026-12-01").snoozed(day("2026-12-11"), 7)
        assertNull(task.completed(day("2026-12-12")).snoozedUntil)
        assertEquals(task.snoozedUntil, task.withCompletionMoved(day("2026-11-01"), day("2026-11-02")).snoozedUntil)
    }

    @Test
    fun `history stays sorted and has one entry per day`() {
        val task = task("10 DAYS", "0 DAYS", "2026-12-01")
            .completed(day("2026-12-20"))
            .completed(day("2026-12-10"))
            .completed(day("2026-12-10"))
        assertEquals(listOf("2026-12-01", "2026-12-10", "2026-12-20").map(::day), task.completions.map { it.date })
        assertEquals(day("2026-12-10"), task.withoutCompletion(day("2026-12-20")).lastDone)
    }

    @Test
    fun `the last remaining entry cannot be removed`() {
        val task = task("10 DAYS", "0 DAYS", "2026-12-01")
        assertEquals(task, task.withoutCompletion(day("2026-12-01")))
    }

    @Test
    fun `impossible values are rejected`() {
        assertThrows(IllegalArgumentException::class.java) { span("-1 DAYS") }
        assertThrows(IllegalArgumentException::class.java) { task("0 DAYS", "0 DAYS", "2026-12-01") }
        assertThrows(IllegalArgumentException::class.java) { task("1 DAYS", "0 DAYS", "+999999-12-01") }
        assertThrows(IllegalArgumentException::class.java) { task("1 DAYS", "0 DAYS", "2026-12-02", "2026-12-01") }
    }
}
