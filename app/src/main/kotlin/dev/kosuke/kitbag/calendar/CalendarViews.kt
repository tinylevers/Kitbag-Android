package dev.kosuke.kitbag.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.Deadline
import dev.kosuke.kitbag.core.DeadlineBook
import dev.kosuke.kitbag.core.DeadlineBucket
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.MonthGrid
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.Weekday
import dev.kosuke.kitbag.support.displayText
import dev.kosuke.kitbag.support.format
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.theme.blockColor
import dev.kosuke.kitbag.timetable.ClassLine
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID
import kotlin.math.min

/** The month's name with buttons for the month before and after, weekday initials, then the days in rows of seven. */
@Composable
fun MonthPage(
    grid: MonthGrid,
    today: LocalDate,
    selectedDay: LocalDate,
    firstWeekday: Weekday,
    book: DeadlineBook,
    subscriptionCounts: Map<LocalDate, Int>,
    zone: ZoneId,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (LocalDate) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val locale = Locale.getDefault()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrevMonth) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.calendar_prev_month),
                    tint = colors.accent,
                )
            }
            Text(
                text = grid.month.format("yMMMM", locale),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            IconButton(onClick = onNextMonth) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.calendar_next_month),
                    tint = colors.accent,
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            for (weekday in MonthGrid.columnOrder(firstWeekday)) {
                Text(
                    text = weekday.toJavaDayOfWeek().getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.inkSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clearAndSetSemantics {},
                )
            }
        }

        for (week in grid.weeks) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (day in week) {
                    DayCell(
                        day = day,
                        isToday = day == today,
                        isSelected = day == selectedDay,
                        isInMonth = grid.contains(day),
                        book = book,
                        zone = zone,
                        hasExternal = (subscriptionCounts[day] ?: 0) > 0,
                        onSelect = { onSelectDay(day) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    isToday: Boolean,
    isSelected: Boolean,
    isInMonth: Boolean,
    book: DeadlineBook,
    zone: ZoneId,
    hasExternal: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    val kinds = book.openKinds(day)
    val hasDone = book.on(day, zone).any { it.isDone }
    val description = day.format("EEEEMMMMd")
    val count = if (kinds.isEmpty()) "" else stringResource(R.string.calendar_day_deadlines_fmt, kinds.size)
    // A month grid of seven narrow columns cannot hold the largest text; the Upcoming list beside it can.
    val density = LocalDensity.current
    val numberSize = with(density) { (16.dp * min(density.fontScale, 1.35f)).toSp() }

    Column(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onSelect)
            .clearAndSetSemantics {
                contentDescription = description
                stateDescription = count
                selected = isSelected
                onClick {
                    onSelect()
                    true
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .then(
                    if (isToday && isSelected) {
                        Modifier.border(2.dp, colors.ink.copy(alpha = 0.35f), CircleShape)
                    } else {
                        Modifier
                    },
                )
                .padding(3.dp)
                .clip(CircleShape)
                .then(
                    when {
                        isToday -> Modifier.background(colors.accent)
                        isSelected -> Modifier.border(1.5.dp, colors.accent, CircleShape)
                        else -> Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = day.day.toString(),
                fontSize = numberSize,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isToday -> colors.onAccent
                    isInMonth -> colors.ink
                    else -> colors.inkSecondary
                },
            )
        }
        Row(
            modifier = Modifier.height(6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (kind in kinds.take(3)) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(kind.color(colors.isDark)))
            }
            if (kinds.isEmpty() && hasDone) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(colors.inkSecondary.copy(alpha = 0.8f)))
            }
            if (hasExternal) Box(Modifier.size(5.dp).border(1.dp, colors.inkSecondary, CircleShape))
        }
    }
}

/** What is on the selected day: the terms that begin or end, the classes, the deadlines and the subscribed events. */
@Composable
fun DayAgenda(
    day: LocalDate,
    termEvents: List<Pair<String, Boolean>>,
    slots: List<Timetable.Slot>,
    deadlines: List<Deadline>,
    subscribed: List<SubscribedOccurrence>,
    coursesById: Map<UUID, Course>,
    now: Instant,
    zone: ZoneId,
    onToggleDone: (Deadline) -> Unit,
    onEditDeadline: (Deadline) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val context = LocalContext.current
    ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = day.format("EEEEMMMMd"),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            for ((name, begins) in termEvents) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (begins) Icons.Rounded.Flag else Icons.Rounded.SportsScore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(
                            if (begins) R.string.calendar_term_begins_fmt else R.string.calendar_term_ends_fmt,
                            name,
                        ),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            if (slots.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (slot in slots) ClassLine(slot)
                }
            }
            if (deadlines.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (deadline in deadlines) {
                        DeadlineRow(
                            deadline = deadline,
                            course = deadline.courseID?.let { coursesById[it] },
                            showsDate = false,
                            now = now,
                            zone = zone,
                            onToggleDone = { onToggleDone(deadline) },
                            onClick = { onEditDeadline(deadline) },
                        )
                    }
                }
            }
            if (subscribed.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (item in subscribed) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.EventRepeat,
                                contentDescription = null,
                                tint = colors.inkSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.event.title.ifBlank { item.subscriptionName },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(text = item.subscriptionName, fontSize = 12.sp, color = colors.inkSecondary)
                            }
                            val start = item.start.atZone(zone)
                            Text(
                                text = if (item.event.isAllDay) {
                                    stringResource(R.string.calendar_all_day)
                                } else {
                                    dev.kosuke.kitbag.core.TimeOfDay.of(start.hour, start.minute).displayText(context)
                                },
                                fontSize = 13.sp,
                                color = colors.inkSecondary,
                            )
                        }
                    }
                }
            }
            if (slots.isEmpty() && deadlines.isEmpty() && termEvents.isEmpty() && subscribed.isEmpty()) {
                Text(
                    text = stringResource(R.string.calendar_nothing_on_day),
                    fontSize = 15.sp,
                    color = colors.inkSecondary,
                )
            }
        }
    }
}

