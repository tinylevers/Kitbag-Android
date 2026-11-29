package dev.kosuke.kitbag.notes

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.Formatter
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.LayoutWidth
import dev.kosuke.kitbag.core.LocalDate
import dev.kosuke.kitbag.core.Note
import dev.kosuke.kitbag.core.NoteAttachment
import dev.kosuke.kitbag.core.NoteBook
import dev.kosuke.kitbag.home.ModuleTopBar
import dev.kosuke.kitbag.support.ShareHelper
import dev.kosuke.kitbag.support.findActivity
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.theme.strongColor
import dev.kosuke.kitbag.timetable.TimetableStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.UUID

/**
 * Notes module with search, pinned/recent list, course labels, and full [NoteEditorView].
 */
@Composable
fun NotesScreen(
    noteStore: NoteStore,
    timetableStore: TimetableStore,
    modifier: Modifier = Modifier,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    initialNoteId: UUID? = null,
    onConsumeInitialNote: () -> Unit = {},
) {
    val colors = LocalKitbagColors.current
    val book by noteStore.book.collectAsState()
    val unreadableNotice by noteStore.setAsideUnreadableFile.collectAsState()
    val saveFailedNotice by noteStore.lastSaveFailed.collectAsState()
    val library by timetableStore.library.collectAsState()

    var openNoteIdRaw by rememberSaveable { mutableStateOf<String?>(null) }
    val openNoteId = remember(openNoteIdRaw) {
        openNoteIdRaw?.let { runCatching { UUID.fromString(it) }.getOrNull() }
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(initialNoteId) {
        if (initialNoteId != null) {
            if (noteStore.book.value.note(initialNoteId) != null) {
                openNoteIdRaw = initialNoteId.toString()
            }
            onConsumeInitialNote()
        }
    }

    val courses = remember(library) {
        library.ordered.flatMap { it.courses }.distinctBy { it.id }
    }
    val coursesById = remember(courses) { courses.associateBy { it.id } }
    val latestCourses by rememberUpdatedState(courses)
    val latestCoursesById by rememberUpdatedState(coursesById)

    val editorContent = remember(noteStore) {
        movableContentOf { noteId: UUID, showBack: Boolean ->
            NoteEditorView(
                noteId = noteId,
                noteStore = noteStore,
                courses = latestCourses,
                coursesById = latestCoursesById,
                onBack = { openNoteIdRaw = null },
                showBackButton = showBack,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    val visibleNotes = remember(book, searchQuery) {
        book.search(searchQuery).filterNot { it.isEmpty }
    }
    val pinnedNotes = remember(visibleNotes) { visibleNotes.filter { it.isPinned } }
    val otherNotes = remember(visibleNotes) { visibleNotes.filterNot { it.isPinned } }
    val allNonEmpty = remember(book) { book.notes.any { !it.isEmpty } }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val layoutWidth = LayoutWidth.fromWidth(maxWidth.value.toDouble())
        val activeOpenId = openNoteId

        BackHandler(enabled = !layoutWidth.hasTwoPanes && activeOpenId != null) {
            openNoteIdRaw = null
        }

        if (layoutWidth.hasTwoPanes) {
            Row(modifier = Modifier.fillMaxSize()) {
                NotesListPane(
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    unreadableNotice = unreadableNotice,
                    saveFailedNotice = saveFailedNotice,
                    onDismissNotices = noteStore::dismissNotices,
                    allNonEmpty = allNonEmpty,
                    visibleNotes = visibleNotes,
                    pinnedNotes = pinnedNotes,
                    otherNotes = otherNotes,
                    coursesById = coursesById,
                    zone = zone,
                    now = now,
                    selectedNoteId = activeOpenId,
                    onSelectNote = { id -> openNoteIdRaw = id.toString() },
                    onCreateNote = {
                        val created = noteStore.create()
                        openNoteIdRaw = created.id.toString()
                    },
                    modifier = Modifier
                        .weight(0.85f)
                        .fillMaxHeight(),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(colors.rule),
                )
                Box(
                    modifier = Modifier
                        .weight(1.15f)
                        .fillMaxHeight(),
                ) {
                    if (activeOpenId != null) {
                        editorContent(activeOpenId, false)
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ThemedCard(
                                modifier = Modifier.widthIn(max = 380.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(colors.accentSoft),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Description,
                                            contentDescription = null,
                                            tint = colors.accent,
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.notes_empty_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.ink,
                                    )
                                    Text(
                                        text = stringResource(R.string.notes_empty_hint),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.inkSecondary,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (activeOpenId != null) {
            editorContent(activeOpenId, true)
        } else {
            NotesListPane(
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                unreadableNotice = unreadableNotice,
                saveFailedNotice = saveFailedNotice,
                onDismissNotices = noteStore::dismissNotices,
                allNonEmpty = allNonEmpty,
                visibleNotes = visibleNotes,
                pinnedNotes = pinnedNotes,
                otherNotes = otherNotes,
                coursesById = coursesById,
                zone = zone,
                now = now,
                selectedNoteId = null,
                onSelectNote = { id -> openNoteIdRaw = id.toString() },
                onCreateNote = {
                    val created = noteStore.create()
                    openNoteIdRaw = created.id.toString()
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun NotesListPane(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    unreadableNotice: Boolean,
    saveFailedNotice: Boolean,
    onDismissNotices: () -> Unit,
    allNonEmpty: Boolean,
    visibleNotes: List<Note>,
    pinnedNotes: List<Note>,
    otherNotes: List<Note>,
    coursesById: Map<UUID, Course>,
    zone: ZoneId,
    now: Instant,
    selectedNoteId: UUID?,
    onSelectNote: (UUID) -> Unit,
    onCreateNote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current
    Box(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            ModuleTopBar(title = stringResource(R.string.module_notes))

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 6.dp,
                    bottom = 88.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (unreadableNotice || saveFailedNotice) {
                    item(key = "notices") {
                        NoteNoticeBanner(
                            unreadable = unreadableNotice,
                            saveFailed = saveFailedNotice,
                            onDismiss = onDismissNotices,
                        )
                    }
                }

                item(key = "search") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = {
                            Text(text = stringResource(R.string.notes_search_placeholder))
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = colors.inkSecondary,
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.action_dismiss),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        shape = RoundedCornerShape(14.dp),
                    )
                }

                if (!allNonEmpty && searchQuery.isBlank()) {
                    item(key = "empty") {
                        ThemedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(colors.accentSoft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = colors.accent,
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.notes_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.ink,
                                )
                                Text(
                                    text = stringResource(R.string.notes_empty_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.inkSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else if (visibleNotes.isEmpty() && searchQuery.isNotBlank()) {
                    item(key = "search_empty") {
                        ThemedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.notes_search_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.ink,
                                )
                                Text(
                                    text = stringResource(R.string.notes_search_empty_fmt, searchQuery.trim()),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.inkSecondary,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    if (pinnedNotes.isNotEmpty()) {
                        item(key = "pinned_header") {
                            SectionHeading(title = stringResource(R.string.notes_pinned_heading))
                        }
                        items(pinnedNotes, key = { "pin_${it.id}" }) { note ->
                            NoteRow(
                                note = note,
                                course = note.courseID?.let { coursesById[it] },
                                zone = zone,
                                now = now,
                                isSelected = note.id == selectedNoteId,
                                onClick = { onSelectNote(note.id) },
                            )
                        }
                    }
                    if (otherNotes.isNotEmpty()) {
                        item(key = "all_header") {
                            SectionHeading(title = stringResource(R.string.notes_all_heading))
                        }
                        items(otherNotes, key = { "note_${it.id}" }) { note ->
                            NoteRow(
                                note = note,
                                course = note.courseID?.let { coursesById[it] },
                                zone = zone,
                                now = now,
                                isSelected = note.id == selectedNoteId,
                                onClick = { onSelectNote(note.id) },
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onCreateNote,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp),
            containerColor = colors.accent,
            contentColor = colors.onAccent,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.notes_new_note),
            )
        }
    }
}

@Composable
private fun NoteNoticeBanner(
    unreadable: Boolean,
    saveFailed: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    ThemedCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = colors.warning.copy(alpha = 0.14f),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (unreadable) {
                Text(
                    text = stringResource(R.string.notes_unreadable_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.ink,
                )
            }
            if (saveFailed) {
                Text(
                    text = stringResource(R.string.notes_save_failed_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.danger,
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.action_dismiss))
                }
            }
        }
    }
}

@Composable
private fun NoteRow(
    note: Note,
    course: Course?,
    zone: ZoneId,
    now: Instant,
    isSelected: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val modifiedText = remember(note.modifiedAt, zone, now) {
        val modDate = LocalDate.from(note.modifiedAt, zone)
        val today = LocalDate.from(now, zone)
        if (modDate == today) {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                .withLocale(Locale.getDefault())
                .format(note.modifiedAt.atZone(zone))
        } else {
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(Locale.getDefault())
                .format(modDate.toJavaLocalDate())
        }
    }

    ThemedCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (isSelected) colors.accentSoft else null,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = note.title.ifBlank { stringResource(R.string.today_new_note) },
                style = MaterialTheme.typography.titleMedium,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (note.attachments.isNotEmpty()) {
                    Surface(
                        color = colors.surfaceElevated,
                        contentColor = colors.inkSecondary,
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AttachFile,
                                contentDescription = stringResource(
                                    R.string.notes_attachments_count_fmt,
                                    note.attachments.size,
                                ),
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = note.attachments.size.toString(),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
                if (note.isPinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = stringResource(R.string.notes_pin),
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        if (note.preview.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = note.preview,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (course != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(course.color.strongColor()),
                    )
                    Text(
                        text = course.code.ifBlank { course.title },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            Text(
                text = modifiedText,
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted,
            )
        }
    }
}

/**
 * Full-screen Markdown note editor with pin toggle, course tagging, Photo Picker & SAF attachments,
 * share sheet, delete confirmation, and automatic empty-note cleanup on exit.
 */
@Composable
fun NoteEditorView(
    noteId: UUID,
    noteStore: NoteStore,
    courses: List<Course>,
    coursesById: Map<UUID, Course>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = true,
) {
    val context = LocalContext.current
    val colors = LocalKitbagColors.current
    val scope = rememberCoroutineScope()
    val book by noteStore.book.collectAsState()
    val note = book.note(noteId)

    var showCourseMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var attachFailed by remember { mutableStateOf(false) }

    val activity = remember(context) { context.findActivity() }
    DisposableEffect(noteId) {
        onDispose {
            if (activity?.isChangingConfigurations == true) {
                noteStore.saveNow()
            } else {
                noteStore.finish(noteId)
            }
        }
    }

    fun attachUris(uris: List<Uri>, defaultBaseName: String) {
        if (uris.isEmpty()) return
        scope.launch {
            var anyFailed = false
            withContext(Dispatchers.IO) {
                for (uri in uris) {
                    val fileName = resolveUriDisplayName(context, uri, defaultBaseName)
                    val attached = ShareHelper.withUriInputStream(context, uri) { stream ->
                        noteStore.attachStream(stream, fileName, noteId)
                    }
                    if (attached == null) {
                        anyFailed = true
                    }
                }
            }
            if (anyFailed) {
                attachFailed = true
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        attachUris(uris, defaultBaseName = "photo")
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        attachUris(uris, defaultBaseName = "attachment")
    }

    fun launchPhotoPicker() {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    fun launchFilePicker() {
        filePickerLauncher.launch(arrayOf("*/*"))
    }

    if (note == null) {
        LaunchedEffect(noteId) {
            onBack()
        }
        return
    }

    val assignedCourse = note.courseID?.let { coursesById[it] }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(
                    start = if (showBackButton) 8.dp else 16.dp,
                    end = 66.dp,
                    top = 8.dp,
                    bottom = 6.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                if (showBackButton) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back),
                            tint = colors.ink,
                        )
                    }
                }

                Box {
                    Surface(
                        onClick = { showCourseMenu = true },
                        shape = RoundedCornerShape(999.dp),
                        color = colors.surfaceElevated,
                        contentColor = colors.ink,
                        border = BorderStroke(1.dp, colors.rule),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (assignedCourse != null) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(assignedCourse.color.strongColor()),
                                )
                                Text(
                                    text = assignedCourse.code.ifBlank { assignedCourse.title },
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.School,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = colors.inkSecondary,
                                )
                                Text(
                                    text = stringResource(R.string.notes_no_course),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = showCourseMenu,
                        onDismissRequest = { showCourseMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.notes_no_course)) },
                            onClick = {
                                showCourseMenu = false
                                noteStore.setCourse(noteId, null)
                            },
                        )
                        for (course in courses) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(course.color.strongColor()),
                                    )
                                },
                                text = {
                                    Text(
                                        text = listOfNotNull(
                                            course.code.takeIf { it.isNotBlank() },
                                            course.title.takeIf { it.isNotBlank() },
                                        ).joinToString(" · "),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                onClick = {
                                    showCourseMenu = false
                                    noteStore.setCourse(noteId, course.id)
                                },
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { noteStore.setPinned(noteId, !note.isPinned) },
                    modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp),
                ) {
                    Icon(
                        imageVector = if (note.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = stringResource(
                            if (note.isPinned) R.string.notes_unpin else R.string.notes_pin,
                        ),
                        tint = if (note.isPinned) colors.accent else colors.inkSecondary,
                    )
                }

                Box {
                    IconButton(
                        onClick = { showAttachMenu = true },
                        modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AttachFile,
                            contentDescription = stringResource(R.string.notes_attach),
                            tint = colors.ink,
                        )
                    }
                    DropdownMenu(
                        expanded = showAttachMenu,
                        onDismissRequest = { showAttachMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.notes_add_photo)) },
                            onClick = {
                                showAttachMenu = false
                                launchPhotoPicker()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.notes_attach_file)) },
                            onClick = {
                                showAttachMenu = false
                                launchFilePicker()
                            },
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { showMoreMenu = true },
                        modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.notes_share),
                            tint = colors.ink,
                        )
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.notes_share)) },
                            enabled = note.body.isNotBlank(),
                            onClick = {
                                showMoreMenu = false
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, note.body)
                                }
                                try {
                                    context.startActivity(Intent.createChooser(sendIntent, null))
                                } catch (_: ActivityNotFoundException) {
                                    // No share target installed.
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_delete),
                                    color = colors.danger,
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                confirmDelete = true
                            },
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = colors.rule)

        key(noteId) {
            MarkdownEditor(
                text = note.body,
                onTextChange = { updated -> noteStore.updateBody(noteId, updated) },
                onPickPhoto = { launchPhotoPicker() },
                onPickFile = { launchFilePicker() },
                attachmentStrip = if (note.attachments.isNotEmpty()) {
                    {
                        AttachmentStrip(
                            noteId = noteId,
                            attachments = note.attachments,
                            noteStore = noteStore,
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.notes_delete_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        noteStore.remove(noteId)
                        onBack()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = colors.danger,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (attachFailed) {
        AlertDialog(
            onDismissRequest = { attachFailed = false },
            title = { Text(stringResource(R.string.notes_attach_failed)) },
            confirmButton = {
                TextButton(onClick = { attachFailed = false }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }
}

@Composable
private fun AttachmentStrip(
    noteId: UUID,
    attachments: List<NoteAttachment>,
    noteStore: NoteStore,
) {
    val colors = LocalKitbagColors.current
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = colors.rule)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceElevated.copy(alpha = 0.6f)),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(attachments, key = { it.id }) { attachment ->
                AttachmentCard(
                    noteId = noteId,
                    attachment = attachment,
                    noteStore = noteStore,
                    onOpen = {
                        openAttachmentFile(context, noteStore, noteId, attachment)
                    },
                    onShare = {
                        shareAttachmentFile(context, noteStore, noteId, attachment)
                    },
                    onRemove = {
                        noteStore.removeAttachment(attachment.id, noteId)
                    },
                )
            }
        }
    }
}

@Composable
private fun AttachmentCard(
    noteId: UUID,
    attachment: NoteAttachment,
    noteStore: NoteStore,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }

    val storedFile = remember(noteId, attachment.id, attachment.storedName) {
        try {
            noteStore.attachmentFile(noteId, attachment)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    val thumbnail by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = storedFile?.absolutePath,
        key2 = attachment.isImage,
    ) {
        value = if (attachment.isImage && storedFile != null && storedFile.exists()) {
            withContext(Dispatchers.IO) {
                decodeSampledThumbnail(storedFile, targetPx = 160)
            }
        } else {
            null
        }
    }

    Box {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = { showMenu = true },
                ),
            shape = RoundedCornerShape(12.dp),
            color = colors.surface,
            contentColor = colors.ink,
            border = BorderStroke(1.dp, colors.ruleStrong),
        ) {
            if (attachment.isImage) {
                Box(modifier = Modifier.size(76.dp)) {
                    val bmp = thumbnail
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = attachment.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(colors.surfaceElevated),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.InsertDriveFile,
                                contentDescription = attachment.name,
                                tint = colors.inkSecondary,
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .sizeIn(maxWidth = 190.dp)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.InsertDriveFile,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = attachment.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = Formatter.formatShortFileSize(context, attachment.byteCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkMuted,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.notes_open_attachment)) },
                onClick = {
                    showMenu = false
                    onOpen()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.notes_share)) },
                onClick = {
                    showMenu = false
                    onShare()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.notes_remove_attachment),
                        color = colors.danger,
                    )
                },
                onClick = {
                    showMenu = false
                    onRemove()
                },
            )
        }
    }
}

private fun decodeSampledThumbnail(file: File, targetPx: Int): ImageBitmap? = try {
    val boundsOpts = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
    }
    BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
    val width = boundsOpts.outWidth
    val height = boundsOpts.outHeight
    if (width <= 0 || height <= 0) {
        null
    } else {
        var sampleSize = 1
        while ((width / sampleSize) > targetPx * 2 && (height / sampleSize) > targetPx * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
        }
        BitmapFactory.decodeFile(file.absolutePath, decodeOpts)?.asImageBitmap()
    }
} catch (_: Exception) {
    null
}

private fun openAttachmentFile(
    context: Context,
    noteStore: NoteStore,
    noteId: UUID,
    attachment: NoteAttachment,
) {
    val file = try {
        noteStore.attachmentFile(noteId, attachment)
    } catch (_: IllegalArgumentException) {
        return
    }
    if (!file.exists()) return
    val mimeType = mimeTypeForAttachment(attachment)
    val uri = try {
        ShareHelper.uriForExport(context, file)
    } catch (_: IllegalArgumentException) {
        return
    }
    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(viewIntent)
    } catch (_: ActivityNotFoundException) {
        ShareHelper.shareFile(context, file, mimeType)
    }
}

