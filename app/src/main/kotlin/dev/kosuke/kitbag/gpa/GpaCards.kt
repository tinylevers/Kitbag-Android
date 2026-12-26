package dev.kosuke.kitbag.gpa

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RemoveCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.GPA
import dev.kosuke.kitbag.core.GPAMode
import dev.kosuke.kitbag.core.GradeScale
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.theme.strongColor
import java.util.Locale
import java.util.UUID

internal fun gpaText(value: Double): String = String.format(Locale.ROOT, "%.2f", value)

/** Up to two decimals, and none for a whole number. */
internal fun creditsText(credits: Double): String =
    String.format(Locale.ROOT, "%.2f", credits).trimEnd('0').trimEnd('.')

internal fun parseCredits(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }

internal val GradeScale.topPoints: Double get() = grades.mapNotNull { it.points }.maxOrNull() ?: 4.0

/** The grades that count in a GPA: the ones with points. */
internal val GradeScale.countedGrades: List<String> get() = grades.filter { it.points != null }.map { it.label }

/** The GPA of every term that counts, large, with a bar showing how near the top of the scale it is. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CumulativeCard(result: GPA.Result?, earnedCredits: Double, top: Double) {
    val colors = LocalKitbagColors.current
    val titleFont = LocalKitbagTitleFont.current
    ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeading(title = stringResource(R.string.gpa_cumulative_heading))
            Text(
                text = result?.let { gpaText(it.gpa) } ?: "–",
                fontFamily = titleFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 56.sp,
                lineHeight = 62.sp,
                color = if (result != null) colors.ink else colors.inkSecondary,
            )
            if (result != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(colors.ink.copy(alpha = 0.1f))
                        .clearAndSetSemantics {},
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((result.gpa / top).coerceIn(0.0, 1.0).toFloat())
                            .fillMaxHeight()
                            .background(colors.accent, CircleShape),
                    )
                }
                // One under the other when large text leaves no room for both.
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.gpa_credits_counted_fmt, gpaText(result.credits)),
                        fontSize = 13.sp,
                        color = colors.inkSecondary,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                    Text(
                        text = stringResource(R.string.gpa_credits_earned_fmt, gpaText(earnedCredits)),
                        fontSize = 13.sp,
                        color = colors.inkSecondary,
                    )
                }
            } else {
                Text(stringResource(R.string.gpa_empty_hint), fontSize = 13.sp, color = colors.inkSecondary)
            }
        }
    }
}

/** A grade in a capsule that opens the choices. */
@Composable
internal fun GradeMenu(
    selected: String?,
    options: List<String>,
    noneLabel: String,
    description: String,
    onSelect: (String?) -> Unit,
    tinted: Boolean = false,
) {
    val colors = LocalKitbagColors.current
    var open by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clickable(onClickLabel = description) { open = true }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .background(
                    if (tinted) colors.accent.copy(alpha = 0.15f) else colors.ink.copy(alpha = 0.08f),
                    CircleShape,
                )
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selected ?: "–",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.widthIn(min = 28.dp),
            )
            Icon(Icons.Rounded.UnfoldMore, contentDescription = null, modifier = Modifier.size(16.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(noneLabel) },
                onClick = {
                    open = false
                    onSelect(null)
                },
            )
            for (option in options) {
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun CourseDot(course: Course) {
    Box(
        Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(course.color.strongColor()),
    )
}

/** One term: its name, note and GPA, and its courses with their grades. */
@Composable
internal fun TermCard(
    term: Timetable,
    name: String,
    note: String?,
    result: GPA.Result?,
    grades: List<String>,
    onAddCourse: () -> Unit,
    onPickScale: () -> Unit,
    onToggleCounts: () -> Unit,
    onEditTerm: () -> Unit,
    onOpenCourse: (Course) -> Unit,
    onSetGrade: (Course, String?) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val titleFont = LocalKitbagTitleFont.current
    var showMenu by remember(term.id) { mutableStateOf(false) }
    ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(name, fontFamily = titleFont, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    if (note != null) Text(note, fontSize = 12.sp, color = colors.inkSecondary)
                }
                Text(
                    text = result?.let { gpaText(it.gpa) } ?: "–",
                    fontFamily = titleFont,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (result != null) colors.ink else colors.inkSecondary,
                )
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = stringResource(R.string.gpa_term_options),
                            tint = colors.inkSecondary,
                        )
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        fun choose(action: () -> Unit) {
                            showMenu = false
                            action()
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.timetable_add_course)) },
                            onClick = { choose(onAddCourse) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gpa_scale_for_term)) },
                            onClick = { choose(onPickScale) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gpa_count_in_cumulative)) },
                            trailingIcon = if (term.countsInCumulativeGPA) {
                                { Icon(Icons.Rounded.Check, contentDescription = null) }
                            } else {
                                null
                            },
                            onClick = { choose(onToggleCounts) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gpa_edit_term_menu)) },
                            onClick = { choose(onEditTerm) },
                        )
                    }
                }
            }
            Column {
                for (course in term.courses) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onOpenCourse(course) }
                                .heightIn(min = 44.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CourseDot(course)
                            Text(
                                text = course.code.ifBlank { course.title },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            val credits = course.credits
                            if (credits != null) {
                                Text(creditsText(credits), fontSize = 12.sp, color = colors.inkSecondary)
                            } else {
                                Text(stringResource(R.string.gpa_add_credits), fontSize = 12.sp, color = colors.warning)
                            }
                            if (course.gpaMode != GPAMode.COUNTED) {
                                Icon(
                                    imageVector = if (course.gpaMode == GPAMode.EXCLUDED) {
                                        Icons.Rounded.DoNotDisturbOn
                                    } else {
                                        Icons.Rounded.LocalParking
                                    },
                                    contentDescription = stringResource(
                                        if (course.gpaMode == GPAMode.EXCLUDED) {
                                            R.string.gpa_mode_excluded
                                        } else {
                                            R.string.gpa_mode_pass_fail
                                        },
                                    ),
                                    tint = colors.inkSecondary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        GradeMenu(
                            selected = course.grade,
                            options = grades,
                            noneLabel = stringResource(R.string.course_not_graded),
                            description = stringResource(
                                R.string.gpa_grade_of_fmt,
                                course.code.ifBlank { course.title },
                            ),
                            onSelect = { onSetGrade(course, it) },
                        )
                    }
                }
            }
            if (term.courses.isEmpty()) {
                Text(stringResource(R.string.gpa_no_courses_term), fontSize = 13.sp, color = colors.inkSecondary)
            }
        }
    }
}

