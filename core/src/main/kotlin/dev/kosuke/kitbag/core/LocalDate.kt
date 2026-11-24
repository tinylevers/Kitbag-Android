package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Timezone-independent Gregorian calendar day (YYYY-MM-DD) with strict parser, day arithmetic, and string JSON codec.
 */
@Serializable(with = LocalDateSerializer::class)
data class LocalDate(
    val year: Int,
    val month: Int,
    val day: Int,
) : Comparable<LocalDate> {

    val text: String
        get() = "%04d-%02d-%02d".format(Locale.ROOT, year, month, day)

    fun toJavaLocalDate(): java.time.LocalDate =
        java.time.LocalDate.of(year, month, day)

    fun atStartOfDay(zone: ZoneId): Instant =
        toJavaLocalDate().atStartOfDay(zone).toInstant()

    fun addingDays(days: Int): LocalDate =
        from(toJavaLocalDate().plusDays(days.toLong()))

    fun daysSince(other: LocalDate): Int =
        ChronoUnit.DAYS.between(other.toJavaLocalDate(), toJavaLocalDate()).toInt()

    fun weekday(): Weekday =
        Weekday.from(toJavaLocalDate().dayOfWeek)

    override fun compareTo(other: LocalDate): Int =
        compareValuesBy(this, other, LocalDate::year, LocalDate::month, LocalDate::day)

    companion object {
        fun from(javaDate: java.time.LocalDate): LocalDate =
            LocalDate(javaDate.year, javaDate.monthValue, javaDate.dayOfMonth)

        fun from(instant: Instant, zone: ZoneId): LocalDate =
            from(instant.atZone(zone).toLocalDate())

        fun parse(text: String): LocalDate? {
            val parts = text.split('-')
            if (parts.size != 3) return null
            val (yPart, mPart, dPart) = parts
            if (yPart.length != 4 || mPart.length != 2 || dPart.length != 2) return null
            if (!yPart.all { it in '0'..'9' } ||
                !mPart.all { it in '0'..'9' } ||
                !dPart.all { it in '0'..'9' }
            ) {
                return null
            }

            val y = yPart.toIntOrNull() ?: return null
            val m = mPart.toIntOrNull() ?: return null
            val d = dPart.toIntOrNull() ?: return null
            return try {
                from(java.time.LocalDate.of(y, m, d))
            } catch (_: DateTimeException) {
                null
            }
        }
    }
}

/**
 * Serializes [LocalDate] as strict `"YYYY-MM-DD"` strings.
 */
object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDate) {
        encoder.encodeString(value.text)
    }

    override fun deserialize(decoder: Decoder): LocalDate {
        val raw = decoder.decodeString()
        return LocalDate.parse(raw)
            ?: throw SerializationException("Invalid LocalDate: $raw")
    }
}
