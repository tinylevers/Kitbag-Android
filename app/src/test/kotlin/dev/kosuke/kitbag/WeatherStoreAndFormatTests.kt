package dev.kosuke.kitbag

import dev.kosuke.kitbag.core.Connection
import dev.kosuke.kitbag.core.DataSource
import dev.kosuke.kitbag.core.FetchBlock
import dev.kosuke.kitbag.core.Place
import dev.kosuke.kitbag.core.RefreshChoice
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.support.EphemeralHttpClient
import dev.kosuke.kitbag.support.EphemeralHttpResponse
import dev.kosuke.kitbag.support.InMemoryKeyValueStore
import dev.kosuke.kitbag.support.NetworkMonitor
import dev.kosuke.kitbag.weather.OpenMeteoPlaceSearcher
import dev.kosuke.kitbag.weather.WeatherFormat
import dev.kosuke.kitbag.weather.WeatherStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset

class WeatherStoreAndFormatTests {

    @Test
    fun weatherFormatHandlesMetricUsAndCompassDirections() {
        val metric = WeatherFormat(usesUSUnits = false)
        val us = WeatherFormat(usesUSUnits = true)

        assertEquals("0°", metric.temperature(0.0))
        assertEquals("32°", us.temperature(0.0))
        assertEquals("100°", metric.temperature(100.0))
        assertEquals("212°", us.temperature(100.0))

        assertEquals("km/h", metric.windUnit)
        assertEquals("mph", us.windUnit)
        assertEquals("mm", metric.rainUnit)
        assertEquals("in", us.rainUnit)
        assertEquals("hPa", metric.pressureUnit)
        assertEquals("inHg", us.pressureUnit)

        assertEquals("N", WeatherFormat.compass(0.0))
        assertEquals("E", WeatherFormat.compass(90.0))
        assertEquals("S", WeatherFormat.compass(180.0))
        assertEquals("W", WeatherFormat.compass(270.0))
    }

    @Test
    fun parsesOpenMeteoGeocodingCandidatesWithoutLocationPermissions() {
        val json = """
            {
              "results": [
                {"name": "Madison", "admin1": "Wisconsin", "country": "United States", "latitude": 43.0731, "longitude": -89.4012},
                {"name": "Madison", "admin1": "Wisconsin", "country": "United States", "latitude": 43.0732, "longitude": -89.4011},
                {"name": "Sendai", "admin1": "Miyagi", "country": "Japan", "latitude": 38.2682, "longitude": 140.8694}
              ]
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val places = OpenMeteoPlaceSearcher.parseGeocodingResponse(json)
        assertEquals(2, places.size)
        assertEquals("Madison", places[0].name)
        assertEquals("Wisconsin, United States", places[0].detail)
        assertEquals("Sendai", places[1].name)
        assertEquals("Miyagi, Japan", places[1].detail)
    }

    @Test
    fun weatherStoreFetchesCachesToWeatherV3JsonAndRespectsDataUseBlocks(@TempDir tempDir: Path) = runTest {
        val sampleWeatherJson = """
            {
              "timezone": "UTC",
              "current": {
                "time": "2026-10-19T12:00",
                "temperature_2m": 18.5,
                "apparent_temperature": 17.8,
                "relative_humidity_2m": 55,
                "is_day": 1,
                "weather_code": 1,
                "pressure_msl": 1015.0,
                "wind_speed_10m": 12.0,
                "wind_direction_10m": 180.0,
                "wind_gusts_10m": 20.0
              },
              "hourly": {
                "time": ["2026-10-19T12:00", "2026-10-19T13:00"],
                "temperature_2m": [18.5, 19.2],
                "apparent_temperature": [17.8, 18.6],
                "weather_code": [1, 2],
                "precipitation_probability": [10, 20],
                "is_day": [1, 1],
                "uv_index": [4.0, 4.5],
                "visibility": [10000.0, 10000.0],
                "wind_speed_10m": [12.0, 14.0],
                "relative_humidity_2m": [55.0, 52.0],
                "precipitation": [0.0, 0.2],
                "cloud_cover": [25.0, 40.0],
                "pressure_msl": [1015.0, 1014.8],
                "wind_gusts_10m": [20.0, 22.0],
                "wind_direction_10m": [180.0, 190.0]
              },
              "daily": {
                "time": ["2026-10-19"],
                "weather_code": [1],
                "temperature_2m_max": [21.0],
                "temperature_2m_min": [11.0],
                "precipitation_probability_max": [20.0],
                "precipitation_sum": [0.2],
                "uv_index_max": [5.0],
                "sunrise": ["2026-10-19T06:30"],
                "sunset": ["2026-10-19T17:45"],
                "wind_speed_10m_max": [16.0],
                "wind_gusts_10m_max": [24.0]
              }
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val conn = MutableStateFlow(Connection.WIFI)
        val network = object : NetworkMonitor {
            override val connectionFlow: StateFlow<Connection> = conn
            override fun currentConnection(): Connection = conn.value
        }
        val http = object : EphemeralHttpClient {
            override suspend fun fetch(url: String, allowMetered: Boolean): EphemeralHttpResponse =
                EphemeralHttpResponse(200, sampleWeatherJson, sampleWeatherJson.size.toLong())
        }
        val now = Instant.parse("2026-10-19T12:00:00Z")
        val kv = InMemoryKeyValueStore()
        val dataUse = DataUseStore(
            storage = kv,
            networkMonitor = network,
            httpClient = http,
            nowProvider = { now },
            zoneProvider = { ZoneOffset.UTC },
        )
        val dataDir = tempDir.toFile()
        val store = WeatherStore(
            dataDir = dataDir,
            storage = kv,
            dataUse = dataUse,
            nowProvider = { now },
        )

        val sendai = Place(name = "Sendai", detail = "Miyagi, Japan", latitude = 38.2682, longitude = 140.8694)
        store.choose(sendai)

        assertNotNull(store.forecast.value)
        assertEquals("Sendai", store.forecast.value!!.place.name)
        assertEquals(18.5, store.forecast.value!!.current.temperature)
        assertTrue(File(dataDir, WeatherStore.CACHE_FILE_NAME).exists())
        assertTrue(dataUse.usage.value.tally(DataSource.WEATHER, now, ZoneOffset.UTC).wifi > 0L)

        // Reload restores cached weather-v3.json without network
        val reloaded = WeatherStore(dataDir = dataDir, storage = kv, dataUse = dataUse, nowProvider = { now })
        assertEquals(sendai, reloaded.place.value)
        assertNotNull(reloaded.forecast.value)

        // Switching to mobile with NOT_ON_MOBILE sets blocked state and preserves cached forecast
        conn.value = Connection.MOBILE
        dataUse.updateSettings { it.copy(weatherOnMobile = RefreshChoice.NOT_ON_MOBILE) }
        reloaded.refresh(force = true)
        assertEquals(FetchBlock.NOT_ON_MOBILE, reloaded.blocked.value)
        assertNotNull(reloaded.forecast.value)
        assertNull(reloaded.searchBlocked.value)
    }
}