/** A course that is only imagined: credits and a grade, in no term. */
internal data class HypotheticalCourse(
    val id: UUID = UUID.randomUUID(),
    val credits: Double,
    val grade: String,
)

/** What the GPA would come to with grades imagined for open courses, courses imagined, and courses left out. */
@Composable
internal fun WhatIfCard(
    open: List<Pair<Timetable, Course>>,
    graded: List<Pair<Timetable, Course>>,
    termName: (Timetable) -> String,
    gradesFor: (Timetable) -> List<String>,
    newGrades: List<String>,
    imagined: Map<UUID, String>,
    onImagine: (UUID, String?) -> Unit,
    hypothetical: List<HypotheticalCourse>,
    onAddHypothetical: (HypotheticalCourse) -> Unit,
    onRemoveHypothetical: (HypotheticalCourse) -> Unit,
    leftOut: Set<UUID>,
    onLeaveOut: (UUID, Boolean) -> Unit,
    now: GPA.Result?,
    projected: GPA.Result?,
    onStartOver: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    var creditsField by rememberSaveable { mutableStateOf("") }
    var newGrade by rememberSaveable { mutableStateOf<String?>(null) }
    var showsGraded by rememberSaveable { mutableStateOf(false) }

    ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeading(title = stringResource(R.string.gpa_what_if_heading))
            if (open.isNotEmpty()) {
                Text(stringResource(R.string.gpa_what_if_open_hint), fontSize = 13.sp, color = colors.inkSecondary)
                for ((term, course) in open) {
                    val code = course.code.ifBlank { course.title }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CourseDot(course)
                        Text(code, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = termName(term),
                            fontSize = 12.sp,
                            color = colors.inkSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        GradeMenu(
                            selected = imagined[course.id],
                            options = gradesFor(term),
                            noneLabel = stringResource(R.string.gpa_no_grade),
                            description = stringResource(R.string.gpa_grade_of_fmt, code),
                            onSelect = { onImagine(course.id, it) },
                            tinted = true,
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.rule)
            Text(
                text = stringResource(R.string.gpa_what_if_hypothetical_hint),
                fontSize = 13.sp,
                color = colors.inkSecondary,
            )
            for (course in hypothetical) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.gpa_credits_count_fmt, creditsText(course.credits)),
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(course.grade, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    IconButton(onClick = { onRemoveHypothetical(course) }) {
                        Icon(
                            imageVector = Icons.Rounded.RemoveCircle,
                            contentDescription = stringResource(R.string.action_remove),
                            tint = colors.inkSecondary,
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = creditsField,
                    onValueChange = { creditsField = it },
                    placeholder = { Text(stringResource(R.string.course_credits), maxLines = 1) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.width(112.dp),
                )
                GradeMenu(
                    selected = newGrade,
                    options = newGrades,
                    noneLabel = stringResource(R.string.gpa_no_grade),
                    description = stringResource(R.string.course_grade),
                    onSelect = { newGrade = it },
                    tinted = true,
                )
                Spacer(Modifier.weight(1f))
                val credits = parseCredits(creditsField)
                TextButton(
                    onClick = {
                        val grade = newGrade
                        if (credits != null && grade != null) {
                            onAddHypothetical(HypotheticalCourse(credits = credits, grade = grade))
                            creditsField = ""
                        }
                    },
                    enabled = credits != null && newGrade != null,
                ) {
                    Icon(Icons.Rounded.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_add))
                }
            }

            if (graded.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showsGraded = !showsGraded }
                        .heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.gpa_leave_courses_out),
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (showsGraded) {
                            Icons.Rounded.KeyboardArrowDown
                        } else {
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight
                        },
                        contentDescription = null,
                        tint = colors.accent,
                    )
                }
                if (showsGraded) {
                    for ((term, course) in graded) {
                        val included = course.id !in leftOut
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onLeaveOut(course.id, included) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(course.code.ifBlank { course.title }, fontSize = 15.sp)
                            Text(
                                text = termName(term),
                                fontSize = 12.sp,
                                color = colors.inkSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(checked = included, onCheckedChange = { onLeaveOut(course.id, !it) })
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.rule)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(stringResource(R.string.gpa_now_label), fontSize = 12.sp, color = colors.inkSecondary)
                    Text(now?.let { gpaText(it.gpa) } ?: "–", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.weight(1f))
                if (now != null && projected != null) {
                    val up = projected.gpa >= now.gpa
                    Icon(
                        imageVector = if (up) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription = null,
                        tint = if (up) colors.success else colors.danger,
                    )
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.gpa_what_if_heading), fontSize = 12.sp, color = colors.inkSecondary)
                    Text(projected?.let { gpaText(it.gpa) } ?: "–", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (imagined.isNotEmpty() || hypothetical.isNotEmpty() || leftOut.isNotEmpty()) {
                TextButton(onClick = onStartOver) {
                    Text(stringResource(R.string.gpa_start_over), color = colors.danger)
                }
            }
        }
    }
}

