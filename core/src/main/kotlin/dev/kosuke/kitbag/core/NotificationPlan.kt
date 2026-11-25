package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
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
 * User preferences governing deadline reminders, class reminders, quiet hours, and follow-ups.
 */
@Serializable(with = NotificationPreferencesSerializer::class)
class NotificationPreferences(
    val deadlinesEnabled: Boolean = true,
    val classesEnabled: Boolean = false,
    classLeadMinutes: Int = 10,
    val mutedCourseIDs: Set<UUID> = emptySet(),
    val deadlineKinds: Set<DeadlineKind> = DeadlineKind.entries.toSet(),
    val defaultAlerts: Map<DeadlineKind, List<DeadlineAlert>> = emptyMap(),
    val allDayTime: TimeOfDay = TimeOfDay.USUAL_REMINDER,
    followUpDays: Int = 0,
    val quietHoursEnabled: Boolean = false,
    val quietStart: TimeOfDay = TimeOfDay.of(22, 0),
    val quietEnd: TimeOfDay = TimeOfDay.of(7, 0),
    val signatureEnabled: Boolean = true,
) {
    val classLeadMinutes: Int = maxOf(0, classLeadMinutes)
    val followUpDays: Int = followUpDays.coerceIn(0, MAX_FOLLOW_UPS)

    fun alerts(kind: DeadlineKind): List<DeadlineAlert> =
        defaultAlerts[kind] ?: DeadlineAlert.standard(kind)

    fun withAlerts(alerts: List<DeadlineAlert>, kind: DeadlineKind): NotificationPreferences {
        val next = defaultAlerts.toMutableMap()
        next[kind] = DeadlineAlert.normalized(alerts, hasTime = null)
        return copy(defaultAlerts = next)
    }

    fun hasCustomAlerts(kind: DeadlineKind): Boolean =
        kind in defaultAlerts

    fun isQuiet(minutesOfDay: Int): Boolean {
        val start = quietStart.minutes
        val end = quietEnd.minutes
        if (start == end) return false
        return if (start < end) {
            minutesOfDay in start until end
        } else {
            minutesOfDay >= start || minutesOfDay < end
        }
    }

    fun adjusted(fire: Instant, notAfter: Instant, zone: ZoneId): Instant {
        if (!quietHoursEnabled || quietStart == quietEnd) return fire
        val zdt = fire.atZone(zone)
        val minutesOfDay = zdt.hour * 60 + zdt.minute
        if (!isQuiet(minutesOfDay)) return fire

        val baseDate = zdt.toLocalDate()
        val endDate = if (quietStart.minutes > quietEnd.minutes && minutesOfDay >= quietStart.minutes) {
            baseDate.plusDays(1)
        } else {
            baseDate
        }
        val candidate = if (quietEnd.minutes >= 1440) {
            endDate.plusDays(1).atStartOfDay(zone).toInstant()
        } else {
            ZonedDateTime.of(endDate, LocalTime.of(quietEnd.hour, quietEnd.minute), zone).toInstant()
        }
        return if (candidate.isAfter(notAfter)) fire else candidate
    }

    fun copy(
        deadlinesEnabled: Boolean = this.deadlinesEnabled,
        classesEnabled: Boolean = this.classesEnabled,
        classLeadMinutes: Int = this.classLeadMinutes,
        mutedCourseIDs: Set<UUID> = this.mutedCourseIDs,
        deadlineKinds: Set<DeadlineKind> = this.deadlineKinds,
        defaultAlerts: Map<DeadlineKind, List<DeadlineAlert>> = this.defaultAlerts,
        allDayTime: TimeOfDay = this.allDayTime,
        followUpDays: Int = this.followUpDays,
        quietHoursEnabled: Boolean = this.quietHoursEnabled,
        quietStart: TimeOfDay = this.quietStart,
        quietEnd: TimeOfDay = this.quietEnd,
        signatureEnabled: Boolean = this.signatureEnabled,
    ): NotificationPreferences = NotificationPreferences(
        deadlinesEnabled = deadlinesEnabled,
        classesEnabled = classesEnabled,
        classLeadMinutes = classLeadMinutes,
        mutedCourseIDs = mutedCourseIDs,
        deadlineKinds = deadlineKinds,
        defaultAlerts = defaultAlerts,
        allDayTime = allDayTime,
        followUpDays = followUpDays,
        quietHoursEnabled = quietHoursEnabled,
        quietStart = quietStart,
        quietEnd = quietEnd,
        signatureEnabled = signatureEnabled,
    )

    override fun equals(other: Any?): Boolean =
        this === other || (
            other is NotificationPreferences &&
                deadlinesEnabled == other.deadlinesEnabled &&
                classesEnabled == other.classesEnabled &&
                classLeadMinutes == other.classLeadMinutes &&
                mutedCourseIDs == other.mutedCourseIDs &&
                deadlineKinds == other.deadlineKinds &&
                defaultAlerts == other.defaultAlerts &&
                allDayTime == other.allDayTime &&
                followUpDays == other.followUpDays &&
                quietHoursEnabled == other.quietHoursEnabled &&
                quietStart == other.quietStart &&
                quietEnd == other.quietEnd &&
                signatureEnabled == other.signatureEnabled
            )

    override fun hashCode(): Int {
        var result = deadlinesEnabled.hashCode()
        result = 31 * result + classesEnabled.hashCode()
        result = 31 * result + classLeadMinutes
        result = 31 * result + mutedCourseIDs.hashCode()
        result = 31 * result + deadlineKinds.hashCode()
        result = 31 * result + defaultAlerts.hashCode()
        result = 31 * result + allDayTime.hashCode()
        result = 31 * result + followUpDays
        result = 31 * result + quietHoursEnabled.hashCode()
        result = 31 * result + quietStart.hashCode()
        result = 31 * result + quietEnd.hashCode()
        result = 31 * result + signatureEnabled.hashCode()
        return result
    }

    override fun toString(): String =
        "NotificationPreferences(deadlinesEnabled=$deadlinesEnabled, classesEnabled=$classesEnabled, classLeadMinutes=$classLeadMinutes, mutedCourseIDs=$mutedCourseIDs, deadlineKinds=$deadlineKinds, defaultAlerts=$defaultAlerts, allDayTime=$allDayTime, followUpDays=$followUpDays, quietHoursEnabled=$quietHoursEnabled, quietStart=$quietStart, quietEnd=$quietEnd, signatureEnabled=$signatureEnabled)"

    companion object {
        const val MAX_FOLLOW_UPS: Int = 3
    }
}

