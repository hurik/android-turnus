package de.andreasgiemza.turnus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.andreasgiemza.turnus.R
import de.andreasgiemza.turnus.data.Result
import de.andreasgiemza.turnus.data.Score
import de.andreasgiemza.turnus.data.Store
import de.andreasgiemza.turnus.data.Task
import de.andreasgiemza.turnus.data.Turn
import de.andreasgiemza.turnus.data.averageDays
import de.andreasgiemza.turnus.data.daysUntil
import de.andreasgiemza.turnus.data.finishedTurns
import de.andreasgiemza.turnus.data.judgedTurns
import java.time.LocalDate

/** Everything about one task: its status, its numbers and its history. */
@Composable
fun TaskDetailsScreen(task: Task, today: LocalDate, onEdit: () -> Unit, onBack: () -> Unit) {
    val turns = task.finishedTurns().asReversed() // newest first
    Column(Modifier.fillMaxSize()) {
        TitleBar(task.name, onBack) {
            SymbolButton(R.drawable.ic_edit, R.string.edit, onEdit)
            SymbolButton(R.drawable.ic_delete, R.string.delete) { Store.delete(task) }
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { StatusSection(task, today) }
            if (turns.isNotEmpty()) item { NumbersSection(task, today) }
            item {
                Text(
                    stringResource(R.string.history), Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            // All bars use the same scale, so you can see at a glance which turns took longer.
            val longestTurn = turns.maxOfOrNull { it.chartDays } ?: 1
            items(turns, key = { it.end.toString() }) { TurnRow(task, it, longestTurn) }
            item { StartRow(task) }
        }
    }
}

/** What is important now: when the task is due, and buttons to tick it off. */
@Composable
private fun StatusSection(task: Task, today: LocalDate) = Section(title = null) {
    var choosingDate by remember { mutableStateOf(false) }

    TaskStatus(task, today)
    Fact(stringResource(R.string.last_done), task.lastDone.text())
    Fact(stringResource(R.string.due), task.dueOn.text())
    if (task.grace.amount > 0) Fact(stringResource(R.string.grace_period_until), task.deadline.text())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val doneToday = task.lastDone == today
        Button(onClick = { Store.complete(task.id) }, enabled = !doneToday) {
            Text(stringResource(if (doneToday) R.string.done_today else R.string.done))
        }
        OutlinedButton(onClick = { choosingDate = true }) { Text(stringResource(R.string.done_on)) }
    }
    SnoozeButtons(task, today)

    if (choosingDate) {
        DateDialog(today, onDismiss = { choosingDate = false }) { Store.complete(task.id, it) }
    }
}

/** How reliable the user was with this task, and how often it was really done. */
@Composable
private fun NumbersSection(task: Task, today: LocalDate) = Section(title = null) {
    val score = Score(task.judgedTurns(today))
    if (score.total > 0) {
        Fact(stringResource(R.string.reliability), score.reliabilityText())
        ShareBar(score)
        ResultLegend(score)
    }
    Fact(stringResource(R.string.planned), task.interval.everyText(LocalResources.current))
    task.averageDays()?.let { Fact(stringResource(R.string.on_average), everyDaysText(it)) }
}

/** A line with a name on the left and a value on the right. */
@Composable
private fun Fact(name: String, value: String) = Row(Modifier.fillMaxWidth()) {
    Text(name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value)
}

/** One finished turn: when, after how many days, and how well it went. */
@Composable
private fun TurnRow(task: Task, turn: Turn, longestTurn: Int) = HistoryRow(task, turn.end) {
    Row {
        Text(turn.end.text(), Modifier.weight(1f))
        Text(
            turn.resultText(),
            color = trafficLightText()[turn.result.ordinal],
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Timeline(turn, daysInWidth = longestTurn)
    Text(
        pluralStringResource(R.plurals.after_days, turn.days, turn.days),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

/** The oldest entry. Nothing came before it, so it cannot be on time or late. */
@Composable
private fun StartRow(task: Task) = HistoryRow(task, task.completions.first().date) {
    Text(task.completions.first().date.text())
    Text(
        stringResource(R.string.starting_point),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Any row of the history, with a menu to correct mistakes. */
@Composable
private fun HistoryRow(task: Task, date: LocalDate, content: @Composable () -> Unit) {
    var menuIsOpen by remember { mutableStateOf(false) }
    var choosingDate by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) { content() }
        Box {
            SymbolButton(R.drawable.ic_more, R.string.more) { menuIsOpen = true }
            DropdownMenu(menuIsOpen, onDismissRequest = { menuIsOpen = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.change_date)) },
                    onClick = { menuIsOpen = false; choosingDate = true },
                )
                // Every task needs at least one date to count from.
                if (task.completions.size > 1) DropdownMenuItem(
                    text = { Text(stringResource(R.string.remove_entry)) },
                    onClick = { menuIsOpen = false; Store.removeCompletion(task.id, date) },
                )
            }
        }
    }
    if (choosingDate) {
        DateDialog(date, onDismiss = { choosingDate = false }) { Store.moveCompletion(task.id, date, it) }
    }
}

/** For example "on time" or "3 days too late". */
@Composable
private fun Turn.resultText() = when (result) {
    Result.ON_TIME -> stringResource(R.string.on_time)
    Result.IN_GRACE -> stringResource(R.string.in_grace)
    Result.LATE -> deadline.daysUntil(end).let { pluralStringResource(R.plurals.days_late, it, it) }
}
