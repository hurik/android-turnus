package de.andreasgiemza.turnus.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import de.andreasgiemza.turnus.R
import de.andreasgiemza.turnus.reminder.ReminderProblem
import de.andreasgiemza.turnus.reminder.Reminders

/** Tells the user if reminders might not arrive, and leads to the setting that fixes it. */
@Composable
fun ReminderHint() {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var problem by remember { mutableStateOf(Reminders.findProblem(context)) }
    // Check again when the user comes back from the settings.
    LifecycleResumeEffect(Unit) {
        problem = Reminders.findProblem(context)
        onPauseOrDispose { }
    }
    val askForPermission = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        problem = Reminders.findProblem(context)
        // Android only shows its question twice. After that, only the settings can help.
        val canAskAgain = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true
        if (!granted && !canAskAgain) context.openNotificationSettings()
    }

    when (problem) {
        ReminderProblem.NOTIFICATIONS_OFF -> Hint(
            stringResource(R.string.notifications_off),
            stringResource(R.string.turn_on),
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    askForPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.openNotificationSettings()
                }
            },
        )
        ReminderProblem.BACKGROUND_RESTRICTED -> Hint(
            stringResource(R.string.background_restricted),
            stringResource(R.string.open_settings),
            onClick = { context.openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) },
        )
        ReminderProblem.MAY_BE_PAUSED -> Hint(
            stringResource(R.string.may_be_paused),
            stringResource(R.string.open_settings),
            onClick = { context.openSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) },
            onHide = {
                Reminders.hidePauseHint(context)
                problem = null
            },
        )
        null -> {}
    }
}

/** Opens the page where the user can turn on the notifications of Turnus. */
private fun Context.openNotificationSettings() = tryToOpen(
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
)

/** Opens one of the pages that Android has for every app. */
fun Context.openSettings(page: String) = tryToOpen(Intent(page, Uri.fromParts("package", packageName, null)))

/** Opens something outside of Turnus. That must not crash the app if this phone does not have it. */
fun Context.tryToOpen(target: Intent) = try {
    startActivity(target)
} catch (_: ActivityNotFoundException) {
    // Some manufacturers remove settings, and some people their browser. We cannot do anything about it.
}
