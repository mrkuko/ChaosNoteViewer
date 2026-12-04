package com.chaosnoteviewer.ui.screens

import com.chaosnoteviewer.ui.AppIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chaosnoteviewer.data.NoteEntity
import com.chaosnoteviewer.data.NoteFilter
import com.chaosnoteviewer.data.NoteQuery
import com.chaosnoteviewer.data.SortField
import com.chaosnoteviewer.ui.ListState
import com.chaosnoteviewer.ui.NotesViewModel
import com.chaosnoteviewer.ui.SyncViewModel
import com.chaosnoteviewer.sync.KeyPhase
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size
import com.chaosnoteviewer.ui.NoteText
import com.chaosnoteviewer.ui.Markdown
import com.chaosnoteviewer.ui.TagList
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Switch
import androidx.compose.runtime.saveable.rememberSaveable
import com.chaosnoteviewer.data.Tags
import com.chaosnoteviewer.ui.TagChip
import com.chaosnoteviewer.data.NoteFields
import com.chaosnoteviewer.ui.linkify
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chaosnoteviewer.ui.UpdateViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesListScreen(vm: NotesViewModel, syncVm: SyncViewModel, onOpenNote: (String) -> Unit, onNewNote: () -> Unit, onOpenSettings: () -> Unit, onOpenCalendar: () -> Unit = {}) {
    val state by vm.list.collectAsStateWithLifecycle()
    val sync by syncVm.state.collectAsStateWithLifecycle()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var sortMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var confirmDeleteCompleted by remember { mutableStateOf(false) }
    // the tag filter row: open by the tag button, and shown anyway while tags are chosen (desktop tagBarShown)
    var tagBarOpen by rememberSaveable { mutableStateOf(false) }
    val tagBarShown = tagBarOpen || state.tagFilter.isNotEmpty()

    // Back closes the open drawer first
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }

    // Side navigation, pulled out from the left edge or with the menu button: which notes the list
    // shows, settings at the bottom (same structure as the desktop app).
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet {
                Text(
                    "Chaos Note Viewer",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                )
                for (f in NoteFilter.entries.filter { it != NoteFilter.IDEAS })
                    NavigationDrawerItem(
                        icon = { AppIcon(f.iconName) },
                        label = { Text(f.menuLabel) },
                        badge = { Text((state.counts[f] ?: 0).toString()) },
                        selected = state.filter == f,
                        onClick = { vm.setFilter(f); scope.launch { drawer.close() } },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                // under Important, like on desktop
                NavigationDrawerItem(
                    icon = { AppIcon("calendar") },
                    label = { Text("Calendar") },
                    selected = false,
                    onClick = { scope.launch { drawer.close() }; onOpenCalendar() },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                // under Calendar, like on desktop
                NavigationDrawerItem(
                    icon = { AppIcon(NoteFilter.IDEAS.iconName) },
                    label = { Text(NoteFilter.IDEAS.menuLabel) },
                    badge = { Text((state.counts[NoteFilter.IDEAS] ?: 0).toString()) },
                    selected = state.filter == NoteFilter.IDEAS,
                    onClick = { vm.setFilter(NoteFilter.IDEAS); scope.launch { drawer.close() } },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                Spacer(Modifier.weight(1f))
                HorizontalDivider(Modifier.padding(horizontal = 28.dp))
                NavigationDrawerItem(
                    icon = { AppIcon("gear") },
                    label = { Text("Settings") },
                    selected = false,
                    onClick = { scope.launch { drawer.close() }; onOpenSettings() },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(state.filter.title) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawer.open() } }) {
                            AppIcon("menu", "Menu")
                        }
                    },
                    actions = {
                        // sync: only when signed in; while the key is not ready it leads to the key in Settings
                        if (sync.signedIn)
                            IconButton(
                                onClick = { if (sync.phase == KeyPhase.Ready) syncVm.sync() else onOpenSettings() },
                                enabled = !sync.syncing,
                            ) {
                                if (sync.syncing)
                                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                else
                                    AppIcon(
                                        "sync-arrows",
                                        "Sync",
                                        tint = if (sync.syncError.isNotEmpty() || sync.phase != KeyPhase.Ready) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurface,
                                    )
                            }
                        IconButton(onClick = { vm.setStarredFirst(!state.starredFirst) }) {
                            AppIcon(
                                if (state.starredFirst) "star-filled" else "star",
                                if (state.starredFirst) "Starred notes first, tap to turn off" else "Show starred notes first",
                                tint = if (state.starredFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        // choose tags to narrow the list; a tap while the row is shown closes it and turns the filter off
                        IconButton(onClick = {
                            if (tagBarShown) { tagBarOpen = false; vm.clearTagFilter() } else tagBarOpen = true
                        }) {
                            AppIcon(
                                "tag",
                                when {
                                    state.tagFilter.isEmpty() -> if (tagBarShown) "Close the tag filter" else "Filter by tags"
                                    state.tagInvert -> "Hiding tags: ${state.tagFilter.joinToString()}. Tap to turn the filter off"
                                    else -> "Filtered by tags: ${state.tagFilter.joinToString()}. Tap to turn the filter off"
                                },
                                tint = if (tagBarShown) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Box {
                            IconButton(onClick = { sortMenu = true }) {
                                AppIcon("sort", "Sort")
                            }
                            SortMenu(state, expanded = sortMenu, onDismiss = { sortMenu = false }, onSort = vm::setSort)
                        }
                        // desktop shows this button only in the Completed list
                        if (state.filter == NoteFilter.COMPLETED && state.completedCount > 0)
                            Box {
                                IconButton(onClick = { moreMenu = true }) {
                                    AppIcon("more-vertical", "More")
                                }
                                DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Delete all completed (${state.completedCount})") },
                                        onClick = { moreMenu = false; confirmDeleteCompleted = true },
                                    )
                                }
                            }
                    },
                )
            },
            floatingActionButton = {
                FloatingActionButton(onClick = onNewNote) {
                    AppIcon("plus", "New note")
                }
            },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                UpdateNotice()
                if (tagBarShown)
                    TagFilterBar(state, onToggle = vm::toggleTagFilter, onInvert = vm::setTagInvert)
                // a forced order is on: show it, a tap goes back to your own order
                if (state.dragLocked)
                    Row(Modifier.padding(horizontal = 12.dp)) {
                        AssistChip(
                            onClick = { if (state.sorted) vm.setSort(SortField.OWN, false) else vm.setStarredFirst(false) },
                            label = { Text(if (state.sorted) state.sortText else "Starred first") },
                            trailingIcon = { AppIcon("x-circle", "Back to your order", size = 18.dp) },
                        )
                    }
                if (state.loaded && state.shown.isEmpty())
                    EmptyText(state)
                else
                    NotesList(state, vm, onOpenNote)
            }
        }
    }

    if (confirmDeleteCompleted) {
        val n = state.completedCount
        ConfirmDialog(
            title = "Delete completed notes?",
            text = if (n == 1) "1 completed note will be deleted." else "$n completed notes will be deleted.",
            confirm = "Delete",
            onConfirm = { vm.deleteCompleted() },
            onDismiss = { confirmDeleteCompleted = false },
        )
    }
}

