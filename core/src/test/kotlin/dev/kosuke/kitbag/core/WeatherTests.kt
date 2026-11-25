package dev.kosuke.kitbag.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.URI
import java.net.URLDecoder
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

// A shortened answer in the shape the Open-Meteo forecast service returns. The numbers are invented.
class WeatherTests {
    private val samplePlace = Place(
        name = "Springfield",
        detail = "Illinois, United States",
        latitude = 39.7817,
        longitude = -89.6501,
    )

    private val forecastJson = """
        {
          "latitude": 43.07, "longitude": -89.4, "timezone": "America/Chicago", "utc_offset_seconds": -18000,
          "current": {
            "time": "2026-10-18T14:15", "interval": 900, "temperature_2m": 12.5, "relative_humidity_2m": 61,
            "apparent_temperature": 10.2, "is_day": 1, "weather_code": 2, "pressure_msl": 1016.4,
            "wind_speed_10m": 14.4, "wind_direction_10m": 250, "wind_gusts_10m": 30.2
          },
          "hourly": {
            "time": ["2026-10-18T13:00", "2026-10-18T14:00", "2026-10-18T15:00", "2026-10-18T16:00"],
            "temperature_2m": [12.0, 12.5, 12.9, null],
            "apparent_temperature": [9.8, 10.2, 10.6, 10.0],
            "weather_code": [2, 2, 3, 61],
            "precipitation_probability": [5, 10, 40, null],
            "is_day": [1, 1, 1, 0],
            "uv_index": [2.1, 1.8, 1.2, 0.0],
            "visibility": [24140.0, 24140.0, 20000.0, 9000.0],
            "wind_speed_10m": [13.0, 14.4, 15.0, 16.0],
            "relative_humidity_2m": [60, 61, 62, 63],
            "precipitation": [0.0, 0.0, 0.2, null],
            "cloud_cover": [20, 30, 80, 100],
            "pressure_msl": [1016.5, 1016.4, 1015.2, 1014.0],
            "wind_gusts_10m": [25.0, 30.2, 32.0, 35.0],
            "wind_direction_10m": [240, 250, 255, 260]
          },
          "daily": {
            "time": ["2026-10-18", "2026-10-19"],
            "weather_code": [2, 61],
            "temperature_2m_max": [13.4, 9.0],
            "temperature_2m_min": [4.1, 3.0],
            "precipitation_probability_max": [10, 80],
            "precipitation_sum": [0.0, 6.5],
            "uv_index_max": [3.4, 1.9],
            "sunrise": ["2026-10-18T07:12", "2026-10-19T07:13"],
            "sunset": ["2026-10-18T18:03", "2026-10-19T18:01"],
            "wind_speed_10m_max": [20.0, 28.0],
            "wind_gusts_10m_max": [30.2, 40.0]
          }
        }
    """.trimIndent()

    private val localFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    private fun moment(text: String, zone: String = "America/Chicago"): Instant =
        LocalDateTime.parse(text, localFormatter).atZone(ZoneId.of(zone)).toInstant()

    @Test
    fun groupsWMOCodes() {
        assertEquals(WeatherKind.CLEAR, WeatherKind.fromCode(0))
        assertEquals(WeatherKind.OVERCAST, WeatherKind.fromCode(3))
        assertEquals(WeatherKind.FOG, WeatherKind.fromCode(45))
        assertEquals(WeatherKind.HEAVY_RAIN, WeatherKind.fromCode(65))
        assertEquals(WeatherKind.SNOW, WeatherKind.fromCode(73))
        assertEquals(WeatherKind.THUNDERSTORM, WeatherKind.fromCode(95))
        assertEquals(WeatherKind.THUNDERSTORM_WITH_HAIL, WeatherKind.fromCode(99))
        assertEquals(WeatherKind.UNKNOWN, WeatherKind.fromCode(4))
    }

    @Test
    fun picksASymbolForDayOrNight() {
        assertEquals("sun.max.fill", WeatherKind.CLEAR.symbolName(isDay = true))
        assertEquals("moon.stars.fill", WeatherKind.CLEAR.symbolName(isDay = false))
        assertEquals("cloud.rain.fill", WeatherKind.RAIN.symbolName(isDay = false))
    }

