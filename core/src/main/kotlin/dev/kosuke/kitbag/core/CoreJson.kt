package dev.kosuke.kitbag.core

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

/**
 * Serializer for [Instant] encoding as ISO-8601 UTC strings (e.g. "2026-10-18T00:00:00Z"). Fractions of a second are
 * dropped on writing, because the iOS app's decoder does not read them; they are still accepted on reading.
 */
object IsoInstantSerializer : KSerializer<Instant> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("Instant", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Instant) {
        encoder.encodeString(DateTimeFormatter.ISO_INSTANT.format(value.truncatedTo(ChronoUnit.SECONDS)))
    }

    override fun deserialize(decoder: Decoder): Instant {
        val raw = decoder.decodeString()
        return try {
            Instant.parse(raw)
        } catch (e: DateTimeParseException) {
            throw SerializationException("Invalid ISO-8601 instant: $raw", e)
        }
    }
}

/**
 * Serializer for [UUID] encoding as uppercase canonical strings and decoding case-insensitively.
 */
object UuidSerializer : KSerializer<UUID> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("UUID", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: UUID) {
        encoder.encodeString(value.toString().uppercase(Locale.ROOT))
    }

    override fun deserialize(decoder: Decoder): UUID {
        val raw = decoder.decodeString()
        return try {
            UUID.fromString(raw)
        } catch (e: IllegalArgumentException) {
            throw SerializationException("Invalid UUID: $raw", e)
        }
    }
}

/**
 * Deterministic pretty-printed sorted-key JSON utilities and shared decoding helpers for iOS Kitbag v0.8.5 wire compatibility.
 */
object CoreJson {
    val json: Json = Json {
        ignoreUnknownKeys = true
    }

    @OptIn(ExperimentalSerializationApi::class)
    private val prettyJson: Json = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    /**
     * Recursively sorts all [JsonObject] entries alphabetically by key and encodes as 2-space
     * indented UTF-8 JSON bytes for deterministic file output.
     */
    fun encodeDeterministicPrettyBytes(element: JsonElement): ByteArray {
        val sorted = sortElement(element)
        return prettyJson.encodeToString(JsonElement.serializer(), sorted).toByteArray(Charsets.UTF_8)
    }

    /**
     * Recursively sorts all [JsonObject] entries alphabetically by key and encodes as compact
     * UTF-8 JSON bytes (for wire-compatible archive manifests).
     */
    fun encodeDeterministicCompactBytes(element: JsonElement): ByteArray {
        val sorted = sortElement(element)
        return json.encodeToString(JsonElement.serializer(), sorted).toByteArray(Charsets.UTF_8)
    }

    private fun sortElement(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(
            element.entries
                .sortedBy { it.key }
                .associate { (key, value) -> key to sortElement(value) },
        )
        is JsonArray -> JsonArray(element.map { sortElement(it) })
        is JsonPrimitive -> element
    }
}

internal fun Decoder.asJsonObject(typeName: String): Pair<JsonObject, Json> {
    val jsonDecoder = this as? JsonDecoder
        ?: throw SerializationException("$typeName only supports JSON decoding")
    val element = jsonDecoder.decodeJsonElement()
    val obj = element as? JsonObject
        ?: throw SerializationException("Expected JSON object for $typeName, got $element")
    return obj to jsonDecoder.json
}

internal fun JsonObject.optionalString(key: String): String? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    val primitive = element as? JsonPrimitive
        ?: throw SerializationException("Expected string for '$key'")
    if (!primitive.isString) {
        throw SerializationException("Expected string for '$key'")
    }
    return primitive.content
}

internal fun JsonObject.requireString(key: String): String =
    optionalString(key) ?: throw SerializationException("Missing required string field '$key'")

internal fun JsonObject.optionalBoolean(key: String): Boolean? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    val primitive = element as? JsonPrimitive
        ?: throw SerializationException("Expected boolean for '$key'")
    if (primitive.isString) {
        throw SerializationException("Expected boolean for '$key'")
    }
    return primitive.booleanOrNull
        ?: throw SerializationException("Invalid boolean for '$key': ${primitive.content}")
}

internal fun JsonObject.optionalInt(key: String): Int? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    val primitive = element as? JsonPrimitive
        ?: throw SerializationException("Expected integer for '$key'")
    if (primitive.isString) {
        throw SerializationException("Expected integer for '$key'")
    }
    return primitive.intOrNull
        ?: throw SerializationException("Invalid integer for '$key': ${primitive.content}")
}

internal fun JsonObject.optionalDouble(key: String): Double? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    val primitive = element as? JsonPrimitive
        ?: throw SerializationException("Expected number for '$key'")
    if (primitive.isString) {
        throw SerializationException("Expected number for '$key'")
    }
    return primitive.doubleOrNull
        ?: throw SerializationException("Invalid number for '$key': ${primitive.content}")
}

internal fun JsonObject.optionalUuid(key: String): UUID? {
    val raw = optionalString(key) ?: return null
    return try {
        UUID.fromString(raw)
    } catch (e: IllegalArgumentException) {
        throw SerializationException("Invalid UUID for '$key': $raw", e)
    }
}

internal fun <T> JsonObject.decodeOrNull(
    key: String,
    json: Json,
    deserializer: DeserializationStrategy<T>,
): T? {
    val element = this[key] ?: return null
    if (element is JsonNull) return null
    return json.decodeFromJsonElement(deserializer, element)
}
