package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class BackupArchiveTests {
    private val moment: Instant = Instant.ofEpochSecond(1_790_000_000L)

    private fun bigEndianUInt64(value: Long): ByteArray =
        ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(value).array()

    @Test
    fun roundTripsFilesOfAnySize(@TempDir work: Path) {
        val small = work.resolve("a.json")
        val empty = work.resolve("empty")
        val large = work.resolve("large.bin")
        Files.write(small, """{"x":1}""".toByteArray(Charsets.UTF_8))
        Files.write(empty, ByteArray(0))
        // More than one 1 MiB chunk, with a pattern that would show a byte out of place.
        val bytes = ByteArray((3 shl 20) + 17) { i -> ((i * 31) and 0xFF).toByte() }
        Files.write(large, bytes)

        val backup = work.resolve("out.kitbag")
        BackupArchive.write(
            files = listOf(
                "data/a.json" to small,
                "attachments/n1/f1/empty" to empty,
                "attachments/n1/f2/large.bin" to large,
            ),
            createdAt = moment,
            to = backup,
        )

        val manifest = BackupArchive.manifest(backup)
        assertEquals(
            listOf("data/a.json", "attachments/n1/f1/empty", "attachments/n1/f2/large.bin"),
            manifest.entries.map { it.path },
        )
        assertEquals(listOf(7L, 0L, bytes.size.toLong()), manifest.entries.map { it.size })
        assertEquals(moment, manifest.createdAt)

        val out = work.resolve("unpacked")
        BackupArchive.unpack(backup, into = out)
        assertArrayEquals("""{"x":1}""".toByteArray(Charsets.UTF_8), Files.readAllBytes(out.resolve("data/a.json")))
        assertEquals(0, Files.readAllBytes(out.resolve("attachments/n1/f1/empty")).size)
        assertArrayEquals(bytes, Files.readAllBytes(out.resolve("attachments/n1/f2/large.bin")))
    }

    @Test
    fun refusesNamesThatLeaveTheFolder(@TempDir work: Path) {
        val file = work.resolve("a")
        Files.write(file, "x".toByteArray(Charsets.UTF_8))
        for (bad in listOf("../evil", "/etc/passwd", "a/../../b", "", "a//b", "./a")) {
            val ex = assertThrows(BackupArchive.Failure.UnsafePath::class.java) {
                BackupArchive.write(listOf(bad to file), createdAt = moment, to = work.resolve("x.kitbag"))
            }
            assertEquals(bad, ex.path)
        }
    }

    @Test
    fun refusesAHandMadeBackupWithAnUnsafeName(@TempDir work: Path) {
        val manifest = """{"version":1,"createdAt":"2026-10-18T00:00:00Z","entries":[{"path":"../escape","size":1}]}"""
            .toByteArray(Charsets.UTF_8)
        val raw = "KITBAGBACKUP1\n".toByteArray(Charsets.UTF_8) +
            bigEndianUInt64(manifest.size.toLong()) +
            manifest +
            "x".toByteArray(Charsets.UTF_8)
        val backup = work.resolve("evil.kitbag")
        Files.write(backup, raw)
        val out = work.resolve("out")
        val ex = assertThrows(BackupArchive.Failure.UnsafePath::class.java) {
            BackupArchive.unpack(backup, into = out)
        }
        assertEquals("../escape", ex.path)
        assertFalse(Files.exists(work.resolve("escape")))
    }

    @Test
    fun recognisesWhatIsNotABackupOrIsCutShort(@TempDir work: Path) {
        val junk = work.resolve("junk")
        Files.write(junk, "this is not a backup at all".toByteArray(Charsets.UTF_8))
        assertThrows(BackupArchive.Failure.NotABackup::class.java) {
            BackupArchive.manifest(junk)
        }

        val file = work.resolve("a")
        Files.write(file, ByteArray(5000) { 7 })
        val backup = work.resolve("ok.kitbag")
        BackupArchive.write(listOf("data/a" to file), createdAt = moment, to = backup)
        val whole = Files.readAllBytes(backup)
        val cut = work.resolve("cut.kitbag")
        Files.write(cut, whole.copyOf(whole.size - 100))
        assertThrows(BackupArchive.Failure.Truncated::class.java) {
            BackupArchive.unpack(cut, into = work.resolve("o"))
        }
    }

    @Test
    fun refusesABackupFromANewerKitbag(@TempDir work: Path) {
        val manifest = """{"version":99,"createdAt":"2026-10-18T00:00:00Z","entries":[]}"""
            .toByteArray(Charsets.UTF_8)
        val raw = "KITBAGBACKUP1\n".toByteArray(Charsets.UTF_8) +
            bigEndianUInt64(manifest.size.toLong()) +
            manifest
        val backup = work.resolve("future.kitbag")
        Files.write(backup, raw)
        val ex = assertThrows(BackupArchive.Failure.NewerVersion::class.java) {
            BackupArchive.manifest(backup)
        }
        assertEquals(99, ex.version)
    }
}
