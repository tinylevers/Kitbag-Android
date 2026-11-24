package dev.kosuke.kitbag.core

/**
 * Shortest-column masonry ColumnPlacement algorithm preserving left-to-right tie breaking.
 */
object ColumnPlacement {
    data class Spot(
        val column: Int,
        val y: Double,
    )

    data class Result(
        val spots: List<Spot>,
        val height: Double,
    )

    fun place(heights: List<Double>, columns: Int, spacing: Double): Result {
        if (heights.isEmpty()) {
            return Result(spots = emptyList(), height = 0.0)
        }
        val columnCount = columns.coerceAtLeast(1)
        val columnHeights = DoubleArray(columnCount)
        val columnCounts = IntArray(columnCount)
        val spots = ArrayList<Spot>(heights.size)

        for (itemHeight in heights) {
            var targetColumn = 0
            for (c in 1 until columnCount) {
                if (columnHeights[c] < columnHeights[targetColumn]) {
                    targetColumn = c
                }
            }
            val y = if (columnCounts[targetColumn] == 0) {
                0.0
            } else {
                columnHeights[targetColumn] + spacing
            }
            spots.add(Spot(column = targetColumn, y = y))
            columnHeights[targetColumn] = y + itemHeight
            columnCounts[targetColumn]++
        }

        val maxHeight = columnHeights.maxOrNull() ?: 0.0
        return Result(spots = spots, height = maxHeight)
    }
}
