package dev.kosuke.kitbag.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.encodeStructure

/**
 * Controls how a course contributes to GPA calculations.
 */
@Serializable(with = GPAModeSerializer::class)
enum class GPAMode(val rawValue: String) {
    COUNTED("counted"),
    EXCLUDED("excluded"),
    PASS_FAIL("passFail"),
    ;

    companion object {
        fun fromRawValue(rawValue: String): GPAMode? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

object GPAModeSerializer : KSerializer<GPAMode> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("GPAMode", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: GPAMode) {
        encoder.encodeString(value.rawValue)
    }

    override fun deserialize(decoder: Decoder): GPAMode {
        val raw = decoder.decodeString()
        return GPAMode.fromRawValue(raw)
            ?: throw SerializationException("Unknown GPAMode: $raw")
    }
}

/**
 * Grading scale with preset scales, legacy ID migration, custom scale lookup, and preset adoption.
 */
@Serializable(with = GradeScaleSerializer::class)
data class GradeScale(
    val id: String,
    val name: String? = null,
    val grades: List<Grade>,
) {
    @Serializable(with = GradeSerializer::class)
    data class Grade(
        val label: String,
        val points: Double? = null,
        val earnsCredit: Boolean = (points ?: 0.0) > 0.0,
    )

    private fun match(grade: String): Grade? {
        val normalized = grade.trim()
        return grades.firstOrNull { it.label.trim().equals(normalized, ignoreCase = true) }
    }

    fun points(grade: String): Double? =
        match(grade)?.points

    fun earnsCredit(grade: String): Boolean =
        match(grade)?.earnsCredit ?: false

    fun contains(grade: String): Boolean =
        match(grade) != null

    companion object {
        val usAB: GradeScale = GradeScale(
            id = "us-ab",
            name = "A, AB, B, BC, C, D, F",
            grades = listOf(
                Grade("A", 4.0),
                Grade("AB", 3.5),
                Grade("B", 3.0),
                Grade("BC", 2.5),
                Grade("C", 2.0),
                Grade("D", 1.0),
                Grade("F", 0.0),
                Grade("S", null, earnsCredit = true),
                Grade("CR", null, earnsCredit = true),
                Grade("P", null, earnsCredit = true),
                Grade("U", null, earnsCredit = false),
                Grade("N", null, earnsCredit = false),
                Grade("I", null, earnsCredit = false),
            ),
        )

        val usPlusMinus: GradeScale = GradeScale(
            id = "us-plus-minus",
            name = "A+, A, A-, B+ \u2026 D, F",
            grades = listOf(
                Grade("A+", 4.0),
                Grade("A", 4.0),
                Grade("A-", 3.7),
                Grade("B+", 3.3),
                Grade("B", 3.0),
                Grade("B-", 2.7),
                Grade("C+", 2.3),
                Grade("C", 2.0),
                Grade("C-", 1.7),
                Grade("D+", 1.3),
                Grade("D", 1.0),
                Grade("D-", 0.7),
                Grade("F", 0.0),
                Grade("P", null, earnsCredit = true),
                Grade("NP", null, earnsCredit = false),
                Grade("I", null, earnsCredit = false),
                Grade("W", null, earnsCredit = false),
            ),
        )

        val japan: GradeScale = GradeScale(
            id = "japan",
            name = "S, A, B, C, D",
            grades = listOf(
                Grade("S", 4.0),
                Grade("A", 3.0),
                Grade("B", 2.0),
                Grade("C", 1.0),
                Grade("D", 0.0),
                Grade("P", null, earnsCredit = true),
                Grade("I", null, earnsCredit = false),
            ),
        )

        val japanAA: GradeScale = GradeScale(
            id = "japan-aa",
            name = "AA, A, B, C, D",
            grades = listOf(
                Grade("AA", 4.0),
                Grade("A", 3.0),
                Grade("B", 2.0),
                Grade("C", 1.0),
                Grade("D", 0.0),
                Grade("P", null, earnsCredit = true),
                Grade("F", null, earnsCredit = false),
                Grade("I", null, earnsCredit = false),
            ),
        )

        val presets: List<GradeScale> = listOf(usAB, usPlusMinus, japan, japanAA)

        val legacyIDs: Map<String, String> = mapOf(
            "uw-madison" to "us-ab",
            "tohoku" to "japan-aa",
        )

        fun canonicalID(id: String): String =
            legacyIDs[id] ?: id

        fun scale(id: String, custom: List<GradeScale> = emptyList()): GradeScale {
            val canonical = canonicalID(id)
            return custom.firstOrNull { canonicalID(it.id) == canonical }
                ?: presets.firstOrNull { it.id == canonical }
                ?: usAB
        }

        fun idsInUse(termScaleIDs: List<String?>, chosen: String?): Set<String> {
            val result = LinkedHashSet<String>()
            val fallback = chosen?.let(::canonicalID) ?: usAB.id
            if (chosen != null) {
                result.add(canonicalID(chosen))
            }
            for (termScaleID in termScaleIDs) {
                result.add(if (termScaleID != null) canonicalID(termScaleID) else fallback)
            }
            return result
        }

        fun presetsToAdopt(inUse: Set<String>, among: List<GradeScale>): List<GradeScale> {
            val canonicalInUse = inUse.mapTo(HashSet()) { canonicalID(it) }
            val existingIDs = among.mapTo(HashSet()) { canonicalID(it.id) }
            return presets.filter { it.id in canonicalInUse && it.id !in existingIDs }
        }
    }
}

object GradeSerializer : KSerializer<GradeScale.Grade> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("Grade") {
        element<String>("label")
        element<Double>("points", isOptional = true)
        element<Boolean>("earnsCredit")
    }

