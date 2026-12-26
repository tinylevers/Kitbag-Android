package dev.kosuke.kitbag.weather

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.Forecast
import dev.kosuke.kitbag.core.WeatherKind
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * User-selected weather measurement unit system matching iOS Kitbag v0.8.5.
 */
enum class UnitPreference(
    val rawValue: String,
    @param:StringRes val labelRes: Int,
) {
    AUTOMATIC("automatic", R.string.weather_units_auto),
    METRIC("metric", R.string.weather_units_metric),
    US("us", R.string.weather_units_us),
    ;

    fun usesUSUnits(locale: Locale = Locale.getDefault()): Boolean = when (this) {
        AUTOMATIC -> locale.country.uppercase(Locale.ROOT) in US_REGIONS
        METRIC -> false
        US -> true
    }

    companion object {
        private val US_REGIONS = setOf("US", "LR", "MM")

        fun fromRawValue(rawValue: String): UnitPreference? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

/**
 * Converts Open-Meteo SI/metric quantities into localized display values in Metric or US units.
 */
class WeatherFormat(
    val usesUSUnits: Boolean,
) {
    val windUnit: String
        get() = if (usesUSUnits) "mph" else "km/h"

    val rainUnit: String
        get() = if (usesUSUnits) "in" else "mm"

    val pressureUnit: String
        get() = if (usesUSUnits) "inHg" else "hPa"

    fun temperatureValue(celsius: Double): Double =
        if (usesUSUnits) (celsius * 9.0 / 5.0) + 32.0 else celsius

    fun temperature(celsius: Double): String =
        "${temperatureValue(celsius).roundToInt()}°"

    fun windValue(kmh: Double): Double =
        if (usesUSUnits) kmh * KMH_TO_MPH else kmh

    fun wind(kmh: Double): String =
        "${windValue(kmh).roundToInt()} $windUnit"

    fun rainValue(mm: Double): Double =
        if (usesUSUnits) mm / MM_PER_INCH else mm

    fun rain(mm: Double): String {
        val v = rainValue(mm)
        return if (usesUSUnits) {
            if (v < 0.005) "0 $rainUnit" else String.format(Locale.ROOT, "%.2f %s", v, rainUnit)
        } else {
            if (v < 0.05) {
                "0 $rainUnit"
            } else if (v >= 10.0) {
                "${v.roundToInt()} $rainUnit"
            } else {
                val formatted = String.format(Locale.ROOT, "%.1f", v).removeSuffix(".0")
                "$formatted $rainUnit"
            }
        }
    }

    fun rainShort(mm: Double): String {
        val v = rainValue(mm)
        return if (usesUSUnits) {
            if (v < 0.005) "0" else String.format(Locale.ROOT, "%.2f", v)
        } else {
            if (v < 0.05) {
                "0"
            } else if (v >= 10.0) {
                "${v.roundToInt()}"
            } else {
                String.format(Locale.ROOT, "%.1f", v).removeSuffix(".0")
            }
        }
    }

    fun pressureValue(hPa: Double): Double =
        if (usesUSUnits) hPa * HPA_TO_INHG else hPa

    fun pressure(hPa: Double): String {
        val v = pressureValue(hPa)
        return if (usesUSUnits) {
            String.format(Locale.ROOT, "%.2f %s", v, pressureUnit)
        } else {
            "${v.roundToInt()} $pressureUnit"
        }
    }

    fun pressureShort(hPa: Double): String {
        val v = pressureValue(hPa)
        return if (usesUSUnits) {
            String.format(Locale.ROOT, "%.2f", v)
        } else {
            "${v.roundToInt()}"
        }
    }

    fun distance(metres: Double): String {
        val safeMetres = metres.coerceAtLeast(0.0)
        return if (usesUSUnits) {
            val miles = safeMetres / METRES_PER_MILE
            if (miles >= 10.0) {
                "${miles.roundToInt()} mi"
            } else if (miles >= 0.5) {
                val text = String.format(Locale.ROOT, "%.1f", miles).removeSuffix(".0")
                "$text mi"
            } else {
                val feet = safeMetres * FEET_PER_METRE
                "${feet.roundToInt()} ft"
            }
        } else {
            if (safeMetres >= 1000.0) {
                val km = safeMetres / 1000.0
                if (km >= 10.0) {
                    "${km.roundToInt()} km"
                } else {
                    val text = String.format(Locale.ROOT, "%.1f", km).removeSuffix(".0")
                    "$text km"
                }
            } else {
                "${safeMetres.roundToInt()} m"
            }
        }
    }

    fun percent(value: Double): String =
        "${value.coerceIn(0.0, 100.0).roundToInt()}%"

    companion object {
        private const val KMH_TO_MPH = 0.6213711922
        private const val MM_PER_INCH = 25.4
        private const val HPA_TO_INHG = 0.029529983
        private const val METRES_PER_MILE = 1609.344
        private const val FEET_PER_METRE = 3.28084

        private val COMPASS_POINTS = arrayOf(
            "N", "NNE", "NE", "ENE",
            "E", "ESE", "SE", "SSE",
            "S", "SSW", "SW", "WSW",
            "W", "WNW", "NW", "NNW",
        )

        /** Index of the nearest of the 16 compass points, or null for a direction that is not a number. */
        fun compassIndex(degrees: Double): Int? {
            if (!degrees.isFinite()) return null
            val normalized = ((degrees % 360.0) + 360.0) % 360.0
            return ((normalized / 22.5) + 0.5).toInt() % COMPASS_POINTS.size
        }

        fun compass(degrees: Double): String = compassIndex(degrees)?.let { COMPASS_POINTS[it] } ?: "—"
    }
}

/**
 * 8 daily weather summary metrics shown on WeatherScreen and opened in detail dialogs.
 */
enum class WeatherMetric(
    @param:StringRes val titleRes: Int,
) {
    TEMPERATURE(R.string.weather_metric_temperature),
    SUN(R.string.weather_metric_sun),
    UV(R.string.weather_metric_uv),
    RAIN(R.string.weather_metric_rain),
    WIND(R.string.weather_metric_wind),
    HUMIDITY(R.string.weather_metric_humidity),
    PRESSURE(R.string.weather_metric_pressure),
    CLOUD(R.string.weather_metric_cloud),
    ;
}

/**
 * Formatted reading for a daily [WeatherMetric] tile or detail figure.
 */
data class MetricReading(
    val primary: String,
    val secondary: String? = null,
    val numericValue: Double? = null,
    val secondaryNumericValue: Double? = null,
)

/**
 * Extracts formatted daily readings, hourly metric values, and UV/daylight helpers matching iOS `WeatherDetail.swift`.
 */
object MetricReader {
    fun reading(
        metric: WeatherMetric,
        forecast: Forecast,
        day: Forecast.Day,
        format: WeatherFormat,
        locale: Locale = Locale.getDefault(),
    ): MetricReading? {
        val zone = forecast.zone
        val averages = forecast.averages(day.date)
        return when (metric) {
            WeatherMetric.TEMPERATURE -> MetricReading(
                primary = "${format.temperature(day.maxTemperature)} / ${format.temperature(day.minTemperature)}",
                numericValue = format.temperatureValue(day.maxTemperature),
                secondaryNumericValue = format.temperatureValue(day.minTemperature),
            )

            WeatherMetric.SUN -> {
                val sunrise = day.sunrise
                val sunset = day.sunset
                if (sunrise == null && sunset == null) {
                    null
                } else {
                    val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
                    val riseText = sunrise?.atZone(zone)?.let(timeFmt::format) ?: "—"
                    val setText = sunset?.atZone(zone)?.let(timeFmt::format) ?: "—"
                    MetricReading(
                        primary = riseText,
                        secondary = setText,
                        numericValue = daylightMinutes(sunrise, sunset)?.toDouble(),
                    )
                }
            }

            WeatherMetric.UV -> {
                val uv = day.uvIndexMax ?: averages.uvIndex ?: return null
                MetricReading(
                    primary = formatUv(uv),
                    numericValue = uv,
                )
            }

            WeatherMetric.RAIN -> {
                val total = day.precipitationSum
                val pop = day.precipitationProbabilityMax
                if (total == null && pop == null) {
                    null
                } else {
                    MetricReading(
                        primary = total?.let(format::rain) ?: "—",
                        secondary = pop?.let(format::percent),
                        numericValue = total?.let(format::rainValue) ?: pop,
                    )
                }
            }

            WeatherMetric.WIND -> {
                val wind = day.windSpeedMax ?: averages.windSpeed ?: return null
                val gust = day.windGustsMax
                MetricReading(
                    primary = format.wind(wind),
                    secondary = gust?.let(format::wind),
                    numericValue = format.windValue(wind),
                )
            }

            WeatherMetric.HUMIDITY -> {
                val hum = averages.humidity ?: return null
                MetricReading(
                    primary = format.percent(hum),
                    numericValue = hum,
                )
            }

            WeatherMetric.PRESSURE -> {
                val pressure = averages.pressure ?: return null
                MetricReading(
                    primary = format.pressure(pressure),
                    numericValue = format.pressureValue(pressure),
                )
            }

            WeatherMetric.CLOUD -> {
                val cloud = averages.cloudCover
                val vis = averages.minVisibility
                if (cloud == null && vis == null) {
                    null
                } else {
                    MetricReading(
                        primary = cloud?.let(format::percent) ?: "—",
                        secondary = vis?.let(format::distance),
                        numericValue = cloud,
                    )
                }
            }
        }
    }

    fun hourlyValue(
        metric: WeatherMetric,
        hour: Forecast.Hour,
        format: WeatherFormat,
    ): Double? = when (metric) {
        WeatherMetric.TEMPERATURE -> format.temperatureValue(hour.temperature)
        WeatherMetric.SUN -> if (hour.isDay) 1.0 else 0.0
        WeatherMetric.UV -> hour.uvIndex
        WeatherMetric.RAIN -> hour.precipitation?.let(format::rainValue) ?: hour.precipitationProbability
        WeatherMetric.WIND -> format.windValue(hour.windSpeed)
        WeatherMetric.HUMIDITY -> hour.humidity
        WeatherMetric.PRESSURE -> hour.pressure?.let(format::pressureValue)
        WeatherMetric.CLOUD -> hour.cloudCover
    }

    @StringRes
    fun uvLevelRes(uv: Double): Int = when {
        uv < 3.0 -> R.string.weather_uv_low
        uv < 6.0 -> R.string.weather_uv_moderate
        uv < 8.0 -> R.string.weather_uv_high
        uv < 11.0 -> R.string.weather_uv_very_high
        else -> R.string.weather_uv_extreme
    }

    fun formatUv(uv: Double): String {
        val rounded = (uv * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) {
            rounded.roundToInt().toString()
        } else {
            String.format(Locale.ROOT, "%.1f", rounded)
        }
    }

    fun daylightMinutes(sunrise: Instant?, sunset: Instant?): Long? {
        if (sunrise == null || sunset == null) return null
        val mins = Duration.between(sunrise, sunset).toMinutes()
        return mins.takeIf { it >= 0L }
    }

    fun formatTime(instant: Instant, zone: ZoneId, locale: Locale = Locale.getDefault()): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(locale)
            .format(instant.atZone(zone))
}

@StringRes
fun WeatherKind.labelRes(): Int = when (this) {
    WeatherKind.CLEAR -> R.string.weather_kind_clear
    WeatherKind.MAINLY_CLEAR -> R.string.weather_kind_mainly_clear
    WeatherKind.PARTLY_CLOUDY -> R.string.weather_kind_partly_cloudy
    WeatherKind.OVERCAST -> R.string.weather_kind_overcast
    WeatherKind.FOG -> R.string.weather_kind_fog
    WeatherKind.DRIZZLE -> R.string.weather_kind_drizzle
    WeatherKind.FREEZING_DRIZZLE -> R.string.weather_kind_freezing_drizzle
    WeatherKind.RAIN -> R.string.weather_kind_rain
    WeatherKind.HEAVY_RAIN -> R.string.weather_kind_heavy_rain
    WeatherKind.FREEZING_RAIN -> R.string.weather_kind_freezing_rain
    WeatherKind.SNOW -> R.string.weather_kind_snow
    WeatherKind.HEAVY_SNOW -> R.string.weather_kind_heavy_snow
    WeatherKind.SNOW_GRAINS -> R.string.weather_kind_snow_grains
    WeatherKind.RAIN_SHOWERS -> R.string.weather_kind_rain_showers
    WeatherKind.HEAVY_RAIN_SHOWERS -> R.string.weather_kind_heavy_rain_showers
    WeatherKind.SNOW_SHOWERS -> R.string.weather_kind_snow_showers
    WeatherKind.THUNDERSTORM -> R.string.weather_kind_thunderstorm
    WeatherKind.THUNDERSTORM_WITH_HAIL -> R.string.weather_kind_thunderstorm_hail
    WeatherKind.UNKNOWN -> R.string.weather_kind_unknown
}

fun WeatherKind.icon(isDay: Boolean = true): ImageVector = when (this) {
    WeatherKind.CLEAR, WeatherKind.MAINLY_CLEAR ->
        if (isDay) Icons.Rounded.WbSunny else Icons.Rounded.NightsStay
    WeatherKind.PARTLY_CLOUDY -> Icons.Rounded.WbCloudy
    WeatherKind.OVERCAST -> Icons.Rounded.Cloud
    WeatherKind.FOG -> Icons.Rounded.Air
    WeatherKind.DRIZZLE, WeatherKind.FREEZING_DRIZZLE -> Icons.Rounded.Grain
    WeatherKind.RAIN,
    WeatherKind.HEAVY_RAIN,
    WeatherKind.FREEZING_RAIN,
    WeatherKind.RAIN_SHOWERS,
    WeatherKind.HEAVY_RAIN_SHOWERS,
    -> Icons.Rounded.WaterDrop
    WeatherKind.SNOW,
    WeatherKind.HEAVY_SNOW,
    WeatherKind.SNOW_GRAINS,
    WeatherKind.SNOW_SHOWERS,
    -> Icons.Rounded.AcUnit
    WeatherKind.THUNDERSTORM, WeatherKind.THUNDERSTORM_WITH_HAIL -> Icons.Rounded.Thunderstorm
    WeatherKind.UNKNOWN -> Icons.AutoMirrored.Rounded.HelpOutline
}

/** The color of the weather's symbol. */
fun WeatherKind.symbolColor(isDay: Boolean): Color = when (this) {
    WeatherKind.CLEAR, WeatherKind.MAINLY_CLEAR -> if (isDay) Color(0xFFF2A900) else Color(0xFF6B66D6)
    WeatherKind.PARTLY_CLOUDY, WeatherKind.OVERCAST, WeatherKind.FOG -> Color(0xFF99A6B8)
    WeatherKind.DRIZZLE, WeatherKind.RAIN, WeatherKind.HEAVY_RAIN, WeatherKind.RAIN_SHOWERS,
    WeatherKind.HEAVY_RAIN_SHOWERS, WeatherKind.FREEZING_DRIZZLE, WeatherKind.FREEZING_RAIN,
    -> Color(0xFF32ADE6)
    WeatherKind.SNOW, WeatherKind.HEAVY_SNOW, WeatherKind.SNOW_GRAINS, WeatherKind.SNOW_SHOWERS -> Color(0xFF5AC8FA)
    WeatherKind.THUNDERSTORM, WeatherKind.THUNDERSTORM_WITH_HAIL -> Color(0xFFD9A400)
    WeatherKind.UNKNOWN -> Color(0xFF8E8E93)
}

/** The tint of a card that shows this weather. */
fun WeatherKind.cardTint(isDay: Boolean): Color = when (this) {
    WeatherKind.CLEAR, WeatherKind.MAINLY_CLEAR -> if (isDay) Color(0xFF4C9BFF) else Color(0xFF5B5BD6)
    WeatherKind.PARTLY_CLOUDY -> if (isDay) Color(0xFF6AA6E8) else Color(0xFF6A6FC9)
    WeatherKind.OVERCAST, WeatherKind.FOG -> Color(0xFF7A8CA8)
    WeatherKind.DRIZZLE, WeatherKind.RAIN, WeatherKind.HEAVY_RAIN, WeatherKind.RAIN_SHOWERS,
    WeatherKind.HEAVY_RAIN_SHOWERS, WeatherKind.FREEZING_DRIZZLE, WeatherKind.FREEZING_RAIN,
    -> Color(0xFF4A7FB5)
    WeatherKind.SNOW, WeatherKind.HEAVY_SNOW, WeatherKind.SNOW_GRAINS, WeatherKind.SNOW_SHOWERS -> Color(0xFF7FC4E6)
    WeatherKind.THUNDERSTORM, WeatherKind.THUNDERSTORM_WITH_HAIL -> Color(0xFF8B6BD6)
    WeatherKind.UNKNOWN -> Color(0xFF8E8E93)
}
