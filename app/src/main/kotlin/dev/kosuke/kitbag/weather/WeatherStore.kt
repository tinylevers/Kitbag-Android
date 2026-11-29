package dev.kosuke.kitbag.weather

import android.content.Context
import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.DataSource
import dev.kosuke.kitbag.core.FetchBlock
import dev.kosuke.kitbag.core.FetchDecision
import dev.kosuke.kitbag.core.Forecast
import dev.kosuke.kitbag.core.OpenMeteo
import dev.kosuke.kitbag.core.Place
import dev.kosuke.kitbag.core.PlaceCandidate
import dev.kosuke.kitbag.support.AppFiles
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.support.KeyValueStore
import dev.kosuke.kitbag.support.MeteredNetworkBlockedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.time.Instant
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Searches named geographic places without requesting device location permissions.
 */
interface PlaceSearcher {
    suspend fun search(query: String): List<Place>
}

/**
 * Open-Meteo geocoding client routed through [DataUseStore] (`DataSource.PLACES`) so usage is
 * metered and data-saving policies are enforced. Zero device location permissions used.
 */
class OpenMeteoPlaceSearcher(
    private val dataUse: DataUseStore,
    private val languageProvider: () -> String = { Locale.getDefault().language.ifBlank { "en" } },
) : PlaceSearcher {

    override suspend fun search(query: String): List<Place> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val lang = languageProvider().ifBlank { "en" }
        val url = buildString {
            append(GEOCODING_URL)
            append("?name=").append(URLEncoder.encode(trimmed, "UTF-8"))
            append("&count=10")
            append("&language=").append(URLEncoder.encode(lang, "UTF-8"))
            append("&format=json")
        }
        val response = dataUse.fetch(url = url, source = DataSource.PLACES)
        if (response.statusCode !in 200..299) {
            throw IOException("Geocoding HTTP ${response.statusCode}")
        }
        return parseGeocodingResponse(response.body)
    }

    companion object {
        private const val GEOCODING_URL = "https://geocoding-api.open-meteo.com/v1/search"

        fun parseGeocodingResponse(bytes: ByteArray): List<Place> {
            val root = CoreJson.json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject
                ?: return emptyList()
            val results = root["results"] as? JsonArray ?: return emptyList()
            val candidates = ArrayList<PlaceCandidate>(results.size)
            for (elem in results) {
                val obj = elem as? JsonObject ?: continue
                val latitude = obj.doubleOrNull("latitude") ?: continue
                val longitude = obj.doubleOrNull("longitude") ?: continue
                candidates.add(
                    PlaceCandidate(
                        name = obj.stringOrNull("name"),
                        locality = obj.stringOrNull("admin2"),
                        administrativeArea = obj.stringOrNull("admin1"),
                        country = obj.stringOrNull("country"),
                        latitude = latitude,
                        longitude = longitude,
                    ),
                )
            }
            return Place.results(candidates)
        }

        private fun JsonObject.stringOrNull(key: String): String? {
            val prim = this[key] as? JsonPrimitive ?: return null
            return if (prim is JsonNull || !prim.isString) null else prim.content
        }

        private fun JsonObject.doubleOrNull(key: String): Double? {
            val prim = this[key] as? JsonPrimitive ?: return null
            return if (prim is JsonNull || prim.isString) null else prim.doubleOrNull
        }
    }
}

/**
 * Coordinates weather forecast fetching, `weather-v3.json` caching, named [Place] selection,
 * unit preference persistence, and [DataUseStore] policy enforcement.
 */
