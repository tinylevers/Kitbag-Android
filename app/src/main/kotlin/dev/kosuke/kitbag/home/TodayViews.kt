package dev.kosuke.kitbag.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.calendar.color
import dev.kosuke.kitbag.calendar.icon
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Note
import dev.kosuke.kitbag.core.TimeOfDay
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.support.displayText
import dev.kosuke.kitbag.support.format
import dev.kosuke.kitbag.theme.DateHeaderStyle
import dev.kosuke.kitbag.theme.EditorialHeading
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagStyle
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.theme.TodayLayout
import dev.kosuke.kitbag.theme.blockColor
import dev.kosuke.kitbag.theme.stickyNoteColor
import dev.kosuke.kitbag.theme.strongColor
import dev.kosuke.kitbag.weather.UnitPreference
import dev.kosuke.kitbag.weather.WeatherFormat
import dev.kosuke.kitbag.weather.cardTint
import dev.kosuke.kitbag.weather.icon
import dev.kosuke.kitbag.weather.labelRes
import dev.kosuke.kitbag.weather.symbolColor
import java.time.Duration
import java.time.ZonedDateTime
import java.util.Locale
import java.util.UUID

private val footnote = 13.sp
private val subheadline = 15.sp

/**
 * Today's date, the face of Today. It stays at the top while everything else scrolls under it, and opens the calendar.
 * How it is drawn depends on the style.
 */
@Composable
fun TodayHeader(
    model: TodayModel,
    onOpenCalendar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    val style = LocalKitbagStyle.current
    val titleFont = LocalKitbagTitleFont.current
    val locale = Locale.getDefault()
    val opensCalendar = stringResource(R.string.today_opens_calendar)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .clickable(onClickLabel = opensCalendar, onClick = onOpenCalendar)
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
    ) {
        when (style.header) {
            DateHeaderStyle.LARGE -> {
                Text(
                    text = model.today.format("EEEE", locale).uppercase(locale),
                    fontSize = subheadline,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.6.sp,
                    color = colors.heading,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = model.today.format("MMMMd", locale),
                        fontSize = 40.sp,
                        lineHeight = 46.sp,
                        fontFamily = titleFont,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Chevron(size = 24.dp)
                }
            }

            DateHeaderStyle.EDITORIAL -> {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = model.today.format("EEEE", locale).uppercase(locale),
                        fontSize = footnote,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.4.sp,
                        color = colors.accent,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = model.today.format("y", locale),
                        fontSize = footnote,
                        fontFamily = FontFamily.Serif,
                        color = colors.heading,
                    )
                }
                Text(
                    text = model.today.format("MMMMd", locale),
                    fontSize = 44.sp,
                    lineHeight = 52.sp,
                    fontFamily = FontFamily.Serif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(thickness = 2.dp, color = colors.accent)
            }

            DateHeaderStyle.COMPACT -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = model.today.format("EEEMMMd", locale),
                        fontSize = 22.sp,
                        fontFamily = titleFont,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Chevron(size = 18.dp)
                }
            }
        }
    }
}

@Composable
private fun Chevron(size: Dp) {
    Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = LocalKitbagColors.current.heading,
        modifier = Modifier
            .padding(start = 4.dp)
            .size(size),
    )
}

/** What the layouts need besides the model. */
private class TodayContext(
    val model: TodayModel,
    val format: WeatherFormat,
    val courseCode: (UUID) -> String?,
    val open: (ModuleRoute) -> Unit,
    val openNote: (UUID) -> Unit,
)

/**
 * The parts of Today the person chose to show, in the order they chose: the weather, the class that is on or comes next,
 * today's classes, what is due soon, pinned notes. How they are arranged depends on the style.
 */
