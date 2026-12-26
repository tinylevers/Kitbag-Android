package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.encodeStructure
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

/**
 * Default morning reminder time (9:00 AM) for all-day deadlines and follow-up notifications.
 */
val TimeOfDay.Companion.USUAL_REMINDER: TimeOfDay
    get() = TimeOfDay.of(9, 0)

/**
 * Category of an academic [Deadline].
 */
@Serializable(with = DeadlineKindSerializer::class)
enum class DeadlineKind(val rawValue: String) {
    ASSIGNMENT("assignment"),
    EXAM("exam"),
    QUIZ("quiz"),
    PROJECT("project"),
    OTHER("other"),
    ;

    companion object {
        fun fromRawValue(rawValue: String): DeadlineKind? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

object DeadlineKindSerializer : KSerializer<DeadlineKind> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("DeadlineKind", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: DeadlineKind) {
        encoder.encodeString(value.rawValue)
    }

    override fun deserialize(decoder: Decoder): DeadlineKind {
        val raw = decoder.decodeString()
        return DeadlineKind.fromRawValue(raw)
            ?: throw SerializationException("Unknown DeadlineKind: $raw")
    }
}

/**
 * Legacy single-choice reminder preference decoded from older Kitbag deadline files.
 */
@Serializable(with = ReminderLeadSerializer::class)
enum class ReminderLead(val rawValue: String) {
    NONE("none"),
    AT_DUE("atDue"),
    HOUR_BEFORE("hourBefore"),
    DAY_BEFORE("dayBefore"),
    TWO_DAYS_BEFORE("twoDaysBefore"),
    ;

    val alerts: List<DeadlineAlert>
        get() = when (this) {
            NONE -> emptyList()
            AT_DUE -> listOf(DeadlineAlert.minutes(0))
            HOUR_BEFORE -> listOf(DeadlineAlert.hours(1))
            DAY_BEFORE -> listOf(DeadlineAlert.days(1))
            TWO_DAYS_BEFORE -> listOf(DeadlineAlert.days(2))
        }

