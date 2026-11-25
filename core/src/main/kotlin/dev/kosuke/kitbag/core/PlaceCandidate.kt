package dev.kosuke.kitbag.core

import kotlin.math.abs

/**
 * Raw geocoding candidate normalized and deduplicated into [Place] entries.
 */
data class PlaceCandidate(
    val name: String? = null,
    val locality: String? = null,
    val administrativeArea: String? = null,
    val country: String? = null,
    val latitude: Double,
    val longitude: Double,
)

internal object PlaceNormalization {
    private const val COORDINATE_DEDUP_DEGREES = 0.01

    fun make(candidate: PlaceCandidate): Place? {
        if (!candidate.latitude.isFinite() || !candidate.longitude.isFinite()) return null
        if (candidate.latitude !in -90.0..90.0 || candidate.longitude !in -180.0..180.0) return null

        val name = candidate.name?.trim()?.takeIf { it.isNotEmpty() }
            ?: candidate.locality?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null

        val seen = HashSet<String>()
        seen.add(name.lowercase())

        val detailParts = ArrayList<String>(3)
        for (rawPart in listOf(candidate.locality, candidate.administrativeArea, candidate.country)) {
            val part = rawPart?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            if (seen.add(part.lowercase())) {
                detailParts.add(part)
            }
        }

        return Place(
            name = name,
            detail = detailParts.joinToString(", "),
            latitude = candidate.latitude,
            longitude = candidate.longitude,
        )
    }

    fun results(candidates: List<PlaceCandidate>, limit: Int = 8): List<Place> {
        if (limit <= 0) return emptyList()
        val accepted = ArrayList<Place>()
        for (candidate in candidates) {
            val place = make(candidate) ?: continue
            val isDuplicate = accepted.any { existing ->
                existing.name.equals(place.name, ignoreCase = true) && (
                    existing.detail.equals(place.detail, ignoreCase = true) ||
                        (
                            abs(existing.latitude - place.latitude) < COORDINATE_DEDUP_DEGREES &&
                                abs(existing.longitude - place.longitude) < COORDINATE_DEDUP_DEGREES
                            )
                    )
            }
            if (!isDuplicate) {
                accepted.add(place)
                if (accepted.size >= limit) break
            }
        }
        return accepted
    }
}
