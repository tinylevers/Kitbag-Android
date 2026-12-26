package dev.kosuke.kitbag.timetable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.calendar.KitbagTimePickerDialog
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.CourseColor
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Meeting
import dev.kosuke.kitbag.core.Season
import dev.kosuke.kitbag.core.TimeOfDay
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.TimetableLibrary
import dev.kosuke.kitbag.core.Weekday
import dev.kosuke.kitbag.support.displayText
import dev.kosuke.kitbag.theme.FormDivider
import dev.kosuke.kitbag.theme.FormMenuRow
import dev.kosuke.kitbag.theme.FormRow
import dev.kosuke.kitbag.theme.FormSection
import dev.kosuke.kitbag.theme.FormSheet
import dev.kosuke.kitbag.theme.FormTextField
import dev.kosuke.kitbag.theme.FormToggleRow
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.blockColor
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

/** Makes a new term or changes one: the year and season, the heading of the printed page and the dates. */
@Composable
fun TermEditorDialog(
    existing: Timetable?,
    existingTerms: List<Timetable>,
    defaultYear: Int,
    onSave: (Timetable) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    /** Whether a new term is one entered for its grades: a past one, with no dates to start with. */
    gradesOnly: Boolean = false,
) {
    val colors = LocalKitbagColors.current
    val context = LocalContext.current
    val thisSeason = remember { seasonOfMonth(java.time.LocalDate.now().monthValue) }
    var year by remember { mutableStateOf(existing?.year ?: defaultYear) }
    var season by remember { mutableStateOf(existing?.season ?: if (gradesOnly) Season.FALL else thisSeason) }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var hasDates by remember { mutableStateOf(existing?.hasDates ?: !gradesOnly) }
    var startDate by remember { mutableStateOf(existing?.startDate ?: season.defaultDates(year).first) }
    var endDate by remember { mutableStateOf(existing?.endDate ?: season.defaultDates(year).second) }
    var copyFrom by remember { mutableStateOf<Timetable?>(null) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val dateOrderError = hasDates && endDate < startDate

    fun save() {
        onSave(
            Timetable(
                id = existing?.id ?: UUID.randomUUID(),
                title = title.trim(),
                year = year,
                season = season,
                startDate = startDate.takeIf { hasDates },
                endDate = endDate.takeIf { hasDates },
                courses = copyFrom?.let { TimetableLibrary().continuing(it) } ?: existing?.courses.orEmpty(),
                gradeScaleID = existing?.gradeScaleID,
                countsInCumulativeGPA = existing?.countsInCumulativeGPA ?: true,
                gradesOnly = existing?.gradesOnly ?: gradesOnly,
            ),
        )
    }

    FormSheet(
        title = stringResource(if (existing == null) R.string.term_new_title else R.string.term_edit_title),
        cancelLabel = stringResource(R.string.action_cancel),
        onCancel = onDismiss,
        confirmLabel = stringResource(R.string.action_save),
        onConfirm = ::save,
        confirmEnabled = !dateOrderError,
    ) {
        FormSection {
            FormRow(label = stringResource(R.string.term_year)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (year > 2000) year -= 1 }) {
                        Icon(Icons.Rounded.Remove, stringResource(R.string.term_year_previous), tint = colors.accent)
                    }
                    Text(year.toString(), fontSize = 16.sp)
                    IconButton(onClick = { if (year < 2100) year += 1 }) {
                        Icon(Icons.Rounded.Add, stringResource(R.string.term_year_next), tint = colors.accent)
                    }
                }
            }
            FormDivider()
            FormMenuRow(
                label = stringResource(R.string.term_season),
                options = Season.entries,
                selected = season,
                optionLabel = { stringResource(it.labelRes) },
                onSelect = { season = it },
            )
            FormDivider()
            FormTextField(
                value = title,
                onValueChange = { title = it },
                // Left empty, the page is headed by the term's name, in whatever language the app is shown in.
                placeholder = Timetable(year = year, season = season).pageHeading(context),
                accessibilityLabel = stringResource(R.string.term_heading_label),
            )
        }

        FormSection(
            footer = {
                Text(stringResource(R.string.term_dates_footer), fontSize = 13.sp, color = colors.inkSecondary)
            },
        ) {
            FormToggleRow(
                label = stringResource(R.string.term_set_dates),
                checked = hasDates,
                onCheckedChange = { hasDates = it },
            )
            if (hasDates) {
                FormDivider()
                FormRow(label = stringResource(R.string.term_first_day), onClick = { pickingStart = true }) {
                    Text(startDate.displayText(), color = colors.accent)
                }
                FormDivider()
                FormRow(label = stringResource(R.string.term_last_day), onClick = { pickingEnd = true }) {
                    Text(endDate.displayText(), color = colors.accent)
                }
                if (dateOrderError) {
                    Text(
                        text = stringResource(R.string.term_date_order_error),
                        fontSize = 13.sp,
                        color = colors.danger,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }

        if (existing == null && existingTerms.isNotEmpty()) {
            FormSection(
                footer = {
                    Text(stringResource(R.string.term_copy_footer), fontSize = 13.sp, color = colors.inkSecondary)
                },
            ) {
                FormMenuRow(
                    label = stringResource(R.string.term_copy_from),
                    options = listOf<Timetable?>(null) + existingTerms,
                    selected = copyFrom,
                    optionLabel = { it?.termName(context) ?: stringResource(R.string.term_copy_nothing) },
                    onSelect = { copyFrom = it },
                )
            }
        }

        if (onDelete != null) {
            FormSection {
                DeleteRow(stringResource(R.string.term_delete)) { confirmDelete = true }
            }
        }
    }

    if (pickingStart) {
        KitbagDatePickerDialog(
            initial = startDate,
            onPicked = {
                startDate = it
                pickingStart = false
            },
            onDismiss = { pickingStart = false },
        )
    }
    if (pickingEnd) {
        KitbagDatePickerDialog(
            initial = endDate,
            onPicked = {
                endDate = it
                pickingEnd = false
            },
            onDismiss = { pickingEnd = false },
        )
    }
    if (confirmDelete && onDelete != null) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.term_delete_confirm),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

private data class MeetingDraft(
    val id: UUID = UUID.randomUUID(),
    val kind: String = "LEC",
    val section: String = "",
    val days: Set<Weekday> = setOf(Weekday.MONDAY),
    val start: TimeOfDay = TimeOfDay.of(9, 0),
    val end: TimeOfDay = TimeOfDay.of(9, 50),
    val location: String = "",
    val instructor: String = "",
) {
    val isValid: Boolean get() = days.isNotEmpty() && end > start
}

private fun Meeting.draft() = MeetingDraft(id, kind, section, days.toSet(), start, end, location, instructor)

private fun MeetingDraft.meeting() = Meeting(
    id = id,
    kind = kind.trim(),
    section = section.trim(),
    days = days.sorted(),
    start = start,
    end = end,
    location = location.trim(),
    instructor = instructor.trim(),
)

/** Makes a new course or changes one: its code and title, credits, color and weekly classes. */
@Composable
fun CourseEditorDialog(
    existing: Course?,
    /** The color a new course starts with: one the term does not use yet. */
    newColor: CourseColor,
    onSave: (Course) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    var code by remember { mutableStateOf(existing?.code.orEmpty()) }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var creditsText by remember { mutableStateOf(existing?.credits?.let(::creditsText).orEmpty()) }
    var color by remember { mutableStateOf(existing?.color ?: newColor) }
    var meetings by remember { mutableStateOf(existing?.meetings?.map { it.draft() }.orEmpty()) }
    var picking by remember { mutableStateOf<Pair<UUID, Boolean>?>(null) } // meeting, whether its start
    var confirmDelete by remember { mutableStateOf(false) }

    val credits = creditsText.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
    val creditsValid = creditsText.isBlank() || credits != null
    val canSave = code.isNotBlank() && creditsValid && meetings.all { it.isValid }

    fun change(id: UUID, change: (MeetingDraft) -> MeetingDraft) {
        meetings = meetings.map { if (it.id == id) change(it) else it }
    }

    fun save() {
        onSave(
            Course(
                id = existing?.id ?: UUID.randomUUID(),
                code = code.trim(),
                title = title.trim(),
                color = color,
                meetings = meetings.map { it.meeting() },
                credits = credits,
                grade = existing?.grade,
                gpaMode = existing?.gpaMode ?: dev.kosuke.kitbag.core.GPAMode.COUNTED,
            ),
        )
    }

    FormSheet(
        title = stringResource(if (existing == null) R.string.course_new_title else R.string.course_edit_title),
        cancelLabel = stringResource(R.string.action_cancel),
        onCancel = onDismiss,
        confirmLabel = stringResource(R.string.action_save),
        onConfirm = ::save,
        confirmEnabled = canSave,
    ) {
        FormSection {
            FormTextField(
                value = code,
                onValueChange = { code = it },
                placeholder = stringResource(R.string.course_code_placeholder),
                accessibilityLabel = stringResource(R.string.course_code),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            )
            FormDivider()
            FormTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = stringResource(R.string.course_title),
            )
            FormDivider()
            FormTextField(
                value = creditsText,
                onValueChange = { creditsText = it },
                placeholder = stringResource(R.string.course_credits),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }

        FormSection(header = stringResource(R.string.course_colour)) {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 8.dp)) {
                for (option in CourseColor.entries) {
                    val chosen = option == color
                    val name = option.name.lowercase().replaceFirstChar { it.uppercase() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .selectable(selected = chosen, role = Role.RadioButton) { color = option }
                            .semantics { contentDescription = name },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(option.blockColor(colors.isDark))
                                .border(0.5.dp, colors.ink.copy(alpha = 0.3f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (chosen) Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        for (draft in meetings) {
            FormSection(
                header = draft.meeting().label.ifEmpty { stringResource(R.string.course_class_heading) },
            ) {
                Row {
                    FormTextField(
                        value = draft.kind,
                        onValueChange = { value -> change(draft.id) { it.copy(kind = value) } },
                        placeholder = stringResource(R.string.course_meeting_kind),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.weight(1f),
                    )
                    FormTextField(
                        value = draft.section,
                        onValueChange = { value -> change(draft.id) { it.copy(section = value) } },
                        placeholder = stringResource(R.string.course_meeting_section),
                        modifier = Modifier.weight(1f),
                    )
                }
                FormDivider()
                DayToggles(draft.days) { days -> change(draft.id) { it.copy(days = days) } }
                FormDivider()
                FormRow(
                    label = stringResource(R.string.course_meeting_starts),
                    onClick = { picking = draft.id to true },
                ) {
                    Text(draft.start.displayText(LocalContext.current), color = colors.accent)
                }
                FormDivider()
                FormRow(
                    label = stringResource(R.string.course_meeting_ends),
                    onClick = { picking = draft.id to false },
                ) {
                    Text(draft.end.displayText(LocalContext.current), color = colors.accent)
                }
                FormDivider()
                FormTextField(
                    value = draft.location,
                    onValueChange = { value -> change(draft.id) { it.copy(location = value) } },
                    placeholder = stringResource(R.string.course_meeting_location),
                )
                FormDivider()
                FormTextField(
                    value = draft.instructor,
                    onValueChange = { value -> change(draft.id) { it.copy(instructor = value) } },
                    placeholder = stringResource(R.string.course_meeting_instructor),
                )
                val error = when {
                    draft.days.isEmpty() -> R.string.course_meeting_day_error
                    draft.end <= draft.start -> R.string.course_meeting_time_error
                    else -> null
                }
                if (error != null) {
                    Text(
                        text = stringResource(error),
                        fontSize = 13.sp,
                        color = colors.danger,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                FormDivider()
                DeleteRow(stringResource(R.string.course_delete_class)) {
                    meetings = meetings.filterNot { it.id == draft.id }
                }
            }
        }

        FormSection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { meetings = meetings + MeetingDraft() }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.accent)
                Text(stringResource(R.string.course_add_class), fontSize = 16.sp, color = colors.accent)
            }
        }

        if (onDelete != null) {
            FormSection {
                DeleteRow(stringResource(R.string.course_delete)) { confirmDelete = true }
            }
        }
    }

    picking?.let { (id, isStart) ->
        val draft = meetings.firstOrNull { it.id == id } ?: return@let
        KitbagTimePickerDialog(
            initial = if (isStart) draft.start else draft.end,
            onPicked = { time ->
                change(id) { if (isStart) it.copy(start = time) else it.copy(end = time) }
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
    if (confirmDelete && onDelete != null) {
        ConfirmDeleteDialog(
            title = stringResource(R.string.course_delete_confirm),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** The seven days of the week side by side, each switched on or off. */
@Composable
private fun DayToggles(days: Set<Weekday>, onChange: (Set<Weekday>) -> Unit) {
    val colors = LocalKitbagColors.current
    val locale = Locale.getDefault()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (day in Weekday.entries) {
            val isOn = day in days
            val full = day.toJavaDayOfWeek().getDisplayName(TextStyle.FULL, locale)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isOn) colors.accent else colors.ink.copy(alpha = 0.07f))
                    .toggleable(value = isOn, role = Role.Checkbox) { onChange(if (it) days + day else days - day) }
                    .semantics { contentDescription = full },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = day.toJavaDayOfWeek().getDisplayName(TextStyle.SHORT, locale),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isOn) colors.onAccent else colors.ink,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun DeleteRow(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, fontSize = 16.sp, color = LocalKitbagColors.current.danger)
    }
}

@Composable
private fun ConfirmDeleteDialog(title: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.action_delete), color = LocalKitbagColors.current.danger)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KitbagDatePickerDialog(
    initial: LocalDate,
    onPicked: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        onPicked(LocalDate.from(Instant.ofEpochMilli(millis), ZoneOffset.UTC))
                    } else {
                        onDismiss()
                    }
                },
            ) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    ) {
        DatePicker(state = state)
    }
}

private fun creditsText(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
