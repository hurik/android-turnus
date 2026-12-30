package de.andreasgiemza.turnus.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import de.andreasgiemza.turnus.R

private const val REPOSITORY = "https://github.com/hurik/android-turnus"

/** Who made Turnus, and where to find its code. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        TitleBar(stringResource(R.string.about), onBack)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterHorizontally,
        ) {
            // The picture of the app symbol has a wide empty edge, which the home screen cuts off. So it
            // has to be larger than the white circle around it.
            Box(Modifier.size(112.dp).background(Color.White, CircleShape)) {
                Image(
                    painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
                    Modifier.requiredSize(168.dp),
                )
            }
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.version, context.appVersion()))
            Text(
                stringResource(R.string.made_by), Modifier.padding(top = 16.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(R.string.made_with_ai))
            TextButton(onClick = { context.tryToOpen(Intent(Intent.ACTION_VIEW, REPOSITORY.toUri())) }) {
                Text(REPOSITORY.removePrefix("https://"))
            }
            Text(stringResource(R.string.license), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** For example "1.0.0". It is defined in app/build.gradle.kts. */
fun Context.appVersion() = packageManager.getPackageInfo(packageName, 0).versionName ?: ""
