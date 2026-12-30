package de.andreasgiemza.turnus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

class StoreTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val file by lazy { File(folder.root, "turnus.json") }

    private val tasks get() = Store.data.value.tasks
    private val log get() = Store.data.value.log
    private val today = LocalDate.now()

    @Before
    fun startWithOneTask() {
        Store.open(file)
        Store.add("Change toothbrush", span("3 MONTHS"), span("2 WEEKS"), lastDone = today.minusDays(200))
    }

    /** Does the same as "undo" in the app: goes back to the data as it was before the last change. */
    private fun undo(before: AppData) = Store.undo(Event.Changed(log.last(), before))

    @Test
    fun `everything is still there after a restart`() {
        Store.complete(tasks.single().id)
        Store.setReminderTime(LocalTime.of(7, 30))
        val before = Store.data.value
        Store.open(file)
        assertEquals(before, Store.data.value)
        assertEquals(listOf(Action.CREATED, Action.DONE, Action.REMINDER_TIME_CHANGED), log.map { it.action })
    }

    @Test
    fun `undo restores the tasks but keeps the log`() {
        val before = Store.data.value
        Store.delete(tasks.single())
        assertTrue(tasks.isEmpty())
        undo(before)
        assertEquals(before.tasks, tasks)
        assertEquals(listOf(Action.CREATED, Action.DELETED, Action.UNDONE), log.map { it.action })
    }

    @Test
    fun `undo does nothing if something else has changed in the meantime`() {
        val before = Store.data.value
        Store.snooze(tasks.single().id, 3)
        val change = Event.Changed(log.last(), before)
        Store.complete(tasks.single().id)
        Store.undo(change)
        assertEquals(today, tasks.single().lastDone)
    }

    @Test
    fun `ticking off twice on the same day counts once`() {
        repeat(2) { Store.complete(tasks.single().id) }
        assertEquals(2, tasks.single().completions.size)
        assertEquals(1, log.count { it.action == Action.DONE })
    }

    @Test
    fun `a fast second tap changes nothing, so undo still brings the task back`() {
        val before = Store.data.value
        val task = tasks.single()
        repeat(2) { Store.delete(task) }
        assertEquals(1, log.count { it.action == Action.DELETED })
        undo(before)
        assertEquals(listOf(task), tasks)

        repeat(2) { Store.setReminderTime(LocalTime.of(7, 30)) }
        assertEquals(1, log.count { it.action == Action.REMINDER_TIME_CHANGED })

        val badges = listOf(Badge(BadgeKind.STREAK, Level.BRONZE, today))
        repeat(2) { Store.addBadges(badges) }
        assertEquals(badges, Store.data.value.badges)
    }

    @Test
    fun `undo takes a new badge back, deleting a task does not`() {
        val badges = listOf(Badge(BadgeKind.STREAK, Level.BRONZE, today))
        val before = Store.data.value
        Store.complete(tasks.single().id)
        Store.addBadges(badges)
        undo(before)
        assertTrue(Store.data.value.badges.isEmpty())

        Store.addBadges(badges)
        Store.delete(tasks.single())
        Store.open(file)
        assertEquals(badges, Store.data.value.badges)
    }

    @Test
    fun `a file without badges can be read`() {
        val text = """{
            "version": 1, "reminderTime": "18:00", "log": [], "tasks": [{
                "id": 1, "name": "Clean bathroom", "interval": "1 WEEKS", "grace": "2 DAYS", "createdOn": "2026-12-26",
                "completions": [{"date": "2026-12-20", "interval": "1 WEEKS", "grace": "2 DAYS"}]
            }]
        }"""
        assertEquals("Clean bathroom", Store.read(text.byteInputStream()).tasks.single().name)
    }

    @Test
    fun `an export can be imported again`() {
        val export = file.readBytes()
        Store.delete(tasks.single())
        val before = Store.data.value
        Store.import(Store.read(export.inputStream()))
        assertEquals("Change toothbrush", tasks.single().name)
        undo(before)
        assertTrue(tasks.isEmpty())
    }

    @Test
    fun `broken files are rejected`() {
        val good = file.readText()
        assertEquals(1, Store.read(good.byteInputStream()).tasks.size)
        val broken = listOf(
            "", "{}", "[]", "null", "Hello", "\u0000\u0001", "{".repeat(10_000),
            good.dropLast(20), // incomplete download
            good + good,
            good.replace("\"version\": 1", "\"version\": 2"),
            good.replace("3 MONTHS", "0 MONTHS"),
            good.replace("3 MONTHS", "-3 MONTHS"),
            good.replace("3 MONTHS", "3 MOONS"),
            good.replace("3 MONTHS", "99999999999 MONTHS"),
            good.replace("Change toothbrush", ""),
            good.replace(today.toString(), "2026-02-31"),
            good.replace(today.toString(), "+99999-01-01"),
        )
        for (text in broken) {
            assertTrue("Should be rejected: $text", runCatching { Store.read(text.byteInputStream()) }.isFailure)
        }
    }

    @Test
    fun `a damaged data file does not crash the app and is kept`() {
        file.writeText("oops")
        repeat(2) { Store.open(file) }
        assertTrue(tasks.isEmpty())
        assertTrue(Store.fileWasDamaged)
        assertEquals("oops", File(file.path + ".damaged").readText())
    }

    @Test
    fun `if saving fails nothing changes`() {
        folder.root.deleteRecursively()
        assertFalse(Store.delete(tasks.single()))
        assertEquals(1, tasks.size)
    }
}
