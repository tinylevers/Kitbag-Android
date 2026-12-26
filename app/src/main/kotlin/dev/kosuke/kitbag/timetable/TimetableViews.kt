package dev.kosuke.kitbag.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.calendar.color
import dev.kosuke.kitbag.calendar.icon
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.Deadline
import dev.kosuke.kitbag.core.GradeScale
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Note
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.support.displayText
import dev.kosuke.kitbag.support.format
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import dev.kosuke.kitbag.theme.MatchDialogBars
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.theme.blockColor
import dev.kosuke.kitbag.theme.strongColor
import java.time.format.TextStyle
import java.util.Locale

/** "Oct 29, 2026 – Feb 14, 2027", the year once when both ends are in the same one. */
private fun Timetable.dateRangeText(locale: Locale): String? {
    val start = startDate
    val end = endDate
    if (start == null || end == null) return (start ?: end)?.format("yMMMd", locale)
    val first = start.format(if (start.year == end.year) "MMMd" else "yMMMd", locale)
    return "$first – ${end.format("yMMMd", locale)}"
}

@Composable
private fun creditsText(credits: Double): String {
    val number = if (credits % 1.0 == 0.0) credits.toInt().toString() else String.format(Locale.getDefault(), "%.1f", credits)
    return stringResource(R.string.timetable_credits_short_fmt, number)
}

/** The term at the top of the timetable: its name (a menu to switch terms), dates, how far along it is, and totals. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TermHeaderCard(
    term: Timetable,
    terms: List<Timetable>,
    isCurrent: Boolean,
    today: LocalDate,
    onSelect: (Timetable) -> Unit,
    onNewTerm: () -> Unit,
    onEditTerm: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    val titleFont = LocalKitbagTitleFont.current
    val locale = Locale.getDefault()
    var showTerms by remember { mutableStateOf(false) }

    ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.DropdownList) { showTerms = true },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = term.termName(context),
                            fontSize = 28.sp,
                            fontFamily = titleFont,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accent,
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = colors.accent)
                    }
                    DropdownMenu(expanded = showTerms, onDismissRequest = { showTerms = false }) {
                        for (other in terms) {
                            DropdownMenuItem(
                                text = { Text(other.termName(context)) },
                                trailingIcon = if (other.id == term.id) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null) }
                                } else {
                                    null
                                },
                                onClick = {
                                    showTerms = false
                                    onSelect(other)
                                },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.timetable_new_term)) },
                            onClick = {
                                showTerms = false
                                onNewTerm()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.timetable_edit_term_menu)) },
                            onClick = {
                                showTerms = false
                                onEditTerm()
                            },
                        )
                    }
                }
                if (isCurrent) {
                    Surface(color = colors.accentSoft, contentColor = colors.accent, shape = CircleShape) {
                        Text(
                            text = stringResource(R.string.timetable_current_badge).uppercase(locale),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            val range = term.dateRangeText(locale)
            if (range != null) {
                val week = term.weekNumber(today)
                val total = term.totalWeeks()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    val weekText = if (week != null && total != null) {
                        " · " + stringResource(R.string.timetable_week_of_fmt, week, total)
                    } else {
                        ""
                    }
                    Text(text = range + weekText, fontSize = 15.sp, color = colors.inkSecondary)
                }
                val start = term.startDate
                val end = term.endDate
                if (start != null && end != null && end > start && term.contains(today)) {
                    val done = today.daysSince(start).toFloat() / end.daysSince(start).toFloat()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(colors.ink.copy(alpha = 0.1f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(done.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(colors.accent),
                        )
                    }
                }
            } else {
                TextButton(onClick = onEditTerm, contentPadding = PaddingValues(0.dp)) {
                    Icon(Icons.Rounded.EditCalendar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.timetable_set_dates))
                }
            }

            val credits = term.totalCredits
            val summary = if (credits > 0.0) {
                val number = if (credits % 1.0 == 0.0) credits.toInt().toString() else String.format(locale, "%.1f", credits)
                stringResource(R.string.timetable_summary_courses_credits_fmt, term.courses.size, number)
            } else {
                stringResource(R.string.timetable_summary_courses_fmt, term.courses.size)
            }
            Text(text = summary, fontSize = 13.sp, color = colors.inkSecondary)
        }
    }
}

/** A course in the list under the timetable: its color, code, title, credits, sections and instructors. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseCard(course: Course, onClick: () -> Unit) {
    val colors = LocalKitbagColors.current
    val titleFont = LocalKitbagTitleFont.current
    ThemedCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(0.dp),
        radius = 18.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(course.color.strongColor()),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = course.code.ifBlank { course.title },
                        fontSize = 19.sp,
                        fontFamily = titleFont,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    course.credits?.let { Capsule(creditsText(it), course.color.strongColor().copy(alpha = 0.18f)) }
                    course.grade?.takeIf { it.isNotBlank() }?.let {
                        Capsule(it, colors.ink.copy(alpha = 0.1f), FontWeight.Bold)
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.inkSecondary.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (course.code.isNotBlank() && course.title.isNotBlank()) {
                    Text(text = course.title, fontSize = 15.sp)
                }
                val sections = course.sectionsSummary
                val instructors = course.instructors.joinToString(", ")
                if (sections.isNotBlank() || instructors.isNotBlank()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (sections.isNotBlank()) {
                            Text(sections, style = MaterialTheme.typography.bodySmall, color = colors.inkSecondary)
                        }
                        if (instructors.isNotBlank()) {
                            Text(
                                text = instructors,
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
    }
}

@Composable
private fun Capsule(text: String, color: androidx.compose.ui.graphics.Color, weight: FontWeight = FontWeight.SemiBold) {
    Surface(color = color, contentColor = LocalKitbagColors.current.ink, shape = CircleShape) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = weight,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/** What the course sheet does besides showing the course. */
