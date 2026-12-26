package dev.kosuke.kitbag.theme

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

val LocalKitbagTheme = staticCompositionLocalOf { KitbagThemeSpec.of(ThemeId.IVORY) }
val LocalKitbagStyle = staticCompositionLocalOf { KitbagStyleSpec.of(StyleId.CLASSIC) }
val LocalKitbagColors = staticCompositionLocalOf { KitbagThemeSpec.of(ThemeId.IVORY).light }
val LocalKitbagTitleFont = staticCompositionLocalOf<FontFamily> { FontFamily.Serif }

@Composable
fun KitbagTheme(
    themeStore: ThemeStore,
    content: @Composable () -> Unit,
) {
    val themeId by themeStore.themeId.collectAsState()
    val styleId by themeStore.styleId.collectAsState()
    val appearance by themeStore.appearance.collectAsState()
    KitbagTheme(
        themeId = themeId,
        styleId = styleId,
        appearance = appearance,
        content = content,
    )
}

@Composable
fun KitbagTheme(
    themeId: ThemeId = ThemeId.IVORY,
    styleId: StyleId = StyleId.CLASSIC,
    appearance: AppearanceMode = AppearanceMode.SYSTEM,
    darkTheme: Boolean? = null,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val themeSpec = remember(themeId) { KitbagThemeSpec.of(themeId) }
    val styleSpec = remember(styleId) { KitbagStyleSpec.of(styleId) }

    val resolvedDark = darkTheme ?: when {
        themeSpec.forcedDark != null -> themeSpec.forcedDark
        appearance == AppearanceMode.LIGHT -> false
        appearance == AppearanceMode.DARK -> true
        else -> systemDark
    }

    val context = LocalContext.current
    val baseColors = if (resolvedDark) themeSpec.dark else themeSpec.light
    val colors = remember(themeId, resolvedDark, context) {
        if (themeId == ThemeId.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val dynamic = if (resolvedDark) {
                dynamicDarkColorScheme(context)
            } else {
                dynamicLightColorScheme(context)
            }
            baseColors.copy(
                background = dynamic.background,
                backgroundSecondary = dynamic.surfaceContainerLow,
                surface = dynamic.surfaceContainerLowest,
                surfaceElevated = dynamic.surfaceContainerHigh,
                surfaceGlass = dynamic.surface.copy(alpha = if (resolvedDark) 0.72f else 0.80f),
                ink = dynamic.onBackground,
                inkSecondary = dynamic.onSurfaceVariant,
                inkMuted = dynamic.onSurfaceVariant.copy(alpha = 0.82f),
                accent = dynamic.primary,
                onAccent = dynamic.onPrimary,
                accentSoft = dynamic.primary.copy(alpha = if (resolvedDark) 0.20f else 0.12f),
                rule = dynamic.outlineVariant,
                ruleStrong = dynamic.outline,
                danger = dynamic.error,
            )
        } else {
            baseColors
        }
    }

    val titleFont = if (themeSpec.usesSerif || styleSpec.todayLayout == TodayLayout.EDITORIAL) {
        FontFamily.Serif
    } else {
        FontFamily.SansSerif
    }
    val headingFont = if (themeSpec.usesSerif) FontFamily.Serif else FontFamily.SansSerif

    val materialScheme = remember(colors) {
        if (colors.isDark) {
            darkColorScheme(
                primary = colors.accent,
                onPrimary = colors.onAccent,
                primaryContainer = colors.accentSoft,
                onPrimaryContainer = colors.ink,
                secondary = colors.accent,
                onSecondary = colors.onAccent,
                background = colors.background,
                onBackground = colors.ink,
                surface = colors.surface,
                onSurface = colors.ink,
                surfaceVariant = colors.surfaceElevated,
                onSurfaceVariant = colors.inkSecondary,
                outline = colors.ruleStrong,
                outlineVariant = colors.rule,
                error = colors.danger,
                // Dialogs, menus, sheets and chips take these; left alone they are Material's lavender.
                surfaceTint = colors.accent,
                secondaryContainer = colors.accentSoft,
                onSecondaryContainer = colors.ink,
                tertiary = colors.accent,
                onTertiary = colors.onAccent,
                tertiaryContainer = colors.accentSoft,
                onTertiaryContainer = colors.ink,
                surfaceDim = colors.backgroundSecondary,
                surfaceBright = colors.surface,
                surfaceContainerLowest = colors.surface,
                surfaceContainerLow = colors.surface,
                surfaceContainer = colors.surface,
                surfaceContainerHigh = colors.backgroundSecondary,
                surfaceContainerHighest = colors.surfaceElevated,
            )
        } else {
            lightColorScheme(
                primary = colors.accent,
                onPrimary = colors.onAccent,
                primaryContainer = colors.accentSoft,
                onPrimaryContainer = colors.ink,
                secondary = colors.accent,
                onSecondary = colors.onAccent,
                background = colors.background,
                onBackground = colors.ink,
                surface = colors.surface,
                onSurface = colors.ink,
                surfaceVariant = colors.surfaceElevated,
                onSurfaceVariant = colors.inkSecondary,
                outline = colors.ruleStrong,
                outlineVariant = colors.rule,
                error = colors.danger,
                // Dialogs, menus, sheets and chips take these; left alone they are Material's lavender.
                surfaceTint = colors.accent,
                secondaryContainer = colors.accentSoft,
                onSecondaryContainer = colors.ink,
                tertiary = colors.accent,
                onTertiary = colors.onAccent,
                tertiaryContainer = colors.accentSoft,
                onTertiaryContainer = colors.ink,
                surfaceDim = colors.backgroundSecondary,
                surfaceBright = colors.surface,
                surfaceContainerLowest = colors.surface,
                surfaceContainerLow = colors.surface,
                surfaceContainer = colors.surface,
                surfaceContainerHigh = colors.backgroundSecondary,
                surfaceContainerHighest = colors.surfaceElevated,
            )
        }
    }

    val typography = remember(headingFont) {
        buildKitbagTypography(headingFont)
    }

    CompositionLocalProvider(
        LocalKitbagTheme provides themeSpec,
        LocalKitbagStyle provides styleSpec,
        LocalKitbagColors provides colors,
        LocalKitbagTitleFont provides titleFont,
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = typography,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides colors.ink,
                content = content,
            )
        }
    }
}

