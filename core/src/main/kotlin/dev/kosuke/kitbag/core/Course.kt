package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.encodeStructure
import java.util.UUID

/**
 * Palette color assigned to a [Course].
 */
@Serializable(with = CourseColorSerializer::class)
enum class CourseColor(val rawValue: String) {
    LAVENDER("lavender"),
    PERIWINKLE("periwinkle"),
    MINT("mint"),
    ROSE("rose"),
    PEACH("peach"),
    BUTTER("butter"),
    SKY("sky"),
    SAGE("sage"),
    ;

    companion object {
        val COBALT: CourseColor
            get() = PERIWINKLE

        fun fromRawValue(rawValue: String): CourseColor? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

object CourseColorSerializer : KSerializer<CourseColor> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("CourseColor", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: CourseColor) {
        encoder.encodeString(value.rawValue)
    }

    override fun deserialize(decoder: Decoder): CourseColor {
        val raw = decoder.decodeString()
        return CourseColor.fromRawValue(raw)
            ?: throw SerializationException("Unknown CourseColor: $raw")
    }
}

/**
 * Weekly scheduled session of a [Course] with [days] always deduplicated and sorted by ISO weekday.
 */
@Serializable(with = MeetingSerializer::class)
class Meeting(
    val id: UUID = UUID.randomUUID(),
    val kind: String = "",
    val section: String = "",
    days: List<Weekday>,
    val start: TimeOfDay,
    val end: TimeOfDay,
    val location: String = "",
    val instructor: String = "",
) {
    val days: List<Weekday> = normalizeDays(days)

    constructor(
        id: UUID = UUID.randomUUID(),
        kind: String = "",
        section: String = "",
        days: Set<Weekday>,
        start: TimeOfDay,
        end: TimeOfDay,
        location: String = "",
        instructor: String = "",
    ) : this(
        id = id,
        kind = kind,
        section = section,
        days = days.toList(),
        start = start,
        end = end,
        location = location,
        instructor = instructor,
    )

    val label: String
        get() = listOf(kind, section).filter { it.isNotEmpty() }.joinToString(" ")

    fun copy(
        id: UUID = this.id,
        kind: String = this.kind,
        section: String = this.section,
        days: List<Weekday> = this.days,
        start: TimeOfDay = this.start,
        end: TimeOfDay = this.end,
        location: String = this.location,
        instructor: String = this.instructor,
    ): Meeting = Meeting(
        id = id,
        kind = kind,
        section = section,
        days = days,
        start = start,
        end = end,
        location = location,
        instructor = instructor,
    )

    override fun equals(other: Any?): Boolean =
        this === other || (
            other is Meeting &&
                id == other.id &&
                kind == other.kind &&
                section == other.section &&
                days == other.days &&
                start == other.start &&
                end == other.end &&
                location == other.location &&
                instructor == other.instructor
            )

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + kind.hashCode()
        result = 31 * result + section.hashCode()
        result = 31 * result + days.hashCode()
        result = 31 * result + start.hashCode()
        result = 31 * result + end.hashCode()
        result = 31 * result + location.hashCode()
        result = 31 * result + instructor.hashCode()
        return result
    }

    override fun toString(): String =
        "Meeting(id=$id, kind=$kind, section=$section, days=$days, start=$start, end=$end, location=$location, instructor=$instructor)"

    companion object {
        fun normalizeDays(days: List<Weekday>): List<Weekday> =
            days.distinct().sorted()
    }
}

