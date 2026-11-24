package dev.kosuke.kitbag.core

/**
 * Three-step responsive LayoutWidth breakpoints (narrow < 640, medium 640..<1000, wide >= 1000).
 */
enum class LayoutWidth {
    NARROW,
    MEDIUM,
    WIDE,
    ;

    val hasTwoPanes: Boolean
        get() = this != NARROW

    companion object {
        fun fromWidth(width: Double): LayoutWidth = when {
            width < 640.0 -> NARROW
            width < 1000.0 -> MEDIUM
            else -> WIDE
        }
    }
}
