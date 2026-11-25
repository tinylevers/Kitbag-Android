package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.encodeStructure
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.net.URLEncoder
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

/**
 * Named geographic location for Open-Meteo forecasts.
 */
@Serializable(with = PlaceSerializer::class)
data class Place(
    val name: String,
    val detail: String = "",
    val latitude: Double,
    val longitude: Double,
) {
    companion object {
        fun make(candidate: PlaceCandidate): Place? =
            PlaceNormalization.make(candidate)

        fun results(candidates: List<PlaceCandidate>, limit: Int = 8): List<Place> =
            PlaceNormalization.results(candidates, limit)
    }
}

object PlaceSerializer : KSerializer<Place> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Place") {
        element<String>("name")
        element<String>("detail")
        element<Double>("latitude")
        element<Double>("longitude")
    }

    override fun serialize(encoder: Encoder, value: Place) {
        encoder.encodeStructure(descriptor) {
            encodeStringElement(descriptor, 0, value.name)
            encodeStringElement(descriptor, 1, value.detail)
            encodeDoubleElement(descriptor, 2, value.latitude)
            encodeDoubleElement(descriptor, 3, value.longitude)
        }
    }

    override fun deserialize(decoder: Decoder): Place {
        val (obj, _) = decoder.asJsonObject("Place")
        val name = obj.requireString("name")
        val detail = obj.optionalString("detail") ?: ""
        val latitude = obj.optionalDouble("latitude")
            ?: throw SerializationException("Missing required 'latitude' in Place")
        val longitude = obj.optionalDouble("longitude")
            ?: throw SerializationException("Missing required 'longitude' in Place")
        return Place(name = name, detail = detail, latitude = latitude, longitude = longitude)
    }
}

/**
 * WMO 4677 weather interpretation code categories mapped to SF Symbol-compatible icon keys.
 */
enum class WeatherKind {
    CLEAR,
    MAINLY_CLEAR,
    PARTLY_CLOUDY,
    OVERCAST,
    FOG,
    DRIZZLE,
    FREEZING_DRIZZLE,
    RAIN,
    HEAVY_RAIN,
    FREEZING_RAIN,
    SNOW,
    HEAVY_SNOW,
    SNOW_GRAINS,
    RAIN_SHOWERS,
    HEAVY_RAIN_SHOWERS,
    SNOW_SHOWERS,
    THUNDERSTORM,
    THUNDERSTORM_WITH_HAIL,
    UNKNOWN,
    ;

    fun symbolName(isDay: Boolean): String = when (this) {
        CLEAR, MAINLY_CLEAR -> if (isDay) "sun.max.fill" else "moon.stars.fill"
        PARTLY_CLOUDY -> if (isDay) "cloud.sun.fill" else "cloud.moon.fill"
        OVERCAST -> "cloud.fill"
        FOG -> "cloud.fog.fill"
        DRIZZLE -> "cloud.drizzle.fill"
        FREEZING_DRIZZLE, FREEZING_RAIN -> "cloud.sleet.fill"
        RAIN -> "cloud.rain.fill"
        HEAVY_RAIN, HEAVY_RAIN_SHOWERS -> "cloud.heavyrain.fill"
        RAIN_SHOWERS -> if (isDay) "cloud.sun.rain.fill" else "cloud.moon.rain.fill"
        SNOW, HEAVY_SNOW, SNOW_GRAINS, SNOW_SHOWERS -> "cloud.snow.fill"
        THUNDERSTORM, THUNDERSTORM_WITH_HAIL -> "cloud.bolt.rain.fill"
        UNKNOWN -> "questionmark.circle"
    }

    companion object {
        fun fromCode(code: Int): WeatherKind = when (code) {
            0 -> CLEAR
            1 -> MAINLY_CLEAR
            2 -> PARTLY_CLOUDY
            3 -> OVERCAST
            45, 48 -> FOG
            51, 53, 55 -> DRIZZLE
            56, 57 -> FREEZING_DRIZZLE
            61, 63 -> RAIN
            65 -> HEAVY_RAIN
            66, 67 -> FREEZING_RAIN
            71, 73 -> SNOW
            75 -> HEAVY_SNOW
            77 -> SNOW_GRAINS
            80, 81 -> RAIN_SHOWERS
            82 -> HEAVY_RAIN_SHOWERS
            85, 86 -> SNOW_SHOWERS
            95 -> THUNDERSTORM
            96, 99 -> THUNDERSTORM_WITH_HAIL
            else -> UNKNOWN
        }
    }
}

/**
 * Decoded Open-Meteo forecast snapshot with current conditions, hourly points, and daily summaries.
 */
