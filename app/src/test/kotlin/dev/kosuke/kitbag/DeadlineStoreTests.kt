package dev.kosuke.kitbag

import dev.kosuke.kitbag.calendar.DeadlineStore
import dev.kosuke.kitbag.core.Deadline
import dev.kosuke.kitbag.core.DeadlineKind
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.TimeOfDay
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class DeadlineStoreTests {

    @Test
    fun persistsDeadlinesTogglesDoneAndReloads(@TempDir tempDir: Path) {
        val dataDir = tempDir.toFile()
        val store = DeadlineStore(dataDir = dataDir)
        val d1 = Deadline(
            title = "Problem Set 1",
            kind = DeadlineKind.ASSIGNMENT,
            date = LocalDate(2026, 10, 25),
            time = TimeOfDay.of(23, 59),
        )
        store.upsert(d1)
        assertEquals(1, store.book.value.deadlines.size)

        store.setDone(d1.id, true)
        assertTrue(store.book.value.deadlines.first().isDone)

        val reloaded = DeadlineStore(dataDir = dataDir)
        assertEquals(1, reloaded.book.value.deadlines.size)
        assertTrue(reloaded.book.value.deadlines.first().isDone)
        assertFalse(reloaded.setAsideUnreadableFile.value)

        reloaded.remove(d1.id)
        assertTrue(reloaded.book.value.deadlines.isEmpty())
    }

    @Test
    fun keepsAChangeMadeThroughAnotherStore(@TempDir tempDir: Path) {
        val essay = Deadline(title = "Essay", date = LocalDate(2026, 10, 25))
        val screen = DeadlineStore(dataDir = tempDir.toFile())
        screen.upsert(essay)

        // A notification action marks it done while the screen still holds the old list.
        DeadlineStore(dataDir = tempDir.toFile()).setDone(essay.id, true)
        screen.upsert(Deadline(title = "Quiz", date = LocalDate(2026, 10, 26)))

        val saved = DeadlineStore(dataDir = tempDir.toFile()).book.value
        assertEquals(2, saved.deadlines.size)
        assertTrue(saved.deadline(essay.id)!!.isDone)
    }

    @Test
    fun savingAnOpenFormKeepsALaterDone(@TempDir tempDir: Path) {
        val essay = Deadline(title = "Essay", date = LocalDate(2026, 10, 25))
        val screen = DeadlineStore(dataDir = tempDir.toFile())
        screen.upsert(essay)

        // A widget marks it done while its form is open; the form then saves a new title.
        DeadlineStore(dataDir = tempDir.toFile()).setDone(essay.id, true)
        screen.upsert(essay.copy(title = "Essay draft"), openedAs = essay)

        val saved = DeadlineStore(dataDir = tempDir.toFile()).book.value.deadline(essay.id)!!
        assertEquals("Essay draft", saved.title)
        assertTrue(saved.isDone)
    }

    @Test
    fun setsAsideUnreadableDeadlinesFileWithoutOverwriting(@TempDir tempDir: Path) {
        val dataDir = tempDir.toFile()
        val file = File(dataDir, DeadlineStore.FILE_NAME)
        val corruptText = "{not valid json"
        file.writeText(corruptText)

        // Pre-create an existing unreadable file at the same timestamp to verify non-overwriting
        val ts = 1_700_000_000_000L
        val existingQuarantine = File(dataDir, "deadlines.unreadable-$ts.json")
        existingQuarantine.writeText("earlier-corrupt-backup")

        val store = DeadlineStore(dataDir = dataDir, nowMillis = { ts })
        assertTrue(store.setAsideUnreadableFile.value)
        assertTrue(store.book.value.deadlines.isEmpty())
        assertEquals("earlier-corrupt-backup", existingQuarantine.readText())

        val quarantined = dataDir.listFiles().orEmpty()
            .filter { it.name.startsWith("deadlines.unreadable-") && it.name != existingQuarantine.name }
        assertEquals(1, quarantined.size)
        assertEquals(corruptText, quarantined.first().readText())
    }

    @Test
    fun tellsTheScreenAboutAFileThatAnotherStoreSetAside(@TempDir tempDir: Path) {
        val dataDir = tempDir.toFile()
        File(dataDir, DeadlineStore.FILE_NAME).writeText("{not valid json")

        // A widget or a reminder reads the file first; the screen still has to say what happened.
        DeadlineStore(dataDir = dataDir)
        val screen = DeadlineStore(dataDir = dataDir)
        assertTrue(screen.setAsideUnreadableFile.value)

        screen.dismissNotices()
        assertFalse(DeadlineStore(dataDir = dataDir).setAsideUnreadableFile.value)
    }
}
