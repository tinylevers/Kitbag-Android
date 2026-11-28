package dev.kosuke.kitbag.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import dev.kosuke.kitbag.R

/**
 * 5 visual surface and layout styles matching iOS v0.8.5.
 */
enum class StyleId(
    val rawValue: String,
    @param:StringRes val labelRes: Int,
    @param:StringRes val summaryRes: Int,
) {
    CLASSIC("classic", R.string.style_classic, R.string.style_classic_summary),
    GLASS("glass", R.string.style_glass, R.string.style_glass_summary),
    BENTO("bento", R.string.style_bento, R.string.style_bento_summary),
    EDITORIAL("editorial", R.string.style_editorial, R.string.style_editorial_summary),
    COMPACT("compact", R.string.style_compact, R.string.style_compact_summary),
    ;

    companion object {
        fun fromRawValue(rawValue: String): StyleId? =
            entries.firstOrNull { it.rawValue.equals(rawValue, ignoreCase = true) }
    }
}

enum class TodayLayout {
    STACK,
    BENTO,
    EDITORIAL,
    COMPACT,
}

enum class ToolsLayout {
    ICONS,
    SMALL_ICONS,
    TILES,
    LIST,
}

enum class DateHeaderStyle {
    LARGE,
    EDITORIAL,
    COMPACT,
}

/**
 * Layout and surface geometry parameters for a [StyleId].
 */
@Immutable
data class KitbagStyleSpec(
    val id: StyleId,
    val todayLayout: TodayLayout,
    val toolsLayout: ToolsLayout,
    val header: DateHeaderStyle,
    val usesMaterial: Boolean,
    val shadowScale: Float,
    val cornerRadiusDp: Float,
    val cardPaddingDp: Float,
    val sectionSpacingDp: Float,
    val itemSpacingDp: Float,
) {
    companion object {
        private val specs: Map<StyleId, KitbagStyleSpec> = mapOf(
            StyleId.CLASSIC to KitbagStyleSpec(
                id = StyleId.CLASSIC,
                todayLayout = TodayLayout.STACK,
                toolsLayout = ToolsLayout.ICONS,
                header = DateHeaderStyle.LARGE,
                usesMaterial = false,
                shadowScale = 1f,
                cornerRadiusDp = 16f,
                cardPaddingDp = 16f,
                sectionSpacingDp = 16f,
                itemSpacingDp = 10f,
            ),
            StyleId.GLASS to KitbagStyleSpec(
                id = StyleId.GLASS,
                todayLayout = TodayLayout.STACK,
                toolsLayout = ToolsLayout.ICONS,
                header = DateHeaderStyle.LARGE,
                usesMaterial = true,
                shadowScale = 0.7f,
                cornerRadiusDp = 22f,
                cardPaddingDp = 16f,
                sectionSpacingDp = 16f,
                itemSpacingDp = 10f,
            ),
            StyleId.BENTO to KitbagStyleSpec(
                id = StyleId.BENTO,
                todayLayout = TodayLayout.BENTO,
                toolsLayout = ToolsLayout.TILES,
                header = DateHeaderStyle.LARGE,
                usesMaterial = false,
                shadowScale = 0.5f,
                cornerRadiusDp = 20f,
                cardPaddingDp = 14f,
                sectionSpacingDp = 12f,
                itemSpacingDp = 8f,
            ),
            StyleId.EDITORIAL to KitbagStyleSpec(
                id = StyleId.EDITORIAL,
                todayLayout = TodayLayout.EDITORIAL,
                toolsLayout = ToolsLayout.LIST,
                header = DateHeaderStyle.EDITORIAL,
                usesMaterial = false,
                shadowScale = 0f,
                cornerRadiusDp = 2f,
                cardPaddingDp = 12f,
                sectionSpacingDp = 18f,
                itemSpacingDp = 10f,
            ),
            StyleId.COMPACT to KitbagStyleSpec(
                id = StyleId.COMPACT,
                todayLayout = TodayLayout.COMPACT,
                toolsLayout = ToolsLayout.SMALL_ICONS,
                header = DateHeaderStyle.COMPACT,
                usesMaterial = false,
                shadowScale = 0.25f,
                cornerRadiusDp = 12f,
                cardPaddingDp = 11f,
                sectionSpacingDp = 10f,
                itemSpacingDp = 6f,
            ),
        )

        fun of(id: StyleId): KitbagStyleSpec = specs.getValue(id)
    }
}