@Serializable
data class Forecast(
    val place: Place,
    @Serializable(with = IsoInstantSerializer::class)
    val fetchedAt: Instant,
    val timeZoneID: String,
    val current: Current,
    val hourly: List<Hour>,
    val daily: List<Day>,
) {
    @Serializable
    data class Current(
        @Serializable(with = IsoInstantSerializer::class)
        val time: Instant,
        val temperature: Double,
        val apparentTemperature: Double,
        val humidity: Double? = null,
        val windSpeed: Double,
        val windGusts: Double? = null,
        val windDirection: Double? = null,
        val pressure: Double? = null,
        val isDay: Boolean,
        val code: Int,
    ) {
        val kind: WeatherKind
            get() = WeatherKind.fromCode(code)
    }

    @Serializable
    data class Hour(
        @Serializable(with = IsoInstantSerializer::class)
        val time: Instant,
        val temperature: Double,
        val apparentTemperature: Double,
        val precipitationProbability: Double? = null,
        val code: Int,
        val isDay: Boolean,
        val windSpeed: Double,
        val uvIndex: Double? = null,
        val visibility: Double? = null,
        val humidity: Double? = null,
        val precipitation: Double? = null,
        val cloudCover: Double? = null,
        val windGusts: Double? = null,
        val windDirection: Double? = null,
        val pressure: Double? = null,
    ) {
        val kind: WeatherKind
            get() = WeatherKind.fromCode(code)
    }

    @Serializable
    data class Day(
        val date: LocalDate,
        val code: Int,
        val maxTemperature: Double,
        val minTemperature: Double,
        val precipitationProbabilityMax: Double? = null,
        val precipitationSum: Double? = null,
        val uvIndexMax: Double? = null,
        @Serializable(with = IsoInstantSerializer::class)
        val sunrise: Instant? = null,
        @Serializable(with = IsoInstantSerializer::class)
        val sunset: Instant? = null,
        val windSpeedMax: Double? = null,
        val windGustsMax: Double? = null,
    ) {
        val kind: WeatherKind
            get() = WeatherKind.fromCode(code)
    }

    data class DayAverages(
        val humidity: Double?,
        val pressure: Double?,
        val minVisibility: Double?,
        val cloudCover: Double?,
        val windSpeed: Double? = null,
        val uvIndex: Double? = null,
    )

    val zone: ZoneId
        get() = try {
            ZoneId.of(timeZoneID)
        } catch (_: DateTimeException) {
            ZoneOffset.UTC
        }

    fun hours(from: Instant, count: Int): List<Hour> {
        if (count <= 0) return emptyList()
        return hourly
            .filter { it.time.plusSeconds(3600L).isAfter(from) }
            .sortedBy { it.time }
            .take(count)
    }

    fun hours(on: LocalDate): List<Hour> {
        val z = zone
        return hourly.filter { LocalDate.from(it.time, z) == on }
    }

    fun day(on: LocalDate): Day? =
        daily.firstOrNull { it.date == on }

    fun today(now: Instant = Instant.now()): Day? =
        day(LocalDate.from(now, zone))

    fun averages(on: LocalDate): DayAverages {
        val dayHours = hours(on)
        return DayAverages(
            humidity = averageOrNull(dayHours.mapNotNull { it.humidity }),
            pressure = averageOrNull(dayHours.mapNotNull { it.pressure }),
            minVisibility = dayHours.mapNotNull { it.visibility }.minOrNull(),
            cloudCover = averageOrNull(dayHours.mapNotNull { it.cloudCover }),
            windSpeed = averageOrNull(dayHours.mapNotNull { it.windSpeed }),
            uvIndex = averageOrNull(dayHours.mapNotNull { it.uvIndex }),
        )
    }

    private fun averageOrNull(values: List<Double>): Double? =
        if (values.isEmpty()) null else values.sum() / values.size
}

/**
 * Errors produced while decoding an Open-Meteo response.
 */
sealed class OpenMeteoException(message: String) : Exception(message) {
    class Service(val reason: String) : OpenMeteoException(reason)
    class MissingData : OpenMeteoException("Missing weather data")
}

/**
 * Open-Meteo forecast URL builder and JSON response decoder.
 */
object OpenMeteo {
    private const val BASE_URL = "https://api.open-meteo.com/v1/forecast"
    private const val CURRENT_FIELDS =
        "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m"
    private const val HOURLY_FIELDS =
        "temperature_2m,apparent_temperature,weather_code,precipitation_probability,is_day,uv_index,visibility,wind_speed_10m,relative_humidity_2m,precipitation,cloud_cover,pressure_msl,wind_gusts_10m,wind_direction_10m"
    private const val DAILY_FIELDS =
        "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,uv_index_max,sunrise,sunset,wind_speed_10m_max,wind_gusts_10m_max"

