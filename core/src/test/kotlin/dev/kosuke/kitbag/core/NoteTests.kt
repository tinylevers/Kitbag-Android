package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.Locale
import java.util.UUID

class NoteTests {
    private fun moment(seconds: Long): Instant = Instant.ofEpochSecond(1_790_000_000L + seconds)

    @Test
    fun takesTheFirstLineAsTheTitle() {
        assertEquals("Buy a lab notebook", Note(body = "Buy a lab notebook\nBring it on Monday").title)
        assertEquals("Spaced", Note(body = "\n\n  Spaced  \nrest").title)
        assertEquals("Heading", Note(body = "## Heading\ntext").title)
        assertEquals("", Note(body = "").title)
        assertTrue(Note(body = " \n \n").isEmpty)
    }

    @Test
    fun previewsTheRestOnOneLine() {
        assertEquals("first line second line", Note(body = "Title\nfirst line\n\nsecond line").preview)
        assertEquals("", Note(body = "Only a title").preview)
        val long = Note(body = "T\n" + "x".repeat(300))
        assertEquals(161, long.preview.length)
        assertTrue(long.preview.endsWith("…"))
    }

    @Test
    fun ordersPinnedFirstThenNewest() {
        val book = NoteBook(
            notes = listOf(
                Note(body = "old", createdAt = moment(0)),
                Note(body = "new", createdAt = moment(100)),
                Note(body = "pinned old", isPinned = true, createdAt = moment(1)),
                Note(body = "pinned new", isPinned = true, createdAt = moment(50)),
            ),
        )
        assertEquals(listOf("pinned new", "pinned old", "new", "old"), book.sorted.map { it.body })
        assertEquals(listOf("pinned new", "pinned old"), book.pinned.map { it.body })
    }

    @Test
    fun searchesEveryWordIgnoringCaseAndAccents() {
        val book = NoteBook(
            notes = listOf(
                Note(body = "Café hours\nOpen until nine", createdAt = moment(0)),
                Note(body = "Exam topics\nCircuits and signals", createdAt = moment(10)),
            ),
        )
        assertEquals(1, book.search("cafe").size)
        assertEquals(1, book.search("CIRCUITS signals").size)
        assertTrue(book.search("circuits cafe").isEmpty())
        assertEquals(2, book.search("  ").size)
        assertTrue(book.search("zebra").isEmpty())
    }

    @Test
    fun addsReplacesAndRemoves() {
        var book = NoteBook()
        val note = Note(body = "a")
        book = book.upserted(note)
        book = book.upserted(note.copy(body = "b"))
        assertEquals(1, book.notes.size)
        assertEquals("b", book.note(note.id)?.body)
        book = book.removed(note.id)
        assertTrue(book.notes.isEmpty())
    }

    @Test
    fun roundTripsThroughAFile() {
        val book = NoteBook(
            notes = listOf(
                Note(body = "x\ny", isPinned = true, createdAt = moment(0), modifiedAt = moment(5), courseID = UUID.randomUUID()),
            ),
        )
        val data = book.fileData()
        assertEquals(book, NoteBook.fromFileData(data))
        assertTrue(data.decodeToString().contains("2026-"))
    }

    @Test
    fun readsTitleAndPreviewWithoutMarks() {
        val note = Note(body = "## **Shopping** list\n- [ ] milk\n- [x] eggs\n_bold_ move")
        assertEquals("Shopping list", note.title)
        assertEquals("☐ milk ☑ eggs bold move", note.preview)
    }

    @Test
    fun countsAnAttachmentAsContent() {
        val file = NoteAttachment(name = "Lecture 3.pdf", storedName = "a.pdf", byteCount = 10)
        assertFalse(Note(body = "", attachments = listOf(file)).isEmpty)
        assertTrue(Note(body = "").isEmpty)
        val book = NoteBook(notes = listOf(Note(body = "", attachments = listOf(file)), Note(body = "other", createdAt = moment(5))))
        assertEquals(1, book.search("lecture").size)
    }

    @Test
    fun recognisesPicturesAndNamesStoredFiles() {
        val id = UUID.randomUUID()
        val prefix = id.toString().uppercase(Locale.ROOT)
        assertEquals("$prefix/Photo.HEIC", NoteAttachment.storedName(id, "Photo.HEIC"))
        assertEquals("$prefix/a-b- c.pdf", NoteAttachment.storedName(id, "a/b: c.pdf"))
        assertEquals("$prefix/file", NoteAttachment.storedName(id, "  "))
        assertTrue(NoteAttachment(name = "p", storedName = "id/x.jpeg", byteCount = 1).isImage)
        assertTrue(NoteAttachment(name = "p", storedName = "id/x.PNG", byteCount = 1).isImage)
        assertFalse(NoteAttachment(name = "p", storedName = "id/x.pdf", byteCount = 1).isImage)
    }

    @Test
    fun readsAFileFromBeforeAttachments() {
        val json = """
            {"version":1,"notes":[{"id":"6D49C272-CF51-4607-B62C-CCF0D86CEBBB","body":"old","isPinned":false,"createdAt":"2026-10-01T10:00:00Z","modifiedAt":"2026-10-01T10:00:00Z"}]}
        """.trimIndent()
        val book = NoteBook.fromFileData(json.toByteArray(Charsets.UTF_8))
        assertEquals(1, book.notes.size)
        assertTrue(book.notes[0].attachments.isEmpty())
    }

    @Test
    fun roundTripsAttachments() {
        val file = NoteAttachment(name = "Sketch.png", storedName = "b.png", byteCount = 2048, addedAt = moment(3))
        val book = NoteBook(notes = listOf(Note(body = "x", createdAt = moment(0), attachments = listOf(file))))
        assertEquals(book, NoteBook.fromFileData(book.fileData()))
    }
}