object NotificationPreferencesSerializer : KSerializer<NotificationPreferences> {
    private val mutedSerializer = SetSerializer(UuidSerializer)
    private val kindsSerializer = SetSerializer(DeadlineKind.serializer())
    private val defaultAlertsSerializer = MapSerializer(
        DeadlineKind.serializer(),
        ListSerializer(DeadlineAlert.serializer()),
    )

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("NotificationPreferences") {
        element<Boolean>("deadlinesEnabled")
        element<Boolean>("classesEnabled")
        element<Int>("classLeadMinutes")
        element("mutedCourseIDs", mutedSerializer.descriptor)
        element("deadlineKinds", kindsSerializer.descriptor)
        element("defaultAlerts", defaultAlertsSerializer.descriptor)
        element("allDayTime", TimeOfDay.serializer().descriptor)
        element<Int>("followUpDays")
        element<Boolean>("quietHoursEnabled")
        element("quietStart", TimeOfDay.serializer().descriptor)
        element("quietEnd", TimeOfDay.serializer().descriptor)
        element<Boolean>("signatureEnabled")
    }

    override fun serialize(encoder: Encoder, value: NotificationPreferences) {
        encoder.encodeStructure(descriptor) {
            encodeBooleanElement(descriptor, 0, value.deadlinesEnabled)
            encodeBooleanElement(descriptor, 1, value.classesEnabled)
            encodeIntElement(descriptor, 2, value.classLeadMinutes)
            encodeSerializableElement(descriptor, 3, mutedSerializer, value.mutedCourseIDs)
            encodeSerializableElement(descriptor, 4, kindsSerializer, value.deadlineKinds)
            encodeSerializableElement(descriptor, 5, defaultAlertsSerializer, value.defaultAlerts)
            encodeSerializableElement(descriptor, 6, TimeOfDay.serializer(), value.allDayTime)
            encodeIntElement(descriptor, 7, value.followUpDays)
            encodeBooleanElement(descriptor, 8, value.quietHoursEnabled)
            encodeSerializableElement(descriptor, 9, TimeOfDay.serializer(), value.quietStart)
            encodeSerializableElement(descriptor, 10, TimeOfDay.serializer(), value.quietEnd)
            encodeBooleanElement(descriptor, 11, value.signatureEnabled)
        }
    }

