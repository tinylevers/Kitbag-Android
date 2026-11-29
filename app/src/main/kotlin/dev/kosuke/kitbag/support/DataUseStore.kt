package dev.kosuke.kitbag.support

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dev.kosuke.kitbag.core.Connection
import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.DataSource
import dev.kosuke.kitbag.core.DataUsage
import dev.kosuke.kitbag.core.DataUsePolicy
import dev.kosuke.kitbag.core.DataUseSettings
import dev.kosuke.kitbag.core.FetchBlock
import dev.kosuke.kitbag.core.FetchDecision
import dev.kosuke.kitbag.core.RefreshChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Reactive monitor classifying the active network into [Connection.WIFI], [Connection.MOBILE],
 * or [Connection.LOW_DATA].
 */
interface NetworkMonitor {
    val connectionFlow: StateFlow<Connection>
    fun currentConnection(): Connection
}

/**
 * Android [ConnectivityManager]-backed [NetworkMonitor] distinguishing unmetered Wi-Fi,
 * metered mobile/hotspot connections, and Data Saver (`LOW_DATA`).
 */
class AndroidNetworkMonitor(
    context: Context,
) : NetworkMonitor {
    private val connectivityManager: ConnectivityManager? = try {
        context.applicationContext.getSystemService(ConnectivityManager::class.java)
    } catch (_: RuntimeException) {
        null
    }

    private val _connectionFlow = MutableStateFlow(readConnection())
    override val connectionFlow: StateFlow<Connection> = _connectionFlow.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _connectionFlow.value = readConnection()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _connectionFlow.value = readConnection()
        }

        override fun onLost(network: Network) {
            _connectionFlow.value = readConnection()
        }

        override fun onBlockedStatusChanged(network: Network, blocked: Boolean) {
            _connectionFlow.value = readConnection()
        }

        override fun onUnavailable() {
            _connectionFlow.value = readConnection()
        }
    }

    init {
        try {
            connectivityManager?.registerDefaultNetworkCallback(callback)
        } catch (_: SecurityException) {
            // Keep safe fallback if ACCESS_NETWORK_STATE is unavailable in restricted contexts.
        } catch (_: RuntimeException) {
            // Ignore registration failures on unsupported devices/tests.
        }
    }

    override fun currentConnection(): Connection {
        val current = readConnection()
        _connectionFlow.value = current
        return current
    }

    fun unregister() {
        try {
            connectivityManager?.unregisterNetworkCallback(callback)
        } catch (_: Exception) {
            // Already unregistered or never registered.
        }
    }

    private fun readConnection(): Connection {
        val cm = connectivityManager ?: return Connection.WIFI
        return try {
            val active = cm.activeNetwork
            val caps = active?.let { cm.getNetworkCapabilities(it) }
            val isUnmetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true &&
                !cm.isActiveNetworkMetered
            if (isUnmetered || (caps == null && !cm.isActiveNetworkMetered)) {
                Connection.WIFI
            } else if (cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED) {
                Connection.LOW_DATA
            } else {
                Connection.MOBILE
            }
        } catch (_: SecurityException) {
            Connection.WIFI
        } catch (_: RuntimeException) {
            Connection.WIFI
        }
    }
}

/**
 * Response payload from an ephemeral cache-free HTTP fetch.
 */
data class EphemeralHttpResponse(
    val statusCode: Int,
    val body: ByteArray,
    val wireBytes: Long,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EphemeralHttpResponse) return false
        return statusCode == other.statusCode &&
            wireBytes == other.wireBytes &&
            body.contentEquals(other.body)
    }

    override fun hashCode(): Int {
        var result = statusCode
        result = 31 * result + body.contentHashCode()
        result = 31 * result + wireBytes.hashCode()
        return result
    }
}

/**
 * Thrown when a fetch is blocked by user data usage policy before or during dispatch.
 */
class MeteredNetworkBlockedException(
    val block: FetchBlock,
) : IOException("Network request blocked by data usage policy: $block")

private class PartialWireIOException(
    val wireBytes: Long,
    cause: IOException,
) : IOException(cause.message, cause)