private val NoteFilter.title: String
    get() = when (this) {
        NoteFilter.OPEN -> "Open notes"
        NoteFilter.COMPLETED -> "Completed"
        NoteFilter.ALL -> "All notes"
        NoteFilter.IMPORTANT -> "Important"
        NoteFilter.IDEAS -> "Ideas"
    }

private val NoteFilter.menuLabel: String
    get() = when (this) {
        NoteFilter.IMPORTANT -> "Important"
        else -> label
    }

private val NoteFilter.iconName: String
    get() = when (this) {
        NoteFilter.OPEN -> "checkbox"
        NoteFilter.COMPLETED -> "check-circle"
        NoteFilter.ALL -> "list"
        NoteFilter.IMPORTANT -> "exclamation"
        NoteFilter.IDEAS -> "bulb"
    }

// Every known tag as a chip, a tap chooses or drops it (several can be chosen). At the right end a switch inverts
// the filter: off, a note needs all the chosen tags, on, notes with any of them are hidden. Like desktop
// shared/TagFilterBar.qml.
@OptIn(ExperimentalLayoutApi::class)
// A newer version is out (update/Updates.kt): Open shows the release page with the APK, Later hides this version.
@Composable
private fun UpdateNotice() {
    val vm: UpdateViewModel = viewModel(factory = UpdateViewModel.Factory)
    val state by vm.state.collectAsStateWithLifecycle()
    val update = state.update
    if (!state.shown || update == null) return
    val context = LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Version ${update.version} is available",
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text("Open") }
            TextButton(onClick = { vm.dismiss() }) { Text("Later") }
        }
    }
}