@Composable
fun TodayBody(
    model: TodayModel,
    visibleSections: List<TodaySection>,
    onOpenModule: (ModuleRoute) -> Unit,
    modifier: Modifier = Modifier,
    weatherFormat: WeatherFormat = WeatherFormat(usesUSUnits = UnitPreference.AUTOMATIC.usesUSUnits()),
    onOpenNote: ((UUID) -> Unit)? = null,
    courseCode: (UUID) -> String? = { null },
) {
    val style = LocalKitbagStyle.current
    val sections = visibleSections.filter { model.hasContent(it) }
    if (sections.isEmpty()) return
    val context = TodayContext(
        model = model,
        format = weatherFormat,
        courseCode = courseCode,
        open = onOpenModule,
        openNote = { id -> onOpenNote?.invoke(id) ?: onOpenModule(ModuleRoute.Notes) },
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(style.sectionSpacingDp.dp),
    ) {
        when (style.todayLayout) {
            TodayLayout.STACK -> for (section in sections) StackPart(section, context)
            TodayLayout.BENTO -> BentoParts(sections, context)
            TodayLayout.EDITORIAL -> for (section in sections) EditorialPart(section, context)
            TodayLayout.COMPACT -> for (section in sections) CompactPart(section, context)
        }
    }
}

// The classic stack: one card under another.

@Composable
private fun StackPart(section: TodaySection, context: TodayContext) {
    when (section) {
        TodaySection.WEATHER -> WeatherCard(context)
        TodaySection.NEXT_CLASS -> NextClass(context, tile = false)
        TodaySection.TODAYS_CLASSES -> TitledCard(stringResource(R.string.today_heading_today), spacing = 10.dp) {
            ClassLines(context, spacing = 10.dp)
        }
        TodaySection.DUE_SOON -> TitledCard(stringResource(R.string.today_heading_due_soon), spacing = 12.dp) {
            DueSoonLines(context, spacing = 12.dp)
        }
        TodaySection.PINNED_NOTES -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeading(title = stringResource(R.string.today_heading_pinned))
            for (note in context.model.pinnedNotes.take(3)) {
                PinnedNoteCard(note, onClick = { context.openNote(note.id) })
            }
        }
    }
}

@Composable
private fun TitledCard(
    title: String,
    spacing: Dp,
    padding: Dp = 16.dp,
    radius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = LocalKitbagStyle.current
    ThemedCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(padding * style.paddingScale),
        radius = radius,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            SectionHeading(title = title)
            content()
        }
    }
}

// Bento: tiles of different sizes, the weather and the next class side by side.

@Composable
private fun BentoParts(sections: List<TodaySection>, context: TodayContext) {
    val style = LocalKitbagStyle.current
    val large = LocalDensity.current.fontScale >= 1.5f
    val rows = mutableListOf<MutableList<TodaySection>>()
    for (section in sections) {
        val last = rows.lastOrNull()
        if (!large && section.isTile && last != null && last.size == 1 && last[0].isTile) {
            last.add(section)
        } else {
            rows.add(mutableListOf(section))
        }
    }
    for (row in rows) {
        if (row.size == 2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(style.sectionSpacingDp.dp),
            ) {
                for (section in row) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (section == TodaySection.WEATHER) {
                            WeatherTile(context, Modifier.fillMaxHeight())
                        } else {
                            NextClass(context, tile = true, modifier = Modifier.fillMaxHeight())
                        }
                    }
                }
            }
        } else {
            BentoWidePart(row[0], context)
        }
    }
}

private val TodaySection.isTile: Boolean
    get() = this == TodaySection.WEATHER || this == TodaySection.NEXT_CLASS