    override fun deserialize(decoder: Decoder): NotificationPreferences {
        val (obj, json) = decoder.asJsonObject("NotificationPreferences")
        return NotificationPreferences(
            deadlinesEnabled = obj.optionalBoolean("deadlinesEnabled") ?: true,
            classesEnabled = obj.optionalBoolean("classesEnabled") ?: false,
            classLeadMinutes = obj.optionalInt("classLeadMinutes") ?: 10,
            mutedCourseIDs = obj.decodeOrNull("mutedCourseIDs", json, mutedSerializer) ?: emptySet(),
            deadlineKinds = obj.decodeOrNull("deadlineKinds", json, kindsSerializer)
                ?: DeadlineKind.entries.toSet(),
            defaultAlerts = obj.decodeOrNull("defaultAlerts", json, defaultAlertsSerializer) ?: emptyMap(),
            allDayTime = obj.decodeOrNull("allDayTime", json, TimeOfDay.serializer())
                ?: TimeOfDay.USUAL_REMINDER,
            followUpDays = (obj.optionalInt("followUpDays") ?: 0)
                .coerceIn(0, NotificationPreferences.MAX_FOLLOW_UPS),
            quietHoursEnabled = obj.optionalBoolean("quietHoursEnabled") ?: false,
            quietStart = obj.decodeOrNull("quietStart", json, TimeOfDay.serializer())
                ?: TimeOfDay.of(22, 0),
            quietEnd = obj.decodeOrNull("quietEnd", json, TimeOfDay.serializer())
                ?: TimeOfDay.of(7, 0),
            signatureEnabled = obj.optionalBoolean("signatureEnabled") ?: true,
        )
    }
}

/**
 * Planned notification item for a [Deadline].
 */
data class DeadlineReminder(
    val id: String,
    val deadline: Deadline,
    val kind: Kind,
    val fireDate: Instant,
) {
    sealed interface Kind {
        data class Alert(val alert: DeadlineAlert) : Kind
        data class FollowUp(val day: Int) : Kind
    }

    companion object {
        fun idPrefix(deadlineID: UUID): String =
            "kitbag.deadline.${deadlineID.toString().uppercase(Locale.ROOT)}."
    }
}

/**
 * Planned notification item for a scheduled timetable class session.
 */
data class ClassReminder(
    val id: String,
    val courseID: UUID,
    val code: String,
    val title: String,
    val kind: String,
    val section: String,
    val location: String,
    val start: Instant,
    val fireDate: Instant,
)

/**
 * Deterministic notification planner producing upcoming [DeadlineReminder]s and [ClassReminder]s.
 */
