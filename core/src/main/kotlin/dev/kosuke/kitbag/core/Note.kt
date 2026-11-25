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
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.text.Normalizer
import java.time.Instant
import java.util.Locale
import java.util.UUID

/**
 * File attachment linked to a [Note], with safe archive path naming and image detection.
 */
@Serializable(with = NoteAttachmentSerializer::class)
data class NoteAttachment(
    val id: UUID = UUID.randomUUID(),
    val name: String,
    val storedName: String,
    val byteCount: Long,
    val addedAt: Instant = Instant.now(),
) {
    val isImage: Boolean
        get() {
            val candidate = storedName.substringAfterLast('/', storedName)
            val ext = candidate.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext in imageExtensions) return true
            val fallbackExt = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            return fallbackExt in imageExtensions
        }

    companion object {
        val imageExtensions: Set<String> = setOf(
            "png", "jpg", "jpeg", "heic", "heif", "webp", "gif", "bmp", "tiff", "tif",
        )

        fun storedName(id: UUID, originalName: String): String {
            val prefix = id.toString().uppercase(Locale.ROOT)
            val cleaned = originalName.trim()
                .replace('/', '-')
                .replace(':', '-')
                .replace('\\', '-')
            val fileName = if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") "file" else cleaned
            return "$prefix/$fileName"
        }
    }
}

object NoteAttachmentSerializer : KSerializer<NoteAttachment> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("NoteAttachment") {
        element("id", UuidSerializer.descriptor)
        element<String>("name")
        element<String>("storedName")
        element<Long>("byteCount")
        element("addedAt", IsoInstantSerializer.descriptor)
    }

    override fun serialize(encoder: Encoder, value: NoteAttachment) {
        encoder.encodeStructure(descriptor) {
            encodeSerializableElement(descriptor, 0, UuidSerializer, value.id)
            encodeStringElement(descriptor, 1, value.name)
            encodeStringElement(descriptor, 2, value.storedName)
            encodeLongElement(descriptor, 3, value.byteCount)
            encodeSerializableElement(descriptor, 4, IsoInstantSerializer, value.addedAt)
        }
    }

    override fun deserialize(decoder: Decoder): NoteAttachment {
        val (obj, json) = decoder.asJsonObject("NoteAttachment")
        val id = obj.optionalUuid("id") ?: UUID.randomUUID()
        val name = obj.requireString("name")
        val storedName = obj.requireString("storedName")
        val byteCountElement = obj["byteCount"]?.let { elem ->
            val prim = elem as? JsonPrimitive
                ?: throw SerializationException("Expected integer for 'byteCount' in NoteAttachment")
            if (prim is JsonNull || prim.isString) {
                throw SerializationException("Expected integer for 'byteCount' in NoteAttachment")
            }
            prim.longOrNull
                ?: throw SerializationException("Invalid integer for 'byteCount' in NoteAttachment: ${prim.content}")
        } ?: throw SerializationException("Missing required 'byteCount' in NoteAttachment")
        val addedAt = obj.decodeOrNull("addedAt", json, IsoInstantSerializer) ?: Instant.now()
        return NoteAttachment(
            id = id,
            name = name,
            storedName = storedName,
            byteCount = byteCountElement,
            addedAt = addedAt,
        )
    }
}

/**
 * Markdown note with computed plain title/preview, optional course link, pin flag, and attachments.
 */
@Serializable(with = NoteSerializer::class)
data class Note(
    val id: UUID = UUID.randomUUID(),
    val body: String = "",
    val isPinned: Boolean = false,
    val createdAt: Instant = Instant.now(),
    val modifiedAt: Instant = createdAt,
    val courseID: UUID? = null,
    val attachments: List<NoteAttachment> = emptyList(),
) {
    val isEmpty: Boolean
        get() = body.isBlank() && attachments.isEmpty()

    val title: String
        get() {
            val firstLine = lines().firstOrNull { it.isNotBlank() } ?: return ""
            return Markdown.plain(firstLine.trim()).trim()
        }

    val preview: String
        get() {
            val allLines = lines()
            val firstIdx = allLines.indexOfFirst { it.isNotBlank() }
            if (firstIdx < 0 || firstIdx + 1 >= allLines.size) return ""
            val joined = allLines
                .drop(firstIdx + 1)
                .mapNotNull { line ->
                    val trimmed = line.trim()
                    if (trimmed.isEmpty()) {
                        null
                    } else {
                        Markdown.plain(trimmed, decorated = true).trim().takeIf { it.isNotEmpty() }
                    }
                }
                .joinToString(" ")
            return if (joined.length > PREVIEW_LIMIT) {
                val cut = if (Character.isHighSurrogate(joined[PREVIEW_LIMIT - 1])) {
                    PREVIEW_LIMIT - 1
                } else {
                    PREVIEW_LIMIT
                }
                joined.substring(0, cut) + "\u2026"
            } else {
                joined
            }
        }

    private fun lines(): List<String> =
        body.replace("\r\n", "\n").replace('\r', '\n').split('\n')

    companion object {
        private const val PREVIEW_LIMIT = 160
    }
}

