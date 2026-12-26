package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.encodeStructure
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/**
 * Networked data feature category governed by [DataUsePolicy].
 */
@Serializable(with = DataSourceSerializer::class)
enum class DataSource(val rawValue: String) {
    WEATHER("weather"),
    CALENDARS("calendars"),
    PLACES("places"),
    ;

    companion object {
        fun fromRawValue(rawValue: String): DataSource? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

object DataSourceSerializer : KSerializer<DataSource> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("DataSource", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: DataSource) {
        encoder.encodeString(value.rawValue)
    }

    override fun deserialize(decoder: Decoder): DataSource {
        val raw = decoder.decodeString()
        return DataSource.fromRawValue(raw)
            ?: throw SerializationException("Unknown DataSource: $raw")
    }
}

/**
 * Active network classification affecting refresh throttling and metered data limits.
 */
enum class Connection(val rawValue: String) {
    WIFI("wifi"),
    MOBILE("mobile"),
    LOW_DATA("lowData"),
    ;

    val isMetered: Boolean
        get() = this != WIFI
}

/**
 * User-selected refresh cadence per source and network type.
 */
@Serializable(with = RefreshChoiceSerializer::class)
enum class RefreshChoice(val rawValue: String) {
    AUTOMATIC("automatic"),
    EVERY_15_MINUTES("every15Minutes"),
    EVERY_30_MINUTES("every30Minutes"),
    EVERY_HOUR("everyHour"),
    EVERY_3_HOURS("every3Hours"),
    EVERY_6_HOURS("every6Hours"),
    MANUAL("manual"),
    NOT_ON_MOBILE("notOnMobile"),
    ;

    companion object {
        fun fromRawValue(rawValue: String): RefreshChoice? {
            // Versions up to 0.1.8 offered "every 12 hours", which the iOS app does not have.
            if (rawValue.equals("every12Hours", ignoreCase = true)) return EVERY_6_HOURS
            return entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
        }
    }
}

object RefreshChoiceSerializer : KSerializer<RefreshChoice> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("RefreshChoice", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: RefreshChoice) {
        encoder.encodeString(value.rawValue)
    }

    override fun deserialize(decoder: Decoder): RefreshChoice {
        val raw = decoder.decodeString()
        return RefreshChoice.fromRawValue(raw)
            ?: throw SerializationException("Unknown RefreshChoice: $raw")
    }
}

/**
 * Data-saving and refresh cadence preferences with backward-compatible JSON defaults.
 */
@Serializable(with = DataUseSettingsSerializer::class)
data class DataUseSettings(
    val saveMobileData: Boolean = true,
    val weatherOnWiFi: RefreshChoice = RefreshChoice.AUTOMATIC,
    val weatherOnMobile: RefreshChoice = RefreshChoice.AUTOMATIC,
    val calendarsOnWiFi: RefreshChoice = RefreshChoice.AUTOMATIC,
    val calendarsOnMobile: RefreshChoice = RefreshChoice.AUTOMATIC,
    val monthlyMobileLimit: Long? = null,
) {
    fun choice(source: DataSource, connection: Connection): RefreshChoice = when (source) {
        DataSource.CALENDARS -> if (connection == Connection.WIFI) calendarsOnWiFi else calendarsOnMobile
        DataSource.WEATHER, DataSource.PLACES -> if (connection == Connection.WIFI) weatherOnWiFi else weatherOnMobile
    }
}

