package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.encodeStructure
import kotlinx.serialization.json.JsonObject
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.time.Instant

/**
 * Header manifest embedded inside `.kitbag` backup archives.
 */
@Serializable(with = BackupManifestSerializer::class)
data class BackupManifest(
    val version: Int = BackupArchive.FORMAT_VERSION,
    val createdAt: Instant,
    val entries: List<Entry> = emptyList(),
) {
    @Serializable
    data class Entry(
        val path: String,
        val size: Long,
    )
}

object BackupManifestSerializer : KSerializer<BackupManifest> {
    private val entriesSerializer = ListSerializer(BackupManifest.Entry.serializer())

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("BackupManifest") {
        element<Int>("version")
        element("createdAt", IsoInstantSerializer.descriptor)
        element("entries", entriesSerializer.descriptor)
    }

    override fun serialize(encoder: Encoder, value: BackupManifest) {
        encoder.encodeStructure(descriptor) {
            encodeIntElement(descriptor, 0, value.version)
            encodeSerializableElement(descriptor, 1, IsoInstantSerializer, value.createdAt)
            encodeSerializableElement(descriptor, 2, entriesSerializer, value.entries)
        }
    }

    override fun deserialize(decoder: Decoder): BackupManifest {
        val (obj, json) = decoder.asJsonObject("BackupManifest")
        val version = obj.optionalInt("version")
            ?: throw SerializationException("Missing required 'version' in BackupManifest")
        val createdAt = obj.decodeOrNull("createdAt", json, IsoInstantSerializer)
            ?: throw SerializationException("Missing required 'createdAt' in BackupManifest")
        val entries = obj.decodeOrNull("entries", json, entriesSerializer)
            ?: throw SerializationException("Missing required 'entries' in BackupManifest")
        return BackupManifest(
            version = version,
            createdAt = createdAt,
            entries = entries,
        )
    }
}

/**
 * Streaming `.kitbag` backup archive reader/writer wire-compatible with iOS Kitbag v0.8.5,
 * enforcing strict archive path validation, symlink rejection, and directory containment checks.
 */
object BackupArchive {
    const val FORMAT_VERSION: Int = 1
    private const val CHUNK_SIZE: Int = 1 shl 20 // 1 MiB
    private const val MAX_PATH_LENGTH: Int = 512
    private const val MAX_MANIFEST_BYTES: Long = 64L * 1024L * 1024L
    private val MAGIC_BYTES: ByteArray = "KITBAGBACKUP1\n".toByteArray(Charsets.UTF_8)

    sealed class Failure(message: String) : Exception(message) {
        class NotABackup : Failure("Not a valid Kitbag backup archive")
        class NewerVersion(val version: Int) : Failure("Backup version $version is newer than supported ($FORMAT_VERSION)")
        class UnsafePath(val path: String) : Failure("Unsafe archive entry path: $path")
        class Truncated : Failure("Backup archive is truncated")
        class ChangedWhileReading(val path: String) : Failure("File size changed while reading: $path")
    }

