package de.andreasgiemza.turnus.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.andreasgiemza.turnus.R
import de.andreasgiemza.turnus.data.AppData
import de.andreasgiemza.turnus.data.Badge
import de.andreasgiemza.turnus.data.BadgeKind
import de.andreasgiemza.turnus.data.Level
import de.andreasgiemza.turnus.data.Statistics
import de.andreasgiemza.turnus.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.random.Random

/*
 * Badges: the medals in the statistics, and the celebration when a new one was earned. Model.kt says
 * what they are awarded for, Statistics.kt finds out which ones were reached.
 */

/** What belongs to a kind of badge on the screen: a symbol, a title and a text for the celebration. */
private class Look(@DrawableRes val symbol: Int, @StringRes val title: Int, @StringRes val praise: Int)

private val BadgeKind.look get() = when (this) {
    BadgeKind.STREAK -> Look(R.drawable.ic_flame, R.string.badge_streak, R.string.praise_streak)
    BadgeKind.TOTAL -> Look(R.drawable.ic_check, R.string.badge_total, R.string.praise_total)
    BadgeKind.CALM -> Look(R.drawable.ic_sun, R.string.badge_calm, R.string.praise_calm)
    BadgeKind.IMPROVEMENT -> Look(R.drawable.ic_trending_up, R.string.badge_improvement, R.string.praise_improvement)
}

private val Level.title get() = when (this) {
    Level.BRONZE -> R.string.bronze
    Level.SILVER -> R.string.silver
    Level.GOLD -> R.string.gold
    Level.DIAMOND -> R.string.diamond
}

/** The colors of a medal: its edge, its center and the symbol. */
private class MedalColors(val edge: Color, val center: Color, val symbol: Color)

/** Real medals look the same by day and by night, so there are no extra colors for the dark mode. */
private val Level.colors get() = when (this) {
    Level.BRONZE -> MedalColors(Color(0xFFC07A45), Color(0xFFF6DEC9), Color(0xFF6B3A16))
    Level.SILVER -> MedalColors(Color(0xFF93A1B5), Color(0xFFE6EBF2), Color(0xFF3B4656))
    Level.GOLD -> MedalColors(Color(0xFFE2AE22), Color(0xFFFCEDB8), Color(0xFF654A00))
    Level.DIAMOND -> MedalColors(Color(0xFF4B8FE3), Color(0xFFD6E8FD), Color(0xFF123F78))
}

/**
 * One medal. It is gray until it [isEarned]. If there is a [progress] from 0 to 1, a ring around the
 * medal shows it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class) // for the shape with the twelve waves
@Composable
private fun Medal(kind: BadgeKind, level: Level, isEarned: Boolean, modifier: Modifier, progress: Float? = null) {
    val theme = MaterialTheme.colorScheme
    val colors = if (isEarned) level.colors
    else MedalColors(theme.surfaceContainerHighest, theme.surfaceContainerLow, theme.outline)

    Box(modifier, contentAlignment = Alignment.Center) {
        if (progress != null) CircularProgressIndicator(
            progress = { progress },
            Modifier.fillMaxSize(),
            color = trafficLight()[0],
            strokeWidth = 3.dp,
            trackColor = theme.surfaceContainerHighest,
        )
        Box(Modifier.fillMaxSize(0.8f).background(colors.edge, MaterialShapes.Cookie12Sided.toShape()))
        Box(Modifier.fillMaxSize(0.55f).background(colors.center, CircleShape))
        Icon(
            painterResource(kind.look.symbol), stringResource(level.title),
            Modifier.fillMaxSize(0.38f), tint = colors.symbol,
        )
    }
}

/** All badges: one row for each kind, one column for each level. */
@Composable
fun BadgeSection(statistics: Statistics, earned: List<Badge>) =
    Section(stringResource(R.string.badges, earned.size, BadgeKind.entries.size * Level.entries.size)) {
        val typography = MaterialTheme.typography
        Row {
            for (level in Level.entries) {
                OneLineText(
                    stringResource(level.title), Modifier.weight(1f),
                    typography.labelSmall.copy(textAlign = TextAlign.Center),
                )
            }
        }
        for (kind in BadgeKind.entries) {
            Text(stringResource(kind.look.title), Modifier.padding(top = 4.dp), style = typography.bodyMedium)
            val value = statistics.badgeValue(kind)
            val nextLevel = Level.entries.find { level -> earned.none { it.kind == kind && it.level == level } }
            Row {
                for (level in Level.entries) {
                    val badge = earned.find { it.kind == kind && it.level == level }
                    val goal = kind.goals[level.ordinal]
                    val isNext = level == nextLevel
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Medal(
                            kind, level, isEarned = badge != null, Modifier.size(58.dp),
                            progress = if (isNext) minOf(value, goal) / goal.toFloat() else null,
                        )
                        Text(if (kind == BadgeKind.IMPROVEMENT) "+$goal" else "$goal", style = typography.titleSmall)
                        OneLineText(
                            when {
                                badge != null -> badge.earnedOn.text()
                                isNext -> stringResource(R.string.progress, minOf(value, goal), goal)
                                else -> ""
                            },
                            Modifier.padding(horizontal = 2.dp),
                            typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        )
                    }
                }
            }
        }
    }

