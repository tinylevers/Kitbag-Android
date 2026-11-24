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
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/**
 * Academic term season.
 */
@Serializable(with = SeasonSerializer::class)
enum class Season(val rawValue: String) {
    SPRING("spring"),
    SUMMER("summer"),
    FALL("fall"),
    WINTER("winter"),
    ;

    companion object {
        fun fromRawValue(rawValue: String): Season? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

object SeasonSerializer : KSerializer<Season> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("Season", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Season) {
        encoder.encodeString(value.rawValue)
    }

    override fun deserialize(decoder: Decoder): Season {
        val raw = decoder.decodeString()
        return Season.fromRawValue(raw)
            ?: throw SerializationException("Unknown Season: $raw")
    }
}

/**
 * Academic term timetable (term date containment, week numbering, slots, upcoming class lookup,
 * hourRange, visibleDays, and deterministic v2 JSON file codec).
 */
@Serializable(with = TimetableSerializer::class)
data class Timetable(
    val id: UUID = UUID.randomUUID(),
    val title: String = "",
    val year: Int? = null,
    val season: Season? = null,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
    val courses: List<Course> = emptyList(),
    val gradeScaleID: String? = null,
    val countsInCumulativeGPA: Boolean = true,
    val gradesOnly: Boolean = false,
) {
    data class Slot(
        val course: Course,
        val meeting: Meeting,
        val day: Weekday,
    ) {
        val id: String
            get() = "${meeting.id.toString().uppercase(Locale.ROOT)}-${day.rawValue}"
    }

    data class Upcoming(
        val slot: Slot,
        val start: Instant,
        val end: Instant,
    ) {
        fun isInProgress(at: Instant): Boolean =
            !at.isBefore(start) && at.isBefore(end)
    }

    val isGradesOnly: Boolean
        get() = gradesOnly && courses.all { it.meetings.isEmpty() }

    val hasDates: Boolean
        get() = startDate != null || endDate != null

    val totalCredits: Double
        get() = courses.sumOf { it.credits ?: 0.0 }

    val hourRange: IntRange
        get() {
            var minHour = 8
            var maxHour = 17
            for (course in courses) {
                for (meeting in course.meetings) {
                    minHour = minOf(minHour, meeting.start.hour.coerceAtMost(23))
                    if (meeting.end.minutes > 0) {
                        val endHour = minOf(23, (meeting.end.minutes - 1) / 60)
                        maxHour = maxOf(maxHour, endHour)
                    }
                }
            }
            return minHour..maxHour
        }

    val visibleDays: List<Weekday>
        get() {
            val used = HashSet<Weekday>()
            for (course in courses) {
                for (meeting in course.meetings) {
                    used.addAll(meeting.days)
                }
            }
            return when {
                Weekday.SUNDAY in used -> Weekday.entries
                Weekday.SATURDAY in used -> Weekday.schoolWeek + Weekday.SATURDAY
                else -> Weekday.schoolWeek
            }
        }

    fun contains(day: LocalDate): Boolean {
        if (startDate != null && day < startDate) return false
        if (endDate != null && day > endDate) return false
        return true
    }

    fun weekNumber(on: LocalDate): Int? {
        val start = startDate ?: return null
        if (!contains(on)) return null
        val days = on.daysSince(start)
        if (days < 0) return null
        return (days / 7) + 1
    }

    fun totalWeeks(): Int? {
        val start = startDate ?: return null
        val end = endDate ?: return null
        val days = end.daysSince(start)
        if (days < 0) return null
        return (days / 7) + 1
    }

    fun course(id: UUID): Course? =
        courses.firstOrNull { it.id == id }

    fun slots(on: Weekday): List<Slot> =
        courses.flatMap { course ->
            course.meetings
                .filter { on in it.days }
                .map { meeting -> Slot(course = course, meeting = meeting, day = on) }
        }.sortedWith(compareBy<Slot> { it.meeting.start }.thenBy { it.course.code })

    fun slots(on: LocalDate): List<Slot> {
        if (!contains(on)) return emptyList()
        return slots(on = on.weekday())
    }

    fun upcoming(after: Instant, zone: ZoneId, days: Int = 14): Upcoming? {
        val baseDay = LocalDate.from(after, zone)
        for (offset in 0 until days) {
            val day = baseDay.addingDays(offset)
            for (slot in slots(on = day)) {
                val startInstant = instantOn(day, slot.meeting.start, zone)
                val endInstant = instantOn(day, slot.meeting.end, zone)
                if (endInstant.isAfter(after)) {
                    return Upcoming(slot = slot, start = startInstant, end = endInstant)
                }
            }
        }
        return null
    }

    fun fileData(): ByteArray {
        val element = CoreJson.json.encodeToJsonElement(Timetable.serializer(), this)
        return CoreJson.encodeDeterministicPrettyBytes(element)
    }

    private fun instantOn(day: LocalDate, time: TimeOfDay, zone: ZoneId): Instant =
        if (time.minutes >= 1440) {
            day.addingDays(1).atStartOfDay(zone)
        } else {
            day.toJavaLocalDate().atTime(time.hour, time.minute).atZone(zone).toInstant()
        }

    companion object {
        const val FILE_VERSION: Int = 2

        fun fromFileData(data: ByteArray): Timetable =
            CoreJson.json.decodeFromString(Timetable.serializer(), data.toString(Charsets.UTF_8))
    }
}

object TimetableSerializer : KSerializer<Timetable> {
    private val coursesSerializer = ListSerializer(Course.serializer())

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Timetable") {
        element<Int>("version")
        element("id", UuidSerializer.descriptor)
        element<String>("title")
        element<Int>("year", isOptional = true)
        element("season", Season.serializer().descriptor, isOptional = true)
        element("startDate", LocalDate.serializer().descriptor, isOptional = true)
        element("endDate", LocalDate.serializer().descriptor, isOptional = true)
        element("courses", coursesSerializer.descriptor)
        element<String>("gradeScaleID", isOptional = true)
        element<Boolean>("countsInCumulativeGPA", isOptional = true)
        element<Boolean>("gradesOnly", isOptional = true)
    }