/**
 * Cache-free HTTP client abstraction suitable for mocking in unit tests.
 */
interface EphemeralHttpClient {
    suspend fun fetch(url: String, allowMetered: Boolean): EphemeralHttpResponse
}

/**
 * Ephemeral [OkHttpClient] wrapper configured with `cache(null)`, `CacheControl.FORCE_NETWORK`,
 * wire-byte metering via [EventListener], and pre-dispatch metered gating.
 */
class OkHttpEphemeralClient(
    private val networkMonitor: NetworkMonitor? = null,
    val client: OkHttpClient = buildClient(),
) : EphemeralHttpClient {

    override suspend fun fetch(url: String, allowMetered: Boolean): EphemeralHttpResponse {
        if (!allowMetered && networkMonitor?.currentConnection()?.isMetered == true) {
            throw MeteredNetworkBlockedException(FetchBlock.NOT_ON_MOBILE)
        }
        val wireCounter = AtomicLong(0L)
        val request = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("Cache-Control", "no-cache, no-store, max-age=0")
            .header("Pragma", "no-cache")
            .tag(AtomicLong::class.java, wireCounter)
            .build()

        return withContext(Dispatchers.IO) {
            if (!allowMetered && networkMonitor?.currentConnection()?.isMetered == true) {
                throw MeteredNetworkBlockedException(FetchBlock.NOT_ON_MOBILE)
            }
            val call = client.newCall(request)
            val job = coroutineContext[Job]
            val handle = job?.invokeOnCompletion { cause ->
                if (cause != null) {
                    call.cancel()
                }
            }
            try {
                call.execute().use { response ->
                    val bodyBytes = response.body?.bytes() ?: ByteArray(0)
                    val totalWire = maxOf(wireCounter.get(), bodyBytes.size.toLong())
                    EphemeralHttpResponse(
                        statusCode = response.code,
                        body = bodyBytes,
                        wireBytes = totalWire,
                    )
                }
            } catch (e: MeteredNetworkBlockedException) {
                throw e
            } catch (e: IOException) {
                val partialBytes = wireCounter.get()
                if (partialBytes > 0L) {
                    throw PartialWireIOException(partialBytes, e)
                }
                throw e
            } finally {
                handle?.dispose()
            }
        }
    }

    private class MeteringEventListener : EventListener() {
        override fun requestHeadersEnd(call: Call, request: Request) {
            val counter = call.request().tag(AtomicLong::class.java) ?: return
            counter.addAndGet(estimateRequestHeaderBytes(request))
        }

        override fun requestBodyEnd(call: Call, byteCount: Long) {
            if (byteCount > 0L) {
                call.request().tag(AtomicLong::class.java)?.addAndGet(byteCount)
            }
        }

        override fun responseHeadersEnd(call: Call, response: Response) {
            val counter = call.request().tag(AtomicLong::class.java) ?: return
            counter.addAndGet(estimateResponseHeaderBytes(response))
        }

        override fun responseBodyEnd(call: Call, byteCount: Long) {
            if (byteCount > 0L) {
                call.request().tag(AtomicLong::class.java)?.addAndGet(byteCount)
            }
        }

        private fun estimateRequestHeaderBytes(request: Request): Long {
            var bytes = request.method.length.toLong() + request.url.toString().length + 12L
            val headers = request.headers
            for (i in 0 until headers.size) {
                bytes += headers.name(i).length + headers.value(i).length + 4L
            }
            return bytes
        }

        private fun estimateResponseHeaderBytes(response: Response): Long {
            var bytes = response.message.length.toLong() + 16L
            val headers = response.headers
            for (i in 0 until headers.size) {
                bytes += headers.name(i).length + headers.value(i).length + 4L
            }
            return bytes
        }
    }

    companion object {
        private fun buildClient(): OkHttpClient = OkHttpClient.Builder()
            .cache(null)
            .eventListener(MeteringEventListener())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}

/**
 * Coordinates [DataUseSettings] persistence, [DataUsage] metering, policy checks, and
 * cache-free network requests through [EphemeralHttpClient].
 */
class DataUseStore(
    private val storage: KeyValueStore,
    val networkMonitor: NetworkMonitor,
    private val httpClient: EphemeralHttpClient = OkHttpEphemeralClient(networkMonitor),
    private val nowProvider: () -> Instant = { Instant.now() },
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<DataUseSettings> = _settings.asStateFlow()

    private val _usage = MutableStateFlow(loadUsage())
    val usage: StateFlow<DataUsage> = _usage.asStateFlow()

    val connectionFlow: StateFlow<Connection> = networkMonitor.connectionFlow

    @Synchronized
    fun updateSettings(transform: (DataUseSettings) -> DataUseSettings) {
        val next = transform(_settings.value)
        if (next == _settings.value) return
        _settings.value = next
        persistSettings(next)
    }

    fun decide(
        source: DataSource,
        byRequest: Boolean,
        lastFetched: Instant?,
        now: Instant = nowProvider(),
    ): FetchDecision {
        val conn = networkMonitor.currentConnection()
        val zone = zoneProvider()
        val mobileBytes = _usage.value.mobileBytes(inMonthOf = now, zone = zone)
        return DataUsePolicy.decide(
            source = source,
            byRequest = byRequest,
            lastFetched = lastFetched,
            now = now,
            connection = conn,
            settings = _settings.value,
            mobileBytesThisMonth = mobileBytes,
        )
    }

    @Synchronized
    fun record(
        source: DataSource,
        bytes: Long,
        metered: Boolean = networkMonitor.currentConnection().isMetered,
        at: Instant = nowProvider(),
    ) {
        if (bytes <= 0L) return
        val next = _usage.value.added(
            source = source,
            bytes = bytes,
            metered = metered,
            at = at,
            zone = zoneProvider(),
        )
        _usage.value = next
        persistUsage(next)
    }

    @Synchronized
    fun reset() {
        val next = _usage.value.reset(at = nowProvider())
        _usage.value = next
        persistUsage(next)
    }

    @Synchronized
    fun reload() {
        _settings.value = loadSettings()
        _usage.value = loadUsage()
    }

    suspend fun fetch(url: String, source: DataSource): EphemeralHttpResponse {
        val conn = networkMonitor.currentConnection()
        val currentSettings = _settings.value
        val activeChoice = currentSettings.choice(source, conn)
        if (conn.isMetered && activeChoice == RefreshChoice.NOT_ON_MOBILE) {
            throw MeteredNetworkBlockedException(FetchBlock.NOT_ON_MOBILE)
        }
        val allowMetered = currentSettings.choice(source, Connection.MOBILE) != RefreshChoice.NOT_ON_MOBILE
        return try {
            val response = httpClient.fetch(url = url, allowMetered = allowMetered)
            if (response.wireBytes > 0L) {
                record(source = source, bytes = response.wireBytes, metered = conn.isMetered)
            }
            response
        } catch (e: PartialWireIOException) {
            if (e.wireBytes > 0L) {
                record(source = source, bytes = e.wireBytes, metered = conn.isMetered)
            }
            throw (e.cause ?: e)
        }
    }

    private fun loadSettings(): DataUseSettings {
        val raw = storage.getString(KEY_SETTINGS) ?: return DataUseSettings()
        return try {
            CoreJson.json.decodeFromString(DataUseSettings.serializer(), raw)
        } catch (_: Exception) {
            DataUseSettings()
        }
    }

    private fun loadUsage(): DataUsage {
        val raw = storage.getString(KEY_USAGE) ?: return DataUsage(since = nowProvider())
        return try {
            CoreJson.json.decodeFromString(DataUsage.serializer(), raw)
        } catch (_: Exception) {
            DataUsage(since = nowProvider())
        }
    }

    private fun persistSettings(value: DataUseSettings) {
        storage.putString(KEY_SETTINGS, CoreJson.json.encodeToString(DataUseSettings.serializer(), value))
    }

    private fun persistUsage(value: DataUsage) {
        storage.putString(KEY_USAGE, CoreJson.json.encodeToString(DataUsage.serializer(), value))
    }

    companion object {
        const val KEY_SETTINGS = "kitbag.dataUse.settings"
        const val KEY_USAGE = "kitbag.dataUse.usage"
    }
}
