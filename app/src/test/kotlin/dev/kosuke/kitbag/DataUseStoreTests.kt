package dev.kosuke.kitbag

import dev.kosuke.kitbag.core.Connection
import dev.kosuke.kitbag.core.DataSource
import dev.kosuke.kitbag.core.DataUseSettings
import dev.kosuke.kitbag.core.FetchBlock
import dev.kosuke.kitbag.core.FetchDecision
import dev.kosuke.kitbag.core.RefreshChoice
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.support.EphemeralHttpClient
import dev.kosuke.kitbag.support.EphemeralHttpResponse
import dev.kosuke.kitbag.support.InMemoryKeyValueStore
import dev.kosuke.kitbag.support.MeteredNetworkBlockedException
import dev.kosuke.kitbag.support.NetworkMonitor
import dev.kosuke.kitbag.support.OkHttpEphemeralClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneOffset

private class FakeNetworkMonitor(initial: Connection) : NetworkMonitor {
    private val state = MutableStateFlow(initial)
    override val connectionFlow: StateFlow<Connection> = state
    override fun currentConnection(): Connection = state.value
    fun set(connection: Connection) {
        state.value = connection
    }
}

private class FakeHttpClient(
    private val responder: (String, Boolean) -> EphemeralHttpResponse,
) : EphemeralHttpClient {
    var callCount: Int = 0
    override suspend fun fetch(url: String, allowMetered: Boolean): EphemeralHttpResponse {
        callCount += 1
        return responder(url, allowMetered)
    }
}

class DataUseStoreTests {

    @Test
    fun okHttpEphemeralClientHasNoDiskCache() {
        val client = OkHttpEphemeralClient()
        assertNull(client.client.cache)
    }

    @Test
    fun enforcesPolicyMetersBytesPersistsAndRespectsNotOnMobile() = runTest {
        val kv = InMemoryKeyValueStore()
        val network = FakeNetworkMonitor(Connection.WIFI)
        val now = Instant.parse("2026-10-15T12:00:00Z")
        val http = FakeHttpClient { _, _ ->
            EphemeralHttpResponse(
                statusCode = 200,
                body = "hello".toByteArray(),
                wireBytes = 1_500L,
            )
        }
        val store = DataUseStore(
            storage = kv,
            networkMonitor = network,
            httpClient = http,
            nowProvider = { now },
            zoneProvider = { ZoneOffset.UTC },
        )

        // Wi-Fi fetch records Wi-Fi bytes
        val res = store.fetch("https://example.edu/cal.ics", DataSource.CALENDARS)
        assertEquals(200, res.statusCode)
        assertEquals(1_500L, store.usage.value.tally(DataSource.CALENDARS, now, ZoneOffset.UTC).wifi)
        assertEquals(0L, store.usage.value.tally(DataSource.CALENDARS, now, ZoneOffset.UTC).mobile)

        // Switch to mobile with NOT_ON_MOBILE -> blocks both decide() and fetch()
        network.set(Connection.MOBILE)
        store.updateSettings {
            it.copy(calendarsOnMobile = RefreshChoice.NOT_ON_MOBILE)
        }
        assertEquals(
            FetchDecision.Blocked(FetchBlock.NOT_ON_MOBILE),
            store.decide(DataSource.CALENDARS, byRequest = true, lastFetched = null, now = now),
        )
        val prevCalls = http.callCount
        var blockedThrown = false
        try {
            store.fetch("https://example.edu/cal.ics", DataSource.CALENDARS)
        } catch (_: MeteredNetworkBlockedException) {
            blockedThrown = true
        }
        assertEquals(true, blockedThrown)
        assertEquals(prevCalls, http.callCount)

        // Switch to MANUAL with monthly limit -> automatic blocked, manual request allowed and metered as mobile
        store.updateSettings {
            DataUseSettings(
                saveMobileData = true,
                calendarsOnMobile = RefreshChoice.MANUAL,
                monthlyMobileLimit = 1_000L,
            )
        }
        assertEquals(
            FetchDecision.Blocked(FetchBlock.MANUAL_ONLY),
            store.decide(DataSource.CALENDARS, byRequest = false, lastFetched = null, now = now),
        )
        assertEquals(
            FetchDecision.Fetch,
            store.decide(DataSource.CALENDARS, byRequest = true, lastFetched = null, now = now),
        )
        store.fetch("https://example.edu/cal.ics", DataSource.CALENDARS)
        assertEquals(1_500L, store.usage.value.mobileBytes(now, ZoneOffset.UTC))

        // Reloading from KeyValueStore preserves settings and usage
        val reloaded = DataUseStore(
            storage = kv,
            networkMonitor = network,
            httpClient = http,
            nowProvider = { now },
            zoneProvider = { ZoneOffset.UTC },
        )
        assertEquals(1_000L, reloaded.settings.value.monthlyMobileLimit)
        assertEquals(1_500L, reloaded.usage.value.mobileBytes(now, ZoneOffset.UTC))

        // Reset clears usage
        reloaded.reset()
        assertEquals(0L, reloaded.usage.value.tally().total)
    }
}