object DataUseSettingsSerializer : KSerializer<DataUseSettings> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("DataUseSettings") {
        element<Boolean>("saveMobileData")
        element("weatherOnWiFi", RefreshChoice.serializer().descriptor)
        element("weatherOnMobile", RefreshChoice.serializer().descriptor)
        element("calendarsOnWiFi", RefreshChoice.serializer().descriptor)
        element("calendarsOnMobile", RefreshChoice.serializer().descriptor)
        element<Long>("monthlyMobileLimit", isOptional = true)
    }

    override fun serialize(encoder: Encoder, value: DataUseSettings) {
        encoder.encodeStructure(descriptor) {
            encodeBooleanElement(descriptor, 0, value.saveMobileData)
            encodeSerializableElement(descriptor, 1, RefreshChoice.serializer(), value.weatherOnWiFi)
            encodeSerializableElement(descriptor, 2, RefreshChoice.serializer(), value.weatherOnMobile)
            encodeSerializableElement(descriptor, 3, RefreshChoice.serializer(), value.calendarsOnWiFi)
            encodeSerializableElement(descriptor, 4, RefreshChoice.serializer(), value.calendarsOnMobile)
            if (value.monthlyMobileLimit != null) {
                encodeLongElement(descriptor, 5, value.monthlyMobileLimit)
            }
        }
    }

    override fun deserialize(decoder: Decoder): DataUseSettings {
        val (obj, json) = decoder.asJsonObject("DataUseSettings")
        val limit = obj["monthlyMobileLimit"]?.let { elem ->
            if (elem is JsonNull) {
                null
            } else {
                val prim = elem as? JsonPrimitive
                    ?: throw SerializationException("Expected integer for 'monthlyMobileLimit'")
                if (prim.isString) {
                    throw SerializationException("Expected integer for 'monthlyMobileLimit'")
                }
                prim.longOrNull
                    ?: throw SerializationException("Invalid integer for 'monthlyMobileLimit': ${prim.content}")
            }
        }
        return DataUseSettings(
            saveMobileData = obj.optionalBoolean("saveMobileData") ?: true,
            weatherOnWiFi = obj.decodeOrNull("weatherOnWiFi", json, RefreshChoice.serializer())
                ?: RefreshChoice.AUTOMATIC,
            weatherOnMobile = obj.decodeOrNull("weatherOnMobile", json, RefreshChoice.serializer())
                ?: RefreshChoice.AUTOMATIC,
            calendarsOnWiFi = obj.decodeOrNull("calendarsOnWiFi", json, RefreshChoice.serializer())
                ?: RefreshChoice.AUTOMATIC,
            calendarsOnMobile = obj.decodeOrNull("calendarsOnMobile", json, RefreshChoice.serializer())
                ?: RefreshChoice.AUTOMATIC,
            monthlyMobileLimit = limit,
        )
    }
}

/**
 * Reason a network fetch was blocked by [DataUsePolicy].
 */
enum class FetchBlock {
    MANUAL_ONLY,
    NOT_ON_MOBILE,
    MONTHLY_LIMIT,
}

/**
 * Result of [DataUsePolicy.decide].
 */
sealed interface FetchDecision {
    data object Fetch : FetchDecision
    data object TooSoon : FetchDecision
    data class Blocked(val reason: FetchBlock) : FetchDecision
}

/**
 * Evaluates whether a fetch for [DataSource] should proceed given user settings, elapsed time,
 * network connection, and monthly mobile usage.
 */
object DataUsePolicy {
    /** How long a source is left alone between automatic updates on Wi-Fi. */
    private fun usualSeconds(source: DataSource): Long = when (source) {
        DataSource.WEATHER -> 15 * 60L
        DataSource.CALENDARS -> 60 * 60L
        DataSource.PLACES -> 0L
    }

