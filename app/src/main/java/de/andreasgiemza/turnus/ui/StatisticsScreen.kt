package de.andreasgiemza.turnus.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.andreasgiemza.turnus.R
import de.andreasgiemza.turnus.data.Badge
import de.andreasgiemza.turnus.data.Comparison
import de.andreasgiemza.turnus.data.Result
import de.andreasgiemza.turnus.data.Score
import de.andreasgiemza.turnus.data.Statistics
import de.andreasgiemza.turnus.data.Task
import de.andreasgiemza.turnus.data.Trend
import de.andreasgiemza.turnus.data.averageDays
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** Am I getting more reliable? How the numbers are calculated is explained in Statistics.kt. */
@Composable
fun StatisticsScreen(tasks: List<Task>, badges: List<Badge>, today: LocalDate, onOpen: (Int) -> Unit) {
    // Only calculate everything again if the tasks or the day have changed.
    val statistics = remember(tasks, today) { Statistics(tasks, today) }
    Column(Modifier.fillMaxSize()) {
        TitleBar(stringResource(R.string.statistics))
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (statistics.allTime.total == 0) {
                Text(stringResource(R.string.no_statistics), Modifier.padding(16.dp), textAlign = TextAlign.Center)
                BadgeSection(statistics, badges)
                return@Column // everything below needs at least one result
            }
            ReliabilitySection(statistics)
            if (statistics.scoreByMonth.size > 1) DevelopmentSection(statistics)
            OverdueSection(statistics, today)
            // IntrinsicSize.Max makes both boxes as high as the higher one.
            Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
                StreakSection(statistics, Modifier.weight(1f).fillMaxHeight())
                ProblemChildSection(statistics, Modifier.weight(1f).fillMaxHeight())
            }
            BadgeSection(statistics, badges)
            CompletionsSection(statistics)
            RankingSection(statistics, onOpen)
        }
    }
}

/** The share of deadlines that were met, and whether that has become better. */
@Composable
private fun ReliabilitySection(statistics: Statistics) = Section(stringResource(R.string.reliability)) {
    val score = statistics.recent
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(score.reliabilityText(), style = MaterialTheme.typography.displayLarge)
        Column {
            Text(stringResource(R.string.deadlines_met, score.inTime, score.total))
            Text(stringResource(R.string.last_half_year), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    TrendLine(statistics.comparison)
    Text(stringResource(R.string.trend_explanation), style = MaterialTheme.typography.bodySmall)
}

/** The answer to the most interesting question. */
@Composable
private fun TrendLine(comparison: Comparison?) {
    if (comparison == null) {
        Text(stringResource(R.string.trend_unknown), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val points = abs(comparison.points)
    val (icon, text) = when (comparison.trend) {
        Trend.BETTER -> R.drawable.ic_trending_up to pluralStringResource(R.plurals.trend_better, points, points)
        Trend.SAME -> R.drawable.ic_trending_flat to stringResource(R.string.trend_same)
        Trend.WORSE -> R.drawable.ic_trending_down to pluralStringResource(R.plurals.trend_worse, points, points)
    }
    val color = when (comparison.trend) {
        Trend.BETTER -> trafficLightText()[0]
        Trend.SAME -> MaterialTheme.colorScheme.onSurface
        Trend.WORSE -> trafficLightText()[2]
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = color)
        Text(text, color = color, style = MaterialTheme.typography.titleSmall)
    }
}

/** The same share as a curve over the last twelve months. */
@Composable
private fun DevelopmentSection(statistics: Statistics) = Section(stringResource(R.string.development)) {
    val months = statistics.scoreByMonth
    DevelopmentChart(months.map { (_, score) -> score })
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(months.first().first.text(), style = MaterialTheme.typography.labelSmall)
        Text(months.last().first.text(), style = MaterialTheme.typography.labelSmall)
    }
    ResultLegend(statistics.recent)
    Text(stringResource(R.string.development_hint), style = MaterialTheme.typography.bodySmall)
}

/** A calendar with the number of overdue tasks on each day. */
@Composable
private fun OverdueSection(statistics: Statistics, today: LocalDate) =
    Section(stringResource(R.string.overdue_per_day)) {
        OverdueMap(statistics, today)
        val colors = overdueColors()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Legend(colors[0], stringResource(R.string.none))
            Legend(colors[1], "1")
            Legend(colors[2], stringResource(R.string.two_or_more))
        }
    }

/** How many deadlines in a row were met. */
@Composable
private fun StreakSection(statistics: Statistics, modifier: Modifier) =
    Section(stringResource(R.string.streak), modifier) {
        Text(statistics.streak.toString(), style = MaterialTheme.typography.headlineLarge)
        Text(
            stringResource(R.string.streak_hint, statistics.bestStreak),
            style = MaterialTheme.typography.bodySmall,
        )
    }

/** The task that was late most often. */
@Composable
private fun ProblemChildSection(statistics: Statistics, modifier: Modifier) =
    Section(stringResource(R.string.problem_child), modifier) {
        val (task, score) = statistics.problemChild ?: (null to null)
        Text(
            task?.name ?: stringResource(R.string.no_problem_child),
            maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge,
        )
        Text(
            if (score == null) stringResource(R.string.no_problem_child_hint)
            else stringResource(R.string.deadlines_met, score.inTime, score.total),
            style = MaterialTheme.typography.bodySmall,
        )
    }

/** How much was done, and how well it went from the first day until now. */
@Composable
private fun CompletionsSection(statistics: Statistics) = Section(stringResource(R.string.completions)) {
    Row {
        for ((number, text) in listOf(
            statistics.doneThisMonth to R.string.this_month,
            statistics.doneThisYear to R.string.this_year,
            statistics.doneInTotal to R.string.in_total,
        )) {
            Column(Modifier.weight(1f)) {
                Text(number.toString(), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(text), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    ShareBar(statistics.allTime)
    ResultLegend(statistics.allTime)
}

/** All tasks, the most reliable one first. A tap opens the details. */
@Composable
private fun RankingSection(statistics: Statistics, onOpen: (Int) -> Unit) =
    Section(stringResource(R.string.by_task)) {
        for ((task, score) in statistics.ranking) {
            Column(
                Modifier.fillMaxWidth().clickable { onOpen(task.id) }.padding(vertical = 8.dp),
                Arrangement.spacedBy(4.dp),
            ) {
                Row {
                    Text(task.name, Modifier.weight(1f))
                    Text(score.reliabilityText())
                }
                ShareBar(score)
                task.averageDays()?.let { average ->
                    Text(
                        stringResource(
                            R.string.planned_and_average,
                            task.interval.everyText(LocalResources.current), everyDaysText(average),
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }

/** Explains the three colors, together with their shares. */
@Composable
fun ResultLegend(score: Score) {
    val colors = trafficLight()
    val names = listOf(R.string.on_time, R.string.in_grace, R.string.late)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        for (result in Result.entries) {
            val name = stringResource(names[result.ordinal])
            Legend(colors[result.ordinal], "$name ${score.share(result).percentText()}")
        }
    }
}

/** For example "every 16 days". */
@Composable
fun everyDaysText(days: Int) = pluralStringResource(R.plurals.every_days, days, days)

/** Without any turns there is no percentage. */
fun Score.reliabilityText() = if (total == 0) "–" else reliability.percentText()

/** For example "Dec 2026". */
private fun YearMonth.text() = format(DateTimeFormatter.ofPattern("MMM yyyy"))
