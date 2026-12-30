package de.andreasgiemza.turnus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.andreasgiemza.turnus.R
import de.andreasgiemza.turnus.data.Span
import de.andreasgiemza.turnus.data.SpanUnit
import de.andreasgiemza.turnus.data.Store
import de.andreasgiemza.turnus.data.Task
import de.andreasgiemza.turnus.data.plus
import java.time.LocalDate

/** The form to add a task, or to edit it if [task] is not null. */
@Composable
fun TaskFormScreen(task: Task?, onClose: () -> Unit) {
    // While the user is typing, a number can be empty or wrong. So it is kept as text until saving.
    var name by rememberSaveable { mutableStateOf(task?.name ?: "") }
    var intervalAmount by rememberSaveable { mutableStateOf((task?.interval?.amount ?: 2).toString()) }
    var intervalUnit by rememberSaveable { mutableStateOf(task?.interval?.unit ?: SpanUnit.WEEKS) }
    var hasGrace by rememberSaveable { mutableStateOf(task == null || task.grace.amount > 0) }
    var graceAmount by rememberSaveable { mutableStateOf((task?.grace?.amount ?: 3).coerceAtLeast(1).toString()) }
    var graceUnit by rememberSaveable { mutableStateOf(task?.grace?.unit ?: SpanUnit.DAYS) }
    var lastDone by rememberSaveable { mutableStateOf(task?.lastDone ?: LocalDate.now()) }
    var choosingDate by rememberSaveable { mutableStateOf(false) }
    var showErrors by rememberSaveable { mutableStateOf(false) }
    var isSaved by remember { mutableStateOf(false) }

    // null if the input is not valid
    val interval = toSpan(intervalAmount, intervalUnit)
    val grace = if (hasGrace) toSpan(graceAmount, graceUnit) else Span.NONE

    fun save() {
        if (isSaved) return // a fast second tap must not add the task twice
        if (name.isBlank() || interval == null || grace == null) {
            showErrors = true
            return
        }
        isSaved = if (task == null) Store.add(name.trim(), interval, grace, lastDone)
        else Store.edit(task.id, name.trim(), interval, grace)
        // If saving was not possible, the form stays open. App.kt shows a message.
        if (isSaved) onClose()
    }

    Column(Modifier.fillMaxSize()) {
        TitleBar(stringResource(if (task == null) R.string.new_task else R.string.edit_task), onClose) {
            TextButton(onClick = ::save) { Text(stringResource(R.string.save)) }
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val nameIsMissing = showErrors && name.isBlank()
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(Task.MAX_NAME_LENGTH) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.name)) },
                supportingText = if (nameIsMissing) ({ Text(stringResource(R.string.name_missing)) }) else null,
                isError = nameIsMissing,
                singleLine = true,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
            )

            Section(stringResource(R.string.interval)) {
                SpanInput(intervalAmount, intervalUnit, { intervalAmount = it }, { intervalUnit = it })
            }

            Section(title = null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 16.dp)) {
                        Text(stringResource(R.string.grace_period), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.grace_period_hint), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(hasGrace, onCheckedChange = { hasGrace = it })
                }
                if (hasGrace) SpanInput(graceAmount, graceUnit, { graceAmount = it }, { graceUnit = it })
            }

            // Later changes are made in the history of the task.
            if (task == null) Section(stringResource(R.string.last_done_on)) {
                OutlinedButton(onClick = { choosingDate = true }) {
                    Icon(painterResource(R.drawable.ic_event), contentDescription = null)
                    Text(lastDone.text(), Modifier.padding(start = 8.dp))
                }
            }

            if (interval != null && grace != null) {
                val dueOn = lastDone + interval
                Text(stringResource(R.string.form_preview, dueOn.text(), (dueOn + grace).text()))
            }
        }
    }

    if (choosingDate) DateDialog(lastDone, onDismiss = { choosingDate = false }) { lastDone = it }
}

/** A number and a unit, for example "2 weeks". */
@Composable
private fun SpanInput(
    amount: String,
    unit: SpanUnit,
    onAmountChange: (String) -> Unit,
    onUnitChange: (SpanUnit) -> Unit,
) {
    val isError = toSpan(amount, unit) == null
    OutlinedTextField(
        value = amount,
        onValueChange = { text -> onAmountChange(text.filter { it.isDigit() }.take(3)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.amount)) },
        supportingText = if (isError) ({ Text(stringResource(R.string.amount_invalid)) }) else null,
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
    val names = listOf(R.string.unit_days, R.string.unit_weeks, R.string.unit_months, R.string.unit_years)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        SpanUnit.entries.forEachIndexed { index, entry ->
            SegmentedButton(
                selected = entry == unit,
                onClick = { onUnitChange(entry) },
                shape = SegmentedButtonDefaults.itemShape(index, names.size),
                icon = {},
            ) { OneLineText(stringResource(names[index])) }
        }
    }
}

/** Returns null if [amount] is not a number from 1 to 999. */
private fun toSpan(amount: String, unit: SpanUnit): Span? {
    val number = amount.toIntOrNull() ?: return null
    return if (number in 1..Span.MAX_AMOUNT) Span(number, unit) else null
}
