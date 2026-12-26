package dev.kosuke.kitbag.gpa

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.CourseColor
import dev.kosuke.kitbag.core.GPAMode
import dev.kosuke.kitbag.core.GradeScale
import dev.kosuke.kitbag.theme.FormDivider
import dev.kosuke.kitbag.theme.FormMenuRow
import dev.kosuke.kitbag.theme.FormSection
import dev.kosuke.kitbag.theme.FormSheet
import dev.kosuke.kitbag.theme.FormTextField
import dev.kosuke.kitbag.theme.LocalKitbagColors
import java.util.UUID

/**
 * A course for the GPA: its code, credits, grade, and how it counts. The timetable's courses and the ones entered only for
 * their grades are the same thing, so this edits either.
 */
@Composable
internal fun GpaCourseEditorDialog(
    existingCourse: Course?,
    scale: GradeScale,
    onSave: (Course) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    var code by remember { mutableStateOf(existingCourse?.code.orEmpty()) }
    var title by remember { mutableStateOf(existingCourse?.title.orEmpty()) }
    var credits by remember { mutableStateOf(existingCourse?.credits?.let(::creditsText).orEmpty()) }
    var grade by remember { mutableStateOf(existingCourse?.grade) }
    var mode by remember { mutableStateOf(existingCourse?.gpaMode ?: GPAMode.COUNTED) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun save() {
        onSave(
            Course(
                id = existingCourse?.id ?: UUID.randomUUID(),
                code = code.trim(),
                title = title.trim(),
                color = existingCourse?.color ?: CourseColor.LAVENDER,
                meetings = existingCourse?.meetings.orEmpty(),
                credits = parseCredits(credits),
                grade = grade,
                gpaMode = mode,
            ),
        )
    }

    FormSheet(
        title = if (existingCourse == null) stringResource(R.string.course_new_title) else existingCourse.code,
        cancelLabel = stringResource(R.string.action_cancel),
        onCancel = onDismiss,
        confirmLabel = stringResource(R.string.action_save),
        onConfirm = ::save,
        confirmEnabled = code.isNotBlank() && (credits.isBlank() || parseCredits(credits) != null),
    ) {
        FormSection {
            FormTextField(
                value = code,
                onValueChange = { code = it },
                placeholder = stringResource(R.string.course_code),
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
                value = credits,
                onValueChange = { credits = it },
                placeholder = stringResource(R.string.course_credits),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
        FormSection(
            footer = {
                Text(stringResource(R.string.gpa_mode_footer), fontSize = 13.sp, color = colors.inkSecondary)
            },
        ) {
            FormMenuRow(
                label = stringResource(R.string.course_grade),
                options = listOf<String?>(null) + scale.grades.map { it.label },
                selected = grade,
                optionLabel = { it ?: stringResource(R.string.course_not_graded) },
                onSelect = { grade = it },
            )
            FormDivider()
            FormMenuRow(
                label = stringResource(R.string.gpa_in_gpa_label),
                options = GPAMode.entries,
                selected = mode,
                optionLabel = {
                    stringResource(
                        when (it) {
                            GPAMode.COUNTED -> R.string.gpa_mode_counted
                            GPAMode.EXCLUDED -> R.string.gpa_mode_excluded
                            GPAMode.PASS_FAIL -> R.string.gpa_mode_pass_fail
                        },
                    )
                },
                onSelect = { mode = it },
            )
        }
        if (onDelete != null) {
            FormSection(
                footer = if (existingCourse?.meetings.isNullOrEmpty()) {
                    null
                } else {
                    {
                        Text(
                            text = stringResource(R.string.gpa_course_delete_timetable_note),
                            fontSize = 13.sp,
                            color = colors.inkSecondary,
                        )
                    }
                },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { confirmDelete = true }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(stringResource(R.string.course_delete), fontSize = 16.sp, color = colors.danger)
                }
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.course_delete_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                ) {
                    Text(stringResource(R.string.action_delete), color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
