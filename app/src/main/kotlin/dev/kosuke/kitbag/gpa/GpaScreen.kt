package dev.kosuke.kitbag.gpa

import dev.kosuke.kitbag.timetable.termName
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.key
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.GPA
import dev.kosuke.kitbag.core.GPAMode
import dev.kosuke.kitbag.core.GradeScale
import dev.kosuke.kitbag.core.ReportedTerm
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.home.ModuleTopBar
import dev.kosuke.kitbag.support.ShareHelper
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.timetable.TermEditorDialog
import dev.kosuke.kitbag.timetable.TimetableStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Year
import java.util.Locale
import java.util.UUID
import dev.kosuke.kitbag.core.ReportedCourse

/**
 * GPA calculator, per-term breakdown, What-If & Target GPA calculators,
 * custom Grade Scales manager, and Japanese university grade-list PDF importer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GpaScreen(
    timetableStore: TimetableStore,
    gradeScaleStore: GradeScaleStore,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    val scope = rememberCoroutineScope()
    val library by timetableStore.library.collectAsState()
    val chosenScaleId by gradeScaleStore.chosenId.collectAsState()
    val customScales by gradeScaleStore.scales.collectAsState()

    val orderedTerms = remember(library) { library.ordered }
    val activeScale = remember(chosenScaleId, customScales) {
        gradeScaleStore.scale(chosenScaleId)
    }
    val allScales = remember(chosenScaleId, customScales) {
        gradeScaleStore.allSelectableScales()
    }

    val termInputs = remember(orderedTerms, chosenScaleId, customScales) {
        orderedTerms.map { term ->
            val scale = gradeScaleStore.scale(term.gradeScaleID)
            val entries = term.courses.map { course ->
                GPA.Entry(
                    credits = course.credits ?: 0.0,
                    grade = course.grade,
                    mode = course.gpaMode,
                )
            }
            GPA.TermInput(entries = entries, scale = scale, included = term.countsInCumulativeGPA)
        }
    }

    val cumulativeResult = remember(termInputs) { GPA.cumulative(termInputs) }
    val totalEarnedCredits = remember(orderedTerms, chosenScaleId, customScales) {
        orderedTerms.sumOf { term ->
            val scale = gradeScaleStore.scale(term.gradeScaleID)
            val entries = term.courses.map {
                GPA.Entry(credits = it.credits ?: 0.0, grade = it.grade, mode = it.gpaMode)
            }
            GPA.earnedCredits(entries, scale)
        }
    }

    // What-If state
    val openCourseOverrides = remember { mutableStateMapOf<UUID, String>() }
    val excludedInWhatIf = remember { mutableStateMapOf<UUID, Boolean>() }
    var hypotheticalCourses by remember { mutableStateOf<List<HypotheticalCourse>>(emptyList()) }

    val whatIfResult = remember(
        orderedTerms,
        chosenScaleId,
        customScales,
        openCourseOverrides.toMap(),
        excludedInWhatIf.toMap(),
        hypotheticalCourses,
    ) {
        val inputs = orderedTerms.map { term ->
            val scale = gradeScaleStore.scale(term.gradeScaleID)
            val entries = term.courses.mapNotNull { course ->
                if (excludedInWhatIf[course.id] == true) return@mapNotNull null
                val effectiveGrade = course.grade ?: openCourseOverrides[course.id]
                GPA.Entry(
                    credits = course.credits ?: 0.0,
                    grade = effectiveGrade,
                    mode = course.gpaMode,
                )
            }
            GPA.TermInput(entries = entries, scale = scale, included = term.countsInCumulativeGPA)
        } + if (hypotheticalCourses.isNotEmpty()) {
            listOf(
                GPA.TermInput(
                    entries = hypotheticalCourses.map {
                        GPA.Entry(credits = it.credits, grade = it.grade, mode = GPAMode.COUNTED)
                    },
                    scale = activeScale,
                    included = true,
                ),
            )
        } else {
            emptyList()
        }
        GPA.cumulative(inputs)
    }

    var target by rememberSaveable { mutableStateOf(3.5) }
    var plannedCreditsText by rememberSaveable { mutableStateOf("") }

    // Menus & dialogs
    var showTopMenu by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }
    var showScalesManager by remember { mutableStateOf(false) }
    var addPastTermOpen by remember { mutableStateOf(false) }
    var editingTerm by remember { mutableStateOf<Timetable?>(null) }
    var addingCourseToTerm by remember { mutableStateOf<Timetable?>(null) }
    var editingCourseEntry by remember { mutableStateOf<Pair<Timetable, Course>?>(null) }
    var pickingTermScaleFor by remember { mutableStateOf<Timetable?>(null) }

    // PDF Import state
    var isParsingPdf by remember { mutableStateOf(false) }
    var pdfImportPreview by remember { mutableStateOf<List<ReportedTerm>?>(null) }
    var showPdfFailedDialog by remember { mutableStateOf(false) }

    val importPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isParsingPdf = true
        scope.launch {
            val parsedTerms = withContext(Dispatchers.IO) {
                try {
                    val extractor = PdfBoxTextExtractor(context)
                    ShareHelper.withUriInputStream(context, uri) { input ->
                        GradeReportImporter.read(input, extractor)
                    }?.let { ReportedTerm.group(it) }
                } catch (_: Exception) {
                    null
                }
            }
            isParsingPdf = false
            if (parsedTerms.isNullOrEmpty()) {
                showPdfFailedDialog = true
            } else {
                pdfImportPreview = parsedTerms
            }
        }
    }

    val openCourses = remember(orderedTerms) {
        orderedTerms
            .filter { it.countsInCumulativeGPA }
            .flatMap { term ->
                term.courses
                    .filter { it.grade == null && it.credits != null && it.gpaMode == GPAMode.COUNTED }
                    .map { term to it }
            }
    }
    val gradedCourses = remember(orderedTerms) {
        orderedTerms.flatMap { term ->
            term.courses.filter { it.grade != null && it.credits != null }.map { term to it }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ModuleTopBar(
            title = stringResource(R.string.module_gpa),
            actions = {
                Box {
                    IconButton(onClick = { showTopMenu = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = stringResource(R.string.gpa_grade_scale),
                            tint = colors.accent,
                        )
                    }
                    DropdownMenu(expanded = showTopMenu, onDismissRequest = { showTopMenu = false }) {
                        for (scale in allScales) {
                            val chosen = GradeScale.canonicalID(scale.id) == GradeScale.canonicalID(chosenScaleId)
                            DropdownMenuItem(
                                text = { Text(scale.name ?: scale.id) },
                                trailingIcon = if (chosen) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null) }
                                } else {
                                    null
                                },
                                onClick = {
                                    showTopMenu = false
                                    gradeScaleStore.setChosen(scale.id)
                                    gradeScaleStore.adoptInUse()
                                },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gpa_edit_grade_scales)) },
                            onClick = {
                                showTopMenu = false
                                showScalesManager = true
                            },
                        )
                    }
                }
                Box {
                    IconButton(onClick = { showAddMenu = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.action_add),
                            tint = colors.accent,
                        )
                    }
                    DropdownMenu(expanded = showAddMenu, onDismissRequest = { showAddMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gpa_add_term_menu)) },
                            onClick = {
                                showAddMenu = false
                                addPastTermOpen = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gpa_import_pdf_menu)) },
                            onClick = {
                                showAddMenu = false
                                importPdfLauncher.launch(arrayOf("application/pdf"))
                            },
                        )
                        orderedTerms.firstOrNull()?.let { current ->
                            DropdownMenuItem(
                                text = {
                                    Text(stringResource(R.string.gpa_add_course_to_term_fmt, current.termName(context)))
                                },
                                onClick = {
                                    showAddMenu = false
                                    addingCourseToTerm = current
                                },
                            )
                        }
                    }
                }
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (isParsingPdf) {
                ThemedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text(
                            text = stringResource(R.string.gpa_import_pdf_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink,
                        )
                    }
                }
            }

            CumulativeCard(cumulativeResult, totalEarnedCredits, activeScale.topPoints)

            if (orderedTerms.isEmpty()) {
                Text(stringResource(R.string.gpa_add_first_hint), fontSize = 15.sp, color = colors.inkSecondary)
            }

            for (term in orderedTerms) {
                val scale = gradeScaleStore.scale(term.gradeScaleID ?: chosenScaleId)
                val entries = term.courses.map {
                    GPA.Entry(credits = it.credits ?: 0.0, grade = it.grade, mode = it.gpaMode)
                }
                val notes = listOfNotNull(
                    term.gradeScaleID?.let { stringResource(R.string.gpa_graded_on_fmt, scale.name ?: scale.id) },
                    stringResource(R.string.gpa_not_in_cumulative).takeIf { !term.countsInCumulativeGPA },
                )
                key(term.id) {
                    TermCard(
                        term = term,
                        name = term.termName(context),
                        note = notes.joinToString(" · ").ifEmpty { null },
                        result = GPA.result(entries, scale),
                        grades = scale.grades.map { it.label },
                        onAddCourse = { addingCourseToTerm = term },
                        onPickScale = { pickingTermScaleFor = term },
                        onToggleCounts = {
                            timetableStore.setTermCountsInCumulativeGpa(!term.countsInCumulativeGPA, term.id)
                        },
                        onEditTerm = { editingTerm = term },
                        onOpenCourse = { editingCourseEntry = term to it },
                        onSetGrade = { course, grade -> timetableStore.setGrade(grade, course.id, term.id) },
                    )
                }
            }

            if (openCourses.isNotEmpty() || orderedTerms.isNotEmpty()) {
                WhatIfCard(
                    open = openCourses,
                    graded = gradedCourses,
                    termName = { it.termName(context) },
                    gradesFor = { gradeScaleStore.scale(it.gradeScaleID ?: chosenScaleId).countedGrades },
                    newGrades = activeScale.countedGrades,
                    imagined = openCourseOverrides,
                    onImagine = { id, grade ->
                        if (grade == null) openCourseOverrides.remove(id) else openCourseOverrides[id] = grade
                    },
                    hypothetical = hypotheticalCourses,
                    onAddHypothetical = { hypotheticalCourses = hypotheticalCourses + it },
                    onRemoveHypothetical = { gone ->
                        hypotheticalCourses = hypotheticalCourses.filterNot { it.id == gone.id }
                    },
                    leftOut = excludedInWhatIf.keys,
                    onLeaveOut = { id, out ->
                        if (out) excludedInWhatIf[id] = true else excludedInWhatIf.remove(id)
                    },
                    now = cumulativeResult,
                    projected = whatIfResult,
                    onStartOver = {
                        openCourseOverrides.clear()
                        excludedInWhatIf.clear()
                        hypotheticalCourses = emptyList()
                    },
                )
            }

            if (orderedTerms.isNotEmpty()) {
                TargetCard(
                    now = cumulativeResult,
                    openCredits = openCourses.sumOf { it.second.credits ?: 0.0 },
                    scale = activeScale,
                    target = target,
                    onTargetChange = { target = it },
                    plannedText = plannedCreditsText,
                    onPlannedChange = { plannedCreditsText = it },
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (addPastTermOpen) {
        TermEditorDialog(
            existing = null,
            existingTerms = orderedTerms,
            defaultYear = Year.now().value,
            gradesOnly = true,
            onSave = { newTerm ->
                timetableStore.upsertTerm(newTerm)
                gradeScaleStore.adoptInUse()
                addPastTermOpen = false
            },
            onDelete = null,
            onDismiss = { addPastTermOpen = false },
        )
    }

    editingTerm?.let { toEdit ->
        TermEditorDialog(
            existing = toEdit,
            existingTerms = orderedTerms,
            defaultYear = Year.now().value,
            onSave = { saved ->
                timetableStore.upsertTerm(saved)
                editingTerm = null
            },
            onDelete = {
                timetableStore.deleteTerm(toEdit.id)
                editingTerm = null
            },
            onDismiss = { editingTerm = null },
        )
    }

    addingCourseToTerm?.let { term ->
        GpaCourseEditorDialog(
            existingCourse = null,
            scale = gradeScaleStore.scale(term.gradeScaleID ?: chosenScaleId),
            onSave = { savedCourse ->
                timetableStore.upsertCourse(savedCourse, term.id)
                addingCourseToTerm = null
            },
            onDelete = null,
            onDismiss = { addingCourseToTerm = null },
        )
    }

    editingCourseEntry?.let { (term, course) ->
        GpaCourseEditorDialog(
            existingCourse = course,
            scale = gradeScaleStore.scale(term.gradeScaleID ?: chosenScaleId),
            onSave = { savedCourse ->
                timetableStore.upsertCourse(savedCourse, term.id)
                editingCourseEntry = null
            },
            onDelete = {
                timetableStore.deleteCourse(course.id, term.id)
                editingCourseEntry = null
            },
            onDismiss = { editingCourseEntry = null },
        )
    }

    pickingTermScaleFor?.let { term ->
        ScalePickerDialog(
            title = stringResource(R.string.gpa_scale_for_term),
            scales = allScales,
            selectedId = term.gradeScaleID?.let(GradeScale::canonicalID),
            includeSameAsEverywhere = true,
            onSelect = { selected ->
                timetableStore.setTermGradeScale(selected, term.id)
                if (selected != null) {
                    gradeScaleStore.adoptInUse()
                }
                pickingTermScaleFor = null
            },
            onDismiss = { pickingTermScaleFor = null },
        )
    }

    if (showScalesManager) {
        GradeScalesDialog(
            store = gradeScaleStore,
            onDismiss = { showScalesManager = false },
        )
    }

    if (showPdfFailedDialog) {
        AlertDialog(
            onDismissRequest = { showPdfFailedDialog = false },
            title = { Text(stringResource(R.string.gpa_import_pdf_failed_title)) },
            text = { Text(stringResource(R.string.gpa_import_pdf_failed_message)) },
            confirmButton = {
                TextButton(onClick = { showPdfFailedDialog = false }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }

    pdfImportPreview?.let { previewTerms ->
        val firstSemesterFmt = stringResource(R.string.gpa_import_term_first_fmt)
        val secondSemesterFmt = stringResource(R.string.gpa_import_term_second_fmt)
        val titleFor = { term: ReportedTerm ->
            val format = if (term.semester == ReportedCourse.Semester.FIRST) firstSemesterFmt else secondSemesterFmt
            String.format(Locale.ROOT, format, term.year)
        }
        val totalCourses = previewTerms.sumOf { it.courses.size }
        AlertDialog(
            onDismissRequest = { pdfImportPreview = null },
            title = { Text(stringResource(R.string.gpa_import_pdf_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(
                            R.string.gpa_import_pdf_summary_fmt,
                            totalCourses,
                            previewTerms.size,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink,
                    )
                    Text(
                        text = stringResource(R.string.gpa_import_pdf_privacy_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )
                    HorizontalDivider(thickness = 1.dp, color = colors.rule)
                    for (t in previewTerms) {
                        Text(
                            text = titleFor(t),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.ink,
                        )
                        for (c in t.courses) {
                            Text(
                                text = "${c.name} · ${creditsText(c.credits)} · ${c.grade ?: "—"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        GradeReportImporter.apply(previewTerms, timetableStore, titleFor)
                        gradeScaleStore.adoptInUse()
                        pdfImportPreview = null
                    },
                ) {
                    Text(stringResource(R.string.action_import))
                }
            },
            dismissButton = {
                TextButton(onClick = { pdfImportPreview = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ScalePickerDialog(
    title: String,
    scales: List<GradeScale>,
    selectedId: String?,
    includeSameAsEverywhere: Boolean,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (includeSameAsEverywhere) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(null) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.gpa_scale_same_everywhere),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        if (selectedId == null) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.accent)
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = colors.rule)
                }
                scales.forEachIndexed { idx, scale ->
                    val chosen = selectedId == GradeScale.canonicalID(scale.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(scale.id) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = scale.name ?: scale.id,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        if (chosen) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.accent)
                        }
                    }
                    if (idx < scales.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = colors.rule)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun GradeScalesDialog(
    store: GradeScaleStore,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val scales by store.scales.collectAsState()
    val chosenId by store.chosenId.collectAsState()
    var editingScale by remember { mutableStateOf<GradeScale?>(null) }
    var showAddKindMenu by remember { mutableStateOf(false) }
    var showPresetPicker by remember { mutableStateOf(false) }
    var inUseWarning by remember { mutableStateOf<GradeScaleStore.Usage?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gpa_scales_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.gpa_scales_section_heading),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.inkSecondary,
                )
                val displayScales = store.allSelectableScales()
                displayScales.forEachIndexed { idx, scale ->
                    val isChosen = GradeScale.canonicalID(chosenId) == GradeScale.canonicalID(scale.id)
                    val isStored = scales.any { GradeScale.canonicalID(it.id) == GradeScale.canonicalID(scale.id) }
                    val canDel = store.canDelete(scale.id)
                    val usage = store.usage(scale.id)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                store.setChosen(scale.id)
                                store.adoptInUse()
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = scale.name ?: scale.id,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isChosen) FontWeight.SemiBold else FontWeight.Normal,
                                color = colors.ink,
                            )
                            Text(
                                text = scale.grades.joinToString(", ") { it.label },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isChosen) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.accent,
                            )
                        }
                        if (!store.isBuiltIn(scale.id)) {
                            IconButton(onClick = { editingScale = scale }) {
                                Icon(Icons.Rounded.Edit, contentDescription = null)
                            }
                            if (isStored && (canDel || usage.isChosen || usage.terms > 0)) {
                                IconButton(
                                    onClick = {
                                        if (canDel) {
                                            store.remove(scale.id)
                                        } else {
                                            inUseWarning = usage
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = if (canDel) colors.danger else colors.inkMuted,
                                    )
                                }
                            }
                        }
                    }
                    if (idx < displayScales.lastIndex) {
                        HorizontalDivider(thickness = 1.dp, color = colors.rule)
                    }
                }

                Box {
                    OutlinedButton(
                        onClick = { showAddKindMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.gpa_scales_add))
                    }
                    DropdownMenu(
                        expanded = showAddKindMenu,
                        onDismissRequest = { showAddKindMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gpa_scales_from_scratch)) },
                            onClick = {
                                showAddKindMenu = false
                                editingScale = GradeScale(
                                    id = UUID.randomUUID().toString(),
                                    name = "",
                                    grades = listOf(
                                        GradeScale.Grade("A", 4.0),
                                        GradeScale.Grade("B", 3.0),
                                        GradeScale.Grade("C", 2.0),
                                        GradeScale.Grade("D", 1.0),
                                        GradeScale.Grade("F", 0.0),
                                    ),
                                )
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gpa_scales_from_preset)) },
                            onClick = {
                                showAddKindMenu = false
                                showPresetPicker = true
                            },
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.gpa_scales_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_done))
            }
        },
    )

    if (showPresetPicker) {
        AlertDialog(
            onDismissRequest = { showPresetPicker = false },
            title = { Text(stringResource(R.string.gpa_scales_from_preset)) },
            text = {
                Column {
                    for (preset in GradeScale.presets) {
                        TextButton(
                            onClick = {
                                showPresetPicker = false
                                editingScale = preset.copy(id = UUID.randomUUID().toString())
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(preset.name ?: preset.id)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPresetPicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    editingScale?.let { draft ->
        GradeScaleEditorDialog(
            initial = draft,
            onSave = { saved ->
                store.upsert(saved)
                editingScale = null
            },
            onDismiss = { editingScale = null },
        )
    }

    inUseWarning?.let { usage ->
        AlertDialog(
            onDismissRequest = { inUseWarning = null },
            title = { Text(stringResource(R.string.gpa_scales_in_use_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (usage.isChosen) {
                        Text(stringResource(R.string.gpa_scales_in_use_chosen))
                    }
                    if (usage.terms > 0) {
                        Text(stringResource(R.string.gpa_scales_in_use_terms_fmt, usage.terms))
                    }
                    Text(stringResource(R.string.gpa_scales_in_use_choose_other))
                }
            },
            confirmButton = {
                TextButton(onClick = { inUseWarning = null }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }
}

private data class GradeDraftRow(
    val label: String,
    val pointsText: String,
    val earnsCredit: Boolean,
)

@Composable
private fun GradeScaleEditorDialog(
    initial: GradeScale,
    onSave: (GradeScale) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    var name by remember { mutableStateOf(initial.name ?: "") }
    var rows by remember {
        mutableStateOf(
            initial.grades.map {
                GradeDraftRow(
                    label = it.label,
                    pointsText = it.points?.toString() ?: "",
                    earnsCredit = it.earnsCredit,
                )
            },
        )
    }

    val valid = name.isNotBlank() &&
        rows.isNotEmpty() &&
        rows.all {
            it.label.isNotBlank() &&
                (it.pointsText.isBlank() || parseFiniteNonNegativeDouble(it.pointsText) != null)
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gpa_scales_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.gpa_scale_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.gpa_scale_grades_heading),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                )
                rows.forEachIndexed { index, row ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.rule),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = row.label,
                                    onValueChange = { nextLabel ->
                                        rows = rows.toMutableList().apply {
                                            set(index, row.copy(label = nextLabel))
                                        }
                                    },
                                    label = { Text(stringResource(R.string.course_grade)) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                val ptsInvalid = row.pointsText.isNotBlank() &&
                                    parseFiniteNonNegativeDouble(row.pointsText) == null
                                OutlinedTextField(
                                    value = row.pointsText,
                                    onValueChange = { nextPts ->
                                        val pts = parseFiniteNonNegativeDouble(nextPts)
                                        rows = rows.toMutableList().apply {
                                            set(
                                                index,
                                                row.copy(
                                                    pointsText = nextPts,
                                                    earnsCredit = if (pts != null) pts > 0.0 else row.earnsCredit,
                                                ),
                                            )
                                        }
                                    },
                                    label = { Text(stringResource(R.string.gpa_scale_points_label)) },
                                    isError = ptsInvalid,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        if (rows.size > 1) {
                                            rows = rows.filterIndexed { i, _ -> i != index }
                                        }
                                    },
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = stringResource(R.string.action_remove),
                                        tint = colors.danger,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.gpa_scale_earns_credit),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkSecondary,
                                )
                                Switch(
                                    checked = row.earnsCredit,
                                    onCheckedChange = { checked ->
                                        rows = rows.toMutableList().apply {
                                            set(index, row.copy(earnsCredit = checked))
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                TextButton(
                    onClick = {
                        rows = rows + GradeDraftRow(label = "", pointsText = "", earnsCredit = true)
                    },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.gpa_scale_add_grade))
                }
                Text(
                    text = stringResource(R.string.gpa_scale_editor_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    val grades = rows.map {
                        GradeScale.Grade(
                            label = it.label.trim(),
                            points = if (it.pointsText.isBlank()) null else parseFiniteNonNegativeDouble(it.pointsText),
                            earnsCredit = it.earnsCredit,
                        )
                    }
                    onSave(initial.copy(name = name.trim(), grades = grades))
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
}

private fun parseFiniteNonNegativeDouble(text: String): Double? =
    text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }

private fun parseFinitePositiveDouble(text: String): Double? =
    text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