/** What the next credits must average to reach a target GPA, and the lowest grade that does it. */
@Composable
internal fun TargetCard(
    now: GPA.Result?,
    openCredits: Double,
    scale: GradeScale,
    target: Double,
    onTargetChange: (Double) -> Unit,
    plannedText: String,
    onPlannedChange: (String) -> Unit,
) {
    val colors = LocalKitbagColors.current
    val planned = parseCredits(plannedText) ?: openCredits
    val needed = GPA.requiredAverage(now, planned, target)
    ThemedCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionHeading(title = stringResource(R.string.gpa_target_heading))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.gpa_target_label), fontSize = 16.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { onTargetChange((target - 0.05).coerceAtLeast(0.0)) }) {
                    Icon(Icons.Rounded.Remove, stringResource(R.string.gpa_target_lower), tint = colors.accent)
                }
                Text(gpaText(target), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = { onTargetChange((target + 0.05).coerceAtMost(scale.topPoints)) }) {
                    Icon(Icons.Rounded.Add, stringResource(R.string.gpa_target_raise), tint = colors.accent)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.gpa_planned_credits), fontSize = 16.sp, modifier = Modifier.weight(1f))
                OutlinedTextField(
                    value = plannedText,
                    onValueChange = onPlannedChange,
                    placeholder = { Text(gpaText(openCredits)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.width(112.dp),
                )
            }
            when {
                needed == null -> Text(
                    text = stringResource(R.string.gpa_target_enter_credits),
                    fontSize = 13.sp,
                    color = colors.inkSecondary,
                )
                needed > scale.topPoints + 1e-9 -> Text(
                    text = stringResource(R.string.gpa_target_out_of_reach),
                    fontSize = 15.sp,
                    color = colors.danger,
                )
                needed <= 0.0 -> Text(
                    text = stringResource(R.string.gpa_target_already_safe),
                    fontSize = 15.sp,
                    color = colors.success,
                )
                else -> {
                    Text(
                        text = stringResource(R.string.gpa_target_needs_avg_fmt, gpaText(needed)),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    GPA.lowestGrade(needed, scale)?.let {
                        Text(
                            text = stringResource(R.string.gpa_target_lowest_grade_fmt, it),
                            fontSize = 13.sp,
                            color = colors.inkSecondary,
                        )
                    }
                }
            }
        }
    }
}
