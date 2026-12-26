package dev.kosuke.kitbag.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.calendar.indicatorColor
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.theme.DateHeaderStyle
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagStyle
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.theme.TodayLayout
import dev.kosuke.kitbag.theme.strongColor
import dev.kosuke.kitbag.weather.UnitPreference
import dev.kosuke.kitbag.weather.WeatherFormat
import dev.kosuke.kitbag.weather.icon
import dev.kosuke.kitbag.weather.labelRes
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.UUID
import dev.kosuke.kitbag.support.displayText

/**
 * Pinned date and active-term masthead for the Home screen.
 */
@Composable
fun TodayHeader(
    model: TodayModel,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    val style = LocalKitbagStyle.current
    val titleFont = LocalKitbagTitleFont.current

    val locale = Locale.getDefault()
    val dateLine = model.today.toJavaLocalDate().format(
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale),
    )
    val shortDateLine = model.today.toJavaLocalDate().format(
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale),
    )

    val weekBadge = model.weekNumber?.let { week ->
        val total = model.totalWeeks
        if (total != null) {
            stringResource(R.string.timetable_week_of_fmt, week, total)
        } else {
            null
        }
    }
    val termLabel = model.activeTerm?.title?.takeIf { it.isNotBlank() }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.background.copy(alpha = 0.94f),
        contentColor = colors.ink,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(
                    horizontal = 20.dp,
                    vertical = when (style.header) {
                        DateHeaderStyle.COMPACT -> 10.dp
                        DateHeaderStyle.EDITORIAL -> 14.dp
                        DateHeaderStyle.LARGE -> 16.dp
                    },
                ),
        ) {
            when (style.header) {
                DateHeaderStyle.LARGE -> {
                    Text(
                        text = dateLine,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.today_heading_today),
                            style = MaterialTheme.typography.displaySmall.copy(fontFamily = titleFont),
                            color = colors.ink,
                        )
                        TermMetaPill(termLabel = termLabel, weekBadge = weekBadge)
                    }
                }

                DateHeaderStyle.EDITORIAL -> {
                    Text(
                        text = stringResource(R.string.today_heading_today).uppercase(locale),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = dateLine,
                            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Serif),
                            color = colors.ink,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TermMetaPill(termLabel = termLabel, weekBadge = weekBadge)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(thickness = 1.dp, color = colors.ruleStrong)
                }

                DateHeaderStyle.COMPACT -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.today_heading_today),
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = titleFont),
                                color = colors.ink,
                            )
                            Text(
                                text = shortDateLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TermMetaPill(termLabel = termLabel, weekBadge = weekBadge)
                    }
                }
            }
        }
    }
}

@Composable
private fun TermMetaPill(
    termLabel: String?,
    weekBadge: String?,
) {
    val colors = LocalKitbagColors.current
    val parts = listOfNotNull(termLabel, weekBadge)
    if (parts.isEmpty()) return
    Surface(
        color = colors.accentSoft,
        contentColor = colors.accent,
        shape = RoundedCornerShape(999.dp),
    ) {
        Text(
            text = parts.joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Renders Today sections in user-chosen order across Stack, Bento, Editorial, and Compact layouts,
 * omitting sections that have no content.
 */
@Composable
fun TodayBody(
    model: TodayModel,
    visibleSections: List<TodaySection>,
    onOpenModule: (ModuleRoute) -> Unit,
    modifier: Modifier = Modifier,
    weatherFormat: WeatherFormat = WeatherFormat(usesUSUnits = UnitPreference.AUTOMATIC.usesUSUnits()),
    onOpenNote: ((UUID) -> Unit)? = null,
) {
    val style = LocalKitbagStyle.current
    val activeSections = visibleSections.filter { model.hasContent(it) }

    if (activeSections.isEmpty()) {
        EmptyTodayBanner(
            onOpenTimetable = { onOpenModule(ModuleRoute.Timetable()) },
            modifier = modifier,
        )
        return
    }

    when (style.todayLayout) {
        TodayLayout.STACK -> {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(style.sectionSpacingDp.dp),
            ) {
                for (section in activeSections) {
                    TodaySectionCard(
                        section = section,
                        model = model,
                        onOpenModule = onOpenModule,
                        compact = false,
                        weatherFormat = weatherFormat,
                        onOpenNote = onOpenNote,
                    )
                }
            }
        }

        TodayLayout.BENTO -> {
            BentoTodayLayout(
                sections = activeSections,
                model = model,
                onOpenModule = onOpenModule,
                weatherFormat = weatherFormat,
                onOpenNote = onOpenNote,
                modifier = modifier,
            )
        }

        TodayLayout.EDITORIAL -> {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(style.sectionSpacingDp.dp),
            ) {
                for (section in activeSections) {
                    TodayEditorialSection(
                        section = section,
                        model = model,
                        onOpenModule = onOpenModule,
                        weatherFormat = weatherFormat,
                        onOpenNote = onOpenNote,
                    )
                }
            }
        }

        TodayLayout.COMPACT -> {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(style.sectionSpacingDp.dp),
            ) {
                for (section in activeSections) {
                    TodaySectionCard(
                        section = section,
                        model = model,
                        onOpenModule = onOpenModule,
                        compact = true,
                        weatherFormat = weatherFormat,
                        onOpenNote = onOpenNote,
                    )
                }
            }
        }
    }
}

