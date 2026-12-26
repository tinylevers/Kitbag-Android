package dev.kosuke.kitbag.timetable

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.CourseColor
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Meeting
import dev.kosuke.kitbag.core.Season
import dev.kosuke.kitbag.core.TimeOfDay
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.core.Weekday
import dev.kosuke.kitbag.gpa.GradeScaleStore
import dev.kosuke.kitbag.home.ModuleTopBar
import dev.kosuke.kitbag.support.ShareHelper
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.theme.strongColor
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID
import dev.kosuke.kitbag.support.displayText

/**
 * Full Timetable management module: multi-term switcher, A4 preview & zoom viewer,
 * PDF export (FileProvider share + SAF save), term/course editors, and SAF JSON import/export.
 */
@Composable
fun TimetableScreen(
    store: TimetableStore,
    gradeScaleStore: GradeScaleStore,
    now: Instant,
    modifier: Modifier = Modifier,
    zone: ZoneId = ZoneId.systemDefault(),
    initialCourseId: UUID? = null,
    onConsumeInitialCourse: () -> Unit = {},
) {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    val library by store.library.collectAsState()
    val setAsideNotice by store.setAsideUnreadableFile.collectAsState()
    val saveFailedNotice by store.lastSaveFailed.collectAsState()

    val orderedTerms = remember(library) { library.ordered }
    val activeTerm = remember(library, now, zone) { library.active(now, zone) }
    var selectedTermId by remember { mutableStateOf(activeTerm?.id ?: orderedTerms.firstOrNull()?.id) }

    LaunchedEffect(orderedTerms, activeTerm) {
        val currentExists = selectedTermId != null && orderedTerms.any { it.id == selectedTermId }
        if (!currentExists) {
            selectedTermId = activeTerm?.id ?: orderedTerms.firstOrNull()?.id
        }
    }

    val selectedTerm = orderedTerms.firstOrNull { it.id == selectedTermId } ?: orderedTerms.firstOrNull()

    var showMenu by remember { mutableStateOf(false) }
    var showZoomViewer by remember { mutableStateOf(false) }
    var showPdfChoiceDialog by remember { mutableStateOf(false) }
    var showExportFailedDialog by remember { mutableStateOf(false) }
    var showImportFailedDialog by remember { mutableStateOf(false) }
    var editingTerm by remember { mutableStateOf<Timetable?>(null) }
    var creatingNewTerm by remember { mutableStateOf(false) }
    var detailCoursePair by remember { mutableStateOf<Pair<UUID, UUID>?>(null) } // termId to courseId
    var editingCourseState by remember { mutableStateOf<Pair<UUID, Course?>?>(null) } // termId to course?

    LaunchedEffect(initialCourseId) {
        if (initialCourseId != null) {
            val owningTerm = store.termForCourse(initialCourseId)
            if (owningTerm != null) {
                selectedTermId = owningTerm.id
                detailCoursePair = owningTerm.id to initialCourseId
            }
            onConsumeInitialCourse()
        }
    }

    val notesLegendHeading = stringResource(R.string.timetable_notes_legend)
    val untitledTermLabel = stringResource(R.string.timetable_untitled_term)

    fun termDisplayTitle(term: Timetable): String = term.title.ifBlank { untitledTermLabel }

    val selectedPdfHeading = selectedTerm?.let {
        stringResource(R.string.timetable_page_heading_fmt, termDisplayTitle(it))
    } ?: ""

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        val term = selectedTerm ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = ShareHelper.writeUriStream(context, uri) { out ->
            TimetablePdfRenderer.writeA4Pdf(
                timetable = term,
                pageHeading = selectedPdfHeading,
                notesLegendHeading = notesLegendHeading,
                outputStream = out,
            )
        }
        if (!ok) {
            showExportFailedDialog = true
        }
    }

    val createJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val term = selectedTerm ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = ShareHelper.writeUriBytes(context, uri, term.fileData())
        if (!ok) {
            showExportFailedDialog = true
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val bytes = ShareHelper.readUriBytes(context, uri)
            if (bytes == null) {
                showImportFailedDialog = true
                return@rememberLauncherForActivityResult
            }
            val importedId = store.importJsonBytes(bytes)
            selectedTermId = importedId
        } catch (_: Exception) {
            showImportFailedDialog = true
        }
    }

    fun sharePdf(term: Timetable, pageHeading: String) {
        try {
            val fileName = "${termDisplayTitle(term)}-timetable.pdf"
            val outFile = ShareHelper.writeExportFile(
                context = context,
                fileName = fileName,
                fallbackName = "timetable.pdf",
            ) { out ->
                TimetablePdfRenderer.writeA4Pdf(
                    timetable = term,
                    pageHeading = pageHeading,
                    notesLegendHeading = notesLegendHeading,
                    outputStream = out,
                )
            }
            if (!ShareHelper.shareFile(context, outFile, "application/pdf", pageHeading)) {
                showExportFailedDialog = true
            }
        } catch (_: Exception) {
            showExportFailedDialog = true
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ModuleTopBar(
            title = stringResource(R.string.module_timetable),
            actions = {
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.timetable_options),
                        )
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.timetable_new_term)) },
                            onClick = {
                                showMenu = false
                                creatingNewTerm = true
                            },
                        )
                        if (selectedTerm != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.timetable_edit_term_menu)) },
                                onClick = {
                                    showMenu = false
                                    editingTerm = selectedTerm
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.timetable_export_pdf)) },
                                onClick = {
                                    showMenu = false
                                    showPdfChoiceDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.timetable_export_file)) },
                                onClick = {
                                    showMenu = false
                                    val safeBase = ShareHelper.sanitizeFileName(
                                        "${selectedTerm.termName(context)}.json",
                                        fallback = "timetable.json",
                                    )
                                    createJsonLauncher.launch(safeBase)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.timetable_import_file)) },
                            onClick = {
                                showMenu = false
                                importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                        )
                    }
                }
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (setAsideNotice) {
                NoticeCard(
                    message = stringResource(R.string.timetable_unreadable_notice),
                    isError = true,
                    onDismiss = store::dismissUnreadableNotice,
                )
            }
            if (saveFailedNotice) {
                NoticeCard(
                    message = stringResource(R.string.timetable_save_failed_notice),
                    isError = true,
                    onDismiss = store::dismissSaveFailedNotice,
                )
            }

            if (orderedTerms.isEmpty() || selectedTerm == null) {
                ThemedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.timetable_empty_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.ink,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.timetable_empty_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { creatingNewTerm = true }) {
                            Text(stringResource(R.string.timetable_add_term))
                        }
                        OutlinedButton(
                            onClick = {
                                importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                        ) {
                            Text(stringResource(R.string.timetable_import_file))
                        }
                    }
                }
            } else {
                // Term selector chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (term in orderedTerms) {
                        val isSelected = term.id == selectedTerm.id
                        val isCurrent = activeTerm?.id == term.id
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedTermId = term.id
                                store.setPreferredTerm(term.id)
                            },
                            label = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = termDisplayTitle(term),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (isCurrent) {
                                        Surface(
                                            color = colors.accentSoft,
                                            contentColor = colors.accent,
                                            shape = RoundedCornerShape(999.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.timetable_current_badge),
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }
                }

                // Term summary card
                val today = LocalDate.from(now, zone)
                val weekNum = selectedTerm.weekNumber(today)
                val totalWeeks = selectedTerm.totalWeeks()
                val creditsSum = selectedTerm.totalCredits
                val summaryLine = if (creditsSum > 0.0) {
                    stringResource(
                        R.string.timetable_summary_courses_credits_fmt,
                        selectedTerm.courses.size,
                        formatCredits(creditsSum),
                    )
                } else {
                    stringResource(R.string.timetable_summary_courses_fmt, selectedTerm.courses.size)
                }

                ThemedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = summaryLine,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink,
                            )
                            if (weekNum != null && totalWeeks != null) {
                                Text(
                                    text = stringResource(R.string.timetable_week_of_fmt, weekNum, totalWeeks),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accent,
                                )
                            } else if (!selectedTerm.hasDates) {
                                TextButton(
                                    onClick = { editingTerm = selectedTerm },
                                    contentPadding = PaddingValues(0.dp),
                                ) {
                                    Text(stringResource(R.string.timetable_set_dates))
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { showZoomViewer = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.ZoomIn,
                                    contentDescription = stringResource(R.string.timetable_open_large),
                                    tint = colors.accent,
                                )
                            }
                            IconButton(onClick = { editingTerm = selectedTerm }) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.term_edit_title),
                                    tint = colors.inkSecondary,
                                )
                            }
                        }
                    }
                }

                // Embedded A4 screen canvas
                if (!selectedTerm.isGradesOnly) {
                    ThemedCard(contentPadding = PaddingValues(8.dp)) {
                        TimetablePageCanvas(
                            timetable = selectedTerm,
                            style = TimetablePageStyle.SCREEN,
                            now = now,
                            zone = zone,
                            onSelectCourse = { course ->
                                detailCoursePair = selectedTerm.id to course.id
                            },
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(onClick = { showZoomViewer = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.ZoomIn,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.timetable_open_large))
                            }
                        }
                    }
                }

                // Courses list
                SectionHeading(
                    title = stringResource(R.string.timetable_courses_heading),
                    action = {
                        TextButton(onClick = { editingCourseState = selectedTerm.id to null }) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.timetable_add_course))
                        }
                    },
                )

                ThemedCard {
                    if (selectedTerm.courses.isEmpty()) {
                        Text(
                            text = stringResource(R.string.timetable_no_courses),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary,
                        )
                    } else {
                        selectedTerm.courses.forEachIndexed { index, course ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { detailCoursePair = selectedTerm.id to course.id }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(course.color.strongColor()),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = course.code.ifBlank { course.title },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val subParts = listOfNotNull(
                                        course.title.takeIf { it.isNotBlank() && course.code.isNotBlank() },
                                        course.sectionsSummary.takeIf { it.isNotBlank() },
                                    )
                                    if (subParts.isNotEmpty()) {
                                        Text(
                                            text = subParts.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (course.credits != null) {
                                    Text(
                                        text = stringResource(
                                            R.string.timetable_credits_short_fmt,
                                            formatCredits(course.credits!!),
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.inkSecondary,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                if (!course.grade.isNullOrBlank()) {
                                    Surface(
                                        color = colors.accentSoft,
                                        contentColor = colors.accent,
                                        shape = RoundedCornerShape(6.dp),
                                    ) {
                                        Text(
                                            text = course.grade!!,
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            if (index < selectedTerm.courses.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = colors.rule)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showZoomViewer && selectedTerm != null) {
        ZoomableTimetableDialog(
            timetable = selectedTerm,
            now = now,
            zone = zone,
            onSharePdf = { sharePdf(selectedTerm, selectedPdfHeading) },
            onSavePdf = {
                val safeName = ShareHelper.sanitizeFileName(
                    "${termDisplayTitle(selectedTerm)}-timetable.pdf",
                    fallback = "timetable.pdf",
                )
                createPdfLauncher.launch(safeName)
            },
            onDismiss = { showZoomViewer = false },
        )
    }

    if (showPdfChoiceDialog && selectedTerm != null) {
        AlertDialog(
            onDismissRequest = { showPdfChoiceDialog = false },
            title = { Text(stringResource(R.string.timetable_export_pdf)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            showPdfChoiceDialog = false
                            sharePdf(selectedTerm, selectedPdfHeading)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.timetable_share_pdf))
                    }
                    OutlinedButton(
                        onClick = {
                            showPdfChoiceDialog = false
                            val safeName = ShareHelper.sanitizeFileName(
                                "${termDisplayTitle(selectedTerm)}-timetable.pdf",
                                fallback = "timetable.pdf",
                            )
                            createPdfLauncher.launch(safeName)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.timetable_save_to_device))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPdfChoiceDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showExportFailedDialog) {
        AlertDialog(
            onDismissRequest = { showExportFailedDialog = false },
            title = { Text(stringResource(R.string.timetable_export_failed)) },
            confirmButton = {
                TextButton(onClick = { showExportFailedDialog = false }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }

    if (showImportFailedDialog) {
        AlertDialog(
            onDismissRequest = { showImportFailedDialog = false },
            title = { Text(stringResource(R.string.timetable_import_failed_title)) },
            text = { Text(stringResource(R.string.timetable_import_failed_message)) },
            confirmButton = {
                TextButton(onClick = { showImportFailedDialog = false }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }

    if (creatingNewTerm || editingTerm != null) {
        TermEditorDialog(
            existing = editingTerm,
            existingTerms = orderedTerms,
            defaultYear = LocalDate.from(now, zone).year,
            onSave = { saved ->
                store.upsertTerm(saved)
                selectedTermId = saved.id
                creatingNewTerm = false
                editingTerm = null
            },
            onDelete = editingTerm?.let { toDelete ->
                {
                    store.deleteTerm(toDelete.id)
                    editingTerm = null
                }
            },
            onDismiss = {
                creatingNewTerm = false
                editingTerm = null
            },
        )
    }

    detailCoursePair?.let { (termId, courseId) ->
        val term = store.term(termId)
        val course = term?.course(courseId)
        CourseDetailDialog(
            term = term,
            course = course,
            onEdit = {
                detailCoursePair = null
                if (term != null && course != null) {
                    editingCourseState = term.id to course
                }
            },
            onDelete = {
                if (term != null && course != null) {
                    store.deleteCourse(course.id, term.id)
                }
                detailCoursePair = null
            },
            onDismiss = { detailCoursePair = null },
        )
    }

    editingCourseState?.let { (initialTermId, existingCourse) ->
        CourseEditorDialog(
            initialTermId = initialTermId,
            existingCourse = existingCourse,
            terms = orderedTerms,
            gradeScaleStore = gradeScaleStore,
            onSave = { targetTermId, updatedCourse ->
                if (existingCourse == null) {
                    store.upsertCourse(updatedCourse, targetTermId)
                } else {
                    store.moveCourse(updatedCourse, initialTermId, targetTermId)
                }
                selectedTermId = targetTermId
                editingCourseState = null
            },
            onDelete = existingCourse?.let { toDelete ->
                {
                    store.deleteCourse(toDelete.id, initialTermId)
                    editingCourseState = null
                }
            },
            onDismiss = { editingCourseState = null },
        )
    }
}

@Composable
private fun NoticeCard(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    ThemedCard(
        containerColor = if (isError) colors.danger.copy(alpha = 0.12f) else colors.accentSoft,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_dismiss))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TermEditorDialog(
    existing: Timetable?,
    existingTerms: List<Timetable>,
    defaultYear: Int,
    onSave: (Timetable) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    var yearText by remember { mutableStateOf((existing?.year ?: defaultYear).toString()) }
    var season by remember { mutableStateOf(existing?.season ?: Season.SPRING) }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var titleEdited by remember { mutableStateOf(existing != null && existing.title.isNotBlank()) }
    var startDate by remember { mutableStateOf(existing?.startDate) }
    var endDate by remember { mutableStateOf(existing?.endDate) }
    var copyFromTermId by remember { mutableStateOf<UUID?>(null) }
    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val seasonLabel = seasonLabel(season)
    LaunchedEffect(yearText, season, titleEdited) {
        if (!titleEdited) {
            val y = yearText.toIntOrNull()
            title = if (y != null) "$y $seasonLabel" else seasonLabel
        }
    }

    val dateOrderError = startDate != null && endDate != null && endDate!! < startDate!!

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (existing == null) R.string.term_new_title else R.string.term_edit_title,
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = yearText,
                    onValueChange = { yearText = it.filter { ch -> ch in '0'..'9' }.take(4) },
                    label = { Text(stringResource(R.string.term_year)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.term_season),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (item in Season.entries) {
                        FilterChip(
                            selected = season == item,
                            onClick = { season = item },
                            label = { Text(seasonLabel(item)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        titleEdited = true
                    },
                    label = { Text(stringResource(R.string.term_heading_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                DateFieldRow(
                    label = stringResource(R.string.term_first_day),
                    value = startDate?.displayText(),
                    onPick = { pickingStartDate = true },
                    onClear = { startDate = null },
                )
                DateFieldRow(
                    label = stringResource(R.string.term_last_day),
                    value = endDate?.displayText(),
                    onPick = { pickingEndDate = true },
                    onClear = { endDate = null },
                )
                if (dateOrderError) {
                    Text(
                        text = stringResource(R.string.term_date_order_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                }
                Text(
                    text = stringResource(R.string.term_dates_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )

                if (existing == null && existingTerms.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.term_copy_from),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = copyFromTermId == null,
                            onClick = { copyFromTermId = null },
                            label = { Text(stringResource(R.string.term_copy_nothing)) },
                        )
                        for (candidate in existingTerms) {
                            FilterChip(
                                selected = copyFromTermId == candidate.id,
                                onClick = { copyFromTermId = candidate.id },
                                label = {
                                    Text(
                                        candidate.title.ifBlank {
                                            stringResource(R.string.timetable_untitled_term)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.term_copy_footer),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted,
                    )
                }

                if (onDelete != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(onClick = { confirmDelete = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = colors.danger,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.term_delete),
                            color = colors.danger,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !dateOrderError,
                onClick = {
                    val copiedCourses = if (existing == null && copyFromTermId != null) {
                        existingTerms.firstOrNull { it.id == copyFromTermId }?.let { source ->
                            dev.kosuke.kitbag.core.TimetableLibrary().continuing(source)
                        } ?: emptyList()
                    } else {
                        existing?.courses ?: emptyList()
                    }
                    val saved = Timetable(
                        id = existing?.id ?: UUID.randomUUID(),
                        title = title.trim(),
                        year = yearText.toIntOrNull(),
                        season = season,
                        startDate = startDate,
                        endDate = endDate,
                        courses = copiedCourses,
                        gradeScaleID = existing?.gradeScaleID,
                        countsInCumulativeGPA = existing?.countsInCumulativeGPA ?: true,
                        gradesOnly = existing?.gradesOnly ?: false,
                    )
                    onSave(saved)
                },
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )

    if (pickingStartDate) {
        KitbagDatePickerDialog(
            initial = startDate,
            onPicked = {
                startDate = it
                pickingStartDate = false
            },
            onDismiss = { pickingStartDate = false },
        )
    }
    if (pickingEndDate) {
        KitbagDatePickerDialog(
            initial = endDate ?: startDate,
            onPicked = {
                endDate = it
                pickingEndDate = false
            },
            onDismiss = { pickingEndDate = false },
        )
    }
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.term_delete_confirm)) },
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
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun DateFieldRow(
    label: String,
    value: String?,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = onPick,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = if (value != null) "$label: $value" else label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (value != null) {
            IconButton(onClick = onClear) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_remove),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KitbagDatePickerDialog(
    initial: LocalDate?,
    onPicked: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialMillis = initial?.atStartOfDay(ZoneOffset.UTC)?.toEpochMilli()
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        val picked = LocalDate.from(Instant.ofEpochMilli(millis), ZoneOffset.UTC)
                        onPicked(picked)
                    } else {
                        onDismiss()
                    }
                },
            ) {
                Text(stringResource(R.string.action_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    ) {
        DatePicker(state = state)
    }
}

@Composable
private fun CourseDetailDialog(
    term: Timetable?,
    course: Course?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    var confirmDelete by remember { mutableStateOf(false) }
    val locale = Locale.getDefault()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            if (course == null) {
                Text(stringResource(R.string.course_missing))
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(course.color.strongColor()),
                    )
                    Text(
                        text = course.code.ifBlank { course.title },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        text = {
            if (course == null) {
                Text(stringResource(R.string.course_missing))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (course.title.isNotBlank()) {
                        Text(
                            text = course.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.ink,
                        )
                    }
                    if (term != null && term.title.isNotBlank()) {
                        Text(
                            text = "${stringResource(R.string.course_term)}: ${term.title}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                    if (course.credits != null) {
                        Text(
                            text = "${stringResource(R.string.course_credits)}: ${formatCredits(course.credits!!)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                    Text(
                        text = "${stringResource(R.string.course_grade)}: ${course.grade ?: stringResource(R.string.course_not_graded)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )
                    if (course.instructors.isNotEmpty()) {
                        Text(
                            text = "${stringResource(R.string.course_instructors)}: ${course.instructors.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                    if (course.meetings.isNotEmpty()) {
                        HorizontalDivider(thickness = 1.dp, color = colors.rule)
                        Text(
                            text = stringResource(R.string.course_schedule),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary,
                        )
                        for (meeting in course.meetings) {
                            val daysText = meeting.days.joinToString(" ") {
                                it.toJavaDayOfWeek().getDisplayName(TextStyle.SHORT, locale)
                            }
                            val line = listOfNotNull(
                                meeting.label.takeIf { it.isNotBlank() },
                                "$daysText ${meeting.start.text}–${meeting.end.text}",
                                meeting.location.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.ink,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (course != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.action_delete), color = colors.danger)
                    }
                    TextButton(onClick = onEdit) {
                        Text(stringResource(R.string.action_edit))
                    }
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_ok))
                }
            }
        },
        dismissButton = {
            if (course != null) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_done))
                }
            }
        },
    )

    if (confirmDelete) {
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
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

private data class MeetingDraft(
    val id: UUID = UUID.randomUUID(),
    val kind: String = "",
    val section: String = "",
    val days: Set<Weekday> = setOf(Weekday.MONDAY),
    val start: TimeOfDay = TimeOfDay.of(9, 0),
    val end: TimeOfDay = TimeOfDay.of(9, 50),
    val location: String = "",
    val instructor: String = "",
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun CourseEditorDialog(
    initialTermId: UUID,
    existingCourse: Course?,
    terms: List<Timetable>,
    gradeScaleStore: GradeScaleStore,
    onSave: (UUID, Course) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val locale = Locale.getDefault()
    var targetTermId by remember { mutableStateOf(initialTermId) }
    var code by remember { mutableStateOf(existingCourse?.code ?: "") }
    var title by remember { mutableStateOf(existingCourse?.title ?: "") }
    var creditsText by remember {
        mutableStateOf(existingCourse?.credits?.let { formatCredits(it) } ?: "")
    }
    var selectedColor by remember { mutableStateOf(existingCourse?.color ?: CourseColor.LAVENDER) }
    var selectedGrade by remember { mutableStateOf(existingCourse?.grade) }
    var meetings by remember {
        mutableStateOf<List<MeetingDraft>>(
            existingCourse?.meetings?.map { m ->
                MeetingDraft(
                    id = m.id,
                    kind = m.kind,
                    section = m.section,
                    days = m.days.toSet(),
                    start = m.start,
                    end = m.end,
                    location = m.location,
                    instructor = m.instructor,
                )
            } ?: emptyList(),
        )
    }
    var timePickerTarget by remember { mutableStateOf<Pair<Int, Boolean>?>(null) } // index, isStart
    var confirmDelete by remember { mutableStateOf(false) }

    val selectedTerm = terms.firstOrNull { it.id == targetTermId }
    val activeScale = gradeScaleStore.scale(selectedTerm?.gradeScaleID)
    val meetingsValid = meetings.all { it.days.isNotEmpty() && it.end > it.start }
    val trimmedCredits = creditsText.trim()
    val parsedCredits = if (trimmedCredits.isEmpty()) null else parseFiniteNonNegativeDouble(trimmedCredits)
    val creditsValid = trimmedCredits.isEmpty() || parsedCredits != null
    val canSave = (code.isNotBlank() || title.isNotBlank()) && meetingsValid && creditsValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (existingCourse == null) R.string.course_new_title else R.string.course_edit_title,
                ),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text(stringResource(R.string.course_code)) },
                    placeholder = { Text(stringResource(R.string.course_code_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.course_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = creditsText,
                    onValueChange = { creditsText = it },
                    label = { Text(stringResource(R.string.course_credits)) },
                    isError = !creditsValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = stringResource(R.string.course_colour),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (c in CourseColor.entries) {
                        val isChosen = selectedColor == c
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c.strongColor())
                                .then(
                                    if (isChosen) {
                                        Modifier.border(2.5.dp, colors.ink, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { selectedColor = c },
                        )
                    }
                }

                if (terms.size > 1) {
                    Text(
                        text = stringResource(R.string.course_term),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (t in terms) {
                            FilterChip(
                                selected = targetTermId == t.id,
                                onClick = { targetTermId = t.id },
                                label = {
                                    Text(t.title.ifBlank { stringResource(R.string.timetable_untitled_term) })
                                },
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.course_grade),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = selectedGrade == null,
                        onClick = { selectedGrade = null },
                        label = { Text(stringResource(R.string.course_not_graded)) },
                    )
                    for (gradeItem in activeScale.grades) {
                        FilterChip(
                            selected = selectedGrade.equals(gradeItem.label, ignoreCase = true),
                            onClick = { selectedGrade = gradeItem.label },
                            label = { Text(gradeItem.label) },
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.course_grade_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )

                HorizontalDivider(thickness = 1.dp, color = colors.rule)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.course_schedule),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.ink,
                    )
                    TextButton(
                        onClick = {
                            meetings = meetings + MeetingDraft()
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.course_add_class))
                    }
                }

                meetings.forEachIndexed { index, draft ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.rule),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${stringResource(R.string.course_class_heading)} ${index + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.ink,
                                )
                                TextButton(
                                    onClick = {
                                        meetings = meetings.filterIndexed { i, _ -> i != index }
                                    },
                                ) {
                                    Text(
                                        text = stringResource(R.string.course_delete_class),
                                        color = colors.danger,
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                for (day in Weekday.entries) {
                                    val chosen = day in draft.days
                                    FilterChip(
                                        selected = chosen,
                                        onClick = {
                                            val nextDays = if (chosen) draft.days - day else draft.days + day
                                            meetings = meetings.toMutableList().apply {
                                                set(index, draft.copy(days = nextDays))
                                            }
                                        },
                                        label = {
                                            Text(day.toJavaDayOfWeek().getDisplayName(TextStyle.SHORT, locale))
                                        },
                                    )
                                }
                            }
                            if (draft.days.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.course_meeting_day_error),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.danger,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { timePickerTarget = index to true },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("${stringResource(R.string.course_meeting_starts)}: ${draft.start.text}")
                                }
                                OutlinedButton(
                                    onClick = { timePickerTarget = index to false },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("${stringResource(R.string.course_meeting_ends)}: ${draft.end.text}")
                                }
                            }
                            if (draft.end <= draft.start) {
                                Text(
                                    text = stringResource(R.string.course_meeting_time_error),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.danger,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = draft.kind,
                                    onValueChange = { nextKind ->
                                        meetings = meetings.toMutableList().apply {
                                            set(index, draft.copy(kind = nextKind))
                                        }
                                    },
                                    label = { Text(stringResource(R.string.course_meeting_kind)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = draft.section,
                                    onValueChange = { nextSec ->
                                        meetings = meetings.toMutableList().apply {
                                            set(index, draft.copy(section = nextSec))
                                        }
                                    },
                                    label = { Text(stringResource(R.string.course_meeting_section)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            OutlinedTextField(
                                value = draft.location,
                                onValueChange = { nextLoc ->
                                    meetings = meetings.toMutableList().apply {
                                        set(index, draft.copy(location = nextLoc))
                                    }
                                },
                                label = { Text(stringResource(R.string.course_meeting_location)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = draft.instructor,
                                onValueChange = { nextInst ->
                                    meetings = meetings.toMutableList().apply {
                                        set(index, draft.copy(instructor = nextInst))
                                    }
                                },
                                label = { Text(stringResource(R.string.course_meeting_instructor)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, tint = colors.danger)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.course_delete), color = colors.danger)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    val savedMeetings = meetings.map { d ->
                        Meeting(
                            id = d.id,
                            kind = d.kind.trim(),
                            section = d.section.trim(),
                            days = d.days.toList(),
                            start = d.start,
                            end = d.end,
                            location = d.location.trim(),
                            instructor = d.instructor.trim(),
                        )
                    }
                    val savedCourse = Course(
                        id = existingCourse?.id ?: UUID.randomUUID(),
                        code = code.trim(),
                        title = title.trim(),
                        color = selectedColor,
                        meetings = savedMeetings,
                        credits = parsedCredits,
                        grade = selectedGrade,
                        gpaMode = existingCourse?.gpaMode ?: dev.kosuke.kitbag.core.GPAMode.COUNTED,
                    )
                    onSave(targetTermId, savedCourse)
                },
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )

    timePickerTarget?.let { (index, isStart) ->
        val draft = meetings.getOrNull(index)
        if (draft != null) {
            val initial = if (isStart) draft.start else draft.end
            val state = rememberTimePickerState(
                initialHour = initial.hour.coerceIn(0, 23),
                initialMinute = initial.minute.coerceIn(0, 59),
                is24Hour = true,
            )
            AlertDialog(
                onDismissRequest = { timePickerTarget = null },
                title = {
                    Text(
                        stringResource(
                            if (isStart) R.string.course_meeting_starts else R.string.course_meeting_ends,
                        ),
                    )
                },
                text = { TimePicker(state = state) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val picked = TimeOfDay.of(state.hour, state.minute)
                            meetings = meetings.toMutableList().apply {
                                set(
                                    index,
                                    if (isStart) draft.copy(start = picked) else draft.copy(end = picked),
                                )
                            }
                            timePickerTarget = null
                        },
                    ) {
                        Text(stringResource(R.string.action_ok))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { timePickerTarget = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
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
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun seasonLabel(season: Season): String = stringResource(
    when (season) {
        Season.SPRING -> R.string.season_spring
        Season.SUMMER -> R.string.season_summer
        Season.FALL -> R.string.season_fall
        Season.WINTER -> R.string.season_winter
    },
)

private fun parseFiniteNonNegativeDouble(text: String): Double? =
    text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }

private fun formatCredits(value: Double): String =
    if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.ROOT, "%.1f", value)
    }
