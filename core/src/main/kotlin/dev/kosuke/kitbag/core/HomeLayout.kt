package dev.kosuke.kitbag.core

import kotlinx.serialization.Serializable

/**
 * HomeLayout ordered/visible item list merging with hide/show and multi-index list move semantics.
 */
@Serializable
data class HomeLayout(
    val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
) {
    fun ordered(known: List<String>): List<String> {
        val knownSet = known.toHashSet()
        val result = ArrayList<String>(known.size)
        val seen = HashSet<String>(known.size)
        for (id in order) {
            if (id in knownSet && seen.add(id)) {
                result.add(id)
            }
        }
        for (id in known) {
            if (seen.add(id)) {
                result.add(id)
            }
        }
        return result
    }

    fun visible(known: List<String>): List<String> =
        ordered(known).filterNot { it in hidden }

    fun isHidden(id: String): Boolean = id in hidden

    fun withHidden(id: String, hidden: Boolean, known: List<String>): HomeLayout {
        val nextHidden = if (hidden) this.hidden + id else this.hidden - id
        return HomeLayout(order = ordered(known), hidden = nextHidden)
    }

    fun moved(fromOffsets: Set<Int>, toOffset: Int, known: List<String>): HomeLayout {
        val current = ordered(known)
        val validIndices = fromOffsets.filter { it in current.indices }.sorted()
        if (validIndices.isEmpty()) {
            return copy(order = current)
        }
        val movingSet = validIndices.toHashSet()
        val moving = validIndices.map { current[it] }
        val remaining = current.filterIndexed { index, _ -> index !in movingSet }.toMutableList()
        val clampedTo = toOffset.coerceIn(0, current.size)
        val removedBefore = validIndices.count { it < clampedTo }
        val insertIndex = (clampedTo - removedBefore).coerceIn(0, remaining.size)
        remaining.addAll(insertIndex, moving)
        return copy(order = remaining)
    }
}
