package de.andreasgiemza.turnus.ui

import android.content.ActivityNotFoundException
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.andreasgiemza.turnus.R
import de.andreasgiemza.turnus.data.AppData
import de.andreasgiemza.turnus.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

/** Time of the reminders, export, import and everything else that can be set. */
@Composable
fun SettingsScreen(reminderTime: LocalTime, showMessage: (Int) -> Unit, onAbout: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var choosingTime by remember { mutableStateOf(false) }
    var dataToImport by remember { mutableStateOf<AppData?>(null) }

    // Android lets the user choose a file and gives us its address (uri), or null if they cancel.
    // The file may be in the cloud, so we must not make the app wait for it. "launch" starts
    // something in the background, and Dispatchers.IO is the right place for reading and writing.
    // "runCatching" catches every error: a broken file must never crash the app.
    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { Store.write(Store.data.value, it) }
                }
            }
            if (result.isSuccess) Store.logExport() else showMessage(R.string.export_failed)
        }
    }
    val import = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)!!.use(Store::read) }
            }
            // Only valid data gets here. It is not used before the user has confirmed it.
            dataToImport = result.getOrNull()
            if (result.isFailure) showMessage(R.string.import_failed)
        }
    }

    // A few phones have no app for choosing files. Then "launch" throws an exception.
    fun chooseFile(launch: () -> Unit) = try {
        launch()
    } catch (_: ActivityNotFoundException) {
        showMessage(R.string.no_file_app)
    }

    Column(Modifier.fillMaxSize()) {
        TitleBar(stringResource(R.string.settings))
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Heading(R.string.reminders)
            val timeHint = stringResource(R.string.reminder_time_hint, reminderTime.text(context))
            Setting(R.drawable.ic_schedule, R.string.reminder_time, timeHint) { choosingTime = true }

            Heading(R.string.data)
            Setting(R.drawable.ic_upload, R.string.export_data, stringResource(R.string.export_hint)) {
                chooseFile { export.launch("turnus-${LocalDate.now()}.json") }
            }
            Setting(R.drawable.ic_download, R.string.import_data, stringResource(R.string.import_hint)) {
                chooseFile { import.launch(arrayOf("*/*")) }
            }

            Heading(R.string.general)
            // Since Android 13 every app can have its own language. Older versions use the one of the phone.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val language = LocalResources.current.configuration.locales[0].displayLanguage
                Setting(R.drawable.ic_language, R.string.language, language) {
                    context.openSettings(Settings.ACTION_APP_LOCALE_SETTINGS)
                }
            }
            val version = stringResource(R.string.version, context.appVersion())
            Setting(R.drawable.ic_info, R.string.about, version, onAbout)
        }
    }

    if (choosingTime) TimeDialog(reminderTime, onDismiss = { choosingTime = false }, Store::setReminderTime)
    dataToImport?.let { data ->
        ConfirmImportDialog(data, onDismiss = { dataToImport = null }) {
            // A fast second tap must not import twice, because then "undo" would not go back far enough.
            if (dataToImport != null) Store.import(data)
            dataToImport = null
        }
    }
}

/** The title of a group of settings. */
@Composable
private fun Heading(text: Int) = Text(
    stringResource(text), Modifier.padding(start = 16.dp, top = 24.dp, bottom = 4.dp),
    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall,
)

/** One line of the settings. The [value] is shown in small letters below the [title]. */
@Composable
private fun Setting(icon: Int, title: Int, value: String, onClick: () -> Unit) = ListItem(
    modifier = Modifier.clickable(onClick = onClick),
    leadingContent = { Icon(painterResource(icon), contentDescription = null) },
    supportingContent = { Text(value) },
) { Text(stringResource(title)) }

/** Lets the user choose the time of the reminders. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour)
    TimePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onPick(LocalTime.of(state.hour, state.minute))
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        title = { Text(stringResource(R.string.reminder_time)) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) { TimePicker(state) }
}

/** The last chance to stop an import, because it replaces everything. */
@Composable
private fun ConfirmImportDialog(data: AppData, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.import_question)) },
    text = { Text(pluralStringResource(R.plurals.import_content, data.tasks.size, data.tasks.size)) },
    confirmButton = { TextButton(onConfirm) { Text(stringResource(R.string.replace)) } },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
)
