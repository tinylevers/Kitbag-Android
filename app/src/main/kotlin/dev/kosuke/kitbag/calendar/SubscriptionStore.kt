package dev.kosuke.kitbag.calendar

import android.content.Context
import dev.kosuke.kitbag.core.CalendarEvent
import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.DataSource
import dev.kosuke.kitbag.core.FetchBlock
import dev.kosuke.kitbag.core.FetchDecision
import dev.kosuke.kitbag.core.ICalendar
import dev.kosuke.kitbag.core.InstantInterval
import dev.kosuke.kitbag.core.IsoInstantSerializer
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Recurrence
import dev.kosuke.kitbag.core.UuidSerializer
import dev.kosuke.kitbag.core.Weekday
import dev.kosuke.kitbag.support.AppFiles
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.support.MeteredNetworkBlockedException
import dev.kosuke.kitbag.support.SecretStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.io.IOException
import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/**
 * Metadata for a subscribed external iCalendar feed. Secret feed URLs are never stored in this
 * model or written to disk; they live exclusively in [SecretStore].
 */
@Serializable
data class CalendarSubscription(
    @Serializable(with = UuidSerializer::class)
    val id: UUID = UUID.randomUUID(),
    val name: String,
    val showsOnToday: Boolean = true,
    @Serializable(with = IsoInstantSerializer::class)
    val lastFetched: Instant? = null,
    val lastError: String? = null,
    val eventCount: Int = 0,
)

/**
 * Typed failures surfaced when adding or refreshing calendar subscriptions.
 */
sealed class SubscriptionError(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class NotACalendarAddress : SubscriptionError("That is not a calendar address")
    data class Server(val statusCode: Int) : SubscriptionError("Server returned HTTP $statusCode")
    class Network(cause: Throwable? = null) : SubscriptionError("Network error", cause)
    class NoEvents : SubscriptionError("There are no events in that calendar")
    class SecretStoreUnavailable : SubscriptionError("Secure address storage is unavailable")
    data class Blocked(val reason: FetchBlock) : SubscriptionError("Blocked by data usage policy: $reason")
}

/**
 * Expanded occurrence from a subscribed calendar feed.
 */
data class SubscribedOccurrence(
    val subscriptionId: UUID,
    val subscriptionName: String,
    val event: CalendarEvent,
    val start: Instant,
    val end: Instant?,
) {
    val id: String
        get() = "$subscriptionId:${event.id}:${start.epochSecond}"

    fun day(zone: ZoneId): LocalDate = event.day(start, zone)
}

@Serializable
private data class StoredRecurrence(
    val frequency: Recurrence.Frequency,
    val interval: Int = 1,
    val count: Int? = null,
    @Serializable(with = IsoInstantSerializer::class)
    val until: Instant? = null,
    val days: List<Weekday> = emptyList(),
)

@Serializable
private data class StoredSubscriptionEvent(
    @Serializable(with = UuidSerializer::class)
    val subscriptionId: UUID,
    val id: String,
    val title: String,
    val location: String = "",
    val notes: String = "",
    @Serializable(with = IsoInstantSerializer::class)
    val start: Instant,
    @Serializable(with = IsoInstantSerializer::class)
    val end: Instant? = null,
    val isAllDay: Boolean = false,
    val timeZoneID: String? = null,
    val recurrence: StoredRecurrence? = null,
    val exceptions: List<@Serializable(with = IsoInstantSerializer::class) Instant> = emptyList(),
    val isTask: Boolean = false,
    val isCompleted: Boolean = false,
) {
    fun toCalendarEvent(): CalendarEvent = CalendarEvent(
        id = id,
        title = title,
        location = location,
        notes = notes,
        start = start,
        end = end,
        isAllDay = isAllDay,
        timeZoneID = timeZoneID,
        recurrence = recurrence?.let {
            Recurrence(
                frequency = it.frequency,
                interval = it.interval,
                count = it.count,
                until = it.until,
                days = it.days,
            )
        },
        exceptions = exceptions.toSet(),
        isTask = isTask,
        isCompleted = isCompleted,
    )

    companion object {
        fun from(subscriptionId: UUID, event: CalendarEvent): StoredSubscriptionEvent = StoredSubscriptionEvent(
            subscriptionId = subscriptionId,
            id = event.id,
            title = event.title,
            location = event.location,
            notes = event.notes,
            start = event.start,
            end = event.end,
            isAllDay = event.isAllDay,
            timeZoneID = event.timeZoneID,
            recurrence = event.recurrence?.let {
                StoredRecurrence(
                    frequency = it.frequency,
                    interval = it.interval,
                    count = it.count,
                    until = it.until,
                    days = it.days,
                )
            },
            exceptions = event.exceptions.toList(),
            isTask = event.isTask,
            isCompleted = event.isCompleted,
        )
    }
}

