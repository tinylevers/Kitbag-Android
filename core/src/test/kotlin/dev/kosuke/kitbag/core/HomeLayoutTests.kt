package dev.kosuke.kitbag.core

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HomeLayoutTests {
    private val known = listOf("a", "b", "c", "d")

    @Test
    fun keepsTheDefaultOrderWhenNothingWasChosen() {
        assertEquals(known, HomeLayout().ordered(known))
        assertEquals(known, HomeLayout().visible(known))
    }

    @Test
    fun followsTheChosenOrderAndAppendsNewItems() {
        val layout = HomeLayout(order = listOf("c", "a"))
        assertEquals(listOf("c", "a", "b", "d"), layout.ordered(known))
    }

    @Test
    fun dropsItemsThatNoLongerExistAndDuplicates() {
        val layout = HomeLayout(order = listOf("gone", "b", "b", "a"))
        assertEquals(listOf("b", "a", "c", "d"), layout.ordered(known))
    }

    @Test
    fun hidesItemsWithoutLosingTheirPlace() {
        var layout = HomeLayout(order = listOf("d", "c", "b", "a"))
        layout = layout.withHidden("c", hidden = true, known = known)
        assertEquals(listOf("d", "b", "a"), layout.visible(known))
        assertEquals(listOf("d", "c", "b", "a"), layout.ordered(known))
        assertTrue(layout.isHidden("c"))
        layout = layout.withHidden("c", hidden = false, known = known)
        assertEquals(listOf("d", "c", "b", "a"), layout.visible(known))
    }

    @Test
    fun movesLikeAList() {
        var layout = HomeLayout()
        layout = layout.moved(fromOffsets = setOf(0), toOffset = 3, known = known)
        assertEquals(listOf("b", "c", "a", "d"), layout.ordered(known))
        layout = layout.moved(fromOffsets = setOf(3), toOffset = 0, known = known)
        assertEquals(listOf("d", "b", "c", "a"), layout.ordered(known))
        layout = layout.moved(fromOffsets = setOf(1), toOffset = 4, known = known)
        assertEquals(listOf("d", "c", "a", "b"), layout.ordered(known))
    }

    @Test
    fun movesSeveralItemsAtOnce() {
        var layout = HomeLayout()
        layout = layout.moved(fromOffsets = setOf(0, 1), toOffset = 4, known = known)
        assertEquals(listOf("c", "d", "a", "b"), layout.ordered(known))
    }

    @Test
    fun roundTripsThroughJSON() {
        val layout = HomeLayout(order = listOf("b", "a")).withHidden("a", hidden = true, known = known)
        val encoded = Json.encodeToString(HomeLayout.serializer(), layout)
        assertEquals(layout, Json.decodeFromString(HomeLayout.serializer(), encoded))
    }
}
