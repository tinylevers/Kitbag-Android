package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ColumnPlacementTests {
    @Test
    fun oneColumnStacksThePartsInOrder() {
        val result = ColumnPlacement.place(heights = listOf(100.0, 50.0, 70.0), columns = 1, spacing = 10.0)
        assertEquals(listOf(0, 0, 0), result.spots.map { it.column })
        assertEquals(listOf(0.0, 110.0, 170.0), result.spots.map { it.y })
        assertEquals(240.0, result.height)
    }

    @Test
    fun theNextPartGoesIntoTheShorterColumn() {
        val result = ColumnPlacement.place(heights = listOf(100.0, 50.0, 50.0, 30.0), columns = 2, spacing = 10.0)
        assertEquals(listOf(0, 1, 1, 0), result.spots.map { it.column })
        assertEquals(60.0, result.spots[2].y)
        assertEquals(110.0, result.spots[3].y)
        assertEquals(140.0, result.height)
    }

    @Test
    fun levelColumnsFillFromTheLeft() {
        val result = ColumnPlacement.place(heights = listOf(40.0, 40.0, 40.0), columns = 3, spacing = 8.0)
        assertEquals(listOf(0, 1, 2), result.spots.map { it.column })
        assertEquals(listOf(0.0, 0.0, 0.0), result.spots.map { it.y })
        assertEquals(40.0, result.height)
    }

    @Test
    fun fewerPartsThanColumnsLeavesColumnsEmpty() {
        val result = ColumnPlacement.place(heights = listOf(60.0), columns = 3, spacing = 12.0)
        assertEquals(listOf(ColumnPlacement.Spot(column = 0, y = 0.0)), result.spots)
        assertEquals(60.0, result.height)
    }

    @Test
    fun noPartsHaveNoHeight() {
        assertEquals(
            ColumnPlacement.Result(spots = emptyList(), height = 0.0),
            ColumnPlacement.place(heights = emptyList(), columns = 2, spacing = 12.0),
        )
    }

    @Test
    fun aNonsenseColumnCountIsOneColumn() {
        assertEquals(
            listOf(0, 0),
            ColumnPlacement.place(heights = listOf(10.0, 10.0), columns = 0, spacing = 0.0).spots.map { it.column },
        )
    }
}