/**
 * Manages subscribed iCalendar feeds with encrypted URLs in [SecretStore],
 * cache-free fetching routed through [DataUseStore], and plaintext-free metadata/event caches.
 */
class SubscriptionStore(
    private val dataDir: File,
    private val secretStore: SecretStore,
    private val dataUse: DataUseStore,
    private val nowProvider: () -> Instant = { Instant.now() },
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val subscriptionsFile = File(dataDir, SUBSCRIPTIONS_FILE_NAME)
    private val eventsFile = File(dataDir, EVENTS_FILE_NAME)
    private val stateLock = Any()

    private val eventsBySubscription = LinkedHashMap<UUID, List<CalendarEvent>>()

    private val _subscriptions = MutableStateFlow<List<CalendarSubscription>>(emptyList())
    val subscriptions: StateFlow<List<CalendarSubscription>> = _subscriptions.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _eventsVersion = MutableStateFlow(0)
    val eventsVersion: StateFlow<Int> = _eventsVersion.asStateFlow()

    init {
        loadFromDisk()
    }

    suspend fun add(name: String, address: String): CalendarSubscription {
        val normalized = normalizeAddress(address)
            ?: throw SubscriptionError.NotACalendarAddress()
        val events = fetchAndParse(normalized)

        val id = UUID.randomUUID()
        try {
            secretStore.set(id.toString(), normalized)
        } catch (_: Exception) {
            throw SubscriptionError.SecretStoreUnavailable()
        }

        val resolvedName = name.trim().ifEmpty {
            runCatching { URI(normalized).host }.getOrNull().orEmpty().ifEmpty { "Calendar" }
        }
        val subscription = CalendarSubscription(
            id = id,
            name = resolvedName,
            showsOnToday = true,
            lastFetched = nowProvider(),
            lastError = null,
            eventCount = events.size,
        )

        synchronized(stateLock) {
            _subscriptions.value = _subscriptions.value + subscription
            eventsBySubscription[id] = events
            persistAllLocked()
        }
        return subscription
    }

    fun remove(id: UUID) {
        try {
            secretStore.delete(id.toString())
        } catch (_: Exception) {
            // Still remove local metadata and cached events.
        }
        synchronized(stateLock) {
            _subscriptions.value = _subscriptions.value.filterNot { it.id == id }
            eventsBySubscription.remove(id)
            persistAllLocked()
        }
    }

    suspend fun refresh(id: UUID, byRequest: Boolean = true): CalendarSubscription? {
        val existing = synchronized(stateLock) {
            _subscriptions.value.firstOrNull { it.id == id }
        } ?: return null

        val decision = dataUse.decide(
            source = DataSource.CALENDARS,
            byRequest = byRequest,
            lastFetched = existing.lastFetched,
            now = nowProvider(),
        )
        when (decision) {
            FetchDecision.TooSoon -> return existing
            is FetchDecision.Blocked -> {
                if (byRequest) {
                    val err = SubscriptionError.Blocked(decision.reason)
                    recordError(id, errorToken(err))
                    throw err
                }
                return existing
            }
            FetchDecision.Fetch -> Unit
        }

        val url = try {
            secretStore.get(id.toString())
        } catch (_: Exception) {
            null
        }
        if (url.isNullOrBlank()) {
            val err = SubscriptionError.SecretStoreUnavailable()
            recordError(id, errorToken(err))
            if (byRequest) throw err
            return existing
        }

        return try {
            val events = fetchAndParse(url)
            synchronized(stateLock) {
                val current = _subscriptions.value.firstOrNull { it.id == id } ?: return@synchronized null
                val updated = current.copy(
                    lastFetched = nowProvider(),
                    lastError = null,
                    eventCount = events.size,
                )
                _subscriptions.value = _subscriptions.value.map { if (it.id == id) updated else it }
                eventsBySubscription[id] = events
                persistAllLocked()
                updated
            }
        } catch (err: SubscriptionError) {
            recordError(id, errorToken(err))
            if (byRequest) throw err
            null
        }
    }

    suspend fun refreshStale() {
        val current = synchronized(stateLock) { _subscriptions.value }
        if (current.isEmpty()) return
        _isRefreshing.value = true
        try {
            for (sub in current) {
                try {
                    refresh(sub.id, byRequest = false)
                } catch (_: SubscriptionError) {
                    // Individual feed errors are recorded on the subscription without interrupting others.
                }
            }
        } finally {
            _isRefreshing.value = false
        }
    }

    fun setShowsOnToday(id: UUID, shows: Boolean) {
        synchronized(stateLock) {
            var changed = false
            val next = _subscriptions.value.map { sub ->
                if (sub.id == id && sub.showsOnToday != shows) {
                    changed = true
                    sub.copy(showsOnToday = shows)
                } else {
                    sub
                }
            }
            if (changed) {
                _subscriptions.value = next
                persistSubscriptionsLocked()
            }
        }
    }

    fun occurrences(
        startDay: LocalDate,
        endDay: LocalDate,
        zone: ZoneId = zoneProvider(),
        subscriptionIds: Set<UUID>? = null,
    ): List<SubscribedOccurrence> {
        if (endDay < startDay) return emptyList()
        val snapshot = synchronized(stateLock) {
            val subs = _subscriptions.value.associateBy { it.id }
            subs to eventsBySubscription.mapValues { it.value.toList() }
        }
        val subs = snapshot.first
        val eventsMap = snapshot.second
        // Pad window by 1 day on both sides because all-day events anchor at UTC midnight.
        val window = InstantInterval(
            start = startDay.addingDays(-1).atStartOfDay(zone),
            end = endDay.addingDays(2).atStartOfDay(zone).minusNanos(1L),
        )
        val result = ArrayList<SubscribedOccurrence>()
        for ((subId, events) in eventsMap) {
            if (subscriptionIds != null && subId !in subscriptionIds) continue
            val sub = subs[subId] ?: continue
            for (event in events) {
                for (occ in event.occurrences(window = window, zone = zone)) {
                    val occDay = occ.event.day(occ.start, zone)
                    if (occDay >= startDay && occDay <= endDay) {
                        result.add(
                            SubscribedOccurrence(
                                subscriptionId = subId,
                                subscriptionName = sub.name,
                                event = occ.event,
                                start = occ.start,
                                end = occ.end,
                            ),
                        )
                    }
                }
            }
        }
        return result.sortedWith(
            compareBy<SubscribedOccurrence>({ it.start }, { it.event.title.lowercase(Locale.ROOT) }),
        )
    }

    fun occurrencesOn(
        day: LocalDate,
        zone: ZoneId = zoneProvider(),
    ): List<SubscribedOccurrence> = occurrences(startDay = day, endDay = day, zone = zone)

    fun counts(
        startDay: LocalDate,
        endDay: LocalDate,
        zone: ZoneId = zoneProvider(),
    ): Map<LocalDate, Int> {
        val list = occurrences(startDay = startDay, endDay = endDay, zone = zone)
        if (list.isEmpty()) return emptyMap()
        val map = LinkedHashMap<LocalDate, Int>()
        for (occ in list) {
            val day = occ.day(zone)
            map[day] = (map[day] ?: 0) + 1
        }
        return map
    }

    fun upcomingForToday(
        now: Instant = nowProvider(),
        zone: ZoneId = zoneProvider(),
        daysAhead: Int = 7,
        limit: Int = 5,
    ): List<SubscribedOccurrence> {
        val todayIds = synchronized(stateLock) {
            _subscriptions.value.filter { it.showsOnToday }.mapTo(HashSet()) { it.id }
        }
        if (todayIds.isEmpty()) return emptyList()
        val today = LocalDate.from(now, zone)
        val endDay = today.addingDays(maxOf(0, daysAhead))
        return occurrences(startDay = today, endDay = endDay, zone = zone, subscriptionIds = todayIds)
            .filter { occ ->
                if (occ.event.isAllDay) {
                    occ.day(zone) >= today
                } else {
                    val cutoff = occ.end ?: occ.start
                    !cutoff.isBefore(now)
                }
            }
            .take(maxOf(0, limit))
    }

    private suspend fun fetchAndParse(url: String): List<CalendarEvent> {
        val response = try {
            dataUse.fetch(url = url, source = DataSource.CALENDARS)
        } catch (e: MeteredNetworkBlockedException) {
            throw SubscriptionError.Blocked(e.block)
        } catch (_: IllegalArgumentException) {
            throw SubscriptionError.NotACalendarAddress()
        } catch (e: IOException) {
            throw SubscriptionError.Network(e)
        }

        if (response.statusCode !in 200..299) {
            throw SubscriptionError.Server(response.statusCode)
        }

        val text = response.body.toString(Charsets.UTF_8)
        if (!text.contains("BEGIN:VCALENDAR", ignoreCase = true)) {
            throw SubscriptionError.NotACalendarAddress()
        }
        val events = ICalendar.parse(text, defaultZone = zoneProvider())
        if (events.isEmpty()) {
            throw SubscriptionError.NoEvents()
        }
        return events
    }

    private fun recordError(id: UUID, token: String) {
        synchronized(stateLock) {
            val current = _subscriptions.value
            if (current.none { it.id == id }) return
            _subscriptions.value = current.map { sub ->
                if (sub.id == id) sub.copy(lastError = token) else sub
            }
            persistSubscriptionsLocked()
        }
    }

    private fun loadFromDisk() {
        synchronized(stateLock) {
            val loadedSubs = if (subscriptionsFile.exists()) {
                try {
                    val text = subscriptionsFile.readText(Charsets.UTF_8)
                    CoreJson.json.decodeFromString(ListSerializer(CalendarSubscription.serializer()), text)
                } catch (_: Exception) {
                    // Keep the file: the next save would otherwise replace the subscriptions with an empty list.
                    AppFiles.setAsideUnreadable(subscriptionsFile)
                    emptyList()
                }
            } else {
                emptyList()
            }

            val loadedEvents = if (eventsFile.exists()) {
                try {
                    val text = eventsFile.readText(Charsets.UTF_8)
                    CoreJson.json.decodeFromString(ListSerializer(StoredSubscriptionEvent.serializer()), text)
                } catch (_: Exception) {
                    emptyList()
                }
            } else {
                emptyList()
            }

            _subscriptions.value = loadedSubs
            eventsBySubscription.clear()
            for (stored in loadedEvents) {
                eventsBySubscription.getOrPut(stored.subscriptionId) { ArrayList() }.let { list ->
                    (list as MutableList).add(stored.toCalendarEvent())
                }
            }
            _eventsVersion.value += 1
        }
    }

    private fun persistAllLocked() {
        persistSubscriptionsLocked()
        persistEventsLocked()
    }

    private fun persistSubscriptionsLocked() {
        try {
            val element = CoreJson.json.encodeToJsonElement(
                ListSerializer(CalendarSubscription.serializer()),
                _subscriptions.value,
            )
            AppFiles.writeAtomically(subscriptionsFile, CoreJson.encodeDeterministicPrettyBytes(element))
        } catch (_: IOException) {
            // Keep in-memory state intact if disk persistence fails.
        }
    }

    private fun persistEventsLocked() {
        try {
            val flat = ArrayList<StoredSubscriptionEvent>()
            for ((subId, events) in eventsBySubscription) {
                for (event in events) {
                    flat.add(StoredSubscriptionEvent.from(subId, event))
                }
            }
            val element = CoreJson.json.encodeToJsonElement(
                ListSerializer(StoredSubscriptionEvent.serializer()),
                flat,
            )
            AppFiles.writeAtomically(eventsFile, CoreJson.encodeDeterministicPrettyBytes(element))
            _eventsVersion.value += 1
        } catch (_: IOException) {
            // Keep in-memory state intact if disk persistence fails.
        }
    }

    companion object {
        const val SUBSCRIPTIONS_FILE_NAME = "subscriptions.json"
        const val EVENTS_FILE_NAME = "subscription-events.json"

        // Safe error tokens that never serialize secret URLs or credentials to disk.
        const val ERR_NOT_CALENDAR = "not_calendar"
        const val ERR_NO_EVENTS = "no_events"
        const val ERR_SECRET_STORE = "secret_store"
        const val ERR_NETWORK = "network"
        const val ERR_SERVER_PREFIX = "server:"
        const val ERR_BLOCKED_PREFIX = "blocked:"

        fun errorToken(error: SubscriptionError): String = when (error) {
            is SubscriptionError.NotACalendarAddress -> ERR_NOT_CALENDAR
            is SubscriptionError.Server -> "$ERR_SERVER_PREFIX${error.statusCode}"
            is SubscriptionError.Network -> ERR_NETWORK
            is SubscriptionError.NoEvents -> ERR_NO_EVENTS
            is SubscriptionError.SecretStoreUnavailable -> ERR_SECRET_STORE
            is SubscriptionError.Blocked -> "$ERR_BLOCKED_PREFIX${error.reason.name}"
        }

        fun normalizeAddress(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val rewritten = if (trimmed.length >= 9 && trimmed.substring(0, 9).equals("webcal://", ignoreCase = true)) {
                "https://" + trimmed.substring(9)
            } else {
                trimmed
            }
            val uri = try {
                URI(rewritten)
            } catch (_: Exception) {
                return null
            }
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host
            if (host.isNullOrBlank()) return null
            return if (rewritten.startsWith(scheme, ignoreCase = true)) {
                scheme + rewritten.substring(scheme.length)
            } else {
                rewritten
            }
        }

        fun forContext(
            context: Context,
            secretStore: SecretStore,
            dataUse: DataUseStore,
        ): SubscriptionStore = SubscriptionStore(
            dataDir = AppFiles.kitbagDir(context),
            secretStore = secretStore,
            dataUse = dataUse,
        )
    }
}
