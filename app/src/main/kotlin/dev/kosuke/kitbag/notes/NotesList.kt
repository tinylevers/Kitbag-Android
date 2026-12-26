package dev.kosuke.kitbag.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.Course
import dev.kosuke.kitbag.core.Note
import dev.kosuke.kitbag.home.ModuleTopBar
import dev.kosuke.kitbag.theme.EmptyState
import dev.kosuke.kitbag.theme.LocalKitbagColors

import dev.kosuke.kitbag.theme.SectionHeading
import dev.kosuke.kitbag.theme.ThemedCard
import dev.kosuke.kitbag.theme.blockColor
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/** The list of notes: a search field, the pinned notes and then the others, and a button for a new one. */
@Composable
internal fun NotesListPane(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    unreadableNotice: Boolean,
    saveFailedNotice: Boolean,
    onDismissNotices: () -> Unit,
    visibleNotes: List<Note>,
    coursesById: Map<UUID, Course>,
    zone: ZoneId,
    selectedNoteId: UUID?,
    onSelectNote: (UUID) -> Unit,
    onSetPinned: (UUID, Boolean) -> Unit,
    onDelete: (UUID) -> Unit,
    onCreateNote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKitbagColors.current

    @Composable
    fun group(notes: List<Note>) {
        ThemedCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
            for ((index, note) in notes.withIndex()) {
                key(note.id) {
                    SwipeActions(
                        isPinned = note.isPinned,
                        onPin = { onSetPinned(note.id, !note.isPinned) },
                        onDelete = { onDelete(note.id) },
                    ) {
                        NoteRow(
                            note = note,
                            course = note.courseID?.let { coursesById[it] },
                            zone = zone,
                            isSelected = note.id == selectedNoteId,
                            onClick = { onSelectNote(note.id) },
                            onPin = { onSetPinned(note.id, !note.isPinned) },
                            onDelete = { onDelete(note.id) },
                        )
                    }
                }
                if (index < notes.lastIndex) {
                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp), color = colors.rule)
                }
            }
        }
    }

    Box(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            ModuleTopBar(title = stringResource(R.string.module_notes))

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (unreadableNotice || saveFailedNotice) {
                    item(key = "notices") {
                        NoteNoticeBanner(unreadableNotice, saveFailedNotice, onDismissNotices)
                    }
                }

                item(key = "search") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(text = stringResource(R.string.notes_search_placeholder)) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.inkSecondary)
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
                        shape = CircleShape,
                    )
                }

                if (visibleNotes.isEmpty()) {
                    item(key = "empty") {
                        if (searchQuery.isBlank()) {
                            EmptyState(
                                icon = Icons.Rounded.Description,
                                title = stringResource(R.string.notes_empty_title),
                                message = stringResource(R.string.notes_empty_hint),
                            )
                        } else {
                            EmptyState(
                                icon = Icons.Rounded.Search,
                                title = stringResource(R.string.notes_search_empty_title),
                                message = stringResource(R.string.notes_search_empty_fmt, searchQuery.trim()),
                            )
                        }
                    }
                } else {
                    val pinned = visibleNotes.filter { it.isPinned }
                    if (searchQuery.isBlank() && pinned.isNotEmpty()) {
                        val others = visibleNotes.filterNot { it.isPinned }
                        item(key = "pinned") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SectionHeading(
                                    title = stringResource(R.string.notes_pinned_heading),
                                    modifier = Modifier.padding(start = 16.dp),
                                )
                                group(pinned)
                            }
                        }
                        if (others.isNotEmpty()) {
                            item(key = "others") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SectionHeading(
                                        title = stringResource(R.string.notes_all_heading),
                                        modifier = Modifier.padding(start = 16.dp),
                                    )
                                    group(others)
                                }
                            }
                        }
                    } else {
                        item(key = "results") { group(visibleNotes) }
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
            shape = CircleShape,
        ) {
            Icon(imageVector = Icons.Rounded.EditNote, contentDescription = stringResource(R.string.notes_new_note))
        }
    }
}

@Composable
private fun NoteNoticeBanner(unreadable: Boolean, saveFailed: Boolean, onDismiss: () -> Unit) {
    val colors = LocalKitbagColors.current
    ThemedCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.warning.copy(alpha = 0.14f)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (unreadable) Text(stringResource(R.string.notes_unreadable_notice), fontSize = 13.sp)
            if (saveFailed) {
                Text(stringResource(R.string.notes_save_failed_notice), fontSize = 13.sp, color = colors.danger)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_dismiss)) }
            }
        }
    }
}

/** A swipe towards the start deletes the note; towards the end pins or unpins it. */
@Composable
private fun SwipeActions(
    isPinned: Boolean,
    onPin: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val state = rememberSwipeToDismissBoxState()
    LaunchedEffect(state.currentValue) {
        when (state.currentValue) {
            SwipeToDismissBoxValue.EndToStart -> onDelete()
            SwipeToDismissBoxValue.StartToEnd -> {
                onPin()
                state.reset()
            }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val pinning = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val deleting = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            if (pinning || deleting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (deleting) colors.danger else colors.warning)
                        .padding(horizontal = 20.dp),
                    contentAlignment = if (deleting) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    Icon(
                        imageVector = if (deleting) Icons.Rounded.Delete else Icons.Rounded.PushPin,
                        contentDescription = stringResource(
                            when {
                                deleting -> R.string.action_delete
                                isPinned -> R.string.notes_unpin
                                else -> R.string.notes_pin
                            },
                        ),
                        tint = Color.White,
                    )
                }
            }
        },
    ) {
        Box(Modifier.background(colors.surface)) { content() }
    }
}

@Composable
private fun NoteRow(
    note: Note,
    course: Course?,
    zone: ZoneId,
    isSelected: Boolean,
    onClick: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    val locale = Locale.getDefault()
    val modified = DateTimeFormatter
        .ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMdjm"), locale)
        .format(note.modifiedAt.atZone(zone))
    val pinLabel = stringResource(if (note.isPinned) R.string.notes_unpin else R.string.notes_pin)
    val deleteLabel = stringResource(R.string.action_delete)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) colors.accentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            // The swipes, for those who cannot swipe.
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(pinLabel) {
                        onPin()
                        true
                    },
                    CustomAccessibilityAction(deleteLabel) {
                        onDelete()
                        true
                    },
                )
            }
            .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = note.title.ifBlank { stringResource(R.string.today_new_note) },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (note.isPinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = stringResource(R.string.notes_pinned_heading),
                        tint = colors.warning,
                        modifier = Modifier.size(14.dp),
                    )
                }
                if (note.attachments.isNotEmpty()) {
                    val count = note.attachments.size
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = pluralStringResource(R.plurals.notes_attachments, count, count),
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(count.toString(), fontSize = 12.sp, color = colors.inkSecondary)
                }
            }
            if (note.preview.isNotBlank()) {
                Text(
                    text = note.preview,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    color = colors.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(modified, fontSize = 12.sp, color = colors.inkSecondary)
                if (course != null) {
                    Box(
                        Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(course.color.blockColor(colors.isDark))
                            .border(0.5.dp, colors.ink.copy(alpha = 0.25f), CircleShape),
                    )
                    Text(course.code, fontSize = 12.sp, color = colors.inkSecondary)
                }
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.inkSecondary.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp),
        )
    }
}