@Composable
private fun TagFilterBar(state: ListState, onToggle: (String) -> Unit, onInvert: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        FlowRow(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            state.knownTags.forEach { t ->
                TagChip(t, selected = Tags.has(state.tagFilter, t), onClick = { onToggle(t) })
            }
        }
        Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Switch(checked = state.tagInvert, onCheckedChange = onInvert)
            Text("Invert", style = MaterialTheme.typography.labelSmall)
        }
    }
}

// Fields; picking the current forced field again flips its direction.
@Composable
private fun SortMenu(state: ListState, expanded: Boolean, onDismiss: () -> Unit, onSort: (SortField, Boolean) -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        for (field in SortField.offeredIn(state.filter)) {
            val current = state.sort == field
            DropdownMenuItem(
                text = {
                    Column {
                        Text(field.label)
                        if (current && field != SortField.OWN && field != SortField.UPCOMING)
                            Text(
                                (if (state.desc) field.descending else field.ascending) + " · tap to flip",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                    }
                },
                leadingIcon = { if (current) AppIcon("check") },
                onClick = {
                    if (current && field != SortField.OWN && field != SortField.UPCOMING) onSort(field, !state.desc)
                    else onSort(field, field.defaultDesc)
                    onDismiss()
                },
            )
        }
    }
}

@Composable
private fun EmptyText(state: ListState) {
    val text = when {
        state.total == 0 -> "No notes yet.\nPress + to add one."
        state.tagFilter.isNotEmpty() ->
            if (state.tagInvert) "Every note here has one of the hidden tags." else "No note here has all the chosen tags."
        state.filter == NoteFilter.IMPORTANT ->
            "Nothing urgent.\nOpen notes that are overdue or due in the next ${NoteFilter.IMPORTANT_DAYS} days show up here."
        state.filter == NoteFilter.IDEAS ->
            "No ideas yet.\nGive a note the tag ${Tags.IDEA} and it shows up here."
        else -> "Nothing here"
    }
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// Drag the handle to reorder (your own order only). The rows move in a local copy while dragging;
// on release the one moved note gets its new position in the database.
@Composable
private fun NotesList(state: ListState, vm: NotesViewModel, onOpenNote: (String) -> Unit) {
    var rows by remember { mutableStateOf(state.shown) }
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragSnapshot by remember { mutableStateOf<List<NoteEntity>>(emptyList()) }

    LaunchedEffect(state.shown) {
        if (dragging == null) rows = state.shown
    }

    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        rows = rows.toMutableList().apply { add(to.index, removeAt(from.index)) }
    }

    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 88.dp), modifier = Modifier.fillMaxSize()) {
        // in the Upcoming order the overdue notes come last, under a divider
        val firstOverdue = if (state.sort == SortField.UPCOMING)
            rows.indexOfFirst { it.dueDate != null && it.dueDate < state.startOfToday } else -1
        itemsIndexed(rows, key = { _, note -> note.id }) { index, note ->
            if (index == firstOverdue) OverdueDivider(Modifier.animateItem())
            val ghost = state.ghosts[note.id]
            if (ghost != null) {
                // just swiped: the row stays here for a few seconds, with a way back
                GhostRow(
                    note = note,
                    completed = ghost,
                    onUndo = { vm.undoSwipe(note.id) },
                    modifier = Modifier.animateItem(),
                )
                HorizontalDivider(Modifier.animateItem())
                return@itemsIndexed
            }
            ReorderableItem(reorder, key = note.id, enabled = !state.dragLocked) { isDragging ->
                SwipeRow(
                    completed = note.completed,
                    enabled = !isDragging,
                    onSwiped = { vm.swipe(note, index) },
                ) {
                    Surface(tonalElevation = if (isDragging) 6.dp else 0.dp, shadowElevation = if (isDragging) 6.dp else 0.dp) {
                        NoteRow(
                            note = note,
                            startOfToday = state.startOfToday,
                            missing = note.id in state.missing,
                            onOpen = { onOpenNote(note.id) },
                            onStar = { vm.setStarred(note.id, it) },
                            handle = if (state.dragLocked) null else {
                                {
                                    IconButton(
                                        onClick = {},
                                        modifier = Modifier.draggableHandle(
                                            onDragStarted = {
                                                dragging = note.id
                                                dragSnapshot = state.shown
                                            },
                                            onDragStopped = {
                                                val from = dragSnapshot.indexOfFirst { it.id == note.id }
                                                val to = rows.indexOfFirst { it.id == note.id }
                                                if (from >= 0 && to >= 0 && from != to)
                                                    vm.move(dragSnapshot, from, to)
                                                dragging = null
                                            },
                                        ),
                                    ) {
                                        AppIcon("menu", "Drag to reorder")
                                    }
                                }
                            },
                        )
                    }
                }
            }
            HorizontalDivider()
        }
    }
}

