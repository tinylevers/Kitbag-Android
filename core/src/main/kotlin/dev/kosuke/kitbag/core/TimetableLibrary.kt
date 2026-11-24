package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.encodeStructure
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * Multi-term timetable collection supporting ordering, active term selection, updates,
 * continuing course templates, and deterministic v1 JSON persistence.
 */
@Serializable(with = TimetableLibrarySerializer::class)
data class TimetableLibrary(
    val timetables: List<Timetable> = emptyList(),
    val preferredID: UUID? = null,
) {
    val ordered: List<Timetable>
        get() = timetables.sortedWith { lhs, rhs ->
            when {
                lhs.startDate != null && rhs.startDate != null -> rhs.startDate.compareTo(lhs.startDate)
                lhs.startDate != null -> -1
                rhs.startDate != null -> 1
                else -> {
                    val yearCmp = (rhs.year ?: 0).compareTo(lhs.year ?: 0)
                    if (yearCmp != 0) {
                        yearCmp
                    } else {
                        (rhs.season?.rawValue ?: "").compareTo(lhs.season?.rawValue ?: "")
                    }
                }
            }
        }

    fun active(on: Instant, zone: ZoneId): Timetable? =
        active(on = LocalDate.from(on, zone))

    fun active(on: LocalDate): Timetable? {
        val sorted = ordered
        val nonGradesOnly = sorted.filterNot { it.isGradesOnly }
        val pool = nonGradesOnly.ifEmpty { sorted }
        if (pool.isEmpty()) return null

        pool.firstOrNull { it.hasDates && it.contains(on) }?.let { return it }
        pool.firstOrNull { it.hasDates && (it.startDate ?: on) <= on }?.let { return it }
        if (preferredID != null) {
            pool.firstOrNull { it.id == preferredID }?.let { return it }
        }
        return pool.firstOrNull()
    }

    fun timetable(id: UUID): Timetable? =
        timetables.firstOrNull { it.id == id }

    fun upserted(timetable: Timetable): TimetableLibrary {
        val index = timetables.indexOfFirst { it.id == timetable.id }
        val next = if (index >= 0) {
            timetables.toMutableList().apply { set(index, timetable) }
        } else {
            timetables + timetable
        }
        return copy(timetables = next)
    }

    fun removed(id: UUID): TimetableLibrary {
        val next = timetables.filterNot { it.id == id }
        val nextPreferred = if (preferredID == id) null else preferredID
        return copy(timetables = next, preferredID = nextPreferred)
    }

    fun continuing(from: Timetable): List<Course> =
        from.courses.map { course ->
            course.copy(
                id = UUID.randomUUID(),
                meetings = course.meetings.map { meeting ->
                    meeting.copy(id = UUID.randomUUID())
                },
                grade = null,
            )
        }

    fun fileData(): ByteArray {
        val element = CoreJson.json.encodeToJsonElement(TimetableLibrary.serializer(), this)
        return CoreJson.encodeDeterministicPrettyBytes(element)
    }

    companion object {
        const val FILE_VERSION: Int = 1

        fun fromFileData(data: ByteArray): TimetableLibrary =
            CoreJson.json.decodeFromString(TimetableLibrary.serializer(), data.toString(Charsets.UTF_8))
    }
}

object TimetableLibrarySerializer : KSerializer<TimetableLibrary> {
    private val timetablesSerializer = ListSerializer(Timetable.serializer())

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("TimetableLibrary") {
        element<Int>("version")
        element("timetables", timetablesSerializer.descriptor)
        element("preferredID", UuidSerializer.descriptor, isOptional = true)
    }

    override fun serialize(encoder: Encoder, value: TimetableLibrary) {
        encoder.encodeStructure(descriptor) {
            encodeIntElement(descriptor, 0, TimetableLibrary.FILE_VERSION)
            encodeSerializableElement(descriptor, 1, timetablesSerializer, value.timetables)
            if (value.preferredID != null) {
                encodeSerializableElement(descriptor, 2, UuidSerializer, value.preferredID)
            }
        }
    }

    override fun deserialize(decoder: Decoder): TimetableLibrary {
        val (obj, json) = decoder.asJsonObject("TimetableLibrary")
        return TimetableLibrary(
            timetables = obj.decodeOrNull("timetables", json, timetablesSerializer) ?: emptyList(),
            preferredID = obj.optionalUuid("preferredID"),
        )
    }
}