    /**
     * Whether to fetch now. [byRequest] is true when the person asked (a pull to refresh, a button, a new place or
     * calendar), which skips the rhythm and the monthly limit but not "not on mobile data". The same rules as iOS.
     */
    fun decide(
        source: DataSource,
        byRequest: Boolean,
        lastFetched: Instant?,
        now: Instant,
        connection: Connection,
        settings: DataUseSettings,
        mobileBytesThisMonth: Long,
    ): FetchDecision {
        // A search for a place is only ever asked for; "not on mobile data" applies to it as to the weather itself.
        val choice = if (source == DataSource.PLACES) RefreshChoice.MANUAL else settings.choice(source, connection)
        if (connection.isMetered && settings.choice(source, connection) == RefreshChoice.NOT_ON_MOBILE) {
            return FetchDecision.Blocked(FetchBlock.NOT_ON_MOBILE)
        }
        if (byRequest) return FetchDecision.Fetch
        val limit = settings.monthlyMobileLimit
        if (connection.isMetered && limit != null && mobileBytesThisMonth >= limit) {
            return FetchDecision.Blocked(FetchBlock.MONTHLY_LIMIT)
        }
        val interval = intervalSeconds(source, connection, choice, settings.saveMobileData)
            ?: return FetchDecision.Blocked(FetchBlock.MANUAL_ONLY)
        if (lastFetched == null) return FetchDecision.Fetch
        val elapsed = Duration.between(lastFetched, now).seconds
        return if (elapsed >= interval) FetchDecision.Fetch else FetchDecision.TooSoon
    }

    /** The seconds to wait between automatic updates, or null when they are not automatic. */
    private fun intervalSeconds(
        source: DataSource,
        connection: Connection,
        choice: RefreshChoice,
        saveMobileData: Boolean,
    ): Long? = when (choice) {
        RefreshChoice.AUTOMATIC -> {
            val usual = usualSeconds(source)
            when {
                !saveMobileData || connection == Connection.WIFI -> usual
                connection == Connection.MOBILE -> usual * 2
                else -> usual * 4
            }
        }
        RefreshChoice.EVERY_15_MINUTES -> 15 * 60L
        RefreshChoice.EVERY_30_MINUTES -> 30 * 60L
        RefreshChoice.EVERY_HOUR -> 3_600L
        RefreshChoice.EVERY_3_HOURS -> 3 * 3_600L
        RefreshChoice.EVERY_6_HOURS -> 6 * 3_600L
        RefreshChoice.MANUAL, RefreshChoice.NOT_ON_MOBILE -> null
    }
}

/**
 * Rolling 13-month byte and request meter partitioned by calendar month and [DataSource].
 */
@Serializable(with = DataUsageSerializer::class)
data class DataUsage(
    val since: Instant = Instant.now(),
    val months: Map<String, Map<DataSource, Tally>> = emptyMap(),
) {
    @Serializable(with = DataUsageTallySerializer::class)
    data class Tally(
        val wifi: Long = 0L,
        val mobile: Long = 0L,
        val requests: Int = 0,
    ) {
        val total: Long
            get() = wifi + mobile
    }

    fun added(
        source: DataSource,
        bytes: Long,
        metered: Boolean,
        at: Instant,
        zone: ZoneId,
    ): DataUsage {
        val key = monthKey(at, zone)
        val nextMonths = months.toMutableMap()
        val monthMap = (nextMonths[key] ?: emptyMap()).toMutableMap()
        val prev = monthMap[source] ?: Tally()
        monthMap[source] = Tally(
            wifi = prev.wifi + if (metered) 0L else bytes,
            mobile = prev.mobile + if (metered) bytes else 0L,
            requests = prev.requests + 1,
        )
        nextMonths[key] = monthMap

        if (nextMonths.size > MONTHS_KEPT) {
            val keysToKeep = nextMonths.keys.sorted().takeLast(MONTHS_KEPT).toHashSet()
            nextMonths.keys.retainAll(keysToKeep)
        }
        return copy(months = nextMonths)
    }

    fun tally(
        source: DataSource? = null,
        inMonthOf: Instant? = null,
        zone: ZoneId = ZoneOffset.UTC,
    ): Tally {
        var wifi = 0L
        var mobile = 0L
        var requests = 0

        val targetMonths = if (inMonthOf != null) {
            listOfNotNull(months[monthKey(inMonthOf, zone)])
        } else {
            months.values
        }

        for (bySource in targetMonths) {
            if (source != null) {
                val t = bySource[source] ?: continue
                wifi += t.wifi
                mobile += t.mobile
                requests += t.requests
            } else {
                for (t in bySource.values) {
                    wifi += t.wifi
                    mobile += t.mobile
                    requests += t.requests
                }
            }
        }
        return Tally(wifi = wifi, mobile = mobile, requests = requests)
    }

    fun mobileBytes(inMonthOf: Instant, zone: ZoneId): Long =
        tally(inMonthOf = inMonthOf, zone = zone).mobile

    fun averageRequest(source: DataSource): Long? {
        val t = tally(source = source)
        return if (t.requests == 0) null else t.total / t.requests
    }

    fun reset(at: Instant): DataUsage =
        DataUsage(since = at, months = emptyMap())

    companion object {
        const val MONTHS_KEPT: Int = 13

        fun monthKey(at: Instant, zone: ZoneId): String {
            val zdt = at.atZone(zone)
            return "%04d-%02d".format(Locale.ROOT, zdt.year, zdt.monthValue)
        }
    }
}