/** One deadline: a check circle to mark it done, the title, and what kind and when. */
@Composable
fun DeadlineRow(
    deadline: Deadline,
    course: Course?,
    showsDate: Boolean,
    now: Instant,
    zone: ZoneId,
    onToggleDone: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    val context = LocalContext.current
    val overdue = deadline.isOverdue(now, zone)
    val markLabel = stringResource(
        if (deadline.isDone) R.string.calendar_mark_not_done else R.string.calendar_mark_done,
    )
    val kindLabel = deadlineKindLabel(deadline.kind)
    val time = deadline.time?.displayText(context)
    val due = when {
        showsDate -> listOfNotNull(deadline.date.format("EEEMMMd"), time).joinToString(" ")
        time != null -> time
        else -> stringResource(R.string.calendar_due_any_time)
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(role = Role.Checkbox, onClickLabel = markLabel, onClick = onToggleDone)
                .semantics { contentDescription = markLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (deadline.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (deadline.isDone) colors.success else colors.inkSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onClick)
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = deadline.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                textDecoration = if (deadline.isDone) TextDecoration.LineThrough else null,
                color = if (deadline.isDone) colors.inkSecondary else colors.ink,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = deadline.kind.icon(),
                    contentDescription = kindLabel,
                    tint = deadline.kind.color(colors.isDark),
                    modifier = Modifier.size(14.dp),
                )
                if (course != null) {
                    Box(
                        Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(course.color.blockColor(colors.isDark))
                            .border(0.5.dp, colors.ink.copy(alpha = 0.25f), CircleShape),
                    )
                    Text(text = course.code, fontSize = 12.sp, color = colors.inkSecondary)
                }
                if (overdue) {
                    Icon(
                        imageVector = Icons.Rounded.Error,
                        contentDescription = stringResource(R.string.calendar_bucket_overdue),
                        tint = colors.danger,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(text = due, fontSize = 12.sp, color = if (overdue) colors.danger else colors.inkSecondary)
            }
        }
    }
}

/** The open deadlines in groups by how soon they are, then the finished ones, folded away. A swipe deletes. */
@Composable
fun UpcomingList(
    book: DeadlineBook,
    coursesById: Map<UUID, Course>,
    now: Instant,
    zone: ZoneId,
    showsDone: Boolean,
    onToggleShowsDone: () -> Unit,
    onToggleDone: (Deadline) -> Unit,
    onEditDeadline: (Deadline) -> Unit,
    onDelete: (Deadline) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val groups = book.grouped(now, zone)
    val done = book.done(zone)

    if (groups.isEmpty() && done.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier = Modifier.size(48.dp),
            )
            Text(stringResource(R.string.calendar_no_deadlines), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                text = stringResource(R.string.calendar_no_deadlines_hint),
                fontSize = 15.sp,
                color = colors.inkSecondary,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    @Composable
    fun rows(deadlines: List<Deadline>) {
        ThemedCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            for ((index, deadline) in deadlines.withIndex()) {
                key(deadline.id) {
                    SwipeToDelete(onDelete = { onDelete(deadline) }) {
                        DeadlineRow(
                            deadline = deadline,
                            course = deadline.courseID?.let { coursesById[it] },
                            showsDate = true,
                            now = now,
                            zone = zone,
                            onToggleDone = { onToggleDone(deadline) },
                            onClick = { onEditDeadline(deadline) },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                if (index < deadlines.lastIndex) HorizontalDivider(color = colors.rule)
            }
        }
    }

    for (group in groups) {
        val title = stringResource(
            when (group.bucket) {
                DeadlineBucket.OVERDUE -> R.string.calendar_bucket_overdue
                DeadlineBucket.TODAY -> R.string.calendar_bucket_today
                DeadlineBucket.TOMORROW -> R.string.calendar_bucket_tomorrow
                DeadlineBucket.THIS_WEEK -> R.string.calendar_bucket_this_week
                DeadlineBucket.LATER -> R.string.calendar_bucket_later
            },
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionHeading(title = title, modifier = Modifier.padding(start = 12.dp))
            rows(group.deadlines)
        }
    }

    if (done.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clickable(onClick = onToggleShowsDone)
                    .padding(start = 12.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SectionHeading(title = stringResource(R.string.calendar_done_section))
                Icon(
                    imageVector = if (showsDone) {
                        Icons.Rounded.KeyboardArrowDown
                    } else {
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight
                    },
                    contentDescription = null,
                    tint = colors.inkSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (showsDone) rows(done)
        }
    }
}

@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val colors = LocalKitbagColors.current
    val state = rememberSwipeToDismissBoxState()
    LaunchedEffect(state.currentValue) {
        if (state.currentValue == SwipeToDismissBoxValue.EndToStart) onDelete()
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.danger)
                        .padding(end = 20.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = Color.White,
                    )
                }
            }
        },
    ) {
        Box(Modifier.background(colors.surface)) { content() }
    }
}
