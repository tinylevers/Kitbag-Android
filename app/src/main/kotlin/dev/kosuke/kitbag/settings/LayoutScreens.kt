package dev.kosuke.kitbag.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.home.LayoutStore
import dev.kosuke.kitbag.home.TodaySection
import dev.kosuke.kitbag.home.ToolIcon
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import dev.kosuke.kitbag.theme.ThemedCard
import kotlin.math.roundToInt

private val ROW_HEIGHT = 56.dp

/** The tools in their order, each with a switch and a handle to drag it. */
@Composable
fun ToolsLayoutScreen(layoutStore: LayoutStore, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val ordered by layoutStore.orderedTools.collectAsState()
    val visible by layoutStore.visibleTools.collectAsState()
    LayoutScreen(
        title = stringResource(R.string.settings_tools),
        hint = stringResource(R.string.settings_tools_hint),
        onBack = onBack,
        modifier = modifier,
    ) {
        ReorderList(
            items = ordered,
            name = { stringResource(it.labelRes) },
            leading = { ToolIcon(it, 30.dp) },
            isShown = { it in visible },
            canToggle = { it.canHide },
            onToggle = { tool, shown -> layoutStore.setToolHidden(tool, !shown) },
            onMove = { from, to -> layoutStore.moveTools(setOf(from), if (to > from) to + 1 else to) },
        )
    }
}

/** The parts of the Today screen, in order, each with a switch and a handle to drag it. */
@Composable
fun TodayLayoutScreen(layoutStore: LayoutStore, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalKitbagColors.current
    val ordered by layoutStore.orderedSections.collectAsState()
    val visible by layoutStore.visibleSections.collectAsState()
    LayoutScreen(
        title = stringResource(R.string.today_heading_today),
        hint = stringResource(R.string.settings_today_hint),
        onBack = onBack,
        modifier = modifier,
    ) {
        ReorderList(
            items = ordered,
            name = { stringResource(it.labelRes) },
            leading = {
                Icon(
                    imageVector = when (it) {
                        TodaySection.WEATHER -> Icons.Rounded.WbCloudy
                        TodaySection.NEXT_CLASS -> Icons.Rounded.Schedule
                        TodaySection.TODAYS_CLASSES -> Icons.Rounded.ViewAgenda
                        TodaySection.DUE_SOON -> Icons.Rounded.Checklist
                        TodaySection.PINNED_NOTES -> Icons.Rounded.PushPin
                    },
                    contentDescription = null,
                    tint = colors.inkSecondary,
                    modifier = Modifier.size(22.dp),
                )
            },
            isShown = { it in visible },
            canToggle = { true },
            onToggle = { section, shown -> layoutStore.setSectionHidden(section, !shown) },
            onMove = { from, to -> layoutStore.moveSections(setOf(from), if (to > from) to + 1 else to) },
        )
    }
}

@Composable
private fun LayoutScreen(
    title: String,
    hint: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    list: @Composable () -> Unit,
) {
    val colors = LocalKitbagColors.current
    BackHandler(onBack = onBack)
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 8.dp, end = 70.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.nav_back))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = LocalKitbagTitleFont.current),
                color = colors.ink,
            )
        }
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemedCard { list() }
                Text(hint, fontSize = 13.sp, color = colors.inkSecondary, modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
    }
}

/**
 * Rows of one height that can be dragged into another order by their handle, or moved with the actions a screen reader
 * offers. The new order is stored when the finger lifts.
 */
@Composable
private fun <T : Any> ReorderList(
    items: List<T>,
    name: @Composable (T) -> String,
    leading: @Composable (T) -> Unit,
    isShown: (T) -> Boolean,
    canToggle: (T) -> Boolean,
    onToggle: (T, Boolean) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val rowPixels = with(LocalDensity.current) { ROW_HEIGHT.toPx() }
    var order by remember(items) { mutableStateOf(items) }
    var dragged by remember { mutableStateOf<T?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val stored by rememberUpdatedState(items)
    val move by rememberUpdatedState(onMove)

    fun drop() {
        val item = dragged ?: return
        dragged = null
        offset = 0f
        val from = stored.indexOf(item)
        val to = order.indexOf(item)
        if (from >= 0 && to >= 0 && from != to) move(from, to)
    }

    Column {
        order.forEachIndexed { index, item ->
            key(item) {
                val label = name(item)
                val up = stringResource(R.string.action_move_up)
                val down = stringResource(R.string.action_move_down)
                Column(
                    modifier = Modifier
                        .zIndex(if (dragged == item) 1f else 0f)
                        .graphicsLayer { translationY = if (dragged == item) offset else 0f }
                        .semantics {
                            customActions = listOfNotNull(
                                CustomAccessibilityAction(up) { move(index, index - 1); true }.takeIf { index > 0 },
                                CustomAccessibilityAction(down) { move(index, index + 1); true }
                                    .takeIf { index < order.lastIndex },
                            )
                        },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(ROW_HEIGHT - 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        leading(item)
                        Text(label, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Switch(
                            checked = isShown(item),
                            onCheckedChange = { onToggle(item, it) },
                            enabled = canToggle(item),
                        )
                        Icon(
                            imageVector = Icons.Rounded.DragHandle,
                            contentDescription = null,
                            tint = colors.inkMuted,
                            modifier = Modifier
                                .sizeIn(minWidth = 40.dp, minHeight = 48.dp)
                                .pointerInput(item) {
                                    detectDragGestures(
                                        onDragStart = {
                                            dragged = item
                                            offset = 0f
                                        },
                                        onDragEnd = { drop() },
                                        onDragCancel = { drop() },
                                    ) { change, amount ->
                                        change.consume()
                                        offset += amount.y
                                        val from = order.indexOf(item)
                                        val to = (from + (offset / rowPixels).roundToInt()).coerceIn(0, order.lastIndex)
                                        if (to != from) {
                                            order = order.toMutableList().apply { add(to, removeAt(from)) }
                                            offset -= (to - from) * rowPixels
                                        }
                                    }
                                },
                        )
                    }
                    if (index < order.lastIndex) HorizontalDivider(thickness = 1.dp, color = colors.rule)
                }
            }
        }
    }
}
