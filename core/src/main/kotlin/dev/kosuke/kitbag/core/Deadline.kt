package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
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
import java.util.Locale
import java.util.UUID

/**
 * Paired alert configuration and resolved UTC firing timestamp.
 */
data class AlertFire(
    val alert: DeadlineAlert,
    val fire: Instant,
)

/**
 * Due-soon grouping bucket used in deadline overview screens.
 */
enum class DeadlineBucket {
    OVERDUE,
    TODAY,
    TOMORROW,
    THIS_WEEK,
    LATER,
}

/**
 * Deadlines belonging to a single [DeadlineBucket].
 */
data class DeadlineGroup(
    val bucket: DeadlineBucket,
    val deadlines: List<Deadline>,
)

/**
 * Student deadline entry with due date/time, completion status, alerts, and optional ICS source UID.
 */
@Serializable(with = DeadlineSerializer::class)
data class Deadline(
    val id: UUID = UUID.randomUUID(),
    val title: String,
    val kind: DeadlineKind = DeadlineKind.ASSIGNMENT,
    val courseID: UUID? = null,
    val date: LocalDate,
    val time: TimeOfDay? = null,
    val isDone: Boolean = false,
    val note: String = "",
    val alerts: List<DeadlineAlert> = DeadlineAlert.standard(kind),
    val sourceUID: String? = null,
) {
    /**
     * What to save from a form opened on [openedAs], when the deadline may have changed meanwhile (a notification's
     * or a widget's "Done"): what the form did not change stays as it is in [current].
     */
    fun savingOver(current: Deadline?, openedAs: Deadline): Deadline =
        if (current != null && isDone == openedAs.isDone) copy(isDone = current.isDone) else this

    fun dueInstant(zone: ZoneId): Instant {
        val effectiveTime = time ?: TimeOfDay.of(23, 59)
        return if (effectiveTime.minutes >= 1440) {
            date.addingDays(1).atStartOfDay(zone)
        } else {
            ZonedDateTime.of(
                date.toJavaLocalDate(),
                LocalTime.of(effectiveTime.hour, effectiveTime.minute),
                zone,
            ).toInstant()
        }
    }

    fun isOverdue(at: Instant, zone: ZoneId): Boolean =
        !isDone && at.isAfter(dueInstant(zone))

    fun alertDates(
        defaultTime: TimeOfDay = TimeOfDay.USUAL_REMINDER,
        zone: ZoneId,
    ): List<AlertFire> =
        alerts
            .map { alert ->
                AlertFire(
                    alert = alert,
                    fire = alert.fireDate(
                        dueDay = date,
                        dueTime = time,
                        defaultTime = defaultTime,
                        zone = zone,
                    ),
                )
            }
            .sortedBy { it.fire }
}

object DeadlineSerializer : KSerializer<Deadline> {
    private val alertsSerializer = ListSerializer(DeadlineAlert.serializer())

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Deadline") {
        element("id", UuidSerializer.descriptor)
        element<String>("title")
        element("kind", DeadlineKind.serializer().descriptor)
        element("courseID", UuidSerializer.descriptor, isOptional = true)
        element("date", LocalDate.serializer().descriptor)
        element("time", TimeOfDay.serializer().descriptor, isOptional = true)
        element<Boolean>("isDone")
        element<String>("note")
        element("alerts", alertsSerializer.descriptor)
        element<String>("sourceUID", isOptional = true)
    }

    override fun serialize(encoder: Encoder, value: Deadline) {
        encoder.encodeStructure(descriptor) {
            encodeSerializableElement(descriptor, 0, UuidSerializer, value.id)
            encodeStringElement(descriptor, 1, value.title)
            encodeSerializableElement(descriptor, 2, DeadlineKind.serializer(), value.kind)
            if (value.courseID != null) {
                encodeSerializableElement(descriptor, 3, UuidSerializer, value.courseID)
            }
            encodeSerializableElement(descriptor, 4, LocalDate.serializer(), value.date)
            if (value.time != null) {
                encodeSerializableElement(descriptor, 5, TimeOfDay.serializer(), value.time)
            }
            encodeBooleanElement(descriptor, 6, value.isDone)
            encodeStringElement(descriptor, 7, value.note)
            encodeSerializableElement(descriptor, 8, alertsSerializer, value.alerts)
            if (value.sourceUID != null) {
                encodeStringElement(descriptor, 9, value.sourceUID)
            }
        }
    }

    override fun deserialize(decoder: Decoder): Deadline {
        val (obj, json) = decoder.asJsonObject("Deadline")
        val id = obj.optionalUuid("id") ?: UUID.randomUUID()
        val title = obj.requireString("title")
        val kind = obj.decodeOrNull("kind", json, DeadlineKind.serializer())
            ?: DeadlineKind.ASSIGNMENT
        val courseID = obj.optionalUuid("courseID")
        val date = obj.decodeOrNull("date", json, LocalDate.serializer())
            ?: throw SerializationException("Missing required 'date' in Deadline")
        val time = obj.decodeOrNull("time", json, TimeOfDay.serializer())
        val isDone = obj.optionalBoolean("isDone") ?: false
        val note = obj.optionalString("note") ?: ""
        val decodedAlerts = obj.decodeOrNull("alerts", json, alertsSerializer)
        val alerts = decodedAlerts
            ?: obj.decodeOrNull("reminder", json, ReminderLead.serializer())?.alerts
            ?: ReminderLead.DAY_BEFORE.alerts
        val sourceUID = obj.optionalString("sourceUID")
        return Deadline(
            id = id,
            title = title,
            kind = kind,
            courseID = courseID,
            date = date,
            time = time,
            isDone = isDone,
            note = note,
            alerts = alerts,
            sourceUID = sourceUID,
        )
    }
}

