package dev.kosuke.kitbag.timetable

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.calendar.DeadlineEditorDialog
import dev.kosuke.kitbag.calendar.courseChoices
import dev.kosuke.kitbag.calendar.DeadlineStore
import dev.kosuke.kitbag.calendar.NotificationPreferencesStore
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.CourseColor
import dev.kosuke.kitbag.core.Deadline
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.gpa.GradeScaleStore
import dev.kosuke.kitbag.home.ModuleTopBar
import dev.kosuke.kitbag.notes.NoteStore
import dev.kosuke.kitbag.support.ShareHelper
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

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
    deadlineStore: DeadlineStore? = null,
    noteStore: NoteStore? = null,
    preferencesStore: NotificationPreferencesStore? = null,
    onOpenCalendar: () -> Unit = {},
    onOpenNote: (UUID) -> Unit = {},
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
    var deadlineBeingEdited by remember { mutableStateOf<Pair<Deadline?, UUID>?>(null) } // deadline to courseId
    val deadlineBook = deadlineStore?.book?.collectAsState()?.value
    val noteBook = noteStore?.book?.collectAsState()?.value
    val preferences = preferencesStore?.preferences?.collectAsState()?.value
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

    val selectedPdfHeading = selectedTerm?.pageHeading(context) ?: ""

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
            val fileName = "${term.termName(context)}.pdf"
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
                        if (selectedTerm != null) {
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
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.timetable_new_term)) },
                            onClick = {
                                showMenu = false
                                creatingNewTerm = true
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
                TermHeaderCard(
                    term = selectedTerm,
                    terms = orderedTerms,
                    isCurrent = activeTerm?.id == selectedTerm.id,
                    today = LocalDate.from(now, zone),
                    onSelect = { term ->
                        selectedTermId = term.id
                        store.setPreferredTerm(term.id)
                    },
                    onNewTerm = { creatingNewTerm = true },
                    onEditTerm = { editingTerm = selectedTerm },
                )

                // The week as an A4 page. A class opens its course; the button at the corner opens the page large.
                // A term entered only for its grades has no classes to draw.
                if (!selectedTerm.isGradesOnly) {
                    Box(modifier = Modifier.shadow(10.dp, RoundedCornerShape(10.dp))) {
                        TimetablePageCanvas(
                            timetable = selectedTerm,
                            now = now,
                            zone = zone,
                            onSelectCourse = { course ->
                                detailCoursePair = selectedTerm.id to course.id
                            },
                        )
                        Surface(
                            onClick = { showZoomViewer = true },
                            shape = CircleShape,
                            color = colors.surface.copy(alpha = 0.92f),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInFull,
                                contentDescription = stringResource(R.string.timetable_open_large),
                                tint = colors.accent,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(18.dp),
                            )
                        }
                    }
                }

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
                if (selectedTerm.courses.isEmpty()) {
                    Text(
                        text = stringResource(R.string.timetable_no_courses),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                    )
                }
                for (course in selectedTerm.courses) {
                    CourseCard(course) { detailCoursePair = selectedTerm.id to course.id }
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
            onSelectCourse = { course ->
                showZoomViewer = false
                detailCoursePair = selectedTerm.id to course.id
            },
            onExportPdf = { showPdfChoiceDialog = true },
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
                                "${selectedTerm.termName(context)}.pdf",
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
        val term = library.ordered.firstOrNull { it.id == termId }
        val course = term?.course(courseId)
        if (term == null || course == null) {
            // Deleted meanwhile.
            detailCoursePair = null
        } else {
            CourseSheet(
                course = course,
                term = term,
                scale = gradeScaleStore.scale(term.gradeScaleID),
                deadlines = deadlineBook?.deadlines.orEmpty(),
                notes = noteBook?.sorted?.filter { it.courseID == courseId }.orEmpty(),
                actions = CourseSheetActions(
                    edit = {
                        detailCoursePair = null
                        editingCourseState = term.id to course
                    },
                    setGrade = { grade -> store.setGrade(grade, courseId, termId) },
                    editDeadline = { deadline -> deadlineBeingEdited = deadline to courseId },
                    addDeadline = { deadlineBeingEdited = null to courseId },
                    openCalendar = {
                        detailCoursePair = null
                        onOpenCalendar()
                    },
                    openNote = { note ->
                        detailCoursePair = null
                        onOpenNote(note.id)
                    },
                    newNote = {
                        noteStore?.create(courseId)?.let { note ->
                            detailCoursePair = null
                            onOpenNote(note.id)
                        }
                    },
                    close = { detailCoursePair = null },
                ),
            )
        }
    }

    deadlineBeingEdited?.let { (existing, courseId) ->
        if (deadlineStore != null && preferences != null) {
            DeadlineEditorDialog(
                existing = existing,
                defaultDate = LocalDate.from(now, zone),
                courses = courseChoices(
                    activeTerm,
                    existing?.courseID ?: courseId,
                    library.ordered.flatMap { it.courses }.associateBy { it.id },
                ),
                preferences = preferences,
                now = now,
                zone = zone,
                onSave = { saved ->
                    deadlineStore.upsert(saved)
                    deadlineBeingEdited = null
                },
                onDelete = existing?.let { target ->
                    {
                        deadlineStore.remove(target.id)
                        deadlineBeingEdited = null
                    }
                },
                onDismiss = { deadlineBeingEdited = null },
                initialCourseId = courseId,
            )
        }
    }

    editingCourseState?.let { (initialTermId, existingCourse) ->
        // A new course starts with the first color none of the term's courses has, so that it stands out.
        val used = library.ordered.firstOrNull { it.id == initialTermId }?.courses.orEmpty().map { it.color }.toSet()
        CourseEditorDialog(
            existing = existingCourse,
            newColor = CourseColor.entries.firstOrNull { it !in used } ?: CourseColor.LAVENDER,
            onSave = { saved ->
                store.upsertCourse(saved, initialTermId)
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