    @Test
    fun buildsTheForecastRequest() {
        val url = URI(OpenMeteo.forecastUrl(samplePlace))
        val items = (url.rawQuery ?: "").split("&").associate { pair ->
            val idx = pair.indexOf('=')
            val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
            val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
            k to v
        }
        assertEquals("api.open-meteo.com", url.host)
        assertEquals("39.7817", items["latitude"])
        assertEquals("-89.6501", items["longitude"])
        assertEquals("auto", items["timezone"])
        assertTrue(items["current"]?.contains("temperature_2m") == true)
        assertTrue(items["hourly"]?.contains("precipitation_probability") == true)
        assertTrue(items["daily"]?.contains("sunrise") == true)
        assertEquals("7", items["past_days"])
        assertEquals("10", items["forecast_days"])
        assertTrue(items["hourly"]?.contains("cloud_cover") == true)
        assertTrue(items["hourly"]?.contains("wind_gusts_10m") == true)
    }

    @Test
    fun decodesAForecast() {
        val fetched = moment("2026-10-18T14:16")
        val forecast = OpenMeteo.decodeForecast(forecastJson.toByteArray(Charsets.UTF_8), samplePlace, fetched)
        assertEquals("America/Chicago", forecast.timeZoneID)
        assertEquals(12.5, forecast.current.temperature)
        assertEquals(moment("2026-10-18T14:15"), forecast.current.time)
        assertEquals(WeatherKind.PARTLY_CLOUDY, forecast.current.kind)
        assertTrue(forecast.current.isDay)
        assertEquals(30.2, forecast.current.windGusts)
        // The hour with no temperature is dropped, not guessed.
        assertEquals(3, forecast.hourly.size)
        assertEquals(40.0, forecast.hourly[2].precipitationProbability)
        assertEquals(80.0, forecast.hourly[2].cloudCover)
        assertEquals(62.0, forecast.hourly[2].humidity)
        assertEquals(0.2, forecast.hourly[2].precipitation)
        assertEquals(1015.2, forecast.hourly[2].pressure)
        assertEquals(32.0, forecast.hourly[2].windGusts)
        assertEquals(255.0, forecast.hourly[2].windDirection)
        assertEquals(40.0, forecast.daily[1].windGustsMax)
        assertEquals(2, forecast.daily.size)
        assertEquals(LocalDate(2026, 10, 18), forecast.daily[0].date)
        assertEquals(13.4, forecast.daily[0].maxTemperature)
        assertEquals(WeatherKind.RAIN, forecast.daily[1].kind)
        assertEquals(moment("2026-10-18T07:12"), forecast.daily[0].sunrise)
        assertEquals(moment("2026-10-18T18:03"), forecast.daily[0].sunset)
    }

    @Test
    fun findsTheHoursAheadAndToday() {
        val forecast = OpenMeteo.decodeForecast(forecastJson.toByteArray(Charsets.UTF_8), samplePlace, Instant.now())
        val now = moment("2026-10-18T14:20")
        assertEquals(
            listOf(moment("2026-10-18T14:00"), moment("2026-10-18T15:00")),
            forecast.hours(from = now, count = 2).map { it.time },
        )
        assertEquals(13.4, forecast.today(now)?.maxTemperature)
        assertNull(forecast.today(moment("2026-10-30T10:00")))
    }

    @Test
    fun findsTheHoursAndTheSummaryOfADay() {
        val forecast = OpenMeteo.decodeForecast(forecastJson.toByteArray(Charsets.UTF_8), samplePlace, Instant.now())
        val today = LocalDate(2026, 10, 18)
        assertEquals(3, forecast.hours(on = today).size)
        assertTrue(forecast.hours(on = LocalDate(2026, 10, 19)).isEmpty())
        assertEquals(13.4, forecast.day(today)?.maxTemperature)
        assertNull(forecast.day(LocalDate(2026, 10, 30)))
    }

