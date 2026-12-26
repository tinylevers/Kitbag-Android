package dev.kosuke.kitbag

import dev.kosuke.kitbag.calendar.SubscriptionError
import dev.kosuke.kitbag.calendar.SubscriptionStore
import dev.kosuke.kitbag.core.Connection
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.support.AesGcmCodec
import dev.kosuke.kitbag.support.DataUseStore
import dev.kosuke.kitbag.support.EphemeralHttpClient
import dev.kosuke.kitbag.support.EphemeralHttpResponse
import dev.kosuke.kitbag.support.InMemoryKeyValueStore
import dev.kosuke.kitbag.support.InMemorySecretStore
import dev.kosuke.kitbag.support.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset
import javax.crypto.KeyGenerator

class SecretStoreAndSubscriptionTests {

    @Test
    fun aesGcmCodecEncryptsWithRandomIvAndDetectsTampering() {
        val keyGen = KeyGenerator.getInstance("AES").apply { init(256) }
        val key = keyGen.generateKey()
        val secretUrl = "https://calendar.example.edu/private/secret-token-98765/basic.ics"

        val c1 = AesGcmCodec.encrypt(secretUrl, key)
        val c2 = AesGcmCodec.encrypt(secretUrl, key)
        assertNotEquals(c1, c2)
        assertFalse(c1.contains("secret-token-98765"))
        assertEquals(secretUrl, AesGcmCodec.decrypt(c1, key))
        assertEquals(secretUrl, AesGcmCodec.decrypt(c2, key))

        // Corrupt last character to verify GCM tag authentication fails safely
        val tampered = c1.dropLast(2) + if (c1.endsWith("AA")) "BB" else "AA"
        assertNull(AesGcmCodec.decrypt(tampered, key))
    }

