package dev.kosuke.kitbag

import dev.kosuke.kitbag.backup.BackupFolderGateway
import dev.kosuke.kitbag.backup.BackupFolderStore
import dev.kosuke.kitbag.backup.BackupManager
import dev.kosuke.kitbag.backup.DailyBackupRunner
import dev.kosuke.kitbag.backup.RunOutcome
import dev.kosuke.kitbag.support.InMemoryKeyValueStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset

class BackupFolderAndNamingTests {

    @TempDir
    lateinit var tempDir: Path

    private class DirectoryFolderGateway(private val dir: File) : BackupFolderGateway {
        override fun listFileNames(): List<String> =
            dir.listFiles()?.filter { it.isFile }?.map { it.name }.orEmpty()

        override fun writeFile(name: String, source: File): Boolean {
            dir.mkdirs()
            source.copyTo(File(dir, name), overwrite = true)
            return true
        }

        override fun deleteFile(name: String): Boolean =
            File(dir, name).delete()
    }

    @Test
    fun folderStorePersistsFolderAndDueCheck() {
        val storage = InMemoryKeyValueStore()
        var now = Instant.parse("2026-11-28T08:00:00Z")
        val store = BackupFolderStore(storage = storage, nowProvider = { now })

        assertNull(store.state.value.folderUri)
        assertTrue(store.isDue())

        store.setFolder("content://tree/primary%3AKitbagBackups", "KitbagBackups")
        assertEquals("content://tree/primary%3AKitbagBackups", store.state.value.folderUri)
        assertEquals("KitbagBackups", store.state.value.folderName)

        store.recordSuccess(now)
        assertFalse(store.isDue(now.plusSeconds(3600)))
        assertTrue(store.isDue(now.plusSeconds(20 * 3600)))

        val reloaded = BackupFolderStore(storage = storage, nowProvider = { now })
        assertEquals("KitbagBackups", reloaded.state.value.folderName)
        assertEquals(now, reloaded.state.value.lastBackup)

        reloaded.clearFolder()
        assertNull(reloaded.state.value.folderUri)
        assertNull(reloaded.state.value.folderName)
    }

    @Test
    fun dailyBackupRunnerWritesAndPrunesToLatestTenWithoutTouchingOtherFiles() {
        val kitbagDir = tempDir.resolve("kitbag").toFile().apply { mkdirs() }
        val remoteDir = tempDir.resolve("saf-folder").toFile().apply { mkdirs() }
        val storage = InMemoryKeyValueStore()
        var now = Instant.parse("2026-11-28T10:00:00Z")

        File(kitbagDir, "timetables.json").writeText("""{"timetables":[]}""")

        val folderStore = BackupFolderStore(storage = storage, nowProvider = { now })
        val backupManager = BackupManager(
            kitbagDir = kitbagDir,
            storage = storage,
            safetySnapshotsDir = tempDir.resolve("safety").toFile(),
            nowProvider = { now },
            zoneProvider = { ZoneOffset.UTC },
        )
        val gateway = DirectoryFolderGateway(remoteDir)
        val runner = DailyBackupRunner(
            backupManager = backupManager,
            folderStore = folderStore,
            gatewayProvider = { gateway },
            nowProvider = { now },
            zoneProvider = { ZoneOffset.UTC },
        )

        // Not configured yet
        assertEquals(RunOutcome.NotConfigured, runner.runIfDue())

        // Pre-populate 11 old daily backups + 2 unrelated files
        for (day in 10..20) {
            File(remoteDir, "Kitbag 2026-11-$day.kitbag").writeText("old")
        }
        File(remoteDir, "my-personal-notes.txt").writeText("keep me")
        File(remoteDir, "Before restore 2026-11-01 09.00.00.kitbag").writeText("keep safety")

        folderStore.setFolder("content://tree/test", "TestBackups")
        val first = runner.runIfDue()
        assertTrue(first is RunOutcome.Written)
        val written = first as RunOutcome.Written
        assertEquals("Kitbag 2026-11-28.kitbag", written.fileName)
        assertEquals(listOf("Kitbag 2026-11-11.kitbag", "Kitbag 2026-11-10.kitbag"), written.prunedNames)

        val remaining = remoteDir.listFiles()!!.map { it.name }.toSet()
        assertTrue("Kitbag 2026-11-28.kitbag" in remaining)
        assertTrue("Kitbag 2026-11-12.kitbag" in remaining)
        assertFalse("Kitbag 2026-11-10.kitbag" in remaining)
        assertFalse("Kitbag 2026-11-11.kitbag" in remaining)
        // Non-daily files must NEVER be pruned
        assertTrue("my-personal-notes.txt" in remaining)
        assertTrue("Before restore 2026-11-01 09.00.00.kitbag" in remaining)

        // Running again immediately without force is NotDue
        assertEquals(RunOutcome.NotDue, runner.runIfDue(force = false))

        // Running with force writes immediately
        assertTrue(runner.runIfDue(force = true) is RunOutcome.Written)
    }
}