/**
 * Looks for new badges whenever the tasks have changed or a new day has begun, and celebrates them.
 *
 * A badge is only saved after its celebration. So if the last tick came from the widget or from a
 * notification, the user can still celebrate when the app is opened the next time.
 */
@Composable
fun Celebration(data: AppData, today: LocalDate) {
    var reached by remember { mutableStateOf(emptyList<Badge>()) }
    LaunchedEffect(data.tasks, today) {
        // With years of history this takes a moment. "Default" does it in the background, so the
        // screen does not freeze.
        reached = withContext(Dispatchers.Default) { Statistics(data.tasks, today).badges }
    }
    val new = reached.filter { badge -> data.badges.none { it.kind == badge.kind && it.level == badge.level } }
    if (new.isEmpty()) return

    val close = {
        reached = emptyList()
        Store.addBadges(new)
    }
    // The properties let the dialog fill the whole screen, also behind the status bar.
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier.fillMaxSize().background(Color(0xF0111418)).clickable(onClick = close),
            contentAlignment = Alignment.Center,
        ) {
            Confetti()
            // There can be many at once, for example after an import. Then show the best one of each kind.
            val best = new.groupBy { it.kind }.map { (_, badges) -> badges.maxBy { it.level } }
            val isSingle = best.size == 1
            val scale = remember { Animatable(0.3f) }
            LaunchedEffect(Unit) { scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val typography = MaterialTheme.typography
                for ((kind, level) in best) {
                    val size = if (isSingle) 160.dp else 72.dp
                    Medal(kind, level, isEarned = true, Modifier.scale(scale.value).size(size))
                    Text(
                        stringResource(kind.look.praise, kind.goals[level.ordinal]),
                        color = Color.White, textAlign = TextAlign.Center,
                        style = if (isSingle) typography.headlineSmall else typography.titleMedium,
                    )
                    Text(
                        stringResource(R.string.new_badge, stringResource(level.title)),
                        Modifier.padding(bottom = 16.dp),
                        color = Color.White, style = typography.bodyMedium,
                    )
                }
            }
        }
    }
}

/** Pieces of colored paper that fall from the top to the bottom of the screen, once. */
@Composable
private fun Confetti() {
    val colors = trafficLight() + Color.White + Color(0xFFA0CAFD) // the last one is a light blue
    // Runs from 0 to 1. If animations are turned off in Android, it is 1 right away: no confetti.
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) { time.animateTo(1f, tween(durationMillis = 4000, easing = LinearEasing)) }
    Canvas(Modifier.fillMaxSize()) {
        repeat(80) { number ->
            // Random(5) always gives the same numbers. So piece 5 stays on its path in every frame.
            val random = Random(number)
            val x = random.nextFloat() * size.width
            // All pieces start above the screen, some later than others, and end below it.
            val y = (time.value * 2.1f - 0.05f - random.nextFloat()) * size.height
            rotate(degrees = time.value * random.nextInt(-1500, 1500), pivot = Offset(x, y)) {
                drawRect(colors[number % colors.size], Offset(x, y), Size(7.dp.toPx(), 12.dp.toPx()))
            }
        }
    }
}
