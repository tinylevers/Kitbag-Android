package dev.kosuke.kitbag.gpa

import android.content.Context
import dev.kosuke.kitbag.core.CoreJson
import dev.kosuke.kitbag.core.GradeScale
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.support.AppFiles
import dev.kosuke.kitbag.support.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.IOException

/**
 * Persistence store for [GradeScale] definitions, default GPA scale choice, legacy ID migration,
 * preset adoption, and deletion protection guards.
 */
class GradeScaleStore(
    private val storage: KeyValueStore,
    private val file: File? = null,
    private val termsProvider: () -> List<Timetable> = { emptyList() },
) {
    data class Usage(
        val isChosen: Boolean,
        val terms: Int,
    )

    @Serializable
    private data class GradeScalesFile(
        val version: Int = FILE_VERSION,
        val scales: List<GradeScale> = emptyList(),
    )

    private val _chosenId = MutableStateFlow(loadChosenId())
    val chosenId: StateFlow<String> = _chosenId.asStateFlow()

    private val _scales = MutableStateFlow(loadScales())
    val scales: StateFlow<List<GradeScale>> = _scales.asStateFlow()

    private fun loadChosenId(): String {
        val raw = storage.getString(KEY_CHOSEN) ?: return GradeScale.usAB.id
        val canonical = GradeScale.canonicalID(raw)
        if (canonical != raw) {
            storage.putString(KEY_CHOSEN, canonical)
        }
        return canonical
    }

    private fun loadScales(): List<GradeScale> {
        if (file != null) {
            if (!file.exists()) return emptyList()
            val parsed = decodeScalesBytes(
                try {
                    file.readBytes()
                } catch (_: IOException) {
                    return emptyList()
                },
            )
            if (parsed != null) return parsed
            AppFiles.setAsideUnreadable(file)
            return emptyList()
        }
        val raw = storage.getString(KEY_SCALES_FALLBACK) ?: return emptyList()
        return decodeScalesBytes(raw.toByteArray(Charsets.UTF_8)) ?: emptyList()
    }

    fun setChosen(scaleId: String) {
        val canonical = GradeScale.canonicalID(scaleId)
        _chosenId.value = canonical
        storage.putString(KEY_CHOSEN, canonical)
    }

    fun reload() {
        _chosenId.value = loadChosenId()
        _scales.value = loadScales()
        adoptInUse()
    }

    fun scale(id: String?): GradeScale =
        GradeScale.scale(id ?: _chosenId.value, _scales.value)

    fun allSelectableScales(): List<GradeScale> {
        val existingIds = _scales.value.mapTo(HashSet()) { GradeScale.canonicalID(it.id) }
        val remainingPresets = GradeScale.presets.filter { it.id !in existingIds }
        return _scales.value + remainingPresets
    }

    fun adoptInUse() {
        val terms = termsProvider()
        val inUse = GradeScale.idsInUse(
            termScaleIDs = terms.map { it.gradeScaleID },
            chosen = _chosenId.value,
        )
        val toAdopt = GradeScale.presetsToAdopt(inUse = inUse, among = _scales.value)
        if (toAdopt.isEmpty()) return
        val next = _scales.value + toAdopt
        persistScales(next)
    }

    fun usage(scaleId: String): Usage {
        val canonical = GradeScale.canonicalID(scaleId)
        val isChosen = GradeScale.canonicalID(_chosenId.value) == canonical
        val termsCount = termsProvider().count { term ->
            val termScale = term.gradeScaleID ?: return@count false
            GradeScale.canonicalID(termScale) == canonical
        }
        return Usage(isChosen = isChosen, terms = termsCount)
    }

    fun isBuiltIn(scaleId: String): Boolean {
        val canonical = GradeScale.canonicalID(scaleId)
        return GradeScale.presets.any { it.id == canonical }
    }

    fun canDelete(scaleId: String): Boolean {
        val canonical = GradeScale.canonicalID(scaleId)
        if (isBuiltIn(canonical)) return false
        if (_scales.value.none { GradeScale.canonicalID(it.id) == canonical }) return false
        val currentUsage = usage(canonical)
        return !currentUsage.isChosen && currentUsage.terms == 0
    }

    fun upsert(scale: GradeScale) {
        val canonical = GradeScale.canonicalID(scale.id)
        val normalized = scale.copy(id = canonical)
        val current = _scales.value
        val existingIdx = current.indexOfFirst { GradeScale.canonicalID(it.id) == canonical }
        val next = if (existingIdx >= 0) {
            current.toMutableList().apply { set(existingIdx, normalized) }
        } else {
            current + normalized
        }
        persistScales(next)
    }

    fun remove(scaleId: String): Boolean {
        if (!canDelete(scaleId)) return false
        val canonical = GradeScale.canonicalID(scaleId)
        val next = _scales.value.filterNot { GradeScale.canonicalID(it.id) == canonical }
        persistScales(next)
        return true
    }

    private fun persistScales(next: List<GradeScale>) {
        _scales.value = next
        val payload = GradeScalesFile(version = FILE_VERSION, scales = next)
        val element = CoreJson.json.encodeToJsonElement(GradeScalesFile.serializer(), payload)
        val bytes = CoreJson.encodeDeterministicPrettyBytes(element)
        if (file != null) {
            try {
                AppFiles.writeAtomically(file, bytes)
            } catch (_: IOException) {
                // Keep in-memory state consistent if disk write fails.
            }
        } else {
            storage.putString(KEY_SCALES_FALLBACK, bytes.toString(Charsets.UTF_8))
        }
    }

    private fun decodeScalesBytes(bytes: ByteArray): List<GradeScale>? = try {
        val element = CoreJson.json.parseToJsonElement(bytes.toString(Charsets.UTF_8))
        when (element) {
            is JsonObject -> {
                if (element["scales"] !is JsonArray) {
                    null
                } else {
                    CoreJson.json.decodeFromJsonElement(GradeScalesFile.serializer(), element).scales
                }
            }
            is JsonArray -> {
                CoreJson.json.decodeFromJsonElement(ListSerializer(GradeScale.serializer()), element)
            }
            else -> null
        }
    } catch (_: Exception) {
        null
    }

    companion object {
        const val FILE_VERSION = 1
        const val KEY_CHOSEN = "kitbag.gradeScale"
        private const val KEY_SCALES_FALLBACK = "kitbag.gradeScales"

        fun forContext(
            context: Context,
            storage: KeyValueStore,
            termsProvider: () -> List<Timetable>,
        ): GradeScaleStore = GradeScaleStore(
            storage = storage,
            file = AppFiles.gradeScalesFile(context),
            termsProvider = termsProvider,
        )
    }
}