    fun validate(path: String) {
        if (path.isEmpty() || path.length > MAX_PATH_LENGTH) {
            throw Failure.UnsafePath(path)
        }
        if (path.startsWith("/") || path.contains('\u0000') || path.contains('\\')) {
            throw Failure.UnsafePath(path)
        }
        val segments = path.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
            throw Failure.UnsafePath(path)
        }
    }

    fun write(
        files: List<Pair<String, Path>>,
        createdAt: Instant = Instant.now(),
        to: Path,
    ) {
        val entries = ArrayList<BackupManifest.Entry>(files.size)
        for ((archivePath, sourcePath) in files) {
            validate(archivePath)
            entries.add(BackupManifest.Entry(path = archivePath, size = Files.size(sourcePath)))
        }

        val manifest = BackupManifest(
            version = FORMAT_VERSION,
            createdAt = createdAt,
            entries = entries,
        )
        val manifestElement = CoreJson.json.encodeToJsonElement(BackupManifest.serializer(), manifest)
        val manifestBytes = CoreJson.encodeDeterministicCompactBytes(manifestElement)
        val lengthBytes = ByteBuffer.allocate(8)
            .order(ByteOrder.BIG_ENDIAN)
            .putLong(manifestBytes.size.toLong())
            .array()

        to.parent?.let { Files.createDirectories(it) }
        val buffer = ByteArray(CHUNK_SIZE)
        Files.newOutputStream(to).use { out ->
            out.write(MAGIC_BYTES)
            out.write(lengthBytes)
            out.write(manifestBytes)

            for ((index, pair) in files.withIndex()) {
                val (archivePath, sourcePath) = pair
                val expectedSize = entries[index].size
                var copied = 0L
                Files.newInputStream(sourcePath).use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        copied += read
                        if (copied > expectedSize) {
                            throw Failure.ChangedWhileReading(archivePath)
                        }
                        out.write(buffer, 0, read)
                    }
                }
                if (copied != expectedSize) {
                    throw Failure.ChangedWhileReading(archivePath)
                }
            }
        }
    }

    fun manifest(backup: Path): BackupManifest =
        Files.newInputStream(backup).use { input ->
            readAndValidateManifest(input)
        }

    fun unpack(backup: Path, into: Path) {
        Files.newInputStream(backup).use { input ->
            val manifest = readAndValidateManifest(input)
            val normalizedTargetRoot = into.toAbsolutePath().normalize()

            for (entry in manifest.entries) {
                validate(entry.path)
                if (entry.size < 0) throw Failure.Truncated()
                val resolved = normalizedTargetRoot.resolve(entry.path).normalize()
                if (!resolved.startsWith(normalizedTargetRoot) || resolved == normalizedTargetRoot) {
                    throw Failure.UnsafePath(entry.path)
                }
                if (Files.exists(normalizedTargetRoot, LinkOption.NOFOLLOW_LINKS)) {
                    verifyNoSymlinksAlongPath(normalizedTargetRoot, entry.path)
                }
            }

            Files.createDirectories(normalizedTargetRoot)
            val canonicalRoot = normalizedTargetRoot.toRealPath()
            val buffer = ByteArray(CHUNK_SIZE)

            for (entry in manifest.entries) {
                verifyNoSymlinksAlongPath(canonicalRoot, entry.path)
                val targetFile = createSafeParentDirectories(canonicalRoot, entry.path)
                if (Files.exists(targetFile, LinkOption.NOFOLLOW_LINKS) &&
                    (Files.isSymbolicLink(targetFile) || Files.isDirectory(targetFile, LinkOption.NOFOLLOW_LINKS))
                ) {
                    throw Failure.UnsafePath(entry.path)
                }

                Files.newOutputStream(targetFile).use { out ->
                    copyExactBytes(input, out, entry.size, buffer)
                }
            }
        }
    }

    private fun verifyNoSymlinksAlongPath(root: Path, archivePath: String) {
        val segments = archivePath.split('/')
        var current = root
        for (i in segments.indices) {
            current = current.resolve(segments[i])
            if (!Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
                return
            }
            if (Files.isSymbolicLink(current)) {
                throw Failure.UnsafePath(archivePath)
            }
            if (i < segments.lastIndex && !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                throw Failure.UnsafePath(archivePath)
            }
        }
    }

    private fun createSafeParentDirectories(canonicalRoot: Path, archivePath: String): Path {
        val segments = archivePath.split('/')
        var current = canonicalRoot
        for (i in 0 until segments.lastIndex) {
            current = current.resolve(segments[i])
            if (Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
                if (Files.isSymbolicLink(current) || !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                    throw Failure.UnsafePath(archivePath)
                }
            } else {
                Files.createDirectory(current)
            }
            if (!current.toRealPath().startsWith(canonicalRoot)) {
                throw Failure.UnsafePath(archivePath)
            }
        }
        val targetFile = current.resolve(segments.last())
        if (!targetFile.normalize().startsWith(canonicalRoot)) {
            throw Failure.UnsafePath(archivePath)
        }
        return targetFile
    }

    private fun readAndValidateManifest(input: InputStream): BackupManifest {
        val magic = ByteArray(MAGIC_BYTES.size)
        val magicRead = readUpTo(input, magic)
        if (magicRead != MAGIC_BYTES.size || !magic.contentEquals(MAGIC_BYTES)) {
            throw Failure.NotABackup()
        }

        val lengthBuf = ByteArray(8)
        if (!readExact(input, lengthBuf)) {
            throw Failure.Truncated()
        }
        val manifestLength = ByteBuffer.wrap(lengthBuf).order(ByteOrder.BIG_ENDIAN).long
        if (manifestLength < 0 || manifestLength > MAX_MANIFEST_BYTES) {
            throw Failure.NotABackup()
        }

        val manifestBytes = ByteArray(manifestLength.toInt())
        if (!readExact(input, manifestBytes)) {
            throw Failure.Truncated()
        }

        val rootObj = try {
            CoreJson.json.parseToJsonElement(manifestBytes.toString(Charsets.UTF_8)) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: throw Failure.NotABackup()

        val version = try {
            rootObj.optionalInt("version")
        } catch (_: SerializationException) {
            null
        } ?: throw Failure.NotABackup()

        if (version < 1) {
            throw Failure.NotABackup()
        }
        if (version > FORMAT_VERSION) {
            throw Failure.NewerVersion(version)
        }

        val manifest = try {
            CoreJson.json.decodeFromJsonElement(BackupManifest.serializer(), rootObj)
        } catch (_: Exception) {
            throw Failure.NotABackup()
        }

        for (entry in manifest.entries) {
            validate(entry.path)
            if (entry.size < 0) throw Failure.Truncated()
        }
        return manifest
    }

    private fun readUpTo(input: InputStream, dest: ByteArray): Int {
        var offset = 0
        while (offset < dest.size) {
            val read = input.read(dest, offset, dest.size - offset)
            if (read < 0) break
            offset += read
        }
        return offset
    }

    private fun readExact(input: InputStream, dest: ByteArray): Boolean =
        readUpTo(input, dest) == dest.size

    private fun copyExactBytes(
        input: InputStream,
        out: OutputStream,
        byteCount: Long,
        buffer: ByteArray,
    ) {
        var remaining = byteCount
        while (remaining > 0) {
            val toRead = minOf(remaining, buffer.size.toLong()).toInt()
            val read = input.read(buffer, 0, toRead)
            if (read < 0) {
                throw Failure.Truncated()
            }
            out.write(buffer, 0, read)
            remaining -= read
        }
    }
}