@Composable
private fun BentoWidePart(section: TodaySection, context: TodayContext) {
    val style = LocalKitbagStyle.current
    val colors = LocalKitbagColors.current
    when (section) {
        TodaySection.DUE_SOON -> ThemedCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionHeading(
                        title = stringResource(R.string.today_heading_due_soon),
                        modifier = Modifier.weight(1f),
                    )
                    if (context.model.overdueCount > 0) {
                        val description =
                            stringResource(R.string.today_overdue_count_fmt, context.model.overdueCount)
                        Surface(color = colors.danger, shape = CircleShape) {
                            Text(
                                text = context.model.overdueCount.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (colors.isDark) Color.Black else Color.White,
                                modifier = Modifier
                                    .clearAndSetSemantics { contentDescription = description }
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                DueSoonLines(context, spacing = 12.dp)
            }
        }
        TodaySection.PINNED_NOTES -> Column(
            verticalArrangement = Arrangement.spacedBy(style.sectionSpacingDp.dp),
        ) {
            for (pair in context.model.pinnedNotes.chunked(2)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(style.sectionSpacingDp.dp),
                ) {
                    for (note in pair) {
                        PinnedNoteCard(
                            note,
                            onClick = { context.openNote(note.id) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            lines = 3,
                        )
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
        else -> StackPart(section, context)
    }
}

// Editorial: a printed page, without boxes, with thin rules between the parts.

@Composable
private fun EditorialPart(section: TodaySection, context: TodayContext) {
    val colors = LocalKitbagColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (section) {
                TodaySection.WEATHER -> EditorialWeather(context)
                TodaySection.NEXT_CLASS -> EditorialNextClass(context)
                TodaySection.TODAYS_CLASSES -> {
                    EditorialHeading(stringResource(R.string.today_heading_today))
                    ClassLines(context, spacing = 8.dp)
                }
                TodaySection.DUE_SOON -> {
                    EditorialHeading(stringResource(R.string.today_heading_due_soon))
                    DueSoonLines(context, spacing = 10.dp)
                }
                TodaySection.PINNED_NOTES -> {
                    EditorialHeading(stringResource(R.string.today_heading_pinned))
                    for (note in context.model.pinnedNotes.take(3)) EditorialNote(note, context)
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.rule)
    }
}

@Composable
private fun EditorialWeather(context: TodayContext) {
    val colors = LocalKitbagColors.current
    val forecast = context.model.forecast ?: return
    val format = context.format
    val today = forecast.today(context.model.now)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { context.open(ModuleRoute.Weather) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        WeatherSymbol(context, size = 24.dp)
        Column {
            Text(
                text = format.temperature(forecast.current.temperature) + " · " +
                    stringResource(forecast.current.kind.labelRes()),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyLarge,
            )
            val range = today?.let {
                stringResource(
                    R.string.weather_high_low_fmt,
                    format.temperature(it.maxTemperature),
                    format.temperature(it.minTemperature),
                )
            }
            Text(
                text = listOfNotNull(range, forecast.place.name).joinToString(" · "),
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontSize = footnote,
                color = colors.heading,
            )
        }
    }
}

@Composable
private fun EditorialNextClass(context: TodayContext) {
    val colors = LocalKitbagColors.current
    val upcoming = context.model.nextClass
    if (upcoming == null) {
        Text(
            text = stringResource(R.string.today_no_classes_week),
            fontFamily = FontFamily.Serif,
            fontStyle = FontStyle.Italic,
            fontSize = subheadline,
            color = colors.inkSecondary,
        )
        return
    }
    val slot = upcoming.slot
    val inProgress = upcoming.isInProgress(context.model.now)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clickable { context.open(ModuleRoute.Timetable()) },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(slot.course.color.blockColor(colors.isDark)),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EditorialHeading(
                    stringResource(if (inProgress) R.string.today_now else R.string.today_next),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = timing(context.model, upcoming, abbreviated = false),
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    fontSize = footnote,
                    color = colors.heading,
                )
            }
            Text(
                text = slot.course.code.ifBlank { slot.course.title },
                fontSize = 36.sp,
                lineHeight = 42.sp,
                fontFamily = FontFamily.Serif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (slot.course.code.isNotBlank() && slot.course.title.isNotBlank()) {
                Text(text = slot.course.title, fontFamily = FontFamily.Serif, fontSize = subheadline)
            }
            Text(
                text = listOf(timeRange(slot), slot.meeting.location).filter { it.isNotBlank() }.joinToString(" · "),
                fontSize = footnote,
                color = colors.inkSecondary,
            )
            if (inProgress) {
                ProgressBar(progress(context.model, upcoming), slot.course.color.strongColor())
            }
        }
    }
}

@Composable
private fun EditorialNote(note: Note, context: TodayContext) {
    val colors = LocalKitbagColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clickable { context.openNote(note.id) },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(stickyNoteColor(colors.isDark)),
        )
        Column {
            Text(
                text = note.title.ifBlank { stringResource(R.string.today_new_note) },
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = subheadline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (note.preview.isNotBlank()) {
                Text(
                    text = note.preview,
                    fontSize = footnote,
                    color = colors.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// Compact: as little room as possible.

@Composable
private fun CompactPart(section: TodaySection, context: TodayContext) {
    when (section) {
        TodaySection.WEATHER -> CompactWeather(context)
        TodaySection.NEXT_CLASS -> CompactNextClass(context)
        TodaySection.TODAYS_CLASSES -> TitledCard(
            stringResource(R.string.today_heading_today),
            spacing = 6.dp,
            padding = 12.dp,
            radius = 16.dp,
        ) { ClassLines(context, spacing = 6.dp) }
        TodaySection.DUE_SOON -> TitledCard(
            stringResource(R.string.today_heading_due_soon),
            spacing = 6.dp,
            padding = 12.dp,
            radius = 16.dp,
        ) { DueSoonLines(context, spacing = 6.dp) }
        TodaySection.PINNED_NOTES -> Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val colors = LocalKitbagColors.current
            for (note in context.model.pinnedNotes) {
                Surface(
                    onClick = { context.openNote(note.id) },
                    shape = CircleShape,
                    color = colors.surface,
                    border = BorderStroke(0.5.dp, colors.rule),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = Color(0xFFD9A400),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = note.title.ifBlank { stringResource(R.string.today_new_note) },
                            fontSize = footnote,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactWeather(context: TodayContext) {
    val colors = LocalKitbagColors.current
    val style = LocalKitbagStyle.current
    val forecast = context.model.forecast ?: return
    val format = context.format
    val today = forecast.today(context.model.now)
    ThemedCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { context.open(ModuleRoute.Weather) },
        contentPadding = PaddingValues(10.dp * style.paddingScale),
        radius = 14.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WeatherSymbol(context, size = 22.dp)
            Text(
                text = format.temperature(forecast.current.temperature),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(forecast.current.kind.labelRes()),
                fontSize = footnote,
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (today != null) {
                Text(
                    text = stringResource(
                        R.string.weather_high_low_fmt,
                        format.temperature(today.maxTemperature),
                        format.temperature(today.minTemperature),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                text = forecast.place.name,
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 80.dp),
            )
        }
    }
}

@Composable
private fun CompactNextClass(context: TodayContext) {
    val colors = LocalKitbagColors.current
    val style = LocalKitbagStyle.current
    val device = LocalContext.current
    val upcoming = context.model.nextClass
    if (upcoming == null) {
        NoClasses()
        return
    }
    val slot = upcoming.slot
    val inProgress = upcoming.isInProgress(context.model.now)
    ThemedCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { context.open(ModuleRoute.Timetable()) },
        contentPadding = PaddingValues(10.dp * style.paddingScale),
        radius = 14.dp,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 4.dp, height = 22.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(slot.course.color.strongColor()),
                )
                Text(
                    text = stringResource(if (inProgress) R.string.today_now else R.string.today_next)
                        .uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.inkSecondary,
                )
                Text(
                    text = slot.course.code.ifBlank { slot.course.title },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                )
                Text(
                    text = slot.meeting.start.displayText(device) + "–" + slot.meeting.end.displayText(device),
                    fontSize = footnote,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = timing(context.model, upcoming, abbreviated = true),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                    maxLines = 1,
                )
            }
            if (slot.meeting.location.isNotBlank()) {
                IconLabel(
                    Icons.Rounded.Place,
                    slot.meeting.location,
                    colors.inkSecondary,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            if (inProgress) {
                ProgressBar(progress(context.model, upcoming), slot.course.color.strongColor())
            }
        }
    }
}

// Parts shared by the layouts.

@Composable
private fun WeatherSymbol(context: TodayContext, size: Dp) {
    val current = context.model.forecast?.current ?: return
    Icon(
        imageVector = current.kind.icon(current.isDay),
        contentDescription = null,
        tint = current.kind.symbolColor(current.isDay),
        modifier = Modifier.size(size),
    )
}

/** A card tinted by the sky, which opens the weather. */
@Composable
private fun TintedWeatherCard(
    context: TodayContext,
    padding: Dp,
    radius: Dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = LocalKitbagStyle.current
    val current = context.model.forecast?.current ?: return
    val tint = current.kind.cardTint(current.isDay)
    ThemedCard(
        modifier = modifier.fillMaxWidth(),
        onClick = { context.open(ModuleRoute.Weather) },
        contentPadding = PaddingValues(0.dp),
        radius = radius,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.30f), tint.copy(alpha = 0.06f))))
                .padding(padding * style.paddingScale),
            content = content,
        )
    }
}

@Composable
private fun WeatherCard(context: TodayContext) {
    val colors = LocalKitbagColors.current
    val forecast = context.model.forecast ?: return
    val format = context.format
    val today = forecast.today(context.model.now)
    TintedWeatherCard(context, padding = 14.dp, radius = 20.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WeatherSymbol(context, size = 34.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = format.temperature(forecast.current.temperature),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(forecast.current.kind.labelRes()),
                    fontSize = footnote,
                    color = colors.inkSecondary,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                if (today != null) {
                    Text(
                        text = stringResource(
                            R.string.weather_high_low_fmt,
                            format.temperature(today.maxTemperature),
                            format.temperature(today.minTemperature),
                        ),
                        fontSize = subheadline,
                    )
                    val chance = today.precipitationProbabilityMax
                    if (chance != null && chance >= 10) {
                        IconLabel(Icons.Rounded.WaterDrop, format.percent(chance), rainColor(colors.isDark))
                    }
                }
                Text(
                    text = forecast.place.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                )
            }
        }
    }
}

@Composable
private fun WeatherTile(context: TodayContext, modifier: Modifier = Modifier) {
    val colors = LocalKitbagColors.current
    val titleFont = LocalKitbagTitleFont.current
    val forecast = context.model.forecast ?: return
    val format = context.format
    val today = forecast.today(context.model.now)
    TintedWeatherCard(context, padding = 16.dp, radius = 22.dp, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            WeatherSymbol(context, size = 30.dp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = format.temperature(forecast.current.temperature),
                fontSize = 38.sp,
                lineHeight = 44.sp,
                fontFamily = titleFont,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = stringResource(forecast.current.kind.labelRes()),
                fontSize = footnote,
                color = colors.inkSecondary,
            )
            if (today != null) {
                Text(
                    text = stringResource(
                        R.string.weather_high_low_fmt,
                        format.temperature(today.maxTemperature),
                        format.temperature(today.minTemperature),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                )
                val chance = today.precipitationProbabilityMax
                if (chance != null && chance >= 10) {
                    IconLabel(Icons.Rounded.WaterDrop, format.percent(chance), rainColor(colors.isDark))
                }
            }
            Text(
                text = forecast.place.name,
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun rainColor(isDark: Boolean): Color = if (isDark) Color(0xFF5ED3F3) else Color(0xFF00687F)

@Composable
private fun NoClasses() {
    Text(
        text = stringResource(R.string.today_no_classes_week),
        fontSize = subheadline,
        color = LocalKitbagColors.current.inkSecondary,
    )
}

/** The class on now or next: when, where, and how long until it starts (or, if it has begun, how far along it is). */
@Composable
private fun NextClass(context: TodayContext, tile: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalKitbagColors.current
    val style = LocalKitbagStyle.current
    val titleFont = LocalKitbagTitleFont.current
    val upcoming = context.model.nextClass
    if (upcoming == null) {
        NoClasses()
        return
    }
    val slot = upcoming.slot
    val color = slot.course.color.blockColor(colors.isDark)
    val inProgress = upcoming.isInProgress(context.model.now)
    val shape = RoundedCornerShape(22.dp * style.radiusScale)
    val soft = colors.ink.copy(alpha = 0.8f)

    Surface(
        onClick = { context.open(ModuleRoute.Timetable()) },
        modifier = modifier
            .fillMaxWidth()
            .shadow((6 * style.shadowScale).dp, shape, ambientColor = color, spotColor = color),
        shape = shape,
        color = colors.surface,
        contentColor = colors.ink,
        border = BorderStroke(0.75.dp, colors.ink.copy(alpha = 0.10f)),
    ) {
        Column(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.72f))))
                .padding((if (tile) 16.dp else 18.dp) * style.paddingScale),
            verticalArrangement = Arrangement.spacedBy(if (tile) 6.dp else 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(if (inProgress) R.string.today_now else R.string.today_next)
                        .uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    color = soft,
                    modifier = Modifier.weight(1f),
                )
                if (!tile) {
                    Text(
                        text = timing(context.model, upcoming, abbreviated = false),
                        fontSize = footnote,
                        fontWeight = FontWeight.Medium,
                        color = soft,
                    )
                }
            }
            Text(
                text = slot.course.code.ifBlank { slot.course.title },
                fontSize = if (tile) 26.sp else 30.sp,
                lineHeight = if (tile) 32.sp else 36.sp,
                fontFamily = titleFont,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (slot.course.code.isNotBlank() && slot.course.title.isNotBlank()) {
                Text(
                    text = slot.course.title,
                    fontSize = subheadline,
                    maxLines = if (tile) 2 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (tile) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    IconLabel(Icons.Rounded.Schedule, timeRange(slot), soft)
                    if (slot.meeting.location.isNotBlank()) {
                        IconLabel(Icons.Rounded.Place, slot.meeting.location, soft)
                    }
                    Text(
                        text = timing(context.model, upcoming, abbreviated = false),
                        fontSize = footnote,
                        fontWeight = FontWeight.Medium,
                        color = soft,
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    IconLabel(Icons.Rounded.Schedule, timeRange(slot), soft)
                    if (slot.meeting.location.isNotBlank()) {
                        IconLabel(Icons.Rounded.Place, slot.meeting.location, soft)
                    }
                }
            }
            if (inProgress) ProgressBar(progress(context.model, upcoming), colors.ink)
        }
    }
}

@Composable
private fun IconLabel(icon: ImageVector, text: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Text(text = text, fontSize = footnote, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun timeRange(slot: Timetable.Slot): String {
    val context = LocalContext.current
    return slot.meeting.start.displayText(context) + "–" + slot.meeting.end.displayText(context)
}

/** "until 9:50 AM" while the class is on, "in 1 hr 5 min" later the same day, else the weekday. */
@Composable
private fun timing(model: TodayModel, upcoming: Timetable.Upcoming, abbreviated: Boolean): String {
    val context = LocalContext.current
    if (upcoming.isInProgress(model.now)) {
        return stringResource(R.string.today_until_fmt, upcoming.slot.meeting.end.displayText(context))
    }
    val day = LocalDate.from(upcoming.start, model.zone)
    if (day != model.today) return day.format(if (abbreviated) "EEE" else "EEEE")
    val minutes = Duration.between(model.now, upcoming.start).toMinutes().coerceAtLeast(0L).toInt()
    return if (minutes < 60) {
        stringResource(R.string.today_in_minutes_fmt, minutes)
    } else {
        stringResource(R.string.today_in_hours_fmt, minutes / 60, minutes % 60)
    }
}

private fun progress(model: TodayModel, upcoming: Timetable.Upcoming): Float {
    val length = Duration.between(upcoming.start, upcoming.end).seconds.coerceAtLeast(1L)
    return (Duration.between(upcoming.start, model.now).seconds.toFloat() / length).coerceIn(0f, 1f)
}

@Composable
private fun ProgressBar(fraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = 0.15f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(color.copy(alpha = 0.55f)),
        )
    }
}

/** Today's classes, one line each, the ones that are over dimmed. */
@Composable
private fun ClassLines(context: TodayContext, spacing: Dp) {
    val colors = LocalKitbagColors.current
    val device = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        for (slot in context.model.slots) {
            val over = context.model.isOver(slot)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .alpha(if (over) 0.4f else 1f)
                        .clip(CircleShape)
                        .background(slot.course.color.strongColor()),
                )
                Text(
                    text = slot.meeting.start.displayText(device) + "\n" + slot.meeting.end.displayText(device),
                    fontSize = footnote,
                    lineHeight = 16.sp,
                    color = colors.inkSecondary,
                    modifier = Modifier.widthIn(min = 64.dp),
                )
                Text(
                    text = slot.course.code.ifBlank { slot.course.title },
                    fontSize = subheadline,
                    fontWeight = FontWeight.Medium,
                    color = if (over) colors.inkSecondary else colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = slot.meeting.location,
                    fontSize = footnote,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 120.dp),
                )
            }
        }
    }
}