    @Test
    fun subscriptionStoreEncryptsSecretUrlNeverWritesPlaintextAndQueriesOccurrences(@TempDir tempDir: Path) = runTest {
        val sampleIcs = """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//Test//Test//EN
            BEGIN:VEVENT
            UID:evt-1@example.edu
            DTSTART:20261020T140000Z
            DTEND:20261020T150000Z
            SUMMARY:Midterm Review Session
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()

        val network = object : NetworkMonitor {
            override val connectionFlow: StateFlow<Connection> = MutableStateFlow(Connection.WIFI)
            override fun currentConnection(): Connection = Connection.WIFI
        }
        val http = object : EphemeralHttpClient {
            override suspend fun fetch(url: String, allowMetered: Boolean): EphemeralHttpResponse =
                EphemeralHttpResponse(200, sampleIcs.toByteArray(Charsets.UTF_8), sampleIcs.length.toLong())
        }
        val now = Instant.parse("2026-10-18T10:00:00Z")
        val dataUse = DataUseStore(
            storage = InMemoryKeyValueStore(),
            networkMonitor = network,
            httpClient = http,
            nowProvider = { now },
            zoneProvider = { ZoneOffset.UTC },
        )
        val secrets = InMemorySecretStore()
        val dataDir = tempDir.toFile()
        val store = SubscriptionStore(
            dataDir = dataDir,
            secretStore = secrets,
            dataUse = dataUse,
            nowProvider = { now },
            zoneProvider = { ZoneOffset.UTC },
        )

        assertEquals(
            "https://canvas.example.edu/feeds/secret.ics",
            SubscriptionStore.normalizeAddress("  webcal://canvas.example.edu/feeds/secret.ics  "),
        )
        assertNull(SubscriptionStore.normalizeAddress("javascript:alert(1)"))
        assertNull(SubscriptionStore.normalizeAddress("file:///etc/passwd"))

        val secretToken = "top-secret-feed-token-12345"
        store.add(name = "Canvas", address = "webcal://canvas.example.edu/$secretToken.ics")

        val subs = store.subscriptions.value
        assertEquals(1, subs.size)
        val sub = subs.first()
        assertEquals("Canvas", sub.name)
        assertEquals(1, sub.eventCount)
        assertEquals("https://canvas.example.edu/$secretToken.ics", secrets.get(sub.id.toString()))

        // Verify secret URL never appears in any file on disk
        val files = dataDir.listFiles().orEmpty()
        assertTrue(files.isNotEmpty())
        for (file: File in files) {
            assertFalse(
                file.readText().contains(secretToken),
                "Plaintext secret URL leaked into ${file.name}",
            )
        }

        // Verify occurrences & month counts & Today projection
        val eventDay = LocalDate(2026, 10, 20)
        assertEquals(1, store.occurrencesOn(eventDay, ZoneOffset.UTC).size)
        assertEquals(1, store.counts(LocalDate(2026, 10, 1), LocalDate(2026, 10, 31), ZoneOffset.UTC)[eventDay])
        assertEquals(1, store.upcomingForToday(now, ZoneOffset.UTC).size)

        // Toggle Show on Today off
        store.setShowsOnToday(sub.id, false)
        assertEquals(0, store.upcomingForToday(now, ZoneOffset.UTC).size)

        // Remove cleans up secret store & events
        store.remove(sub.id)
        assertTrue(store.subscriptions.value.isEmpty())
        assertNull(secrets.get(sub.id.toString()))
        assertEquals(0, store.occurrencesOn(eventDay, ZoneOffset.UTC).size)
    }

    @Test
    fun anAllDayEventOfSeveralDaysIsShownWhileItIsUnderWay(@TempDir tempDir: Path) = runTest {
        val sampleIcs = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:fair@example.edu
            DTSTART;VALUE=DATE:20261020
            DTEND;VALUE=DATE:20261023
            SUMMARY:Career fair
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val network = object : NetworkMonitor {
            override val connectionFlow: StateFlow<Connection> = MutableStateFlow(Connection.WIFI)
            override fun currentConnection(): Connection = Connection.WIFI
        }
        val http = object : EphemeralHttpClient {
            override suspend fun fetch(url: String, allowMetered: Boolean): EphemeralHttpResponse =
                EphemeralHttpResponse(200, sampleIcs.toByteArray(Charsets.UTF_8), sampleIcs.length.toLong())
        }
        val secondDay = Instant.parse("2026-10-21T10:00:00Z")
        val store = SubscriptionStore(
            dataDir = tempDir.toFile(),
            secretStore = InMemorySecretStore(),
            dataUse = DataUseStore(InMemoryKeyValueStore(), network, http),
            nowProvider = { secondDay },
            zoneProvider = { ZoneOffset.UTC },
        )
        store.add("Fair", "https://calendar.example.edu/fair.ics")

        assertEquals(1, store.occurrencesOn(LocalDate(2026, 10, 22), ZoneOffset.UTC).size)
        assertEquals(0, store.occurrencesOn(LocalDate(2026, 10, 23), ZoneOffset.UTC).size)
        val counts = store.counts(LocalDate(2026, 10, 1), LocalDate(2026, 10, 31), ZoneOffset.UTC)
        assertEquals(listOf(20, 21, 22), counts.keys.map { it.day }.sorted())
        assertEquals(1, store.upcomingForToday(secondDay, ZoneOffset.UTC).size)
    }

    @Test
    fun rejectsNonCalendarAddress(@TempDir tempDir: Path) = runTest {
        val network = object : NetworkMonitor {
            override val connectionFlow: StateFlow<Connection> = MutableStateFlow(Connection.WIFI)
            override fun currentConnection(): Connection = Connection.WIFI
        }
        val http = object : EphemeralHttpClient {
            override suspend fun fetch(url: String, allowMetered: Boolean): EphemeralHttpResponse =
                EphemeralHttpResponse(200, "<html>not a calendar</html>".toByteArray(), 25L)
        }
        val store = SubscriptionStore(
            dataDir = tempDir.toFile(),
            secretStore = InMemorySecretStore(),
            dataUse = DataUseStore(InMemoryKeyValueStore(), network, http),
        )
        var thrown: SubscriptionError? = null
        try {
            store.add("Bad", "https://example.edu/index.html")
        } catch (e: SubscriptionError) {
            thrown = e
        }
        assertTrue(thrown is SubscriptionError.NotACalendarAddress)
    }
}