class CourseSheetActions(
    val edit: () -> Unit,
    val setGrade: (String?) -> Unit,
    val editDeadline: (Deadline) -> Unit,
    val addDeadline: () -> Unit,
    val openCalendar: () -> Unit,
    val openNote: (Note) -> Unit,
    val newNote: () -> Unit,
    val close: () -> Unit,
)

/**
 * Everything about one course: credits, instructors, when it meets, its grade, and the deadlines and notes that belong
 * to it, with ways to add one.
 */
@Composable
fun CourseSheet(
    course: Course,
    term: Timetable,
    scale: GradeScale,
    deadlines: List<Deadline>,
    notes: List<Note>,
    actions: CourseSheetActions,
) {
    val colors = LocalKitbagColors.current
    Dialog(
        onDismissRequest = actions.close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        MatchDialogBars()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(colors.background, colors.backgroundSecondary)))
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = actions.edit) { Text(stringResource(R.string.course_edit_title)) }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = actions.close) { Text(stringResource(R.string.action_done)) }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 4.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CourseHeader(course)
                CourseFacts(course, term)
                if (course.meetings.isNotEmpty()) CourseSchedule(course)
                CourseGrade(course, scale, actions.setGrade)
                CourseDeadlines(course, deadlines, actions)
                CourseNotes(notes, actions)
            }
        }
    }
}

@Composable
private fun CourseHeader(course: Course) {
    val colors = LocalKitbagColors.current
    val titleFont = LocalKitbagTitleFont.current
    val color = course.color.blockColor(colors.isDark)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.7f))))
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics { heading() },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = course.code.ifBlank { course.title },
            fontSize = 28.sp,
            lineHeight = 34.sp,
            fontFamily = titleFont,
            fontWeight = FontWeight.SemiBold,
        )
        if (course.code.isNotBlank() && course.title.isNotBlank()) Text(course.title, fontSize = 20.sp)
    }
}

@Composable
private fun SheetSection(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title != null) SectionHeading(title = title, modifier = Modifier.padding(start = 16.dp))
        ThemedCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            content = content,
        )
    }
}

