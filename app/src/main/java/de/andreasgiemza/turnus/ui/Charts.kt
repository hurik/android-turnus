package de.andreasgiemza.turnus.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.dp
import de.andreasgiemza.turnus.data.Result
import de.andreasgiemza.turnus.data.Score
import de.andreasgiemza.turnus.data.Statistics
import de.andreasgiemza.turnus.data.Turn
import de.andreasgiemza.turnus.data.daysUntil
import java.time.LocalDate
import java.time.format.TextStyle

/*
 * All charts of the app. They are drawn on a "Canvas", an empty area on which we can place
 * rectangles and paths. That is less work than it sounds, and saves a library for charts.
 */

/** The number of days a turn needs in the chart: the grace period, or more if the task is late. */
val Turn.chartDays get() = maxOf(start.daysUntil(deadline), days)

/**
 * One turn of a task as a bar: green until the due date, orange in the grace period and red after
 * it. The strong part is in the past, the pale part is still to come.
 *
 * [daysInWidth] is the number of days that fill the whole width.
 */
@Composable
fun Timeline(turn: Turn, modifier: Modifier = Modifier, daysInWidth: Int = turn.chartDays) {
    val (green, orange, red) = trafficLight()
    val due = turn.start.daysUntil(turn.dueOn)
    val deadline = turn.start.daysUntil(turn.deadline)
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val dayWidth = size.width / daysInWidth

        fun part(from: Int, to: Int, color: Color) {
            if (to > from) drawRect(color, Offset(from * dayWidth, 0f), Size((to - from) * dayWidth, size.height))
        }

        val corner = CornerRadius(size.height / 2)
        val bar = RoundRect(0f, 0f, turn.chartDays * dayWidth, size.height, corner)
        clipPath(Path().apply { addRoundRect(bar) }) {
            part(0, due, green.copy(alpha = PALE))
            part(due, deadline, orange.copy(alpha = PALE))
            part(0, minOf(turn.days, due), green)
            part(due, minOf(turn.days, deadline), orange)
            part(deadline, turn.days, red)
        }
    }
}

/** How often a task was done on time, in the grace period and too late, as a bar in three colors. */
@Composable
fun ShareBar(score: Score, modifier: Modifier = Modifier) {
    val colors = trafficLight()
    Row(
        modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (result in Result.entries.filter { score.count(it) > 0 }) {
            Box(Modifier.weight(score.share(result)).fillMaxHeight().background(colors[result.ordinal]))
        }
    }
}

/** How the shares have changed over time, needs at least two [scores]. The more green, the better. */
@Composable
fun DevelopmentChart(scores: List<Score>, modifier: Modifier = Modifier) {
    val (green, orange, red) = trafficLight()
    Canvas(modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(8.dp))) {
        drawRect(red)
        drawArea(scores.map { it.reliability }, orange)
        drawArea(scores.map { it.share(Result.ON_TIME) }, green)
    }
}

/** Fills the area below a line. The [values] go from 0 (bottom) to 1 (top), and there are at least two. */
private fun DrawScope.drawArea(values: List<Float>, color: Color) {
    val path = Path()
    path.moveTo(0f, size.height)
    values.forEachIndexed { index, value ->
        path.lineTo(size.width * index / values.lastIndex, size.height * (1 - value))
    }
    path.lineTo(size.width, size.height)
    drawPath(path, color)
}

/** One line per month with a small square for every day. The more tasks were overdue, the redder. */
@Composable
fun OverdueMap(statistics: Statistics, today: LocalDate, modifier: Modifier = Modifier) {
    val colors = overdueColors()
    val unknown = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(modifier) {
        for (month in statistics.months) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OneLineText(
                    month.month.getDisplayName(TextStyle.SHORT, LocalLocale.current.platformLocale),
                    Modifier.width(36.dp).padding(end = 2.dp), MaterialTheme.typography.labelSmall,
                )
                Canvas(Modifier.weight(1f).height(9.dp)) {
                    val step = size.width / 31
                    val square = Size(step - 1.5.dp.toPx(), size.height)
                    for (day in 1..month.lengthOfMonth()) {
                        val date = month.atDay(day)
                        if (date > today) break
                        val overdue = statistics.overdueByDay[date] ?: 0
                        val color = when {
                            overdue > 0 -> colors[minOf(overdue, 2)]
                            date < statistics.firstDay -> unknown
                            else -> colors[0]
                        }
                        drawRoundRect(color, Offset((day - 1) * step, 0f), square, CornerRadius(2.dp.toPx()))
                    }
                }
            }
        }
    }
}

/** The colors of the squares for no, one, and two or more overdue tasks. */
@Composable
fun overdueColors(): List<Color> {
    val (green, _, red) = trafficLight()
    return listOf(green.copy(alpha = 0.4f), red.copy(alpha = 0.6f), red)
}

/** Explains a color: a small square and a text. */
@Composable
fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).background(color, RoundedCornerShape(2.dp)))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

private const val PALE = 0.25f