    @Test
    fun readsAnOldCachedForecastWithoutTheNewFields() {
        val forecast = OpenMeteo.decodeForecast(forecastJson.toByteArray(Charsets.UTF_8), samplePlace, moment("2026-10-18T14:16"))
        val encoded = Json.encodeToJsonElement(Forecast.serializer(), forecast).jsonObject.toMutableMap()
        val strippedKeys = setOf("humidity", "precipitation", "cloudCover", "windGusts", "windDirection", "pressure")
        val strippedHours = encoded["hourly"]!!.jsonArray.map { elem ->
            JsonObject(elem.jsonObject.filterKeys { it !in strippedKeys })
        }
        encoded["hourly"] = JsonArray(strippedHours)
        val oldJson = Json.encodeToString(JsonObject.serializer(), JsonObject(encoded))
        val decoded = Json.decodeFromString(Forecast.serializer(), oldJson)
        assertNull(decoded.hourly[0].cloudCover)
        assertEquals(forecast.hourly[0].temperature, decoded.hourly[0].temperature)
    }

    @Test
    fun readsTheTimesInThePlacesZoneNotThePhones() {
        val forecast = OpenMeteo.decodeForecast(forecastJson.toByteArray(Charsets.UTF_8), samplePlace, Instant.now())
        assertEquals(moment("2026-10-18T19:15", zone = "UTC"), forecast.current.time)
    }

    @Test
    fun reportsAServiceError() {
        val json = """{"error": true, "reason": "Latitude must be in range of -90 to 90°."}"""
        val ex = assertThrows(OpenMeteoException.Service::class.java) {
            OpenMeteo.decodeForecast(json.toByteArray(Charsets.UTF_8), samplePlace, Instant.now())
        }
        assertEquals("Latitude must be in range of -90 to 90°.", ex.reason)
    }

    @Test
    fun rejectsAnAnswerWithoutHours() {
        val json = forecastJson
            .replace(""""2026-10-18T13:00", "2026-10-18T14:00", "2026-10-18T15:00", "2026-10-18T16:00"""", "")
            .replace("[12.0, 12.5, 12.9, null]", "[]")
            .replace("[2, 2, 3, 61]", "[]")
        assertThrows(OpenMeteoException.MissingData::class.java) {
            OpenMeteo.decodeForecast(json.toByteArray(Charsets.UTF_8), samplePlace, Instant.now())
        }
    }

    @Test
    fun roundTripsAForecastThroughJSON() {
        val forecast = OpenMeteo.decodeForecast(forecastJson.toByteArray(Charsets.UTF_8), samplePlace, moment("2026-10-18T14:16"))
        val encoded = Json.encodeToString(Forecast.serializer(), forecast)
        assertEquals(forecast, Json.decodeFromString(Forecast.serializer(), encoded))
    }

    @Test
    fun averagesTheHoursOfADay() {
        val start = ZonedDateTime.of(2026, 10, 18, 0, 0, 0, 0, ZoneId.of("UTC")).toInstant()
        fun hour(offset: Int, humidity: Double?, pressure: Double?, visibility: Double?): Forecast.Hour = Forecast.Hour(
            time = start.plusSeconds(offset * 3600L),
            temperature = 10.0,
            apparentTemperature = 10.0,
            precipitationProbability = null,
            code = 0,
            isDay = true,
            windSpeed = 5.0,
            uvIndex = null,
            visibility = visibility,
            humidity = humidity,
            precipitation = null,
            cloudCover = null,
            windGusts = null,
            windDirection = null,
            pressure = pressure,
        )
        val forecast = Forecast(
            place = Place(name = "X", latitude = 0.0, longitude = 0.0),
            fetchedAt = start,
            timeZoneID = "UTC",
            current = Forecast.Current(
                time = start, temperature = 10.0, apparentTemperature = 10.0, humidity = 50.0,
                windSpeed = 5.0, windGusts = null, windDirection = 0.0, pressure = 1000.0, isDay = true, code = 0,
            ),
            hourly = listOf(
                hour(0, 40.0, 1000.0, 20000.0),
                hour(1, 60.0, 1010.0, 8000.0),
                hour(2, null, null, null),
                hour(30, 99.0, 900.0, 1.0), // the next day
            ),
            daily = emptyList(),
        )
        val averages = forecast.averages(LocalDate(2026, 10, 18))
        assertEquals(50.0, averages.humidity)
        assertEquals(1005.0, averages.pressure)
        assertEquals(8000.0, averages.minVisibility)
        assertNull(averages.cloudCover)
        assertNull(forecast.averages(LocalDate(2026, 1, 1)).humidity)
    }
}