object NoteSerializer : KSerializer<Note> {
    private val attachmentsSerializer = ListSerializer(NoteAttachment.serializer())

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Note") {
        element("id", UuidSerializer.descriptor)
        element<String>("body")
        element<Boolean>("isPinned")
        element("createdAt", IsoInstantSerializer.descriptor)
        element("modifiedAt", IsoInstantSerializer.descriptor)
        element("courseID", UuidSerializer.descriptor, isOptional = true)
        element("attachments", attachmentsSerializer.descriptor)
    }

    override fun serialize(encoder: Encoder, value: Note) {
        encoder.encodeStructure(descriptor) {
            encodeSerializableElement(descriptor, 0, UuidSerializer, value.id)
            encodeStringElement(descriptor, 1, value.body)
            encodeBooleanElement(descriptor, 2, value.isPinned)
            encodeSerializableElement(descriptor, 3, IsoInstantSerializer, value.createdAt)
            encodeSerializableElement(descriptor, 4, IsoInstantSerializer, value.modifiedAt)
            if (value.courseID != null) {
                encodeSerializableElement(descriptor, 5, UuidSerializer, value.courseID)
            }
            encodeSerializableElement(descriptor, 6, attachmentsSerializer, value.attachments)
        }
    }

    override fun deserialize(decoder: Decoder): Note {
        val (obj, json) = decoder.asJsonObject("Note")
        val id = obj.optionalUuid("id") ?: UUID.randomUUID()
        val body = obj.optionalString("body") ?: ""
        val isPinned = obj.optionalBoolean("isPinned") ?: false
        val createdAt = obj.decodeOrNull("createdAt", json, IsoInstantSerializer) ?: Instant.now()
        val modifiedAt = obj.decodeOrNull("modifiedAt", json, IsoInstantSerializer) ?: createdAt
        val courseID = obj.optionalUuid("courseID")
        val attachments = obj.decodeOrNull("attachments", json, attachmentsSerializer) ?: emptyList()
        return Note(
            id = id,
            body = body,
            isPinned = isPinned,
            createdAt = createdAt,
            modifiedAt = modifiedAt,
            courseID = courseID,
            attachments = attachments,
        )
    }
}

/**
 * Collection of [Note]s with pin-first/newest-first ordering, diacritic-insensitive search,
 * mutation helpers, and deterministic v1 JSON file persistence.
 */
@Serializable(with = NoteBookSerializer::class)
data class NoteBook(
    val notes: List<Note> = emptyList(),
) {
    val sorted: List<Note>
        get() = notes.sortedWith(
            compareByDescending<Note> { it.isPinned }
                .thenByDescending { it.modifiedAt }
                .thenByDescending { it.createdAt }
                .thenBy { it.id },
        )

    val pinned: List<Note>
        get() = sorted.filter { it.isPinned }

    fun search(query: String): List<Note> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return sorted
        val tokens = trimmed.split(WHITESPACE_REGEX)
            .map { foldForSearch(it) }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return sorted

        return sorted.filter { note ->
            val haystack = foldForSearch(
                buildString {
                    append(note.body)
                    for (attachment in note.attachments) {
                        append(' ')
                        append(attachment.name)
                    }
                },
            )
            tokens.all { haystack.contains(it) }
        }
    }

    fun note(id: UUID): Note? =
        notes.firstOrNull { it.id == id }

    fun upserted(note: Note): NoteBook {
        val idx = notes.indexOfFirst { it.id == note.id }
        val next = if (idx >= 0) {
            notes.toMutableList().apply { set(idx, note) }
        } else {
            notes + note
        }
        return copy(notes = next)
    }

    fun removed(id: UUID): NoteBook =
        copy(notes = notes.filterNot { it.id == id })

    fun fileData(): ByteArray {
        val element = CoreJson.json.encodeToJsonElement(NoteBook.serializer(), this)
        return CoreJson.encodeDeterministicPrettyBytes(element)
    }

    companion object {
        const val FILE_VERSION: Int = 1
        private val COMBINING_MARKS_REGEX = Regex("\\p{Mn}+")
        private val WHITESPACE_REGEX = Regex("\\s+")

        fun fromFileData(data: ByteArray): NoteBook =
            CoreJson.json.decodeFromString(NoteBook.serializer(), data.toString(Charsets.UTF_8))

        private fun foldForSearch(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD)
                .replace(COMBINING_MARKS_REGEX, "")
                .lowercase(Locale.ROOT)
    }
}

object NoteBookSerializer : KSerializer<NoteBook> {
    private val notesSerializer = ListSerializer(Note.serializer())

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("NoteBook") {
        element<Int>("version")
        element("notes", notesSerializer.descriptor)
    }

    override fun serialize(encoder: Encoder, value: NoteBook) {
        encoder.encodeStructure(descriptor) {
            encodeIntElement(descriptor, 0, NoteBook.FILE_VERSION)
            encodeSerializableElement(descriptor, 1, notesSerializer, value.notes)
        }
    }

    override fun deserialize(decoder: Decoder): NoteBook {
        val (obj, json) = decoder.asJsonObject("NoteBook")
        val notes = obj.decodeOrNull("notes", json, notesSerializer) ?: emptyList()
        return NoteBook(notes = notes)
    }
}