object NotificationPlanner {
    fun deadlineReminders(
        book: DeadlineBook,
        preferences: NotificationPreferences,
        now: Instant,
        zone: ZoneId,
        limit: Int = 50,
    ): List<DeadlineReminder> {
        if (!preferences.deadlinesEnabled || limit <= 0) return emptyList()

        val reminders = ArrayList<DeadlineReminder>()
        for (deadline in book.deadlines) {
            if (deadline.isDone) continue
            if (deadline.kind !in preferences.deadlineKinds) continue
            if (deadline.alerts.isEmpty()) continue

            val prefix = DeadlineReminder.idPrefix(deadline.id)
            val due = deadline.dueInstant(zone)
            val seenMinutes = HashSet<Long>()

            for ((alert, rawFire) in deadline.alertDates(defaultTime = preferences.allDayTime, zone = zone)) {
                val fire = preferences.adjusted(rawFire, notAfter = due, zone = zone)
                if (!fire.isAfter(now)) continue
                val minuteBucket = Math.floorDiv(fire.epochSecond, 60L)
                if (seenMinutes.add(minuteBucket)) {
                    reminders.add(
                        DeadlineReminder(
                            id = "${prefix}alert.$minuteBucket",
                            deadline = deadline,
                            kind = DeadlineReminder.Kind.Alert(alert),
                            fireDate = fire,
                        ),
                    )
                }
            }

            if (preferences.followUpDays > 0) {
                val t = preferences.allDayTime
                val followTime = LocalTime.of(minOf(t.hour, 23), t.minute)
                for (dayOffset in 1..preferences.followUpDays) {
                    val followDay = deadline.date.addingDays(dayOffset)
                    val rawFollow = ZonedDateTime.of(followDay.toJavaLocalDate(), followTime, zone).toInstant()
                    val fire = preferences.adjusted(rawFollow, notAfter = Instant.MAX, zone = zone)
                    if (!fire.isAfter(now)) continue
                    val minuteBucket = Math.floorDiv(fire.epochSecond, 60L)
                    if (seenMinutes.add(minuteBucket)) {
                        reminders.add(
                            DeadlineReminder(
                                id = "${prefix}followup.$dayOffset",
                                deadline = deadline,
                                kind = DeadlineReminder.Kind.FollowUp(dayOffset),
                                fireDate = fire,
                            ),
                        )
                    }
                }
            }
        }

        return reminders
            .sortedWith(compareBy<DeadlineReminder>({ it.fireDate }, { it.id }))
            .take(limit)
    }

    fun classReminders(
        library: TimetableLibrary,
        preferences: NotificationPreferences,
        now: Instant,
        zone: ZoneId,
        horizonDays: Int = 7,
        limit: Int = 50,
    ): List<ClassReminder> {
        if (!preferences.classesEnabled || horizonDays <= 0 || limit <= 0) return emptyList()
        val term = library.active(on = now, zone = zone) ?: return emptyList()

        val reminders = ArrayList<ClassReminder>()
        val baseDay = LocalDate.from(now, zone)
        for (offset in 0 until horizonDays) {
            val day = baseDay.addingDays(offset)
            for (slot in term.slots(on = day)) {
                if (slot.course.id in preferences.mutedCourseIDs) continue
                val startZdt = if (slot.meeting.start.minutes >= 1440) {
                    day.addingDays(1).toJavaLocalDate().atStartOfDay(zone)
                } else {
                    ZonedDateTime.of(
                        day.toJavaLocalDate(),
                        LocalTime.of(slot.meeting.start.hour, slot.meeting.start.minute),
                        zone,
                    )
                }
                val startInstant = startZdt.toInstant()
                val rawFire = startZdt.minusMinutes(preferences.classLeadMinutes.toLong()).toInstant()
                val fire = preferences.adjusted(rawFire, notAfter = startInstant, zone = zone)
                if (!fire.isAfter(now)) continue

                reminders.add(
                    ClassReminder(
                        id = "kitbag.class.${slot.id}.${day.text}",
                        courseID = slot.course.id,
                        code = slot.course.code,
                        title = slot.course.title,
                        kind = slot.meeting.kind,
                        section = slot.meeting.section,
                        location = slot.meeting.location,
                        start = startInstant,
                        fireDate = fire,
                    ),
                )
            }
        }

        return reminders
            .sortedWith(compareBy<ClassReminder>({ it.fireDate }, { it.id }))
            .take(limit)
    }
}
