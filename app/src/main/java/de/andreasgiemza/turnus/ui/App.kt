package de.andreasgiemza.turnus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import de.andreasgiemza.turnus.R
import de.andreasgiemza.turnus.data.Action
import de.andreasgiemza.turnus.data.Event
import de.andreasgiemza.turnus.data.Store
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.Serializable
import java.time.LocalDate

/** All screens of the app. "Serializable" allows Android to remember which one was open. */
sealed interface Screen : Serializable {
    data object Tasks : Screen
    data object Statistics : Screen
    data object Log : Screen
    data object Settings : Screen
    data object About : Screen
    data class Details(val taskId: Int) : Screen
    data class Form(val taskId: Int?) : Screen // null means that a new task is added
}

/** The buttons at the bottom of the app. */
private enum class Tab(val screen: Screen, val icon: Int, val title: Int) {
    TASKS(Screen.Tasks, R.drawable.ic_tasks, R.string.tasks),
    STATISTICS(Screen.Statistics, R.drawable.ic_statistics, R.string.statistics),
    LOG(Screen.Log, R.drawable.ic_log, R.string.log),
    SETTINGS(Screen.Settings, R.drawable.ic_settings, R.string.settings),
}

/**
 * The whole app: decides which screen is visible and what surrounds it.
 *
 * "remember" keeps a value while the app is open, "rememberSaveable" even if the phone is turned or
 * Android closes the app in the background. "by" lets us use such a value like a normal variable.
 */
@Composable
fun App() {
    val data by Store.data.collectAsState()
    // As long as the app is visible, it checks every second whether a new day has begun. That can happen
    // while the user is away, or at midnight.
    val lifecycle = LocalLifecycleOwner.current
    val today by produceState(LocalDate.now()) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = LocalDate.now()
                delay(1000)
            }
        }
    }

    // The open screens. Only the last one is visible, "back" removes it.
    var screens by rememberSaveable { mutableStateOf(listOf<Screen>(Screen.Tasks)) }
    val screen = screens.last()
    val savedStates = rememberSaveableStateHolder() // remembers how far each screen was scrolled
    val open = { next: Screen -> if (screens.last() != next) screens = screens + next }
    val back = {
        if (screens.size > 1) {
            savedStates.removeState(screens.last().toString())
            screens = screens.dropLast(1)
        }
    }
    BackHandler(enabled = screens.size > 1, onBack = back)

    val messages = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    ShowEvents(messages)

    Scaffold(
        bottomBar = {
            if (Tab.entries.any { it.screen == screen }) {
                TabBar(screen, onSelect = { screens = listOf(Screen.Tasks, it).distinct() })
            }
        },
        floatingActionButton = {
            if (screen == Screen.Tasks) {
                FloatingActionButton(onClick = { open(Screen.Form(null)) }) {
                    Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_task))
                }
            }
        },
        snackbarHost = { SnackbarHost(messages) },
        // Keep away from the edges of the screen and from the keyboard. The title bar does the top.
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            savedStates.SaveableStateProvider(screen.toString()) {
                when (screen) {
                    Screen.Tasks -> TaskListScreen(data.tasks, today, onOpen = { open(Screen.Details(it)) })
                    Screen.Statistics ->
                        StatisticsScreen(data.tasks, data.badges, today, onOpen = { open(Screen.Details(it)) })
                    Screen.Log -> LogScreen(data.log)
                    Screen.Settings -> SettingsScreen(
                        data.reminderTime,
                        showMessage = { scope.launch { messages.show(resources.getString(it)) } },
                        onAbout = { open(Screen.About) },
                    )
                    Screen.About -> AboutScreen(onBack = back)
                    is Screen.Details -> {
                        val task = data.tasks.find { it.id == screen.taskId }
                        if (task == null) LaunchedEffect(Unit) { back() } // it was just deleted
                        else TaskDetailsScreen(task, today, onEdit = { open(Screen.Form(task.id)) }, onBack = back)
                    }
                    is Screen.Form -> TaskFormScreen(data.tasks.find { it.id == screen.taskId }, onClose = back)
                }
            }
        }
    }
    Celebration(data, today)
}

/** The bar at the bottom, with one button for each [Tab]. */
@Composable
private fun TabBar(selected: Screen, onSelect: (Screen) -> Unit) = NavigationBar {
    for (tab in Tab.entries) {
        NavigationBarItem(
            selected = tab.screen == selected,
            onClick = { onSelect(tab.screen) },
            icon = { Icon(painterResource(tab.icon), contentDescription = null) },
            // Letters normally get larger with the setting of the phone ("sp"). There is no space for that
            // here, so they keep the same size on every phone ("dp").
            label = { Text(stringResource(tab.title), fontSize = with(LocalDensity.current) { 12.dp.toSp() }) },
        )
    }
}

/** Shows a message after every change, with a button to undo it if that is possible. */
@Composable
private fun ShowEvents(messages: SnackbarHostState) {
    val resources = LocalResources.current
    // A LaunchedEffect keeps running next to the screen. This one waits for events from the Store.
    // "collectLatest" means that a new event replaces the message of the previous one.
    LaunchedEffect(Unit) {
        Store.events.collectLatest { event ->
            when (event) {
                Event.SavingFailed -> messages.show(resources.getString(R.string.saving_failed))
                is Event.Changed -> {
                    val canUndo = event.entry.action !in
                        listOf(Action.UNDONE, Action.EXPORTED, Action.REMINDER_TIME_CHANGED)
                    val button = if (canUndo) resources.getString(R.string.undo) else null
                    val result = messages.show(event.entry.text(resources), button)
                    if (result == SnackbarResult.ActionPerformed) Store.undo(event)
                }
            }
        }
    }
}

/** "Long" means ten seconds, enough time to read the message and to tap on the button. */
private suspend fun SnackbarHostState.show(text: String, button: String? = null) =
    showSnackbar(text, button, duration = SnackbarDuration.Long)