    override fun serialize(encoder: Encoder, value: Timetable) {
        encoder.encodeStructure(descriptor) {
            encodeIntElement(descriptor, 0, Timetable.FILE_VERSION)
            encodeSerializableElement(descriptor, 1, UuidSerializer, value.id)
            encodeStringElement(descriptor, 2, value.title)
            if (value.year != null) {
                encodeIntElement(descriptor, 3, value.year)
            }
            if (value.season != null) {
                encodeSerializableElement(descriptor, 4, Season.serializer(), value.season)
            }
            if (value.startDate != null) {
                encodeSerializableElement(descriptor, 5, LocalDate.serializer(), value.startDate)
            }
            if (value.endDate != null) {
                encodeSerializableElement(descriptor, 6, LocalDate.serializer(), value.endDate)
            }
            encodeSerializableElement(descriptor, 7, coursesSerializer, value.courses)
            if (value.gradeScaleID != null) {
                encodeStringElement(descriptor, 8, value.gradeScaleID)
            }
            if (!value.countsInCumulativeGPA) {
                encodeBooleanElement(descriptor, 9, value.countsInCumulativeGPA)
            }
            if (value.gradesOnly) {
                encodeBooleanElement(descriptor, 10, value.gradesOnly)
            }
        }
    }

    override fun deserialize(decoder: Decoder): Timetable {
        val (obj, json) = decoder.asJsonObject("Timetable")
        return Timetable(
            id = obj.optionalUuid("id") ?: UUID.randomUUID(),
            title = obj.optionalString("title") ?: "",
            year = obj.optionalInt("year"),
            season = obj.decodeOrNull("season", json, Season.serializer()),
            startDate = obj.decodeOrNull("startDate", json, LocalDate.serializer()),
            endDate = obj.decodeOrNull("endDate", json, LocalDate.serializer()),
            courses = obj.decodeOrNull("courses", json, coursesSerializer) ?: emptyList(),
            gradeScaleID = obj.optionalString("gradeScaleID")?.let { GradeScale.canonicalID(it) },
            countsInCumulativeGPA = obj.optionalBoolean("countsInCumulativeGPA") ?: true,
            gradesOnly = obj.optionalBoolean("gradesOnly") ?: false,
        )
    }
}