/** What is overdue and what is due soon, as lines that open the calendar at that day. */
@Composable
private fun DueSoonLines(context: TodayContext, spacing: Dp) {
    val colors = LocalKitbagColors.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        if (context.model.overdueCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { context.open(ModuleRoute.Calendar(context.model.today)) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Error,
                    contentDescription = null,
                    tint = colors.danger,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.today_overdue_count_fmt, context.model.overdueCount),
                    fontSize = subheadline,
                    fontWeight = FontWeight.Medium,
                    color = colors.danger,
                )
            }
        }
        for (entry in context.model.soon) {
            val open = Modifier.clickable { context.open(ModuleRoute.Calendar(entry.day)) }
            when (entry) {
                is DueEntry.Own -> DueRow(
                    icon = entry.deadline.kind.icon(),
                    tint = entry.deadline.kind.color(colors.isDark),
                    title = entry.deadline.title,
                    detail = entry.deadline.courseID?.let(context.courseCode),
                    due = dueText(entry.deadline.date, entry.deadline.time),
                    modifier = open,
                )
                is DueEntry.External -> DueRow(
                    icon = Icons.Rounded.Event,
                    tint = colors.inkSecondary,
                    title = entry.item.title,
                    detail = entry.item.subscriptionName,
                    due = dueText(entry.item.day, entry.item.startTime),
                    modifier = open,
                )
            }
        }
    }
}

