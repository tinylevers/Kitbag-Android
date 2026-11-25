package dev.kosuke.kitbag.core

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class DataUseTests {
    private val zone: ZoneId = ZoneId.of("America/Chicago")

    private fun date(month: Int, day: Int, hour: Int = 12): Instant =
        ZonedDateTime.of(2026, month, day, hour, 0, 0, 0, zone).toInstant()

    private fun decide(
        source: DataSource = DataSource.WEATHER,
        byRequest: Boolean = false,
        last: Instant? = null,
        now: Instant = date(10, 18),
        connection: Connection = Connection.WIFI,
        settings: DataUseSettings = DataUseSettings(),
        mobileBytes: Long = 0L,
    ): FetchDecision = DataUsePolicy.decide(
        source = source,
        byRequest = byRequest,
        lastFetched = last,
        now = now,
        connection = connection,
        settings = settings,
        mobileBytesThisMonth = mobileBytes,
    )

    @Nested
    inner class DataUsePolicyTests {
        @Test
        fun fetchesAtOnceWhenThereIsNothingYet() {
            assertEquals(FetchDecision.Fetch, decide())
            assertEquals(FetchDecision.Fetch, decide(connection = Connection.MOBILE))
        }

        @Test
        fun waitsTheUsualTimeOnWiFiAndLongerOnMobileData() {
            val now = date(10, 18)
            assertEquals(FetchDecision.TooSoon, decide(last = now.minusSeconds(14 * 60L), now = now))
            assertEquals(FetchDecision.Fetch, decide(last = now.minusSeconds(15 * 60L), now = now))
            assertEquals(FetchDecision.TooSoon, decide(last = now.minusSeconds(20 * 60L), now = now, connection = Connection.MOBILE))
            assertEquals(FetchDecision.Fetch, decide(last = now.minusSeconds(30 * 60L), now = now, connection = Connection.MOBILE))
            assertEquals(FetchDecision.TooSoon, decide(last = now.minusSeconds(45 * 60L), now = now, connection = Connection.LOW_DATA))
            assertEquals(FetchDecision.Fetch, decide(last = now.minusSeconds(60 * 60L), now = now, connection = Connection.LOW_DATA))
            assertEquals(FetchDecision.TooSoon, decide(DataSource.CALENDARS, last = now.minusSeconds(90 * 60L), now = now, connection = Connection.MOBILE))
            assertEquals(FetchDecision.Fetch, decide(DataSource.CALENDARS, last = now.minusSeconds(120 * 60L), now = now, connection = Connection.MOBILE))
        }

        @Test
        fun doesNotSlowDownWhenSavingIsOff() {
            val settings = DataUseSettings(saveMobileData = false)
            val now = date(10, 18)
            assertEquals(FetchDecision.Fetch, decide(last = now.minusSeconds(15 * 60L), now = now, connection = Connection.MOBILE, settings = settings))
        }

        @Test
        fun followsAChosenRhythmWhateverTheConnection() {
            val settings = DataUseSettings(
                weatherOnMobile = RefreshChoice.EVERY_HOUR,
                weatherOnWiFi = RefreshChoice.EVERY_3_HOURS,
            )
            val now = date(10, 18)
            assertEquals(FetchDecision.TooSoon, decide(last = now.minusSeconds(59 * 60L), now = now, connection = Connection.MOBILE, settings = settings))
            assertEquals(FetchDecision.Fetch, decide(last = now.minusSeconds(60 * 60L), now = now, connection = Connection.MOBILE, settings = settings))
            assertEquals(FetchDecision.TooSoon, decide(last = now.minusSeconds(2 * 3600L), now = now, settings = settings))
            assertEquals(FetchDecision.Fetch, decide(last = now.minusSeconds(3 * 3600L), now = now, settings = settings))
        }

        @Test
        fun manualMeansOnlyWhenAsked() {
            val settings = DataUseSettings(weatherOnMobile = RefreshChoice.MANUAL)
            assertEquals(FetchDecision.Blocked(FetchBlock.MANUAL_ONLY), decide(connection = Connection.MOBILE, settings = settings))
            assertEquals(FetchDecision.Fetch, decide(byRequest = true, connection = Connection.MOBILE, settings = settings))
            assertEquals(FetchDecision.Fetch, decide(settings = settings))
        }

        @Test
        fun notOnMobileBlocksEvenARequestButNotWiFi() {
            val settings = DataUseSettings(weatherOnMobile = RefreshChoice.NOT_ON_MOBILE)
            assertEquals(FetchDecision.Blocked(FetchBlock.NOT_ON_MOBILE), decide(connection = Connection.MOBILE, settings = settings))
            assertEquals(FetchDecision.Blocked(FetchBlock.NOT_ON_MOBILE), decide(byRequest = true, connection = Connection.MOBILE, settings = settings))
            assertEquals(FetchDecision.Blocked(FetchBlock.NOT_ON_MOBILE), decide(byRequest = true, connection = Connection.LOW_DATA, settings = settings))
            assertEquals(FetchDecision.Fetch, decide(byRequest = true, connection = Connection.WIFI, settings = settings))
            assertEquals(FetchDecision.Blocked(FetchBlock.NOT_ON_MOBILE), decide(DataSource.PLACES, byRequest = true, connection = Connection.MOBILE, settings = settings))
            assertEquals(FetchDecision.Fetch, decide(DataSource.PLACES, byRequest = true, connection = Connection.WIFI, settings = settings))
        }

        @Test
        fun aSavedWiFiChoiceOfNotOnMobileDoesNothingOnWiFi() {
            val settings = DataUseSettings(weatherOnWiFi = RefreshChoice.NOT_ON_MOBILE)
            assertEquals(FetchDecision.Blocked(FetchBlock.MANUAL_ONLY), decide(settings = settings))
            assertEquals(FetchDecision.Fetch, decide(byRequest = true, settings = settings))
        }

        @Test
        fun theMonthlyLimitStopsAutomaticUpdatesOnMobileDataOnly() {
            val settings = DataUseSettings(monthlyMobileLimit = 10_000_000L)
            assertEquals(FetchDecision.Fetch, decide(connection = Connection.MOBILE, settings = settings, mobileBytes = 9_999_999L))
            assertEquals(FetchDecision.Blocked(FetchBlock.MONTHLY_LIMIT), decide(connection = Connection.MOBILE, settings = settings, mobileBytes = 10_000_000L))
            assertEquals(FetchDecision.Blocked(FetchBlock.MONTHLY_LIMIT), decide(connection = Connection.LOW_DATA, settings = settings, mobileBytes = 12_000_000L))
            assertEquals(FetchDecision.Fetch, decide(byRequest = true, connection = Connection.MOBILE, settings = settings, mobileBytes = 12_000_000L))
            assertEquals(FetchDecision.Fetch, decide(connection = Connection.WIFI, settings = settings, mobileBytes = 12_000_000L))
        }

        @Test
        fun readsAnOlderSettingsFile() {
            val settings = Json.decodeFromString(DataUseSettings.serializer(), """{"saveMobileData":false}""")
            assertFalse(settings.saveMobileData)
            assertEquals(RefreshChoice.AUTOMATIC, settings.weatherOnMobile)
            assertNull(settings.monthlyMobileLimit)
            val full = DataUseSettings(monthlyMobileLimit = 25_000_000L, calendarsOnMobile = RefreshChoice.MANUAL)
            val encoded = Json.encodeToString(DataUseSettings.serializer(), full)
            assertEquals(full, Json.decodeFromString(DataUseSettings.serializer(), encoded))
        }
    }

    @Nested
    inner class DataUsageTests {
        @Test
        fun countsBytesAndRequestsBySourceAndConnection() {
            var usage = DataUsage(since = date(10, 1))
            usage = usage.added(DataSource.WEATHER, bytes = 40_000L, metered = false, at = date(10, 5), zone = zone)
            usage = usage.added(DataSource.WEATHER, bytes = 42_000L, metered = true, at = date(10, 6), zone = zone)
            usage = usage.added(DataSource.CALENDARS, bytes = 9_000L, metered = true, at = date(10, 6), zone = zone)
            val weather = usage.tally(DataSource.WEATHER, inMonthOf = date(10, 18), zone = zone)
            assertEquals(40_000L, weather.wifi)
            assertEquals(42_000L, weather.mobile)
            assertEquals(2, weather.requests)
            assertEquals(91_000L, usage.tally(inMonthOf = date(10, 18), zone = zone).total)
            assertEquals(51_000L, usage.mobileBytes(inMonthOf = date(10, 18), zone = zone))
            assertEquals(41_000L, usage.averageRequest(DataSource.WEATHER))
            assertNull(usage.averageRequest(DataSource.PLACES))
        }

        @Test
        fun keepsMonthsApartSoThatALimitStartsAgain() {
            var usage = DataUsage(since = date(9, 1))
            usage = usage.added(DataSource.WEATHER, bytes = 5_000_000L, metered = true, at = date(9, 30, 23), zone = zone)
            usage = usage.added(DataSource.WEATHER, bytes = 1_000L, metered = true, at = date(10, 1, 0), zone = zone)
            assertEquals(5_000_000L, usage.mobileBytes(inMonthOf = date(9, 15), zone = zone))
            assertEquals(1_000L, usage.mobileBytes(inMonthOf = date(10, 15), zone = zone))
            assertEquals(5_001_000L, usage.tally().mobile)
        }

        @Test
        fun countsTheMonthInTheTimeZone() {
            var usage = DataUsage(since = date(10, 1))
            val utcMorning = Instant.ofEpochSecond(1_793_502_000L) // 2026-11-01T03:00:00Z
            usage = usage.added(DataSource.WEATHER, bytes = 7L, metered = false, at = utcMorning, zone = zone)
            assertEquals("2026-10", DataUsage.monthKey(utcMorning, zone))
            assertEquals(7L, usage.tally(DataSource.WEATHER, inMonthOf = date(10, 31), zone = zone).wifi)
        }

        @Test
        fun forgetsMonthsBeyondTheLastThirteen() {
            var usage = DataUsage(since = date(1, 1))
            val base = ZonedDateTime.of(2026, 1, 15, 12, 0, 0, 0, zone)
            for (offset in 0 until 16) {
                usage = usage.added(DataSource.WEATHER, bytes = 1L, metered = false, at = base.plusMonths(offset.toLong()).toInstant(), zone = zone)
            }
            assertEquals(DataUsage.MONTHS_KEPT, usage.tally(DataSource.WEATHER).requests)
        }

        @Test
        fun resetsToNothing() {
            var usage = DataUsage(since = date(1, 1))
            usage = usage.added(DataSource.WEATHER, bytes = 100L, metered = true, at = date(10, 5), zone = zone)
            usage = usage.reset(at = date(10, 18))
            assertEquals(0L, usage.tally().total)
            assertEquals(date(10, 18), usage.since)
        }

        @Test
        fun roundTripsThroughJSON() {
            val usage = DataUsage(since = date(10, 1))
                .added(DataSource.CALENDARS, bytes = 1234L, metered = true, at = date(10, 5), zone = zone)
            val encoded = Json.encodeToString(DataUsage.serializer(), usage)
            assertEquals(usage, Json.decodeFromString(DataUsage.serializer(), encoded))
        }
    }
}
