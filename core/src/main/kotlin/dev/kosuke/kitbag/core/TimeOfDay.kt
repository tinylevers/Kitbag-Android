package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.util.Locale

/**
 * Minute-precision 24-hour time of day (0..1440) with strict parser, 12-hour/24-hour formatting, and string JSON codec.
 */
@Serializable(with = TimeOfDaySerializer::class)
class TimeOfDay private constructor(
    val minutes: Int,
) : Comparable<TimeOfDay> {

    constructor(hour: Int, minute: Int) : this(clampMinutes(hour, minute))

    val hour: Int
        get() = minutes / 60

    val minute: Int
        get() = minutes % 60

    val text: String
        get() = "%d:%02d".format(Locale.ROOT, hour, minute)

    val twelveHourText: String
        get() {
            val h = if (hour % 12 == 0) 12 else hour % 12
            return "%d:%02d".format(Locale.ROOT, h, minute)
        }

    fun copy(minutes: Int = this.minutes): TimeOfDay = ofMinutes(minutes)

    override fun compareTo(other: TimeOfDay): Int = minutes.compareTo(other.minutes)

    override fun equals(other: Any?): Boolean =
        this === other || (other is TimeOfDay && minutes == other.minutes)

    override fun hashCode(): Int = minutes

    override fun toString(): String = text

    companion object {
        private const val MIN_MINUTES = 0
        private const val MAX_MINUTES = 1440

        fun of(hour: Int, minute: Int = 0): TimeOfDay =
            TimeOfDay(clampMinutes(hour, minute))

        private fun clampMinutes(hour: Int, minute: Int): Int =
            (hour.toLong() * 60L + minute.toLong())
                .coerceIn(MIN_MINUTES.toLong(), MAX_MINUTES.toLong())
                .toInt()

        fun ofMinutes(minutes: Int): TimeOfDay =
            TimeOfDay(minutes.coerceIn(MIN_MINUTES, MAX_MINUTES))

        fun parse(text: String): TimeOfDay? {
            val parts = text.split(':')
            if (parts.size != 2) return null
            val hourPart = parts[0]
            val minutePart = parts[1]
            if (hourPart.length !in 1..2 || minutePart.length != 2) return null
            if (!hourPart.all { it in '0'..'9' } || !minutePart.all { it in '0'..'9' }) return null

            val hour = hourPart.toIntOrNull() ?: return null
            val minute = minutePart.toIntOrNull() ?: return null
            if (hour !in 0..24 || minute !in 0..59) return null

            val total = hour * 60 + minute
            if (total > MAX_MINUTES) return null
            return TimeOfDay(total)
        }
    }
}

/**
 * Serializes [TimeOfDay] as `"H:MM"` / `"HH:MM"` string and rejects malformed time strings.
 */
object TimeOfDaySerializer : KSerializer<TimeOfDay> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("TimeOfDay", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: TimeOfDay) {
        encoder.encodeString(value.text)
    }

    override fun deserialize(decoder: Decoder): TimeOfDay {
        val raw = decoder.decodeString()
        return TimeOfDay.parse(raw)
            ?: throw SerializationException("Invalid TimeOfDay: $raw")
    }
}
