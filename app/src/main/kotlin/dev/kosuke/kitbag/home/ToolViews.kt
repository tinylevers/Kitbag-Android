package dev.kosuke.kitbag.home

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.AuthorApp
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagStyle
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.theme.ToolsLayout

/** The rounded corners of an icon, as a share of its size. */
private fun iconShape(size: Dp) = RoundedCornerShape(size * 0.2237f)

/** A tool's icon at a size: its symbol in white on a colored rounded square. */
@Composable
fun ToolIcon(tool: ModuleId, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(iconShape(size))
            .background(Brush.verticalGradient(listOf(tool.color.copy(alpha = 0.85f), tool.color)))
            .border(BorderStroke(0.5.dp, Color.Black.copy(alpha = 0.08f)), iconShape(size)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = tool.icon(),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.54f),
        )
    }
}

/** The list of tools, laid out the way the style says. */
@Composable
fun ToolsView(
    tools: List<ModuleId>,
    onSelectTool: (ModuleId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = LocalKitbagStyle.current
    val colors = LocalKitbagColors.current

    when (style.toolsLayout) {
        ToolsLayout.ICONS -> BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
            // As many columns of 84 dp or more as fit, 16 dp apart.
            val columns = ((maxWidth + 16.dp) / 100.dp).toInt().coerceAtLeast(2)
            ToolGrid(tools, columns, spacing = 16.dp, rowSpacing = 24.dp) { tool ->
                IconTile(tool, iconSize = 64.dp, onSelectTool)
            }
        }

        ToolsLayout.SMALL_ICONS -> ToolGrid(tools, columns = 4, spacing = 8.dp, rowSpacing = 14.dp, modifier) { tool ->
            IconTile(tool, iconSize = 54.dp, onSelectTool)
        }

        ToolsLayout.TILES -> ToolGrid(tools, columns = 2, spacing = 12.dp, rowSpacing = 12.dp, modifier) { tool ->
            ThemedCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSelectTool(tool) },
                contentPadding = PaddingValues(12.dp * style.paddingScale),
                radius = 18.dp,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ToolIcon(tool, 40.dp)
                    Text(
                        text = stringResource(tool.labelRes),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        ToolsLayout.LIST -> Column(modifier = modifier.fillMaxWidth()) {
            for (tool in tools) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectTool(tool) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ToolIcon(tool, 34.dp)
                    Text(
                        text = stringResource(tool.labelRes),
                        style = MaterialTheme.typography.bodyLarge,
                        fontFamily = FontFamily.Serif,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.heading,
                        modifier = Modifier.size(18.dp),
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = colors.rule)
            }
        }
    }
}

/** A tool's icon with its name below. */
@Composable
private fun IconTile(tool: ModuleId, iconSize: Dp, onSelectTool: (ModuleId) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onSelectTool(tool) }
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ToolIcon(tool, iconSize)
        Text(
            text = stringResource(tool.labelRes),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ToolGrid(
    tools: List<ModuleId>,
    columns: Int,
    spacing: Dp,
    rowSpacing: Dp,
    modifier: Modifier = Modifier,
    cell: @Composable (ModuleId) -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(rowSpacing),
    ) {
        for (row in tools.chunked(columns)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
            ) {
                for (tool in row) {
                    Box(modifier = Modifier.weight(1f)) { cell(tool) }
                }
                repeat(columns - row.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * The author's other apps, as a row under the tools: the icon and the name of each. It is not part of the list of tools
 * (it cannot be reordered or hidden with them); a tap leaves Kitbag for the installed app.
 */
@Composable
fun AuthorAppsRow(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    val pm = context.packageManager

    val items = remember(pm) {
        AuthorApp.all.mapNotNull { app ->
            val launchIntent = try {
                app.validPackageName?.let { pm?.getLaunchIntentForPackage(it) }
            } catch (_: Exception) {
                null
            }
            val action = app.action(installed = launchIntent != null)
            if (action is AuthorApp.Action.Nothing) {
                null
            } else {
                Triple(app, launchIntent, action)
            }
        }
    }
    if (items.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        HorizontalDivider(thickness = 1.dp, color = colors.rule)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            for ((app, launchIntent, action) in items) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val intent = when (action) {
                                is AuthorApp.Action.Open -> launchIntent
                                is AuthorApp.Action.Store ->
                                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(action.url))
                                AuthorApp.Action.Nothing -> null
                            }
                            if (intent != null) {
                                try {
                                    context.startActivity(intent)
                                } catch (_: ActivityNotFoundException) {
                                    // The app went away, or nothing can open the address.
                                }
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val iconRes = when (app.id) {
                        "routeline" -> R.drawable.ic_app_routeline
                        "mantissa" -> R.drawable.ic_app_mantissa
                        else -> null
                    }
                    if (iconRes != null) {
                        Image(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(iconShape(56.dp)),
                        )
                    }
                    Text(text = app.name, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                Spacer(modifier = Modifier.width(0.dp))
            }
        }
    }
}