private fun buildKitbagTypography(headingFont: FontFamily): Typography {
    val bodyFont = FontFamily.SansSerif
    return Typography(
        displaySmall = TextStyle(
            fontFamily = headingFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 32.sp,
            lineHeight = 38.sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = headingFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
        ),
        headlineSmall = TextStyle(
            fontFamily = headingFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
        ),
        titleLarge = TextStyle(
            fontFamily = headingFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            lineHeight = 24.sp,
        ),
        titleMedium = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
        ),
        titleSmall = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 22.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        bodySmall = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        ),
        labelLarge = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 18.sp,
        ),
        labelMedium = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = bodyFont,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
        ),
    )
}

@Composable
fun ThemedBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalKitbagColors.current
    val style = LocalKitbagStyle.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(colors.background, colors.backgroundSecondary),
                ),
            ),
    ) {
        if (style.usesMaterial) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.14f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.12f),
                        radius = size.minDimension * 0.7f,
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.12f),
                    radius = size.minDimension * 0.7f,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colors.accent.copy(alpha = if (colors.isDark) 0.14f else 0.09f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.15f, size.height * 0.65f),
                        radius = size.minDimension * 0.65f,
                    ),
                    center = Offset(size.width * 0.15f, size.height * 0.65f),
                    radius = size.minDimension * 0.65f,
                )
            }
        }
        content()
    }
}

/**
 * A surface for a group of content, with a hairline edge and a soft shadow. How round, padded and shadowed it is, and
 * whether it lets the background through, come from the style; [radius] and [contentPadding] are the card's own size.
 */
@Composable
fun ThemedCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues? = null,
    containerColor: Color? = null,
    radius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalKitbagColors.current
    val style = LocalKitbagStyle.current

    val shape = RoundedCornerShape(radius * style.radiusScale)
    // A see-through card casts no shadow: the shadow would show through it as a second rectangle inside.
    val resolvedColor = containerColor ?: if (style.usesMaterial) colors.surfaceGlass.copy(alpha = 0.55f) else colors.surface
    val border = if (style.usesMaterial) {
        BorderStroke(
            style.strokeWidthDp.dp,
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.45f), colors.rule, Color.White.copy(alpha = 0.08f))),
        )
    } else {
        BorderStroke(style.strokeWidthDp.dp, colors.rule)
    }
    val elevation = if (style.usesMaterial) 0.dp else (2f * style.shadowScale).dp
    val padding = contentPadding ?: PaddingValues(style.cardPaddingDp.dp)
    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding),
            content = content,
        )
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = resolvedColor,
            contentColor = colors.ink,
            border = border,
            shadowElevation = elevation,
            content = body,
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = resolvedColor,
            contentColor = colors.ink,
            border = border,
            shadowElevation = elevation,
            content = body,
        )
    }
}

/** A small heading above a section: capitals, spaced out, in the theme's heading color. */
@Composable
fun SectionHeading(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = LocalKitbagColors.current
    Row(
        // Only a heading with a button takes the whole width, so that one without can have something right after it.
        modifier = if (action != null) modifier.fillMaxWidth() else modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title.uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.1.sp,
            color = colors.heading,
            modifier = Modifier.semantics { heading() },
        )
        if (action != null) {
            action()
        }
    }
}

/** The editorial style's heading on Today: small spaced capitals in serif. */
@Composable
fun EditorialHeading(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title.uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelMedium,
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        letterSpacing = 2.2.sp,
        color = LocalKitbagColors.current.accent,
        modifier = modifier.semantics { heading() },
    )
}