@Composable
private fun LabeledRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label)
        Text(
            text = value,
            color = LocalKitbagColors.current.inkSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CourseFacts(course: Course, term: Timetable) {
    val context = LocalContext.current
    SheetSection(title = null) {
        course.credits?.let { LabeledRow(stringResource(R.string.course_credits), creditsText(it)) }
        if (course.instructors.isNotEmpty()) {
            LabeledRow(stringResource(R.string.course_instructors), course.instructors.joinToString("\n"))
        }
        LabeledRow(stringResource(R.string.course_term), term.termName(context))
    }
}

@Composable
private fun CourseSchedule(course: Course) {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    val locale = Locale.getDefault()
    SheetSection(title = stringResource(R.string.course_schedule)) {
        for ((index, meeting) in course.meetings.withIndex()) {
            if (index > 0) HorizontalDivider(color = colors.rule)
            Column(
                modifier = Modifier.padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = meeting.label,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = meeting.start.displayText(context) + "–" + meeting.end.displayText(context),
                        fontSize = 15.sp,
                    )
                }
                Text(
                    text = meeting.days.joinToString(" ") { it.toJavaDayOfWeek().getDisplayName(TextStyle.SHORT, locale) },
                    fontSize = 13.sp,
                    color = colors.inkSecondary,
                )
                if (meeting.location.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Place, null, tint = colors.inkSecondary, modifier = Modifier.size(14.dp))
                        Text(meeting.location, fontSize = 13.sp, color = colors.inkSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun CourseGrade(course: Course, scale: GradeScale, onSetGrade: (String?) -> Unit) {
    val colors = LocalKitbagColors.current
    var open by remember { mutableStateOf(false) }
    val notGraded = stringResource(R.string.course_not_graded)
    val current = course.grade?.takeIf { it.isNotBlank() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SheetSection(title = stringResource(R.string.course_grade)) {
            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .clickable(role = Role.DropdownList) { open = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.course_grade), modifier = Modifier.weight(1f))
                    Text(current ?: notGraded, color = colors.accent)
                    Icon(Icons.Rounded.KeyboardArrowDown, null, tint = colors.accent)
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    val labels = scale.grades.map { it.label } +
                        listOfNotNull(current?.takeIf { grade -> scale.grades.none { it.label == grade } })
                    for (label in listOf<String?>(null) + labels) {
                        DropdownMenuItem(
                            text = { Text(label ?: notGraded) },
                            trailingIcon = if (label == current) {
                                { Icon(Icons.Rounded.Check, contentDescription = null) }
                            } else {
                                null
                            },
                            onClick = {
                                open = false
                                onSetGrade(label)
                            },
                        )
                    }
                }
            }
        }
        Text(
            text = stringResource(R.string.course_grade_footer),
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkSecondary,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

@Composable
private fun SheetButton(icon: ImageVector?, text: String, onClick: () -> Unit) {
    val colors = LocalKitbagColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = colors.accent, modifier = Modifier.size(20.dp))
        Text(text, color = colors.accent)
    }
}

@Composable
private fun CourseDeadlines(course: Course, deadlines: List<Deadline>, actions: CourseSheetActions) {
    val colors = LocalKitbagColors.current
    val mine = deadlines.filter { it.courseID == course.id }
    val open = mine.filter { !it.isDone }.sortedBy { it.date }
    val stacked = LocalDensity.current.fontScale >= 1.5f
    SheetSection(title = stringResource(R.string.course_deadlines_heading)) {
        for (item in open.take(5)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clickable { actions.editDeadline(item) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(item.kind.icon(), null, tint = item.kind.color(colors.isDark), modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (stacked) Text(item.date.format("MMMd"), fontSize = 13.sp, color = colors.inkSecondary)
                }
                if (!stacked) Text(item.date.format("MMMd"), fontSize = 13.sp, color = colors.inkSecondary)
            }
            HorizontalDivider(color = colors.rule)
        }
        SheetButton(Icons.Rounded.Add, stringResource(R.string.course_add_deadline), actions.addDeadline)
        if (mine.size > open.size || open.size > 5) {
            HorizontalDivider(color = colors.rule)
            SheetButton(null, stringResource(R.string.course_see_calendar), actions.openCalendar)
        }
    }
}

@Composable
private fun CourseNotes(notes: List<Note>, actions: CourseSheetActions) {
    val colors = LocalKitbagColors.current
    SheetSection(title = stringResource(R.string.course_notes_heading)) {
        for (note in notes.take(5)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { actions.openNote(note) }
                    .padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = note.title.ifBlank { stringResource(R.string.today_new_note) },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (note.preview.isNotBlank()) {
                    Text(
                        text = note.preview,
                        fontSize = 13.sp,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(color = colors.rule)
        }
        SheetButton(Icons.Rounded.EditNote, stringResource(R.string.course_new_note), actions.newNote)
    }
}
