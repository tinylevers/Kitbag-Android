package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.util.Locale

/**
 * LanguageChoice (system, en, ja) resolution against BCP-47 preferred locales.
 */
@Serializable(with = LanguageChoiceSerializer::class)
enum class LanguageChoice(val rawValue: String) {
    SYSTEM("system"),
    ENGLISH("en"),
    JAPANESE("ja"),
    ;

    fun resolved(preferred: List<String>): String {
        if (this != SYSTEM) return rawValue
        for (tag in preferred) {
            val primary = tag.trim().lowercase(Locale.ROOT).split('-', '_').firstOrNull()
            if (primary == "ja") return JAPANESE.rawValue
            if (primary == "en") return ENGLISH.rawValue
        }
        return ENGLISH.rawValue
    }

    companion object {
        fun fromRawValue(rawValue: String): LanguageChoice? =
            entries.firstOrNull { it.rawValue == rawValue }
    }
}

object LanguageChoiceSerializer : KSerializer<LanguageChoice> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LanguageChoice", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LanguageChoice) {
        encoder.encodeString(value.rawValue)
    }

    override fun deserialize(decoder: Decoder): LanguageChoice {
        val raw = decoder.decodeString()
        return LanguageChoice.fromRawValue(raw)
            ?: throw SerializationException("Unknown LanguageChoice: $raw")
    }
}
