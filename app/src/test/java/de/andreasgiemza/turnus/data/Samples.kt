package de.andreasgiemza.turnus.data

import java.time.LocalDate

// Small helpers that keep the tests short and readable.

fun day(text: String): LocalDate = LocalDate.parse(text)
fun span(text: String): Span = Span.parse(text)

/** A task that was done on the given days. */
fun task(
    interval: String,
    grace: String = "0 DAYS",
    vararg done: String,
    id: Int = 1,
    createdOn: String = done.first(),
) = Task(
    id = id,
    name = "Task $id",
    interval = span(interval),
    grace = span(grace),
    createdOn = day(createdOn),
    completions = done.map { Completion(day(it), span(interval), span(grace)) },
)
