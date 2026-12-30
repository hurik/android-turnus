package de.andreasgiemza.turnus.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.andreasgiemza.turnus.R
import java.time.LocalDate

/*
 * Building blocks that several screens share.
 *
 * New to Compose? A function with @Composable describes a part of the screen. It can call other
 * such functions, which are then shown inside of it. When the data changes, Android calls the
 * function again, so we never have to update the screen ourselves. A "Modifier" sets things like
 * size and spacing. The unit "dp" looks the same on every phone, no matter how sharp its screen is.
 */

/** The bar at the top of a screen. The arrow only appears if [onBack] is given. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TitleBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) =
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { if (onBack != null) SymbolButton(R.drawable.ic_arrow_back, R.string.back, onBack) },
        actions = actions,
    )

/** A button with an icon. The [description] is read aloud to people who cannot see the icon. */
@Composable
fun SymbolButton(@DrawableRes icon: Int, @StringRes description: Int, onClick: () -> Unit) =
    IconButton(onClick) { Icon(painterResource(icon), stringResource(description)) }

/** A text for places with little space. It gets smaller if the user has chosen very large letters. */
@Composable
fun OneLineText(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current) = Text(
    text, modifier.wrapContentHeight(), // stays in the middle if there is more height than it needs
    autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = style.fontSize),
    maxLines = 1,
    // The unit "em" means "times the size of the letters". So the line gets lower together with them.
    style = style.copy(lineHeight = (style.lineHeight.value / style.fontSize.value).em),
)

/** A box that groups things that belong together. */
@Composable
fun Section(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }

/** A box with an important hint and an optional button. */
@Composable
fun Hint(text: String, button: String? = null, onClick: () -> Unit = {}, onHide: (() -> Unit)? = null) =
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.secondaryContainer)) {
        // Buttons bring their own space around the text, so they need less of it here.
        val bottom = if (button == null) 12.dp else 4.dp
        Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = bottom)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_bell), contentDescription = null)
                Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            }
            Row(Modifier.align(Alignment.End)) {
                if (onHide != null) TextButton(onHide) { Text(stringResource(R.string.hide)) }
                if (button != null) TextButton(onClick) { Text(button) }
            }
        }
    }

/** Lets the user choose a day, but none in the future. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    // Android's date picker counts in milliseconds, we count in days.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = minOf(initial, today).toEpochDay() * MILLIS_PER_DAY,
        yearRange = 1970..today.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.toEpochDay() * MILLIS_PER_DAY
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            // The user can also type a date. If it is not valid, there is no selected date.
            TextButton(enabled = state.selectedDateMillis != null, onClick = {
                state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(it / MILLIS_PER_DAY)) }
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        // If the phone is turned to the side, the calendar is higher than the screen.
        DatePicker(state, Modifier.verticalScroll(rememberScrollState()))
    }
}

private const val MILLIS_PER_DAY = 86_400_000L
