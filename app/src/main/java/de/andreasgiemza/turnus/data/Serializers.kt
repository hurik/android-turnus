package de.andreasgiemza.turnus.data

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/*
 * JSON knows text and numbers, but no dates. These helpers store our values as readable text,
 * for example "2026-12-25", "18:00" or "2 WEEKS".
 */

/** Writes a value with its toString() function and reads it back with [parse]. */
abstract class TextSerializer<T : Any>(name: String, private val parse: (String) -> T) : KSerializer<T> {
    override val descriptor = PrimitiveSerialDescriptor(name, PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: T) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder) = parse(decoder.decodeString())
}

object DateSerializer : TextSerializer<LocalDate>("date", { LocalDate.parse(it) })
object DateTimeSerializer : TextSerializer<LocalDateTime>("dateTime", { LocalDateTime.parse(it) })
object TimeSerializer : TextSerializer<LocalTime>("time", { LocalTime.parse(it) })
object SpanSerializer : TextSerializer<Span>("span", { Span.parse(it) })