@Composable
private fun dueText(date: LocalDate, time: TimeOfDay?): String {
    val context = LocalContext.current
    val day = date.format("EEEMMMd")
    // The time does not break apart, so that a long line wraps between the date and the time.
    return if (time == null) day else day + " " + time.displayText(context).replace(' ', '\u00A0')
}

/** A deadline on Today: its kind, title and when it is due. At large text sizes they each get a line. */
@Composable
private fun DueRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    detail: String?,
    due: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    val stacked = LocalDensity.current.fontScale >= 1.3f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 24.dp),
        verticalAlignment = if (stacked) Alignment.Top else Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        if (stacked) {
            Column {
                Text(text = title, fontSize = subheadline, fontWeight = FontWeight.Medium)
                if (!detail.isNullOrBlank()) {
                    Text(text = detail, style = MaterialTheme.typography.bodySmall, color = colors.inkSecondary)
                }
                Text(text = due, fontSize = footnote, color = colors.inkSecondary)
            }
        } else {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    fontSize = subheadline,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!detail.isNullOrBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 80.dp),
                    )
                }
            }
            Text(
                text = due,
                fontSize = footnote,
                color = colors.inkSecondary,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = 124.dp),
            )
        }
    }
}

/** A pinned note on Today, like a sticky note. */
@Composable
private fun PinnedNoteCard(
    note: Note,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    lines: Int = 2,
) {
    val colors = LocalKitbagColors.current
    val style = LocalKitbagStyle.current
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp * style.radiusScale),
        color = stickyNoteColor(colors.isDark),
        contentColor = colors.ink,
        shadowElevation = (1.5f * style.shadowScale).dp,
    ) {
        Column(
            modifier = Modifier.padding(14.dp * style.paddingScale),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = note.title.ifBlank { stringResource(R.string.today_new_note) },
                fontSize = subheadline,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (note.preview.isNotBlank()) {
                Text(
                    text = note.preview,
                    fontSize = footnote,
                    color = colors.ink.copy(alpha = 0.7f),
                    maxLines = lines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
