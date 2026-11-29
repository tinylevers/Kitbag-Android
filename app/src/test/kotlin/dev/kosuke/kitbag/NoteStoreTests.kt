package dev.kosuke.kitbag

import dev.kosuke.kitbag.notes.NoteStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import java.util.UUID

class NoteStoreTests {

    @Test
    fun createsUpdatesDropsEmptyOnFinishAndReloads(@TempDir tempDir: Path) {
        val dataDir = tempDir.toFile()
        val store = NoteStore(dataDir = dataDir)

        val emptyNote = store.create()
        assertNotNull(store.book.value.note(emptyNote.id))
        store.finish(emptyNote.id)
        assertNull(store.book.value.note(emptyNote.id))

        val courseId = UUID.randomUUID()
        val note = store.create(courseId = courseId)
        store.updateBody(note.id, "# Lecture 1\n- [ ] Review notes")
        store.setPinned(note.id, true)
        store.saveNow()

        val reloaded = NoteStore(dataDir = dataDir)
        val restored = reloaded.book.value.note(note.id)
        assertNotNull(restored)
        assertEquals("Lecture 1", restored!!.title)
        assertTrue(restored.isPinned)
        assertEquals(courseId, restored.courseID)
        assertFalse(reloaded.setAsideUnreadableFile.value)

        reloaded.remove(note.id)
        assertNull(reloaded.book.value.note(note.id))
    }

    @Test
    fun attachesCopiesAndRemovesAttachmentsUnderAttachmentsDir(@TempDir tempDir: Path) {
        val dataDir = tempDir.toFile()
        val store = NoteStore(dataDir = dataDir)
        val note = store.create()
        store.updateBody(note.id, "Lab photo")

        val payload = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4)
        val attachment = store.attachBytes(payload, "diagram.png", note.id)
        assertNotNull(attachment)
        assertTrue(attachment!!.isImage)
        assertEquals(payload.size.toLong(), attachment.byteCount)

        val storedFile = store.attachmentFile(note.id, attachment)
        assertTrue(storedFile.exists())
        assertTrue(storedFile.absolutePath.contains("Attachments"))
        assertEquals(payload.toList(), storedFile.readBytes().toList())

        // Removing attachment deletes its file and updates note
        store.removeAttachment(attachment.id, note.id)
        assertFalse(storedFile.exists())
        assertTrue(store.book.value.note(note.id)?.attachments.orEmpty().isEmpty())

        // Removing note deletes its whole Attachments/<noteId> directory
        val second = store.attachBytes("hello".toByteArray(), "notes.txt", note.id)
        assertNotNull(second)
        val noteFolder = store.attachmentsFolder(note.id)
        assertTrue(noteFolder.exists())
        store.remove(note.id)
        assertFalse(noteFolder.exists())
    }

    @Test
    fun setsAsideUnreadableNotesFileWithoutOverwriting(@TempDir tempDir: Path) {
        val dataDir = tempDir.toFile()
        val file = File(dataDir, NoteStore.FILE_NAME)
        val corrupt = "{corrupt notes json"
        file.writeText(corrupt)

        val store = NoteStore(dataDir = dataDir)
        assertTrue(store.setAsideUnreadableFile.value)
        assertTrue(store.book.value.notes.isEmpty())
        val quarantined = dataDir.listFiles().orEmpty().filter { it.name.startsWith("notes.unreadable-") }
        assertEquals(1, quarantined.size)
        assertEquals(corrupt, quarantined.first().readText())
    }
}
