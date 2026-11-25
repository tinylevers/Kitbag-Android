package dev.kosuke.kitbag.core

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Daily backup file naming, date extraction, newest-first sorting, pruning, and due checks.
 */
object BackupNaming {
    const val PREFIX: String = "Kitbag "
    const val FILE_EXTENSION: String = "kitbag"
    private const val DEFAULT_INTERVAL_SECONDS: Long = 20L * 3600L

    fun fileName(at: Instant, zone: ZoneId): String =
        "$PREFIX${LocalDate.from(at, zone).text}.$FILE_EXTENSION"

    fun day(fileName: String): LocalDate? {
        val suffix = ".$FILE_EXTENSION"
        if (!fileName.startsWith(PREFIX) || !fileName.endsWith(suffix)) return null
        val dateText = fileName.substring(PREFIX.length, fileName.length - suffix.length)
        return LocalDate.parse(dateText)
    }

    fun backups(names: List<String>): List<String> =
        names
            .mapNotNull { name -> day(name)?.let { date -> name to date } }
            .sortedWith(compareByDescending<Pair<String, LocalDate>> { it.second }.thenBy { it.first })
            .map { it.first }

    fun namesToPrune(names: List<String>, keep: Int = 10): List<String> {
        val sorted = backups(names)
        val keepCount = maxOf(1, keep)
        return sorted.drop(keepCount)
    }

    fun isDue(
        lastBackup: Instant?,
        now: Instant = Instant.now(),
        intervalSeconds: Long = DEFAULT_INTERVAL_SECONDS,
    ): Boolean {
        if (lastBackup == null) return true
        return Duration.between(lastBackup, now).seconds >= intervalSeconds
    }
}