// A thin red line, the calendar-alert icon and "Overdue", where the overdue notes start.
@Composable
private fun OverdueDivider(modifier: Modifier = Modifier) {
    val red = MaterialTheme.colorScheme.error
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.width(16.dp), color = red)
        AppIcon("calendar-alert", tint = red, size = 16.dp, modifier = Modifier.padding(start = 8.dp))
        Text(
            "Overdue",
            Modifier.padding(horizontal = 6.dp),
            color = red,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
        HorizontalDivider(Modifier.weight(1f), color = red)
    }
}

@Composable
internal fun NoteRow(
    note: NoteEntity,
    startOfToday: Long,
    missing: Boolean,
    onOpen: () -> Unit,
    onStar: (Boolean) -> Unit,
    handle: (@Composable () -> Unit)?,
) {
    val link = MaterialTheme.colorScheme.primary
    // the description without its pictures (NoteText), a row shows text only
    val text = remember(note.description) { NoteText.withoutImages(note.description).trim() }
    val tags = remember(note.tags) { NoteFields.parseTags(note.tags) }
    ListItem(
        modifier = Modifier.clickable(onClick = onOpen).alpha(if (note.completed) 0.55f else 1f),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        headlineContent = {
            Text(
                linkify(note.title, link),
                textDecoration = if (note.completed) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = if (text.isEmpty() && tags.isEmpty() && note.dueDate == null && !missing) null else {
            {
                Column {
                    if (missing)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon("exclamation", tint = MaterialTheme.colorScheme.error, size = 16.dp)
                            Text(
                                " Not in the cloud any more",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    // the description as Markdown in one piece, cut after 4 lines like on desktop
                    if (text.isNotEmpty())
                        Text(remember(text, link) { Markdown.preview(text, link) }, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    // as many tags as fit on one line, all of them are in the detail
                    TagList(tags, Modifier.padding(top = 4.dp), oneLine = true)
                    if (note.dueDate != null)
                        Box(Modifier.padding(top = 4.dp)) {
                            DueDate(note.dueDate, NoteQuery.isOverdue(note, startOfToday))
                        }
                }
            }
        },
        // Only a starred note shows its star (so the starred ones stand out); a tap on it removes the star. A note is
        // starred from its detail page. The drag handle (your own order only) is next to it.
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (note.starred)
                    IconButton(onClick = { onStar(false) }) {
                        AppIcon("star-filled", "Starred, tap to remove the star", tint = MaterialTheme.colorScheme.primary)
                    }
                handle?.invoke()
            }
        },
    )
}

// A note is completed (or, in the Completed list, reopened) by pulling its row to the left, never by a tap, which
// is too easy to do by accident. Past 40 % of the width the swipe counts, the row then turns into a GhostRow.
// Only to the left: the navigation drawer opens by a drag to the right anywhere on the screen, so a swipe in
// that direction would pull the menu out as well.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeRow(completed: Boolean, enabled: Boolean, onSwiped: () -> Unit, content: @Composable () -> Unit) {
    val haptic = LocalHapticFeedback.current
    // the swipe state is created once per row and keeps the lambda it was given then; the row moves when notes
    // above it come and go, so the current onSwiped (with the current index) has to be looked up at the swipe
    val currentOnSwiped by rememberUpdatedState(onSwiped)
    val state = rememberSwipeToDismissBoxState(
        positionalThreshold = { it * 0.4f },
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.Settled) false
            else {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                currentOnSwiped()
                true
            }
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = enabled,
        backgroundContent = {
            val dir = state.dismissDirection
            if (dir != SwipeToDismissBoxValue.Settled)
                Box(
                    Modifier.fillMaxSize()
                        .background(if (completed) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(if (completed) "undo" else "check-double")
                        Text(
                            if (completed) "  Back to open" else "  Done",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
        },
    ) { content() }
}

// What a swiped row turns into, in the same place: it says what happened and offers to take it back.
// After a few seconds it collapses away (the view model drops it).
@Composable
internal fun GhostRow(note: NoteEntity, completed: Boolean, onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (completed) "Marked as done" else "Moved back to open notes",
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                note.title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textDecoration = if (completed) TextDecoration.LineThrough else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // looks like a link, not like a filled button
        Text(
            "Undo",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier.clickable(role = Role.Button, onClick = onUndo).padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }
}