    companion object {
        fun fromRawValue(rawValue: String): ReminderLead? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

object ReminderLeadSerializer : KSerializer<ReminderLead> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("ReminderLead", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ReminderLead) {
        encoder.encodeString(value.rawValue)
    }

    override fun deserialize(decoder: Decoder): ReminderLead {
        val raw = decoder.decodeString()
        return ReminderLead.fromRawValue(raw)
            ?: throw SerializationException("Unknown ReminderLead: $raw")
    }
}

/**
 * Lead-time offset for a [Deadline] notification, supporting whole-day DST-preserving reminders
 * and optional clock overrides for all-day deadlines.
 */
@Serializable(with = DeadlineAlertSerializer::class)
class DeadlineAlert(
    amount: Int,
    val unit: Unit,
    val timeOfDay: TimeOfDay? = null,
    /** Kept so that a file read and written again is the same to the iOS app; it plays no part in equality here. */
    val id: UUID = UUID.randomUUID(),
) {
    @Serializable(with = DeadlineAlertUnitSerializer::class)
    enum class Unit(
        val rawValue: String,
        val isWholeDays: Boolean,
        val minutesPerUnit: Int,
    ) {
        MINUTES("minutes", isWholeDays = false, minutesPerUnit = 1),
        HOURS("hours", isWholeDays = false, minutesPerUnit = 60),
        DAYS("days", isWholeDays = true, minutesPerUnit = 1440),
        WEEKS("weeks", isWholeDays = true, minutesPerUnit = 10080),
        ;

        companion object {
            fun fromRawValue(rawValue: String): Unit? =
                entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
        }
    }

    val amount: Int = maxOf(0, amount)

    val leadMinutes: Int
        get() = this.amount * unit.minutesPerUnit

    val signature: String
        get() = "$leadMinutes|${timeOfDay?.minutes ?: -1}"

    fun fireDate(
        dueDay: LocalDate,
        dueTime: TimeOfDay?,
        defaultTime: TimeOfDay = TimeOfDay.USUAL_REMINDER,
        zone: ZoneId,
    ): Instant {
        if (dueTime != null) {
            val baseZdt = if (dueTime.minutes >= 1440) {
                dueDay.addingDays(1).toJavaLocalDate().atStartOfDay(zone)
            } else {
                ZonedDateTime.of(
                    dueDay.toJavaLocalDate(),
                    LocalTime.of(dueTime.hour, dueTime.minute),
                    zone,
                )
            }
            val shifted = when (unit) {
                Unit.MINUTES -> baseZdt.minusMinutes(amount.toLong())
                Unit.HOURS -> baseZdt.minusHours(amount.toLong())
                Unit.DAYS -> baseZdt.minusDays(amount.toLong())
                Unit.WEEKS -> baseZdt.minusWeeks(amount.toLong())
            }
            return shifted.toInstant()
        }

        val dayOffset = when (unit) {
            Unit.MINUTES, Unit.HOURS -> 0
            Unit.DAYS -> amount
            Unit.WEEKS -> 7 * amount
        }
        val targetDay = dueDay.addingDays(-dayOffset)
        val t = timeOfDay ?: defaultTime
        return ZonedDateTime.of(
            targetDay.toJavaLocalDate(),
            LocalTime.of(minOf(t.hour, 23), t.minute),
            zone,
        ).toInstant()
    }

    fun copy(
        amount: Int = this.amount,
        unit: Unit = this.unit,
        timeOfDay: TimeOfDay? = this.timeOfDay,
    ): DeadlineAlert = DeadlineAlert(
        amount = amount,
        unit = unit,
        timeOfDay = timeOfDay,
        id = id,
    )

    override fun equals(other: Any?): Boolean =
        this === other || (
            other is DeadlineAlert &&
                amount == other.amount &&
                unit == other.unit &&
                timeOfDay == other.timeOfDay
            )

    override fun hashCode(): Int {
        var result = amount
        result = 31 * result + unit.hashCode()
        result = 31 * result + (timeOfDay?.hashCode() ?: 0)
        return result
    }

    override fun toString(): String =
        "DeadlineAlert(amount=$amount, unit=$unit, timeOfDay=$timeOfDay)"

    companion object {
        fun minutes(amount: Int): DeadlineAlert = DeadlineAlert(amount, Unit.MINUTES)

        fun hours(amount: Int): DeadlineAlert = DeadlineAlert(amount, Unit.HOURS)

        fun days(amount: Int, at: TimeOfDay? = null): DeadlineAlert =
            DeadlineAlert(amount, Unit.DAYS, at)

        fun weeks(amount: Int, at: TimeOfDay? = null): DeadlineAlert =
            DeadlineAlert(amount, Unit.WEEKS, at)

        fun standard(kind: DeadlineKind): List<DeadlineAlert> = when (kind) {
            DeadlineKind.ASSIGNMENT -> listOf(days(1), hours(3))
            DeadlineKind.EXAM -> listOf(weeks(1), days(1), hours(1))
            DeadlineKind.QUIZ -> listOf(days(1), hours(1))
            DeadlineKind.PROJECT -> listOf(weeks(1), days(1))
            DeadlineKind.OTHER -> listOf(days(1))
        }

        fun normalized(alerts: List<DeadlineAlert>, hasTime: Boolean? = null): List<DeadlineAlert> {
            val seen = HashSet<String>()
            val result = ArrayList<DeadlineAlert>(alerts.size)
            for (alert in alerts) {
                val adjusted = when (hasTime) {
                    false -> if (alert.unit.isWholeDays) {
                        alert
                    } else {
                        alert.copy(amount = 0, unit = Unit.DAYS)
                    }
                    true -> alert.copy(timeOfDay = null)
                    null -> alert
                }
                if (seen.add(adjusted.signature)) {
                    result.add(adjusted)
                }
            }
            return result.sortedWith(
                compareByDescending<DeadlineAlert> { it.leadMinutes }
                    .thenBy { it.timeOfDay?.minutes ?: -1 },
            )
        }
    }
}

object DeadlineAlertUnitSerializer : KSerializer<DeadlineAlert.Unit> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("DeadlineAlert.Unit", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: DeadlineAlert.Unit) {
        encoder.encodeString(value.rawValue)
    }

    override fun deserialize(decoder: Decoder): DeadlineAlert.Unit {
        val raw = decoder.decodeString()
        return DeadlineAlert.Unit.fromRawValue(raw)
            ?: throw SerializationException("Unknown DeadlineAlert.Unit: $raw")
    }
}

object DeadlineAlertSerializer : KSerializer<DeadlineAlert> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("DeadlineAlert") {
        element<Int>("amount")
        element("unit", DeadlineAlert.Unit.serializer().descriptor)
        element("timeOfDay", TimeOfDay.serializer().descriptor, isOptional = true)
        element("id", UuidSerializer.descriptor, isOptional = true)
    }

    override fun serialize(encoder: Encoder, value: DeadlineAlert) {
        encoder.encodeStructure(descriptor) {
            encodeSerializableElement(descriptor, 3, UuidSerializer, value.id)
            encodeIntElement(descriptor, 0, value.amount)
            encodeSerializableElement(descriptor, 1, DeadlineAlert.Unit.serializer(), value.unit)
            if (value.timeOfDay != null) {
                encodeSerializableElement(descriptor, 2, TimeOfDay.serializer(), value.timeOfDay)
            }
        }
    }

    override fun deserialize(decoder: Decoder): DeadlineAlert {
        val (obj, json) = decoder.asJsonObject("DeadlineAlert")
        val amount = obj.optionalInt("amount")
            ?: throw SerializationException("Missing required 'amount' in DeadlineAlert")
        val unit = obj.decodeOrNull("unit", json, DeadlineAlert.Unit.serializer())
            ?: throw SerializationException("Missing required 'unit' in DeadlineAlert")
        val timeOfDay = obj.decodeOrNull("timeOfDay", json, TimeOfDay.serializer())
        val id = obj.optionalUuid("id") ?: UUID.randomUUID()
        return DeadlineAlert(amount = amount, unit = unit, timeOfDay = timeOfDay, id = id)
    }
}
