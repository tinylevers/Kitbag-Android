package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File
import java.time.Instant
import java.time.ZoneId

/**
 * Files exchanged with the iOS app. The fixtures in `ios/` were written by the iOS app's own code from invented data
 * (`tools/ios-interop/run.sh`), which also reads back what these tests write.
 */
class IosFileTests {
    private val chicago = ZoneId.of("America/Chicago")
    private val now = Instant.parse("2026-10-01T15:00:00Z")
    private val interopOut: File? = System.getenv("KITBAG_INTEROP_OUT")?.let(::File)

    private fun fixture(name: String): ByteArray = javaClass.getResourceAsStream("/ios/$name")!!.use { it.readBytes() }

    private fun text(name: String): String = fixture(name).toString(Charsets.UTF_8)

    private fun term(): Timetable = CoreJson.json.decodeFromString(Timetable.serializer(), text("term.json"))

    private fun book(): DeadlineBook = CoreJson.json.decodeFromString(DeadlineBook.serializer(), text("deadlines.json"))

    @Test
    fun readsAnIosTermAndWritesItBack() {
        val term = term()
        assertEquals(listOf("A B 101", "C D 210"), term.courses.map { it.code })
        assertEquals(GPAMode.EXCLUDED, term.courses[1].gpaMode)
        val written = term.fileData()
        assertEquals(term, CoreJson.json.decodeFromString(Timetable.serializer(), written.toString(Charsets.UTF_8)))
        interopOut?.resolve("term.json")?.writeBytes(written)
    }

    @Test
    fun readsIosDeadlinesAndWritesThemBack() {
        val book = book()
        assertEquals(4, book.deadlines.size)
        val written = book.fileData()
        assertEquals(book, CoreJson.json.decodeFromString(DeadlineBook.serializer(), written.toString(Charsets.UTF_8)))
        interopOut?.resolve("deadlines.json")?.writeBytes(written)
    }

    @Test
    fun writesTheSameCalendarFilesAsIos() {
        val term = term()
        val deadlines = ICSWriter.deadlines(
            deadlines = book().deadlines,
            courseCode = { id -> term.courses.firstOrNull { it.id == id }?.code },
            zone = chicago,
            now = now,
            allDayTime = TimeOfDay.of(8, 30),
        )
        assertArrayEquals(fixture("deadlines.ics"), deadlines.toByteArray(Charsets.UTF_8), deadlines)
        val classes = ICSWriter.classes(term = term, zone = chicago, now = now)
        assertArrayEquals(fixture("classes.ics"), classes.toByteArray(Charsets.UTF_8), classes)
    }

    @Test
    fun importsAnIosCalendarFileAsIosDoes() {
        val events = ICalendar.parse(text("deadlines.ics"), defaultZone = chicago)
        val imported = DeadlineImport.deadlines(
            events = events,
            courses = term().courses,
            zone = chicago,
            window = InstantInterval(Instant.parse("2026-08-01T00:00:00Z"), Instant.parse("2027-08-01T00:00:00Z")),
        )
        val original = book().deadlines.sortedBy { it.date }
        assertEquals(original.map { it.title }, imported.map { it.title })
        assertEquals(original.map { it.date }, imported.map { it.date })
        assertEquals(original.map { it.kind }, imported.map { it.kind })
        assertEquals(original.map { it.isDone }, imported.map { it.isDone })
        assertEquals(original.map { it.note }, imported.map { it.note })
    }
}
