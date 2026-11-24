package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/**
 * ISO 8601 weekday (Monday=1..Sunday=7) with name/integer JSON codec and calendar symbol indexing.
 */
@Serializable(with = WeekdaySerializer::class)
enum class Weekday(
    val rawValue: Int,
    val fileName: String,
) {
    MONDAY(1, "monday"),
    TUESDAY(2, "tuesday"),
    WEDNESDAY(3, "wednesday"),
    THURSDAY(4, "thursday"),
    FRIDAY(5, "friday"),
    SATURDAY(6, "saturday"),
    SUNDAY(7, "sunday"),
    ;

    /** Zero-based Sunday-first index (Sunday=0, Monday=1..Saturday=6). */
    val calendarSymbolIndex: Int
        get() = rawValue % 7

    fun toJavaDayOfWeek(): DayOfWeek = DayOfWeek.of(rawValue)

    companion object {
        val schoolWeek: List<Weekday> = listOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY)

        fun fromRawValue(rawValue: Int): Weekday? =
            entries.firstOrNull { it.rawValue == rawValue }

        fun fromFileName(name: String): Weekday? =
            entries.firstOrNull { it.fileName.equals(name, ignoreCase = true) }

        fun from(dayOfWeek: DayOfWeek): Weekday =
            fromRawValue(dayOfWeek.value)
                ?: throw IllegalArgumentException("Unexpected DayOfWeek: $dayOfWeek")

        fun from(instant: Instant, zone: ZoneId): Weekday =
            from(instant.atZone(zone).dayOfWeek)
    }
}

/**
 * Serializes [Weekday] as lowercase [Weekday.fileName] and deserializes from case-insensitive names or integers 1..7.
 */
object WeekdaySerializer : KSerializer<Weekday> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("Weekday", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Weekday) {
        encoder.encodeString(value.fileName)
    }

    override fun deserialize(decoder: Decoder): Weekday {
        if (decoder is JsonDecoder) {
            val element = decoder.decodeJsonElement()
            val primitive = element as? JsonPrimitive
                ?: throw SerializationException("Expected string or integer for Weekday, got $element")
            if (primitive.isString) {
                return Weekday.fromFileName(primitive.content)
                    ?: throw SerializationException("Invalid weekday name: ${primitive.content}")
            }
            val rawValue = primitive.intOrNull
                ?: throw SerializationException("Invalid weekday integer: ${primitive.content}")
            return Weekday.fromRawValue(rawValue)
                ?: throw SerializationException("Weekday out of range 1..7: $rawValue")
        }
        val raw = decoder.decodeString()
        return Weekday.fromFileName(raw)
            ?: raw.toIntOrNull()?.let { Weekday.fromRawValue(it) }
            ?: throw SerializationException("Invalid weekday: $raw")
    }
}
