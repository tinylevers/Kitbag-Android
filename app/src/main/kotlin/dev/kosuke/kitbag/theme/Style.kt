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
 * Layout and surface geometry parameters for a [StyleId], with the values of the iOS app.
 */
@Immutable
data class KitbagStyleSpec(
    val id: StyleId,
    val todayLayout: TodayLayout,
    val toolsLayout: ToolsLayout,
    val header: DateHeaderStyle,
    val usesMaterial: Boolean,
    /** What a card's corner radius and padding are multiplied by (each card names its own size). */
    val radiusScale: Float,
    val paddingScale: Float,
    /** How strong a card's shadow is: 0 for none, 1 for the usual one. */
    val shadowScale: Float,
    val strokeWidthDp: Float,
    val sectionSpacingDp: Float,
) {
    val cornerRadiusDp: Float get() = 20f * radiusScale
    val cardPaddingDp: Float get() = 16f * paddingScale

    companion object {
        private val specs: Map<StyleId, KitbagStyleSpec> = mapOf(
            StyleId.CLASSIC to KitbagStyleSpec(
                id = StyleId.CLASSIC,
                todayLayout = TodayLayout.STACK,
                toolsLayout = ToolsLayout.ICONS,
                header = DateHeaderStyle.LARGE,
                usesMaterial = false,
                radiusScale = 1f,
                paddingScale = 1f,
                shadowScale = 1f,
                strokeWidthDp = 0.75f,
                sectionSpacingDp = 18f,
            ),
            StyleId.GLASS to KitbagStyleSpec(
                id = StyleId.GLASS,
                todayLayout = TodayLayout.STACK,
                toolsLayout = ToolsLayout.ICONS,
                header = DateHeaderStyle.LARGE,
                usesMaterial = true,
                radiusScale = 1.45f,
                paddingScale = 1.1f,
                shadowScale = 1.25f,
                strokeWidthDp = 1f,
                sectionSpacingDp = 20f,
            ),
            StyleId.BENTO to KitbagStyleSpec(
                id = StyleId.BENTO,
                todayLayout = TodayLayout.BENTO,
                toolsLayout = ToolsLayout.TILES,
                header = DateHeaderStyle.LARGE,
                usesMaterial = false,
                radiusScale = 1.2f,
                paddingScale = 1f,
                shadowScale = 0.7f,
                strokeWidthDp = 0.75f,
                sectionSpacingDp = 12f,
            ),
            StyleId.EDITORIAL to KitbagStyleSpec(
                id = StyleId.EDITORIAL,
                todayLayout = TodayLayout.EDITORIAL,
                toolsLayout = ToolsLayout.LIST,
                header = DateHeaderStyle.EDITORIAL,
                usesMaterial = false,
                radiusScale = 0.25f,
                paddingScale = 1f,
                shadowScale = 0f,
                strokeWidthDp = 1f,
                sectionSpacingDp = 0f,
            ),
            StyleId.COMPACT to KitbagStyleSpec(
                id = StyleId.COMPACT,
                todayLayout = TodayLayout.COMPACT,
                toolsLayout = ToolsLayout.SMALL_ICONS,
                header = DateHeaderStyle.COMPACT,
                usesMaterial = false,
                radiusScale = 0.7f,
                paddingScale = 0.7f,
                shadowScale = 0.5f,
                strokeWidthDp = 0.5f,
                sectionSpacingDp = 10f,
            ),
        )

        fun of(id: StyleId): KitbagStyleSpec = specs.getValue(id)
    }
}