@Composable
private fun BentoTodayLayout(
    sections: List<TodaySection>,
    model: TodayModel,
    onOpenModule: (ModuleRoute) -> Unit,
    weatherFormat: WeatherFormat,
    onOpenNote: ((UUID) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val style = LocalKitbagStyle.current
    val paired = setOf(TodaySection.WEATHER, TodaySection.NEXT_CLASS, TodaySection.DUE_SOON)
    val rows = buildList {
        var idx = 0
        while (idx < sections.size) {
            val current = sections[idx]
            val next = sections.getOrNull(idx + 1)
            if (current in paired && next != null && next in paired) {
                add(listOf(current, next))
                idx += 2
            } else {
                add(listOf(current))
                idx += 1
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(style.sectionSpacingDp.dp),
    ) {
        for (row in rows) {
            if (row.size == 2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(style.sectionSpacingDp.dp),
                ) {
                    for (item in row) {
                        TodaySectionCard(
                            section = item,
                            model = model,
                            onOpenModule = onOpenModule,
                            compact = true,
                            weatherFormat = weatherFormat,
                            onOpenNote = onOpenNote,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                TodaySectionCard(
                    section = row[0],
                    model = model,
                    onOpenModule = onOpenModule,
                    compact = false,
                    weatherFormat = weatherFormat,
                    onOpenNote = onOpenNote,
                )
            }
        }
    }
}

@Composable
private fun TodaySectionCard(
    section: TodaySection,
    model: TodayModel,
    onOpenModule: (ModuleRoute) -> Unit,
    compact: Boolean,
    weatherFormat: WeatherFormat,
    onOpenNote: ((UUID) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val style = LocalKitbagStyle.current
    val padding = if (compact) PaddingValues(12.dp) else PaddingValues(style.cardPaddingDp.dp)
    ThemedCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = padding,
        onClick = sectionClickTarget(section, model, onOpenModule),
    ) {
        SectionHeading(title = stringResource(sectionTitleRes(section)))
        Spacer(modifier = Modifier.height(if (compact) 6.dp else 10.dp))
        TodaySectionContent(
            section = section,
            model = model,
            onOpenModule = onOpenModule,
            compact = compact,
            weatherFormat = weatherFormat,
            onOpenNote = onOpenNote,
        )
    }
}

@Composable
private fun TodayEditorialSection(
    section: TodaySection,
    model: TodayModel,
    onOpenModule: (ModuleRoute) -> Unit,
    weatherFormat: WeatherFormat,
    onOpenNote: ((UUID) -> Unit)?,
) {
    val colors = LocalKitbagColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .let { base ->
                val click = sectionClickTarget(section, model, onOpenModule)
                if (click != null) base.clickable(onClick = click) else base
            },
    ) {
        SectionHeading(title = stringResource(sectionTitleRes(section)))
        Spacer(modifier = Modifier.height(8.dp))
        TodaySectionContent(
            section = section,
            model = model,
            onOpenModule = onOpenModule,
            compact = false,
            weatherFormat = weatherFormat,
            onOpenNote = onOpenNote,
        )
        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(thickness = 1.dp, color = colors.rule)
    }
}

@Composable
private fun TodaySectionContent(
    section: TodaySection,
    model: TodayModel,
    onOpenModule: (ModuleRoute) -> Unit,
    compact: Boolean,
    weatherFormat: WeatherFormat,
    onOpenNote: ((UUID) -> Unit)?,
) {
    when (section) {
        TodaySection.WEATHER -> WeatherCard(model = model, format = weatherFormat, compact = compact)
        TodaySection.NEXT_CLASS -> NextClassContent(model, onOpenModule, compact)
        TodaySection.TODAYS_CLASSES -> TodaysClassesContent(model, onOpenModule, compact)
        TodaySection.DUE_SOON -> DueSoonContent(model, onOpenModule)
        TodaySection.PINNED_NOTES -> PinnedNotesContent(model, onOpenModule, onOpenNote)
    }
}

@Composable
private fun WeatherCard(
    model: TodayModel,
    format: WeatherFormat,
    compact: Boolean,
) {
    val colors = LocalKitbagColors.current
    val forecast = model.forecast ?: return
    val todaySummary = forecast.today(model.now)
    val rainChance = todaySummary?.precipitationProbabilityMax
        ?: forecast.hours(from = model.now, count = 1).firstOrNull()?.precipitationProbability

    val gradient = Brush.linearGradient(
        colors = listOf(
            colors.accentSoft,
            colors.surfaceElevated.copy(alpha = 0.72f),
        ),
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(gradient)
            .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 8.dp else 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = forecast.current.kind.icon(forecast.current.isDay),
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(if (compact) 26.dp else 32.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = format.temperature(forecast.current.temperature),
                        style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                        color = colors.ink,
                    )
                    Text(
                        text = stringResource(forecast.current.kind.labelRes()),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = forecast.place.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (todaySummary != null) {
                    Text(
                        text = stringResource(
                            R.string.weather_high_low_fmt,
                            format.temperature(todaySummary.maxTemperature),
                            format.temperature(todaySummary.minTemperature),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkSecondary,
                        maxLines = 1,
                    )
                }
                if (rainChance != null && rainChance >= 10.0) {
                    Text(
                        text = stringResource(
                            R.string.weather_rain_short_fmt,
                            format.percent(rainChance),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun NextClassContent(
    model: TodayModel,
    onOpenModule: (ModuleRoute) -> Unit,
    compact: Boolean,
) {
    val colors = LocalKitbagColors.current
    val upcoming = model.nextClass
    if (upcoming == null) {
        Text(
            text = stringResource(R.string.today_no_classes_week),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
        )
        return
    }

    val inProgress = upcoming.isInProgress(model.now)
    val badgeText = stringResource(if (inProgress) R.string.today_now else R.string.today_next)
    val timingText = if (inProgress) {
        stringResource(R.string.today_until_fmt, upcoming.slot.meeting.end.text)
    } else {
        val mins = Duration.between(model.now, upcoming.start).toMinutes().coerceAtLeast(0L)
        when {
            mins < 60L -> stringResource(R.string.today_in_minutes_fmt, mins.toInt())
            mins < 24L * 60L -> stringResource(
                R.string.today_in_hours_fmt,
                (mins / 60L).toInt(),
                (mins % 60L).toInt(),
            )
            else -> {
                val dayName = upcoming.slot.day.toJavaDayOfWeek()
                    .getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())
                "$dayName ${upcoming.slot.meeting.start.text}"
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenModule(ModuleRoute.Timetable(upcoming.slot.course.id)) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(if (compact) 36.dp else 44.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(upcoming.slot.course.color.strongColor()),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    color = if (inProgress) colors.accent else colors.accentSoft,
                    contentColor = if (inProgress) colors.onAccent else colors.accent,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = timingText,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = upcoming.slot.course.code.ifBlank { upcoming.slot.course.title },
                style = MaterialTheme.typography.titleMedium,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                upcoming.slot.course.title.takeIf { it.isNotBlank() && upcoming.slot.course.code.isNotBlank() },
                upcoming.slot.meeting.location.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (meta.isNotBlank() && !compact) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TodaysClassesContent(
    model: TodayModel,
    onOpenModule: (ModuleRoute) -> Unit,
    compact: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
    ) {
        for (slot in model.slots) {
            TodaySlotRow(
                slot = slot,
                inProgress = model.isInProgress(slot),
                isOver = model.isOver(slot),
                compact = compact,
                onClick = { onOpenModule(ModuleRoute.Timetable(slot.course.id)) },
            )
        }
    }
}

@Composable
private fun TodaySlotRow(
    slot: Timetable.Slot,
    inProgress: Boolean,
    isOver: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isOver) 0.55f else 1f)
            .clickable(onClick = onClick)
            .padding(vertical = if (compact) 2.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(slot.course.color.strongColor()),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.width(if (compact) 58.dp else 66.dp)) {
            Text(
                text = slot.meeting.start.text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (inProgress) FontWeight.Bold else FontWeight.Medium,
                color = if (inProgress) colors.accent else colors.ink,
            )
            if (!compact) {
                Text(
                    text = slot.meeting.end.text,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted,
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = slot.course.code.ifBlank { slot.course.title },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(
                slot.meeting.label.takeIf { it.isNotBlank() },
                slot.meeting.location.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DueSoonContent(
    model: TodayModel,
    onOpenModule: (ModuleRoute) -> Unit,
) {
    val colors = LocalKitbagColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenModule(ModuleRoute.Calendar) },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (model.overdueCount > 0) {
            Text(
                text = stringResource(R.string.today_overdue_count_fmt, model.overdueCount),
                style = MaterialTheme.typography.labelMedium,
                color = colors.danger,
            )
        }
        val visibleDeadlines = model.dueSoon.take(3)
        for (deadline in visibleDeadlines) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(deadline.kind.indicatorColor(colors)),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = deadline.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                val dueMeta = listOfNotNull(
                    deadline.date.displayText(),
                    deadline.time?.text,
                ).joinToString(" ")
                Text(
                    text = dueMeta,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                )
            }
        }
        val remainingSlots = (5 - visibleDeadlines.size).coerceAtLeast(1)
        for (item in model.subscribedDueSoon.take(remainingSlots)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Canvas(modifier = Modifier.size(7.dp)) {
                        drawCircle(
                            color = colors.accent,
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                val whenText = listOfNotNull(
                    item.day.displayText(),
                    item.startTime?.text,
                ).joinToString(" ")
                Text(
                    text = whenText,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                )
            }
        }
        Text(
            text = stringResource(R.string.today_opens_calendar),
            style = MaterialTheme.typography.labelSmall,
            color = colors.accent,
        )
    }
}

@Composable
private fun PinnedNotesContent(
    model: TodayModel,
    onOpenModule: (ModuleRoute) -> Unit,
    onOpenNote: ((UUID) -> Unit)? = null,
) {
    val colors = LocalKitbagColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (note in model.pinnedNotes.take(3)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (onOpenNote != null) {
                            onOpenNote(note.id)
                        } else {
                            onOpenModule(ModuleRoute.Notes)
                        }
                    }
                    .padding(vertical = 2.dp),
            ) {
                Text(
                    text = note.title.ifBlank { stringResource(R.string.today_new_note) },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (note.preview.isNotBlank()) {
                    Text(
                        text = note.preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyTodayBanner(
    onOpenTimetable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    ThemedCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onOpenTimetable,
    ) {
        Text(
            text = stringResource(R.string.timetable_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.ink,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.timetable_empty_description),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.timetable_add_term),
            style = MaterialTheme.typography.labelLarge,
            color = colors.accent,
        )
    }
}

private fun sectionTitleRes(section: TodaySection): Int = when (section) {
    TodaySection.WEATHER -> R.string.today_section_weather
    TodaySection.NEXT_CLASS -> R.string.today_section_next_class
    TodaySection.TODAYS_CLASSES -> R.string.today_section_todays_classes
    TodaySection.DUE_SOON -> R.string.today_heading_due_soon
    TodaySection.PINNED_NOTES -> R.string.today_heading_pinned
}

private fun sectionClickTarget(
    section: TodaySection,
    model: TodayModel,
    onOpenModule: (ModuleRoute) -> Unit,
): (() -> Unit)? = when (section) {
    TodaySection.WEATHER -> ({ onOpenModule(ModuleRoute.Weather) })
    TodaySection.NEXT_CLASS -> ({
        val courseId: UUID? = model.nextClass?.slot?.course?.id
        onOpenModule(ModuleRoute.Timetable(courseId))
    })
    TodaySection.TODAYS_CLASSES -> ({ onOpenModule(ModuleRoute.Timetable()) })
    TodaySection.DUE_SOON -> ({ onOpenModule(ModuleRoute.Calendar) })
    TodaySection.PINNED_NOTES -> ({ onOpenModule(ModuleRoute.Notes) })
}