private fun shareAttachmentFile(
    context: Context,
    noteStore: NoteStore,
    noteId: UUID,
    attachment: NoteAttachment,
) {
    val file = try {
        noteStore.attachmentFile(noteId, attachment)
    } catch (_: IllegalArgumentException) {
        return
    }
    if (!file.exists()) return
    val mimeType = mimeTypeForAttachment(attachment)
    try {
        ShareHelper.shareFile(context, file, mimeType)
    } catch (_: IllegalArgumentException) {
        // Ignore if file cannot be exposed via FileProvider.
    }
}

private fun mimeTypeForAttachment(attachment: NoteAttachment): String {
    val ext = attachment.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val mapped = if (ext.isNotEmpty()) {
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    } else {
        null
    }
    return mapped ?: if (attachment.isImage) "image/*" else "application/octet-stream"
}

private fun resolveUriDisplayName(context: Context, uri: Uri, defaultBase: String): String {
    var displayName: String? = null
    try {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    displayName = cursor.getString(idx)
                }
            }
        }
    } catch (_: Exception) {
        displayName = null
    }
    val raw = displayName?.trim()?.takeIf { it.isNotEmpty() }
    val mime = try {
        context.contentResolver.getType(uri)
    } catch (_: Exception) {
        null
    }
    val ext = mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
    return when {
        raw != null && raw.contains('.') -> raw
        raw != null && !ext.isNullOrBlank() -> "$raw.$ext"
        raw != null -> raw
        !ext.isNullOrBlank() -> "$defaultBase.$ext"
        else -> defaultBase
    }
}