/**
 * Collection of [Deadline] entries with chronological querying, bucketing, mutation helpers,
 * and deterministic v1 JSON file persistence.
 */
@Serializable(with = DeadlineBookSerializer::class)
data class DeadlineBook(
    val deadlines: List<Deadline> = emptyList(),
) {
    fun on(day: LocalDate, zone: ZoneId): List<Deadline> =
        deadlines
            .filter { it.date == day }
            .sortedWith(deadlineOrder(zone))

    fun upcoming(after: Instant, zone: ZoneId): List<Deadline> =
        deadlines
            .filter { !it.isDone && !it.isOverdue(after, zone) }
            .sortedWith(deadlineOrder(zone))

    fun overdue(at: Instant, zone: ZoneId): List<Deadline> =
        deadlines
            .filter { it.isOverdue(at, zone) }
            .sortedWith(deadlineOrder(zone))

    fun done(zone: ZoneId): List<Deadline> =
        deadlines
            .filter { it.isDone }
            .sortedWith(deadlineOrder(zone))
            .reversed()

    fun bucket(deadline: Deadline, now: Instant, zone: ZoneId): DeadlineBucket {
        if (deadline.isOverdue(now, zone)) return DeadlineBucket.OVERDUE
        val today = LocalDate.from(now, zone)
        val days = deadline.date.daysSince(today)
        return when {
            days <= 0 -> DeadlineBucket.TODAY
            days == 1 -> DeadlineBucket.TOMORROW
            days <= 14 -> DeadlineBucket.THIS_WEEK
            else -> DeadlineBucket.LATER
        }
    }

    fun grouped(now: Instant, zone: ZoneId): List<DeadlineGroup> {
        val groupedMap = deadlines
            .filterNot { it.isDone }
            .sortedWith(deadlineOrder(zone))
            .groupBy { bucket(it, now, zone) }
        return DeadlineBucket.entries.mapNotNull { b ->
            val items = groupedMap[b]
            if (items.isNullOrEmpty()) null else DeadlineGroup(bucket = b, deadlines = items)
        }
    }

    fun openKinds(day: LocalDate): List<DeadlineKind> =
        deadlines
            .filter { !it.isDone && it.date == day }
            .map { it.kind }

    fun hasDeadlines(day: LocalDate): Boolean =
        deadlines.any { it.date == day }

    fun upserted(deadline: Deadline): DeadlineBook {
        val idx = deadlines.indexOfFirst { it.id == deadline.id }
        val next = if (idx >= 0) {
            deadlines.toMutableList().apply { set(idx, deadline) }
        } else {
            deadlines + deadline
        }
        return copy(deadlines = next)
    }

    fun deadline(id: UUID): Deadline? =
        deadlines.firstOrNull { it.id == id }

    fun removed(id: UUID): DeadlineBook =
        copy(deadlines = deadlines.filterNot { it.id == id })

    fun fileData(): ByteArray {
        val element = CoreJson.json.encodeToJsonElement(DeadlineBook.serializer(), this)
        return CoreJson.encodeDeterministicPrettyBytes(element)
    }

    private fun deadlineOrder(zone: ZoneId): Comparator<Deadline> =
        compareBy<Deadline>(
            { it.dueInstant(zone) },
            { it.title.lowercase(Locale.ROOT) },
            { it.title },
        )

    companion object {
        const val FILE_VERSION: Int = 1

        fun fromFileData(data: ByteArray): DeadlineBook =
            CoreJson.json.decodeFromString(DeadlineBook.serializer(), data.toString(Charsets.UTF_8))
    }
}

object DeadlineBookSerializer : KSerializer<DeadlineBook> {
    private val deadlinesSerializer = ListSerializer(Deadline.serializer())

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("DeadlineBook") {
        element<Int>("version")
        element("deadlines", deadlinesSerializer.descriptor)
    }

    override fun serialize(encoder: Encoder, value: DeadlineBook) {
        encoder.encodeStructure(descriptor) {
            encodeIntElement(descriptor, 0, DeadlineBook.FILE_VERSION)
            encodeSerializableElement(descriptor, 1, deadlinesSerializer, value.deadlines)
        }
    }

    override fun deserialize(decoder: Decoder): DeadlineBook {
        val (obj, json) = decoder.asJsonObject("DeadlineBook")
        val deadlines = obj.decodeOrNull("deadlines", json, deadlinesSerializer) ?: emptyList()
        return DeadlineBook(deadlines = deadlines)
    }
}