    fun forecastUrl(place: Place): String {
        val params = listOf(
            "latitude" to place.latitude.toString(),
            "longitude" to place.longitude.toString(),
            "timezone" to "auto",
            "current" to CURRENT_FIELDS,
            "hourly" to HOURLY_FIELDS,
            "daily" to DAILY_FIELDS,
            "past_days" to "7",
            "forecast_days" to "10",
        )
        val query = params.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        return "$BASE_URL?$query"
    }

    fun decodeForecast(
        data: ByteArray,
        place: Place,
        fetchedAt: Instant = Instant.now(),
    ): Forecast {
        val root = try {
            CoreJson.json.parseToJsonElement(data.toString(Charsets.UTF_8)) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: throw OpenMeteoException.MissingData()

        val hasError = (root["error"] as? JsonPrimitive)?.booleanOrNull == true
        if (hasError) {
            val reason = root.stringOrNull("reason")?.takeIf { it.isNotEmpty() } ?: "Open-Meteo error"
            throw OpenMeteoException.Service(reason)
        }

        val timeZoneID = root.stringOrNull("timezone") ?: "UTC"
        val zone = try {
            ZoneId.of(timeZoneID)
        } catch (_: DateTimeException) {
            ZoneOffset.UTC
        }

        val currentObj = root["current"] as? JsonObject ?: throw OpenMeteoException.MissingData()
        val currentTime = currentObj.stringOrNull("time")?.let { parseLocalDateTime(it, zone) }
            ?: throw OpenMeteoException.MissingData()
        val current = Forecast.Current(
            time = currentTime,
            temperature = currentObj.doubleOrNull("temperature_2m") ?: throw OpenMeteoException.MissingData(),
            apparentTemperature = currentObj.doubleOrNull("apparent_temperature")
                ?: throw OpenMeteoException.MissingData(),
            humidity = currentObj.doubleOrNull("relative_humidity_2m"),
            windSpeed = currentObj.doubleOrNull("wind_speed_10m") ?: throw OpenMeteoException.MissingData(),
            windGusts = currentObj.doubleOrNull("wind_gusts_10m"),
            windDirection = currentObj.doubleOrNull("wind_direction_10m"),
            pressure = currentObj.doubleOrNull("pressure_msl"),
            isDay = currentObj.isDayOrNull("is_day") ?: true,
            code = currentObj.intOrNull("weather_code") ?: throw OpenMeteoException.MissingData(),
        )

        val hourlyObj = root["hourly"] as? JsonObject ?: throw OpenMeteoException.MissingData()
        val hourTimes = hourlyObj.stringArray("time") ?: throw OpenMeteoException.MissingData()
        val hourTemp = hourlyObj.doubleArray("temperature_2m")
        val hourApparent = hourlyObj.doubleArray("apparent_temperature")
        val hourCode = hourlyObj.intArray("weather_code")
        val hourPop = hourlyObj.doubleArray("precipitation_probability")
        val hourIsDay = hourlyObj.isDayArray("is_day")
        val hourUv = hourlyObj.doubleArray("uv_index")
        val hourVisibility = hourlyObj.doubleArray("visibility")
        val hourWindSpeed = hourlyObj.doubleArray("wind_speed_10m")
        val hourHumidity = hourlyObj.doubleArray("relative_humidity_2m")
        val hourPrecip = hourlyObj.doubleArray("precipitation")
        val hourCloud = hourlyObj.doubleArray("cloud_cover")
        val hourPressure = hourlyObj.doubleArray("pressure_msl")
        val hourGusts = hourlyObj.doubleArray("wind_gusts_10m")
        val hourWindDir = hourlyObj.doubleArray("wind_direction_10m")

        val hours = ArrayList<Forecast.Hour>(hourTimes.size)
        for (i in hourTimes.indices) {
            val timeStr = hourTimes[i] ?: continue
            val time = parseLocalDateTime(timeStr, zone) ?: continue
            val temp = hourTemp.getOrNull(i) ?: continue
            val apparent = hourApparent.getOrNull(i) ?: continue
            val code = hourCode.getOrNull(i) ?: continue
            val windSpeed = hourWindSpeed.getOrNull(i) ?: continue
            val isDay = hourIsDay.getOrNull(i) ?: true

            hours.add(
                Forecast.Hour(
                    time = time,
                    temperature = temp,
                    apparentTemperature = apparent,
                    precipitationProbability = hourPop.getOrNull(i),
                    code = code,
                    isDay = isDay,
                    windSpeed = windSpeed,
                    uvIndex = hourUv.getOrNull(i),
                    visibility = hourVisibility.getOrNull(i),
                    humidity = hourHumidity.getOrNull(i),
                    precipitation = hourPrecip.getOrNull(i),
                    cloudCover = hourCloud.getOrNull(i),
                    windGusts = hourGusts.getOrNull(i),
                    windDirection = hourWindDir.getOrNull(i),
                    pressure = hourPressure.getOrNull(i),
                ),
            )
        }
        if (hours.isEmpty()) throw OpenMeteoException.MissingData()

        val days = ArrayList<Forecast.Day>()
        val dailyObj = root["daily"] as? JsonObject
        if (dailyObj != null) {
            val dayTimes = dailyObj.stringArray("time") ?: emptyList()
            val dayCode = dailyObj.intArray("weather_code")
            val dayMax = dailyObj.doubleArray("temperature_2m_max")
            val dayMin = dailyObj.doubleArray("temperature_2m_min")
            val dayPopMax = dailyObj.doubleArray("precipitation_probability_max")
            val dayPrecipSum = dailyObj.doubleArray("precipitation_sum")
            val dayUvMax = dailyObj.doubleArray("uv_index_max")
            val daySunrise = dailyObj.stringArray("sunrise") ?: emptyList()
            val daySunset = dailyObj.stringArray("sunset") ?: emptyList()
            val dayWindMax = dailyObj.doubleArray("wind_speed_10m_max")
            val dayGustsMax = dailyObj.doubleArray("wind_gusts_10m_max")

            for (i in dayTimes.indices) {
                val date = dayTimes[i]?.let { LocalDate.parse(it) } ?: continue
                val code = dayCode.getOrNull(i) ?: continue
                val maxTemp = dayMax.getOrNull(i) ?: continue
                val minTemp = dayMin.getOrNull(i) ?: continue
                days.add(
                    Forecast.Day(
                        date = date,
                        code = code,
                        maxTemperature = maxTemp,
                        minTemperature = minTemp,
                        precipitationProbabilityMax = dayPopMax.getOrNull(i),
                        precipitationSum = dayPrecipSum.getOrNull(i),
                        uvIndexMax = dayUvMax.getOrNull(i),
                        sunrise = daySunrise.getOrNull(i)?.let { parseLocalDateTime(it, zone) },
                        sunset = daySunset.getOrNull(i)?.let { parseLocalDateTime(it, zone) },
                        windSpeedMax = dayWindMax.getOrNull(i),
                        windGustsMax = dayGustsMax.getOrNull(i),
                    ),
                )
            }
        }

        return Forecast(
            place = place,
            fetchedAt = fetchedAt,
            timeZoneID = timeZoneID,
            current = current,
            hourly = hours,
            daily = days,
        )
    }

    private fun parseLocalDateTime(raw: String, zone: ZoneId): Instant? = try {
        LocalDateTime.parse(raw).atZone(zone).toInstant()
    } catch (_: DateTimeParseException) {
        try {
            Instant.parse(raw)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? {
        val prim = this[key] as? JsonPrimitive ?: return null
        return if (prim is JsonNull || !prim.isString) null else prim.content
    }

    private fun JsonObject.doubleOrNull(key: String): Double? {
        val prim = this[key] as? JsonPrimitive ?: return null
        return if (prim is JsonNull || prim.isString) null else prim.doubleOrNull
    }

    private fun JsonObject.intOrNull(key: String): Int? {
        val prim = this[key] as? JsonPrimitive ?: return null
        return if (prim is JsonNull || prim.isString) null else prim.intOrNull
    }

    private fun JsonObject.isDayOrNull(key: String): Boolean? {
        val prim = this[key] as? JsonPrimitive ?: return null
        if (prim is JsonNull) return null
        prim.booleanOrNull?.let { return it }
        return prim.intOrNull?.let { it != 0 }
    }

    private fun JsonObject.stringArray(key: String): List<String?>? {
        val arr = this[key] as? JsonArray ?: return null
        return arr.map { elem ->
            val prim = elem as? JsonPrimitive ?: return@map null
            if (prim is JsonNull || !prim.isString) null else prim.content
        }
    }

    private fun JsonObject.doubleArray(key: String): List<Double?> {
        val arr = this[key] as? JsonArray ?: return emptyList()
        return arr.map { elem ->
            val prim = elem as? JsonPrimitive ?: return@map null
            if (prim is JsonNull || prim.isString) null else prim.doubleOrNull
        }
    }

    private fun JsonObject.intArray(key: String): List<Int?> {
        val arr = this[key] as? JsonArray ?: return emptyList()
        return arr.map { elem ->
            val prim = elem as? JsonPrimitive ?: return@map null
            if (prim is JsonNull || prim.isString) null else prim.intOrNull
        }
    }

    private fun JsonObject.isDayArray(key: String): List<Boolean?> {
        val arr = this[key] as? JsonArray ?: return emptyList()
        return arr.map { elem ->
            val prim = elem as? JsonPrimitive ?: return@map null
            if (prim is JsonNull) return@map null
            prim.booleanOrNull ?: prim.intOrNull?.let { it != 0 }
        }
    }
}
