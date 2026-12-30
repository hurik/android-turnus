package de.andreasgiemza.turnus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.andreasgiemza.turnus.R
import de.andreasgiemza.turnus.data.Store
import de.andreasgiemza.turnus.data.Task
import de.andreasgiemza.turnus.data.byDueDate
import de.andreasgiemza.turnus.data.currentTurn
import java.time.LocalDate

/** The start screen: all tasks, what is due next is at the top. */
@Composable
fun TaskListScreen(tasks: List<Task>, today: LocalDate, onOpen: (Int) -> Unit) {
    val list = rememberLazyListState()
    // A task moves down when it is ticked off. If it was the first one on the screen, the list would
    // follow it. This keeps the list where it is. A SideEffect runs after this function has described
    // the screen again, for example because a task has changed. Scrolling does not cause that.
    SideEffect { list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset) }

    Column(Modifier.fillMaxSize()) {
        TitleBar(stringResource(R.string.app_name))
        // A LazyColumn only creates the rows that are visible, so it can be very long.
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (tasks.isEmpty()) {
                if (Store.fileWasDamaged) item { Hint(stringResource(R.string.file_was_damaged)) }
                item { NoTasks() }
            } else {
                item { ReminderHint() }
            }
            items(tasks.byDueDate(), key = { it.id }) { task ->
                TaskCard(task, today, Modifier.animateItem(), onClick = { onOpen(task.id) })
            }
        }
    }
}

/** Shown instead of an empty list, so new users know what to do. */
@Composable
private fun NoTasks() = Column(
    Modifier.padding(horizontal = 16.dp, vertical = 64.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Icon(
        painterResource(R.drawable.ic_tasks), contentDescription = null,
        Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary,
    )
    Text(stringResource(R.string.no_tasks), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.no_tasks_hint), textAlign = TextAlign.Center)
}

/** One task in the list. A tap opens its details. */
@Composable
private fun TaskCard(task: Task, today: LocalDate, modifier: Modifier, onClick: () -> Unit) = Card(
    onClick, modifier, colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
) {
    Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Text(task.name, style = MaterialTheme.typography.titleMedium)
            TaskStatus(task, today)
            SnoozeButtons(task, today)
        }
        DoneButton(task, today)
    }
}

/** How urgent a task is, as text and as a bar. */
@Composable
fun TaskStatus(task: Task, today: LocalDate) {
    val resources = LocalResources.current
    Text(
        task.statusText(resources, today),
        color = trafficLightText()[task.status(today).ordinal],
        style = MaterialTheme.typography.bodyMedium,
    )
    Timeline(task.currentTurn(today))
}

/** The circle that ticks a task off. After that it stays checked for the rest of the day. */
@Composable
private fun DoneButton(task: Task, today: LocalDate) {
    val vibration = LocalHapticFeedback.current
    val done = task.lastDone == today
    IconButton(
        onClick = {
            vibration.performHapticFeedback(HapticFeedbackType.Confirm)
            Store.complete(task.id)
        },
        Modifier.size(56.dp),
        enabled = !done,
    ) {
        Icon(
            painterResource(if (done) R.drawable.ic_check_circle else R.drawable.ic_circle),
            stringResource(if (done) R.string.done_today else R.string.mark_as_done, task.name),
            Modifier.size(32.dp),
            tint = if (done) trafficLight()[0] else MaterialTheme.colorScheme.primary,
        )
    }
}

/** Only visible once reminders have started. */
@Composable
fun SnoozeButtons(task: Task, today: LocalDate) {
    if (!task.canBeSnoozed(today)) return
    // A FlowRow continues on the next line if there is not enough space. The Row inside of it keeps
    // both buttons together.
    FlowRow(itemVerticalAlignment = Alignment.CenterVertically) {
        Text(
            if (task.needsReminder(today)) stringResource(R.string.remind_later)
            else stringResource(R.string.snoozed_until, task.snoozedUntil!!.text()),
            Modifier.padding(end = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        Row {
            TextButton(onClick = { Store.snooze(task.id, 3) }) { Text(stringResource(R.string.snooze_3_days)) }
            TextButton(onClick = { Store.snooze(task.id, 7) }) { Text(stringResource(R.string.snooze_1_week)) }
        }
    }
}