    override fun serialize(encoder: Encoder, value: GradeScale.Grade) {
        encoder.encodeStructure(descriptor) {
            encodeStringElement(descriptor, 0, value.label)
            if (value.points != null) {
                encodeDoubleElement(descriptor, 1, value.points)
            }
            encodeBooleanElement(descriptor, 2, value.earnsCredit)
        }
    }

    override fun deserialize(decoder: Decoder): GradeScale.Grade {
        val (obj, _) = decoder.asJsonObject("Grade")
        val label = obj.requireString("label")
        val points = obj.optionalDouble("points")
        val earnsCredit = obj.optionalBoolean("earnsCredit") ?: ((points ?: 0.0) > 0.0)
        return GradeScale.Grade(label = label, points = points, earnsCredit = earnsCredit)
    }
}

object GradeScaleSerializer : KSerializer<GradeScale> {
    private val gradesSerializer = ListSerializer(GradeScale.Grade.serializer())

    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("GradeScale") {
        element<String>("id")
        element<String>("name", isOptional = true)
        element("grades", gradesSerializer.descriptor)
    }

    override fun serialize(encoder: Encoder, value: GradeScale) {
        encoder.encodeStructure(descriptor) {
            encodeStringElement(descriptor, 0, value.id)
            if (value.name != null) {
                encodeStringElement(descriptor, 1, value.name)
            }
            encodeSerializableElement(descriptor, 2, gradesSerializer, value.grades)
        }
    }

    override fun deserialize(decoder: Decoder): GradeScale {
        val (obj, json) = decoder.asJsonObject("GradeScale")
        val id = obj.requireString("id")
        val name = obj.optionalString("name")
        val grades = obj.decodeOrNull("grades", json, gradesSerializer) ?: emptyList()
        return GradeScale(id = id, name = name, grades = grades)
    }
}

/**
 * GPA and earned-credit calculations across terms, custom scales, and target simulations.
 */
object GPA {
    private const val TOLERANCE = 1e-9

    data class Entry(
        val credits: Double,
        val grade: String?,
        val mode: GPAMode = GPAMode.COUNTED,
    )

    data class TermInput(
        val entries: List<Entry>,
        val scale: GradeScale,
        val included: Boolean = true,
    )

    data class Result(
        val credits: Double,
        val points: Double,
    ) {
        val gpa: Double
            get() = if (credits > 0.0) points / credits else 0.0

        operator fun plus(other: Result): Result =
            Result(credits = credits + other.credits, points = points + other.points)
    }

    fun result(entries: List<Entry>, scale: GradeScale): Result? {
        var totalCredits = 0.0
        var totalPoints = 0.0
        for (entry in entries) {
            if (entry.mode != GPAMode.COUNTED) continue
            if (entry.credits <= 0.0) continue
            val grade = entry.grade ?: continue
            val points = scale.points(grade) ?: continue
            totalCredits += entry.credits
            totalPoints += entry.credits * points
        }
        return if (totalCredits > 0.0) Result(credits = totalCredits, points = totalPoints) else null
    }

    fun cumulative(terms: List<TermInput>): Result? {
        var combined: Result? = null
        for (term in terms) {
            if (!term.included) continue
            val termResult = result(term.entries, term.scale) ?: continue
            combined = if (combined == null) termResult else combined + termResult
        }
        return combined
    }

    fun earnedCredits(entries: List<Entry>, scale: GradeScale): Double {
        var total = 0.0
        for (entry in entries) {
            if (entry.credits <= 0.0) continue
            val grade = entry.grade ?: continue
            if (scale.earnsCredit(grade)) {
                total += entry.credits
            }
        }
        return total
    }

    fun requiredAverage(current: Result?, plannedCredits: Double, target: Double): Double? {
        if (plannedCredits <= 0.0) return null
        val currentCredits = current?.credits ?: 0.0
        val currentPoints = current?.points ?: 0.0
        val neededPoints = target * (currentCredits + plannedCredits) - currentPoints
        return neededPoints / plannedCredits
    }

    fun lowestGrade(reaching: Double, scale: GradeScale): String? =
        scale.grades
            .asReversed()
            .filter { it.points != null && it.points + TOLERANCE >= reaching }
            .minByOrNull { it.points!! }
            ?.label
}