object DataUsageTallySerializer : KSerializer<DataUsage.Tally> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("DataUsage.Tally") {
        element<Long>("wifi")
        element<Long>("mobile")
        element<Int>("requests")
    }

    override fun serialize(encoder: Encoder, value: DataUsage.Tally) {
        encoder.encodeStructure(descriptor) {
            encodeLongElement(descriptor, 0, value.wifi)
            encodeLongElement(descriptor, 1, value.mobile)
            encodeIntElement(descriptor, 2, value.requests)
        }
    }

    override fun deserialize(decoder: Decoder): DataUsage.Tally {
        val (obj, _) = decoder.asJsonObject("DataUsage.Tally")
        val wifi = obj["wifi"]?.let { elem ->
            val prim = elem as? JsonPrimitive
                ?: throw SerializationException("Expected integer for 'wifi'")
            if (prim is JsonNull) 0L else if (prim.isString) {
                throw SerializationException("Expected integer for 'wifi'")
            } else {
                prim.longOrNull ?: throw SerializationException("Invalid integer for 'wifi': ${prim.content}")
            }
        } ?: 0L
        val mobile = obj["mobile"]?.let { elem ->
            val prim = elem as? JsonPrimitive
                ?: throw SerializationException("Expected integer for 'mobile'")
            if (prim is JsonNull) 0L else if (prim.isString) {
                throw SerializationException("Expected integer for 'mobile'")
            } else {
                prim.longOrNull ?: throw SerializationException("Invalid integer for 'mobile': ${prim.content}")
            }
        } ?: 0L
        val requests = obj.optionalInt("requests") ?: 0
        return DataUsage.Tally(wifi = wifi, mobile = mobile, requests = requests)
    }
}

object DataUsageSerializer : KSerializer<DataUsage> {
    private val monthsSerializer = MapSerializer(
        String.serializer(),
        MapSerializer(DataSource.serializer(), DataUsage.Tally.serializer()),
    )

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("DataUsage") {
        element("since", IsoInstantSerializer.descriptor)
        element("months", monthsSerializer.descriptor)
    }

    override fun serialize(encoder: Encoder, value: DataUsage) {
        encoder.encodeStructure(descriptor) {
            encodeSerializableElement(descriptor, 0, IsoInstantSerializer, value.since)
            encodeSerializableElement(descriptor, 1, monthsSerializer, value.months)
        }
    }

    override fun deserialize(decoder: Decoder): DataUsage {
        val (obj, json) = decoder.asJsonObject("DataUsage")
        val since = obj.decodeOrNull("since", json, IsoInstantSerializer) ?: Instant.now()
        val months = obj.decodeOrNull("months", json, monthsSerializer) ?: emptyMap()
        return DataUsage(since = since, months = months)
    }
}