object MeetingSerializer : KSerializer<Meeting> {
    private val daysSerializer = ListSerializer(Weekday.serializer())

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Meeting") {
        element("id", UuidSerializer.descriptor)
        element<String>("kind")
        element<String>("section")
        element("days", daysSerializer.descriptor)
        element("start", TimeOfDay.serializer().descriptor)
        element("end", TimeOfDay.serializer().descriptor)
        element<String>("location")
        element<String>("instructor")
    }

    override fun serialize(encoder: Encoder, value: Meeting) {
        encoder.encodeStructure(descriptor) {
            encodeSerializableElement(descriptor, 0, UuidSerializer, value.id)
            encodeStringElement(descriptor, 1, value.kind)
            encodeStringElement(descriptor, 2, value.section)
            encodeSerializableElement(descriptor, 3, daysSerializer, value.days)
            encodeSerializableElement(descriptor, 4, TimeOfDay.serializer(), value.start)
            encodeSerializableElement(descriptor, 5, TimeOfDay.serializer(), value.end)
            encodeStringElement(descriptor, 6, value.location)
            encodeStringElement(descriptor, 7, value.instructor)
        }
    }

    override fun deserialize(decoder: Decoder): Meeting {
        val (obj, json) = decoder.asJsonObject("Meeting")
        val id = obj.optionalUuid("id") ?: UUID.randomUUID()
        val kind = obj.optionalString("kind") ?: ""
        val section = obj.optionalString("section") ?: ""
        val days = obj.decodeOrNull("days", json, daysSerializer) ?: emptyList()
        val start = obj.decodeOrNull("start", json, TimeOfDay.serializer())
            ?: throw SerializationException("Missing required 'start' in Meeting")
        val end = obj.decodeOrNull("end", json, TimeOfDay.serializer())
            ?: throw SerializationException("Missing required 'end' in Meeting")
        val location = obj.optionalString("location") ?: ""
        val instructor = obj.optionalString("instructor") ?: ""
        return Meeting(
            id = id,
            kind = kind,
            section = section,
            days = days,
            start = start,
            end = end,
            location = location,
            instructor = instructor,
        )
    }
}

/**
 * Course entry within a [Timetable], carrying optional meetings, credits, grade, and [GPAMode].
 */
@Serializable(with = CourseSerializer::class)
data class Course(
    val id: UUID = UUID.randomUUID(),
    val code: String,
    val title: String = "",
    val color: CourseColor = CourseColor.LAVENDER,
    val meetings: List<Meeting> = emptyList(),
    val credits: Double? = null,
    val grade: String? = null,
    val gpaMode: GPAMode = GPAMode.COUNTED,
) {
    val instructors: List<String>
        get() {
            val seen = LinkedHashSet<String>()
            for (meeting in meetings) {
                if (meeting.instructor.isNotEmpty()) {
                    seen.add(meeting.instructor)
                }
            }
            return seen.toList()
        }

    val sectionsSummary: String
        get() {
            val seen = LinkedHashSet<String>()
            for (meeting in meetings) {
                val label = meeting.label
                if (label.isNotEmpty()) {
                    seen.add(label)
                }
            }
            return seen.joinToString(" + ")
        }
}

object CourseSerializer : KSerializer<Course> {
    private val meetingsSerializer = ListSerializer(Meeting.serializer())

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Course") {
        element("id", UuidSerializer.descriptor)
        element<String>("code")
        element<String>("title")
        element("color", CourseColor.serializer().descriptor)
        element("meetings", meetingsSerializer.descriptor)
        element<Double>("credits", isOptional = true)
        element<String>("grade", isOptional = true)
        element("gpaMode", GPAMode.serializer().descriptor, isOptional = true)
    }

    override fun serialize(encoder: Encoder, value: Course) {
        encoder.encodeStructure(descriptor) {
            encodeSerializableElement(descriptor, 0, UuidSerializer, value.id)
            encodeStringElement(descriptor, 1, value.code)
            encodeStringElement(descriptor, 2, value.title)
            encodeSerializableElement(descriptor, 3, CourseColor.serializer(), value.color)
            encodeSerializableElement(descriptor, 4, meetingsSerializer, value.meetings)
            if (value.credits != null) {
                encodeDoubleElement(descriptor, 5, value.credits)
            }
            if (value.grade != null) {
                encodeStringElement(descriptor, 6, value.grade)
            }
            if (value.gpaMode != GPAMode.COUNTED) {
                encodeSerializableElement(descriptor, 7, GPAMode.serializer(), value.gpaMode)
            }
        }
    }

    override fun deserialize(decoder: Decoder): Course {
        val (obj, json) = decoder.asJsonObject("Course")
        return Course(
            id = obj.optionalUuid("id") ?: UUID.randomUUID(),
            code = obj.optionalString("code") ?: "",
            title = obj.optionalString("title") ?: "",
            color = obj.decodeOrNull("color", json, CourseColor.serializer()) ?: CourseColor.LAVENDER,
            meetings = obj.decodeOrNull("meetings", json, meetingsSerializer) ?: emptyList(),
            credits = obj.optionalDouble("credits"),
            grade = obj.optionalString("grade"),
            gpaMode = obj.decodeOrNull("gpaMode", json, GPAMode.serializer()) ?: GPAMode.COUNTED,
        )
    }
}
