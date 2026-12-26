package dev.kosuke.kitbag.gpa

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.LaunchedEffect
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
import dev.kosuke.kitbag.core.CourseColor
import dev.kosuke.kitbag.core.GPA
import dev.kosuke.kitbag.core.GPAMode
import dev.kosuke.kitbag.core.GradeScale
import dev.kosuke.kitbag.core.ReportedTerm
import dev.kosuke.kitbag.core.Season
import dev.kosuke.kitbag.core.Timetable
import dev.kosuke.kitbag.home.ModuleTopBar
import dev.kosuke.kitbag.support.ShareHelper
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.SectionHeading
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

private data class HypotheticalCourse(
    val id: UUID = UUID.randomUUID(),
    val credits: Double,
    val grade: String,
)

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
    var showAddHypotheticalDialog by remember { mutableStateOf(false) }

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

    // Target GPA state
    var targetGpaText by remember { mutableStateOf("3.50") }
    var plannedCreditsText by remember { mutableStateOf("") }

    // Menus & dialogs
    var showTopMenu by remember { mutableStateOf(false) }
    var showScalesManager by remember { mutableStateOf(false) }
    var addPastTermOpen by remember { mutableStateOf(false) }
    var editingTerm by remember { mutableStateOf<Timetable?>(null) }
    var addingCourseToTerm by remember { mutableStateOf<Timetable?>(null) }
    var editingCourseEntry by remember { mutableStateOf<Pair<Timetable, Course>?>(null) }
    var pickingTermScaleFor by remember { mutableStateOf<Timetable?>(null) }
    var pickingGlobalScale by remember { mutableStateOf(false) }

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
                    .filter { it.grade.isNullOrBlank() && (it.credits ?: 0.0) > 0.0 && it.gpaMode == GPAMode.COUNTED }
                    .map { term to it }
            }
    }
    val gradedCountedCourses = remember(orderedTerms) {
        orderedTerms.flatMap { term ->
            term.courses
                .filter { !it.grade.isNullOrBlank() && it.gpaMode == GPAMode.COUNTED && term.countsInCumulativeGPA }
                .map { term to it }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ModuleTopBar(
            title = stringResource(R.string.module_gpa),
            actions = {
                Box {
                    IconButton(onClick = { showTopMenu = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.gpa_term_options),
                        )
                    }
                    DropdownMenu(
                        expanded = showTopMenu,
                        onDismissRequest = { showTopMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gpa_add_term_menu)) },
                            onClick = {
                                showTopMenu = false
                                addPastTermOpen = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gpa_import_pdf_menu)) },
                            onClick = {
                                showTopMenu = false
                                importPdfLauncher.launch(arrayOf("application/pdf"))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.gpa_edit_grade_scales)) },
                            onClick = {
                                showTopMenu = false
                                showScalesManager = true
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

            // Cumulative GPA summary
            ThemedCard {
                Text(
                    text = stringResource(R.string.gpa_cumulative_heading),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.inkSecondary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (cumulativeResult != null) {
                    Text(
                        text = String.format(Locale.ROOT, "%.2f", cumulativeResult.gpa),
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.ink,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(
                            text = stringResource(
                                R.string.gpa_credits_counted_fmt,
                                formatGpaCredits(cumulativeResult.credits),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                        Text(
                            text = stringResource(
                                R.string.gpa_credits_earned_fmt,
                                formatGpaCredits(totalEarnedCredits),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                } else {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.inkMuted,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            if (orderedTerms.isEmpty()) R.string.gpa_add_first_hint else R.string.gpa_empty_hint,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )
                    if (totalEarnedCredits > 0.0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                R.string.gpa_credits_earned_fmt,
                                formatGpaCredits(totalEarnedCredits),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(thickness = 1.dp, color = colors.rule)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { pickingGlobalScale = true },
                    ) {
                        Text(
                            text = stringResource(R.string.gpa_grade_scale),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkMuted,
                        )
                        Text(
                            text = activeScale.name ?: activeScale.id,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = { showScalesManager = true }) {
                        Text(stringResource(R.string.gpa_edit_grade_scales))
                    }
                }
            }

            // Per-term sections
            for (term in orderedTerms) {
                val scale = gradeScaleStore.scale(term.gradeScaleID)
                val entries = term.courses.map {
                    GPA.Entry(credits = it.credits ?: 0.0, grade = it.grade, mode = it.gpaMode)
                }
                val termResult = GPA.result(entries, scale)
                val termEarned = GPA.earnedCredits(entries, scale)
                var showTermMenu by remember(term.id) { mutableStateOf(false) }
                val termTitle = term.title.ifBlank { stringResource(R.string.timetable_untitled_term) }

                ThemedCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = termTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val subBadges = buildList {
                                if (term.gradeScaleID != null) {
                                    add(stringResource(R.string.gpa_graded_on_fmt, scale.name ?: scale.id))
                                }
                                if (!term.countsInCumulativeGPA) {
                                    add(stringResource(R.string.gpa_not_in_cumulative))
                                }
                                if (termEarned > 0.0) {
                                    add(stringResource(R.string.gpa_credits_earned_fmt, formatGpaCredits(termEarned)))
                                }
                            }
                            if (subBadges.isNotEmpty()) {
                                Text(
                                    text = subBadges.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = termResult?.let { String.format(Locale.ROOT, "%.2f", it.gpa) } ?: "—",
                                style = MaterialTheme.typography.titleLarge,
                                color = if (termResult != null) colors.accent else colors.inkMuted,
                            )
                            Box {
                                IconButton(onClick = { showTermMenu = true }) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = stringResource(R.string.gpa_term_options),
                                    )
                                }
                                DropdownMenu(
                                    expanded = showTermMenu,
                                    onDismissRequest = { showTermMenu = false },
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(R.string.gpa_add_course_to_term_fmt, termTitle))
                                        },
                                        onClick = {
                                            showTermMenu = false
                                            addingCourseToTerm = term
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.gpa_scale_for_term)) },
                                        onClick = {
                                            showTermMenu = false
                                            pickingTermScaleFor = term
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.gpa_count_in_cumulative),
                                                    modifier = Modifier.weight(1f),
                                                )
                                                if (term.countsInCumulativeGPA) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = colors.accent,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            showTermMenu = false
                                            timetableStore.setTermCountsInCumulativeGpa(
                                                !term.countsInCumulativeGPA,
                                                term.id,
                                            )
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.gpa_edit_term_menu)) },
                                        onClick = {
                                            showTermMenu = false
                                            editingTerm = term
                                        },
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    if (term.courses.isEmpty()) {
                        Text(
                            text = stringResource(R.string.gpa_no_courses_term),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    } else {
                        term.courses.forEachIndexed { idx, course ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingCourseEntry = term to course }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = course.code.ifBlank { course.title },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = buildList {
                                        if (course.title.isNotBlank() && course.code.isNotBlank()) {
                                            add(course.title)
                                        }
                                        if (course.credits != null) {
                                            add(
                                                stringResource(
                                                    R.string.gpa_credits_count_fmt,
                                                    formatGpaCredits(course.credits!!),
                                                ),
                                            )
                                        }
                                        if (course.gpaMode != GPAMode.COUNTED) {
                                            add(
                                                stringResource(
                                                    if (course.gpaMode == GPAMode.EXCLUDED) {
                                                        R.string.gpa_mode_excluded
                                                    } else {
                                                        R.string.gpa_mode_pass_fail
                                                    },
                                                ),
                                            )
                                        }
                                    }.joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Surface(
                                    color = if (course.grade != null) colors.accentSoft else colors.surfaceElevated,
                                    contentColor = if (course.grade != null) colors.accent else colors.inkMuted,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = course.grade ?: stringResource(R.string.gpa_no_grade),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            if (idx < term.courses.lastIndex) {
                                HorizontalDivider(thickness = 1.dp, color = colors.rule)
                            }
                        }
                    }
                }
            }

            // What-If Calculator
            SectionHeading(
                title = stringResource(R.string.gpa_what_if_heading),
                action = {
                    val hasChanges = openCourseOverrides.isNotEmpty() ||
                        excludedInWhatIf.isNotEmpty() ||
                        hypotheticalCourses.isNotEmpty()
                    if (hasChanges) {
                        TextButton(
                            onClick = {
                                openCourseOverrides.clear()
                                excludedInWhatIf.clear()
                                hypotheticalCourses = emptyList()
                            },
                        ) {
                            Text(stringResource(R.string.gpa_start_over))
                        }
                    }
                },
            )
            ThemedCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.gpa_now_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkMuted,
                        )
                        Text(
                            text = cumulativeResult?.let { String.format(Locale.ROOT, "%.2f", it.gpa) } ?: "—",
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.inkSecondary,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(R.string.gpa_what_if_heading),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                        )
                        Text(
                            text = whatIfResult?.let { String.format(Locale.ROOT, "%.2f", it.gpa) } ?: "—",
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.accent,
                        )
                    }
                }

                if (openCourses.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.gpa_what_if_open_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    for ((term, course) in openCourses) {
                        val termScale = gradeScaleStore.scale(term.gradeScaleID)
                        val picked = openCourseOverrides[course.id]
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Text(
                                text = stringResource(
                                    R.string.gpa_grade_of_fmt,
                                    course.code.ifBlank { course.title },
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.ink,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                FilterChip(
                                    selected = picked == null,
                                    onClick = { openCourseOverrides.remove(course.id) },
                                    label = { Text(stringResource(R.string.gpa_no_grade)) },
                                )
                                for (g in termScale.grades.filter { it.points != null }) {
                                    FilterChip(
                                        selected = picked == g.label,
                                        onClick = { openCourseOverrides[course.id] = g.label },
                                        label = { Text(g.label) },
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.gpa_what_if_hypothetical_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showAddHypotheticalDialog = true }) {
                        Text(stringResource(R.string.gpa_add_credits))
                    }
                }
                for (hyp in hypotheticalCourses) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "${stringResource(R.string.gpa_credits_count_fmt, formatGpaCredits(hyp.credits))} · ${hyp.grade}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink,
                        )
                        IconButton(
                            onClick = {
                                hypotheticalCourses = hypotheticalCourses.filterNot { it.id == hyp.id }
                            },
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_remove))
                        }
                    }
                }

                if (gradedCountedCourses.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.gpa_leave_courses_out),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.inkSecondary,
                    )
                    for ((_, course) in gradedCountedCourses) {
                        val isExcluded = excludedInWhatIf[course.id] == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isExcluded) {
                                        excludedInWhatIf.remove(course.id)
                                    } else {
                                        excludedInWhatIf[course.id] = true
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = isExcluded,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        excludedInWhatIf[course.id] = true
                                    } else {
                                        excludedInWhatIf.remove(course.id)
                                    }
                                },
                            )
                            Text(
                                text = "${course.code.ifBlank { course.title }} (${course.grade ?: ""})",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Target GPA Calculator
            SectionHeading(title = stringResource(R.string.gpa_target_heading))
            ThemedCard {
                val targetVal = parseFiniteNonNegativeDouble(targetGpaText)
                val plannedVal = parseFinitePositiveDouble(plannedCreditsText)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = targetGpaText,
                        onValueChange = { targetGpaText = it },
                        label = { Text(stringResource(R.string.gpa_target_label)) },
                        isError = targetGpaText.isNotBlank() && targetVal == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = plannedCreditsText,
                        onValueChange = { plannedCreditsText = it },
                        label = { Text(stringResource(R.string.gpa_planned_credits)) },
                        isError = plannedCreditsText.isNotBlank() && plannedVal == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                val maxScalePoints = activeScale.grades.mapNotNull { it.points }.maxOrNull() ?: 4.0
                if (targetVal == null || plannedVal == null) {
                    Text(
                        text = stringResource(R.string.gpa_target_enter_credits),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )
                } else {
                    val needed = GPA.requiredAverage(cumulativeResult, plannedVal, targetVal)
                    when {
                        needed == null || !needed.isFinite() -> {
                            Text(
                                text = stringResource(R.string.gpa_target_enter_credits),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary,
                            )
                        }
                        needed > maxScalePoints + 1e-9 -> {
                            Text(
                                text = stringResource(R.string.gpa_target_out_of_reach),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.danger,
                            )
                        }
                        needed <= 0.0 -> {
                            Text(
                                text = stringResource(R.string.gpa_target_already_safe),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.success,
                            )
                        }
                        else -> {
                            Text(
                                text = stringResource(
                                    R.string.gpa_target_needs_avg_fmt,
                                    String.format(Locale.ROOT, "%.2f", needed),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink,
                            )
                            val lowestGrade = GPA.lowestGrade(needed, activeScale)
                            if (lowestGrade != null) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.gpa_target_lowest_grade_fmt, lowestGrade),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.accent,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (addPastTermOpen) {
        AddPastGradesTermDialog(
            defaultYear = Year.now().value,
            defaultScaleId = chosenScaleId,
            scales = allScales,
            onSave = { newTerm ->
                timetableStore.upsertTerm(newTerm)
                gradeScaleStore.adoptInUse()
                addPastTermOpen = false
            },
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
            term = term,
            existingCourse = null,
            scale = gradeScaleStore.scale(term.gradeScaleID),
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
            term = term,
            existingCourse = course,
            scale = gradeScaleStore.scale(term.gradeScaleID),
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

    if (pickingGlobalScale) {
        ScalePickerDialog(
            title = stringResource(R.string.gpa_grade_scale),
            scales = allScales,
            selectedId = GradeScale.canonicalID(chosenScaleId),
            includeSameAsEverywhere = false,
            onSelect = { selected ->
                if (selected != null) {
                    gradeScaleStore.setChosen(selected)
                    gradeScaleStore.adoptInUse()
                }
                pickingGlobalScale = false
            },
            onDismiss = { pickingGlobalScale = false },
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

    if (showAddHypotheticalDialog) {
        AddHypotheticalCourseDialog(
            scale = activeScale,
            onAdd = { credits, grade ->
                hypotheticalCourses = hypotheticalCourses + HypotheticalCourse(credits = credits, grade = grade)
                showAddHypotheticalDialog = false
            },
            onDismiss = { showAddHypotheticalDialog = false },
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
                                text = "${c.name} · ${formatGpaCredits(c.credits)} · ${c.grade ?: "—"}",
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddPastGradesTermDialog(
    defaultYear: Int,
    defaultScaleId: String,
    scales: List<GradeScale>,
    onSave: (Timetable) -> Unit,
    onDismiss: () -> Unit,
) {
    var yearText by remember { mutableStateOf(defaultYear.toString()) }
    var season by remember { mutableStateOf(Season.SPRING) }
    var title by remember { mutableStateOf("") }
    var titleEdited by remember { mutableStateOf(false) }
    var selectedScaleId by remember { mutableStateOf(defaultScaleId) }

    val seasonLabel = stringResource(
        when (season) {
            Season.SPRING -> R.string.season_spring
            Season.SUMMER -> R.string.season_summer
            Season.FALL -> R.string.season_fall
            Season.WINTER -> R.string.season_winter
        },
    )
    LaunchedEffect(yearText, season, seasonLabel, titleEdited) {
        if (!titleEdited) {
            val y = yearText.toIntOrNull()
            title = if (y != null) "$y $seasonLabel" else seasonLabel
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.term_new_title)) },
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
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (s in Season.entries) {
                        val label = stringResource(
                            when (s) {
                                Season.SPRING -> R.string.season_spring
                                Season.SUMMER -> R.string.season_summer
                                Season.FALL -> R.string.season_fall
                                Season.WINTER -> R.string.season_winter
                            },
                        )
                        FilterChip(
                            selected = season == s,
                            onClick = { season = s },
                            label = { Text(label) },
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
                Text(
                    text = stringResource(R.string.gpa_scale_for_term),
                    style = MaterialTheme.typography.labelMedium,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (scale in scales) {
                        FilterChip(
                            selected = selectedScaleId == scale.id,
                            onClick = { selectedScaleId = scale.id },
                            label = { Text(scale.name ?: scale.id) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        Timetable(
                            title = title.trim(),
                            year = yearText.toIntOrNull(),
                            season = season,
                            gradeScaleID = selectedScaleId,
                            gradesOnly = true,
                        ),
                    )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GpaCourseEditorDialog(
    term: Timetable,
    existingCourse: Course?,
    scale: GradeScale,
    onSave: (Course) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    var code by remember { mutableStateOf(existingCourse?.code ?: "") }
    var title by remember { mutableStateOf(existingCourse?.title ?: "") }
    var creditsText by remember {
        mutableStateOf(existingCourse?.credits?.let { formatGpaCredits(it) } ?: "2")
    }
    var selectedGrade by remember { mutableStateOf(existingCourse?.grade) }
    var gpaMode by remember { mutableStateOf(existingCourse?.gpaMode ?: GPAMode.COUNTED) }
    var confirmDelete by remember { mutableStateOf(false) }

    val trimmedCredits = creditsText.trim()
    val parsedCredits = if (trimmedCredits.isEmpty()) null else parseFiniteNonNegativeDouble(trimmedCredits)
    val creditsValid = trimmedCredits.isEmpty() || parsedCredits != null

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
                        label = { Text(stringResource(R.string.gpa_no_grade)) },
                    )
                    for (g in scale.grades) {
                        FilterChip(
                            selected = selectedGrade.equals(g.label, ignoreCase = true),
                            onClick = { selectedGrade = g.label },
                            label = { Text(g.label) },
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.gpa_in_gpa_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (mode in GPAMode.entries) {
                        val labelRes = when (mode) {
                            GPAMode.COUNTED -> R.string.gpa_mode_counted
                            GPAMode.EXCLUDED -> R.string.gpa_mode_excluded
                            GPAMode.PASS_FAIL -> R.string.gpa_mode_pass_fail
                        }
                        FilterChip(
                            selected = gpaMode == mode,
                            onClick = { gpaMode = mode },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.gpa_mode_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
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
                enabled = (code.isNotBlank() || title.isNotBlank()) && creditsValid,
                onClick = {
                    val saved = Course(
                        id = existingCourse?.id ?: UUID.randomUUID(),
                        code = code.trim(),
                        title = title.trim(),
                        color = existingCourse?.color ?: CourseColor.entries[term.courses.size % CourseColor.entries.size],
                        meetings = existingCourse?.meetings ?: emptyList(),
                        credits = parsedCredits,
                        grade = selectedGrade,
                        gpaMode = gpaMode,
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

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.course_delete_confirm)) },
            text = if (existingCourse != null && existingCourse.meetings.isNotEmpty()) {
                { Text(stringResource(R.string.gpa_course_delete_timetable_note)) }
            } else {
                null
            },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddHypotheticalCourseDialog(
    scale: GradeScale,
    onAdd: (Double, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var creditsText by remember { mutableStateOf("2") }
    val countedGrades = remember(scale) { scale.grades.filter { it.points != null } }
    var gradeLabel by remember(countedGrades) { mutableStateOf(countedGrades.firstOrNull()?.label ?: "") }
    val parsedCredits = parseFinitePositiveDouble(creditsText)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.gpa_add_credits)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = creditsText,
                    onValueChange = { creditsText = it },
                    label = { Text(stringResource(R.string.course_credits)) },
                    isError = creditsText.isNotBlank() && parsedCredits == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (g in countedGrades) {
                        FilterChip(
                            selected = gradeLabel == g.label,
                            onClick = { gradeLabel = g.label },
                            label = { Text(g.label) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsedCredits != null && gradeLabel.isNotBlank(),
                onClick = { if (parsedCredits != null) onAdd(parsedCredits, gradeLabel) },
            ) {
                Text(stringResource(R.string.action_add))
            }
        },
        dismissButton = {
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

private fun formatGpaCredits(value: Double): String =
    if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.ROOT, "%.1f", value)
    }
