package de.andreasgiemza.turnus.data

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/** Something the app should tell the user about. */
sealed interface Event {
    /** The data has changed. "Undo" goes back to the state [before]. */
    data class Changed(val entry: LogEntry, val before: AppData) : Event
    data object SavingFailed : Event
}

/**
 * Holds all data and is the only place that changes it.
 *
 * "object" means that there is exactly one Store, used by the screens, the reminders and the
 * widget. Everything lives in a single JSON file. That keeps the app simple: an export is a copy of
 * the file, an import replaces it, and "undo" goes back to the previous state.
 *
 * The file is small, so every change is written immediately instead of in the background. When one
 * of these functions returns, the change is safely on disk. Call them from the main thread only.
 */
@OptIn(ExperimentalSerializationApi::class) // for reading and writing JSON directly from and to files
object Store {
    private val json = Json {
        prettyPrint = true // easy to read for people, too
        prettyPrintIndent = " "
        ignoreUnknownKeys = true
    }
    private lateinit var file: File
    private val damagedFile get() = File(file.path + ".damaged")
    private var onChange: () -> Unit = {}

    // Only the Store can change "_data", everybody else gets the read-only "data".
    // A StateFlow holds a value and tells everyone who is watching when there is a new one.
    private val _data = MutableStateFlow(AppData.EMPTY)
    val data: StateFlow<AppData> = _data

    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 10)
    val events: SharedFlow<Event> = _events

    /** True if the data file was damaged some time ago, so the app had to start without data. */
    val fileWasDamaged get() = damagedFile.exists()

    /** Loads the data. [onChange] is called after every change. */
    fun open(file: File, onChange: () -> Unit = {}) {
        this.file = file
        this.onChange = onChange
        _data.value = try {
            if (file.exists()) file.inputStream().use(::read) else AppData.EMPTY
        } catch (_: Exception) {
            // Never throw data away. The damaged file is kept for a rescue attempt.
            file.renameTo(damagedFile)
            AppData.EMPTY
        }
    }

    /** Reads and checks a file. Throws an exception if anything about it is wrong. */
    fun read(input: InputStream): AppData = json.decodeFromStream(input)

    fun write(data: AppData, output: OutputStream) = json.encodeToStream(data, output)

    // ---- All possible changes. Each one adds a line to the log. ----
    // They return false if saving was not possible.

    fun add(name: String, interval: Span, grace: Span, lastDone: LocalDate) =
        commit(Action.CREATED, name) { data ->
            // Random ids stay unique even if tasks from another phone are imported later.
            val id = generateSequence { Random.nextInt(1, Int.MAX_VALUE) }
                .first { id -> data.tasks.none { it.id == id } }
            val start = Completion(lastDone, interval, grace)
            data.copy(tasks = data.tasks + Task(id, name, interval, grace, LocalDate.now(), listOf(start)))
        }

    fun edit(id: Int, name: String, interval: Span, grace: Span) =
        change(id, Action.EDITED) { it.copy(name = name, interval = interval, grace = grace) }

    fun delete(task: Task) =
        commit(Action.DELETED, task.name) { data -> data.copy(tasks = data.tasks.filter { it.id != task.id }) }

    fun complete(id: Int, date: LocalDate = LocalDate.now()) =
        change(id, Action.DONE, date) { it.completed(date) }

    fun moveCompletion(id: Int, from: LocalDate, to: LocalDate) =
        change(id, Action.HISTORY_CHANGED, to) { it.withCompletionMoved(from, to) }

    fun removeCompletion(id: Int, date: LocalDate) =
        change(id, Action.HISTORY_REMOVED, date) { it.withoutCompletion(date) }

    fun snooze(id: Int, days: Int) {
        val snoozed = data.value.tasks.find { it.id == id }?.snoozed(LocalDate.now(), days) ?: return
        change(id, Action.SNOOZED, snoozed.snoozedUntil) { snoozed }
    }

    fun setReminderTime(time: LocalTime) =
        commit(Action.REMINDER_TIME_CHANGED) { it.copy(reminderTime = time) }

    fun import(newData: AppData) = commit(Action.IMPORTED) { newData }

    fun logExport() = commit(Action.EXPORTED) { it }

    /**
     * Saves badges that were just celebrated. The user did not do this, so it is not in the log.
     * "Undo" is still possible afterwards and takes the badges back, too.
     */
    fun addBadges(badges: List<Badge>) {
        // After a fast second tap on the celebration, the same badges get here again. Ignore them.
        replaceData(data.value.copy(badges = (data.value.badges + badges).distinctBy { it.kind to it.level }))
    }

    /** Goes back to the state before [change], unless something else has happened since then. */
    fun undo(change: Event.Changed) {
        if (data.value.log.last() !== change.entry) return
        commit(Action.UNDONE, change.entry.taskName) {
            change.before.copy(log = change.before.log + change.entry)
        }
    }

    /** Changes one task. Does nothing if the task no longer exists. */
    private fun change(id: Int, action: Action, date: LocalDate? = null, edit: (Task) -> Task): Boolean {
        val new = data.value.tasks.find { it.id == id }?.let(edit) ?: return true
        return commit(action, new.name, date) { data ->
            data.copy(tasks = data.tasks.map { if (it.id == id) new else it })
        }
    }

    /** Applies a change, adds it to the log, saves everything and tells the rest of the app. */
    private fun commit(
        action: Action,
        taskName: String? = null,
        date: LocalDate? = null,
        edit: (AppData) -> AppData,
    ): Boolean {
        val before = data.value
        val after = edit(before)
        // A fast second tap on the same button changes nothing. It must not count as a change of its own,
        // because then "undo" would only take back the second tap and not the first one. An export
        // never changes anything, but still belongs in the log.
        if (after == before && action != Action.EXPORTED) return true

        val entry = LogEntry(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS), action, taskName, date)
        if (!replaceData(after.copy(log = after.log + entry))) return false
        _events.tryEmit(Event.Changed(entry, before))
        onChange()
        return true
    }

    /** Saves the new data and publishes it. Returns false if that was not possible. */
    private fun replaceData(newData: AppData): Boolean {
        try {
            save(newData)
        } catch (_: Exception) {
            // Probably there is no space left. We keep the old state, so what you see is what is saved.
            _events.tryEmit(Event.SavingFailed)
            return false
        }
        _data.value = newData
        return true
    }

    /**
     * Writes a new file and swaps it with the old one when it is complete. This way the data
     * survives even if the phone switches off while it is being written.
     */
    private fun save(data: AppData) {
        val newFile = File(file.path + ".new")
        FileOutputStream(newFile).use {
            write(data, it)
            it.fd.sync() // wait until everything has really arrived on the disk
        }
        Files.move(newFile.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }
}