class WeatherStore(
    private val dataDir: File,
    private val storage: KeyValueStore,
    private val dataUse: DataUseStore,
    private val placeSearcher: PlaceSearcher = OpenMeteoPlaceSearcher(dataUse),
    private val nowProvider: () -> Instant = { Instant.now() },
) {
    enum class Phase {
        IDLE,
        LOADING,
        FAILED,
    }

    private val stateLock = Any()
    private val cacheFile = File(dataDir, CACHE_FILE_NAME)
    private val refreshGeneration = AtomicLong(0L)

    private val _place = MutableStateFlow(loadPlace())
    val place: StateFlow<Place?> = _place.asStateFlow()

    private val _forecast = MutableStateFlow(loadCachedForecast(_place.value))
    val forecast: StateFlow<Forecast?> = _forecast.asStateFlow()

    private val _phase = MutableStateFlow(Phase.IDLE)
    val phase: StateFlow<Phase> = _phase.asStateFlow()

    private val _blocked = MutableStateFlow<FetchBlock?>(null)
    val blocked: StateFlow<FetchBlock?> = _blocked.asStateFlow()

    private val _searchBlocked = MutableStateFlow<FetchBlock?>(null)
    val searchBlocked: StateFlow<FetchBlock?> = _searchBlocked.asStateFlow()

    private val _searchFailed = MutableStateFlow(false)
    val searchFailed: StateFlow<Boolean> = _searchFailed.asStateFlow()

    private val _unitPreference = MutableStateFlow(loadUnitPreference())
    val unitPreference: StateFlow<UnitPreference> = _unitPreference.asStateFlow()

    fun setUnitPreference(preference: UnitPreference) {
        if (_unitPreference.value == preference) return
        _unitPreference.value = preference
        storage.putString(UNITS_KEY, preference.rawValue)
    }

    fun clearSearchNotices() {
        _searchBlocked.value = null
        _searchFailed.value = false
    }

    fun reload() {
        synchronized(stateLock) {
            refreshGeneration.incrementAndGet()
            val nextPlace = loadPlace()
            _place.value = nextPlace
            _forecast.value = loadCachedForecast(nextPlace)
            _unitPreference.value = loadUnitPreference()
            _blocked.value = null
            _phase.value = Phase.IDLE
        }
    }

    suspend fun refresh(force: Boolean = false) {
        val (targetPlace, generation) = synchronized(stateLock) {
            val currentPlace = _place.value ?: return
            if (!force && _phase.value == Phase.LOADING) {
                return
            }
            val lastFetched = _forecast.value?.takeIf { it.place == currentPlace }?.fetchedAt
            when (val decision = dataUse.decide(DataSource.WEATHER, byRequest = force, lastFetched = lastFetched, now = nowProvider())) {
                FetchDecision.TooSoon -> {
                    if (_phase.value != Phase.LOADING) {
                        _blocked.value = null
                    }
                    return
                }
                is FetchDecision.Blocked -> {
                    refreshGeneration.incrementAndGet()
                    _blocked.value = decision.reason
                    _phase.value = Phase.IDLE
                    return
                }
                FetchDecision.Fetch -> {
                    val gen = refreshGeneration.incrementAndGet()
                    _blocked.value = null
                    _phase.value = Phase.LOADING
                    currentPlace to gen
                }
            }
        }

        try {
            val url = OpenMeteo.forecastUrl(targetPlace)
            val response = dataUse.fetch(url = url, source = DataSource.WEATHER)
            if (response.statusCode !in 200..299) {
                throw IOException("Open-Meteo HTTP ${response.statusCode}")
            }
            val decoded = OpenMeteo.decodeForecast(
                data = response.body,
                place = targetPlace,
                fetchedAt = nowProvider(),
            )
            val shouldCache = synchronized(stateLock) {
                if (refreshGeneration.get() != generation || _place.value != targetPlace) {
                    false
                } else {
                    _forecast.value = decoded
                    _phase.value = Phase.IDLE
                    _blocked.value = null
                    true
                }
            }
            if (shouldCache) {
                persistForecastCache(decoded)
            }
        } catch (e: CancellationException) {
            synchronized(stateLock) {
                if (refreshGeneration.get() == generation && _phase.value == Phase.LOADING) {
                    _phase.value = Phase.IDLE
                }
            }
            throw e
        } catch (e: MeteredNetworkBlockedException) {
            synchronized(stateLock) {
                if (refreshGeneration.get() == generation && _place.value == targetPlace) {
                    _blocked.value = e.block
                    _phase.value = Phase.IDLE
                }
            }
        } catch (_: Exception) {
            synchronized(stateLock) {
                if (refreshGeneration.get() == generation && _place.value == targetPlace) {
                    _phase.value = Phase.FAILED
                }
            }
        }
    }

    suspend fun choose(place: Place) {
        synchronized(stateLock) {
            refreshGeneration.incrementAndGet()
            storage.putString(PLACE_KEY, CoreJson.json.encodeToString(Place.serializer(), place))
            _place.value = place
            _forecast.value = null
            _blocked.value = null
            _phase.value = Phase.IDLE
            if (cacheFile.exists()) {
                cacheFile.delete()
            }
        }
        refresh(force = true)
    }

    suspend fun search(query: String): List<Place> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _searchBlocked.value = null
            _searchFailed.value = false
            return emptyList()
        }

        when (val decision = dataUse.decide(DataSource.PLACES, byRequest = true, lastFetched = null, now = nowProvider())) {
            is FetchDecision.Blocked -> {
                _searchBlocked.value = decision.reason
                _searchFailed.value = false
                return emptyList()
            }
            FetchDecision.Fetch, FetchDecision.TooSoon -> Unit
        }

        _searchBlocked.value = null
        _searchFailed.value = false
        return try {
            placeSearcher.search(trimmed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: MeteredNetworkBlockedException) {
            _searchBlocked.value = e.block
            emptyList()
        } catch (_: Exception) {
            _searchFailed.value = true
            emptyList()
        }
    }

    private fun loadPlace(): Place? {
        val raw = storage.getString(PLACE_KEY) ?: return null
        return try {
            CoreJson.json.decodeFromString(Place.serializer(), raw)
        } catch (_: Exception) {
            null
        }
    }

    private fun loadUnitPreference(): UnitPreference {
        val raw = storage.getString(UNITS_KEY) ?: return UnitPreference.AUTOMATIC
        return UnitPreference.fromRawValue(raw) ?: UnitPreference.AUTOMATIC
    }

    private fun loadCachedForecast(savedPlace: Place?): Forecast? {
        if (savedPlace == null || !cacheFile.exists()) return null
        return try {
            val bytes = cacheFile.readBytes()
            val decoded = CoreJson.json.decodeFromString(Forecast.serializer(), bytes.toString(Charsets.UTF_8))
            if (decoded.place == savedPlace) decoded else null
        } catch (_: Exception) {
            null
        }
    }

    private fun persistForecastCache(forecast: Forecast) {
        try {
            val element = CoreJson.json.encodeToJsonElement(Forecast.serializer(), forecast)
            AppFiles.writeAtomically(cacheFile, CoreJson.encodeDeterministicPrettyBytes(element))
        } catch (_: IOException) {
            // Keep in-memory forecast intact if cache write fails.
        }
    }

    companion object {
        const val CACHE_FILE_NAME = "weather-v3.json"
        const val PLACE_KEY = "weather.place"
        const val UNITS_KEY = "weather.units"

        fun forContext(
            context: Context,
            storage: KeyValueStore,
            dataUse: DataUseStore,
        ): WeatherStore = WeatherStore(
            dataDir = AppFiles.kitbagDir(context),
            storage = storage,
            dataUse = dataUse,
        )
    }
}
