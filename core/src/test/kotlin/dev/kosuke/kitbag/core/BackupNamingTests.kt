package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class BackupNamingTests {
    private val chicago: ZoneId = ZoneId.of("America/Chicago")

    @Test
    fun namesABackupAfterItsDay() {
        val evening = ZonedDateTime.of(2026, 10, 18, 23, 30, 0, 0, chicago).toInstant()
        assertEquals("Kitbag 2026-10-18.kitbag", BackupNaming.fileName(evening, chicago))
        assertEquals(LocalDate(2026, 10, 18), BackupNaming.day("Kitbag 2026-10-18.kitbag"))
        assertNull(BackupNaming.day("Kitbag 2026-13-40.kitbag"))
        assertNull(BackupNaming.day("notes.kitbag"))
        assertNull(BackupNaming.day("Kitbag 2026-10-18.zip"))
        assertNull(BackupNaming.day("Before restore 2026-10-18 11.32.03.kitbag"))
    }

    @Test
    fun ordersAndPrunesOnlyItsOwnFiles() {
        val names = listOf(
            "Kitbag 2026-10-01.kitbag",
            "Kitbag 2026-10-17.kitbag",
            "photo.png",
            "Kitbag 2026-10-09.kitbag",
            "Kitbag 2026-10-18.kitbag",
            "My thesis.kitbag",
            "Kitbag 2026-09-30.kitbag",
        )
        assertEquals(
            listOf(
                "Kitbag 2026-10-18.kitbag",
                "Kitbag 2026-10-17.kitbag",
                "Kitbag 2026-10-09.kitbag",
                "Kitbag 2026-10-01.kitbag",
                "Kitbag 2026-09-30.kitbag",
            ),
            BackupNaming.backups(names),
        )
        assertEquals(
            listOf("Kitbag 2026-10-01.kitbag", "Kitbag 2026-09-30.kitbag"),
            BackupNaming.namesToPrune(names, keep = 3),
        )
        assertTrue(BackupNaming.namesToPrune(names, keep = 10).isEmpty())
        // At least the newest is always kept.
        assertEquals(4, BackupNaming.namesToPrune(names, keep = 0).size)
    }

    @Test
    fun decidesWhenAnotherBackupIsDue() {
        val now = Instant.ofEpochSecond(1_790_000_000L)
        assertTrue(BackupNaming.isDue(lastBackup = null, now = now))
        assertFalse(BackupNaming.isDue(lastBackup = now.minusSeconds(3600L), now = now))
        assertFalse(BackupNaming.isDue(lastBackup = now.minusSeconds(19 * 3600L), now = now))
        assertTrue(BackupNaming.isDue(lastBackup = now.minusSeconds(20 * 3600L), now = now))
    }
}
