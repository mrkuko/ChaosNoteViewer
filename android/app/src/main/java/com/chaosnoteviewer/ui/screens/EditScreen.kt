package com.chaosnoteviewer.ui.screens

import com.chaosnoteviewer.ui.AppIcon
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.chaosnoteviewer.ui.Dates
import com.chaosnoteviewer.ui.NotesViewModel
import com.chaosnoteviewer.ui.TagEditor
import com.chaosnoteviewer.data.NoteFields
import com.chaosnoteviewer.data.Tags
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import com.chaosnoteviewer.data.ImagePaste
import com.chaosnoteviewer.ui.PictureEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// noteId == null: a new note, with the deadline preset to [initialDue] (from the calendar) when given
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun EditScreen(vm: NotesViewModel, noteId: String?, onDone: () -> Unit, initialDue: Long? = null) {
    var title by rememberSaveable { mutableStateOf("") }
    // a TextFieldState, so the field can take pictures (contentReceiver below); saved with the screen like the rest
    val description = rememberTextFieldState()
    var dueDate by rememberSaveable { mutableStateOf(if (noteId == null) initialDue else null) }     // local midnight
    var loaded by rememberSaveable { mutableStateOf(noteId == null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // saved with the note, like on desktop (star and tags in the editor)
    var starred by rememberSaveable { mutableStateOf(false) }
    var tagsJson by rememberSaveable { mutableStateOf(NoteFields.NO_TAGS) }
    val tags = remember(tagsJson) { NoteFields.parseTags(tagsJson) }
    var typedTag by rememberSaveable { mutableStateOf("") }
    val known by vm.knownTags.collectAsStateWithLifecycle()
    // the pictures: the note's own (read once, not part of the saved screen state) and the ones pasted here (kept by
    // the view model until Save). Both count for the next name and the size of the note.
    var started by rememberSaveable { mutableStateOf(false) }
    var ownImages by remember { mutableStateOf(emptyMap<String, String>()) }
    val pasted by vm.pasted.collectAsStateWithLifecycle()
    var pasteNotice by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(noteId) {
        if (!started) {
            vm.startEditing()
            started = true
        }
        if (noteId != null) ownImages = vm.imagesOf(noteId)
        if (!loaded && noteId != null) {
            vm.get(noteId)?.let {
                title = it.title; description.setTextAndPlaceCursorAtEnd(it.description); dueDate = it.dueDate
                starred = it.starred; tagsJson = it.tags
            }
            loaded = true
        }
    }
    LaunchedEffect(pasteNotice) {
        if (pasteNotice.isNotEmpty() && !pasteNotice.endsWith("…")) { delay(5_000); pasteNotice = "" }
    }

    // A picture from the clipboard or the keyboard: shrunk and encoded off the main thread (PictureEncoder), then
    // kept under the next free name and named in the text where the cursor is (ImagePaste, like on desktop).
    fun pastePicture(uri: Uri) = scope.launch {
        pasteNotice = "Adding the picture…"
        val url = withContext(Dispatchers.Default) {
            runCatching { PictureEncoder.read(context, uri)?.let { PictureEncoder.dataUrl(it) } }.getOrNull()
        }
        if (url == null) {
            pasteNotice = "The picture could not be added (too large or unreadable)."
            return@launch
        }
        val all = ownImages + vm.pasted.value
        val name = ImagePaste.nextName(all, url)
        if (!ImagePaste.fits(description.text.toString(), all, name, url)) {
            pasteNotice = "The note is too large for another picture."
            return@launch
        }
        vm.addPasted(name, url)
        description.edit {
            val start = selection.min
            val end = selection.max
            val piece = ImagePaste.snippet(toString(), start, end, name)
            replace(start, end, piece)
            selection = TextRange(start + piece.length)
        }
        pasteNotice = ""
    }

    fun save() {
        // a tag name still in the field is added too (an invalid one is left out)
        val finalTags = Tags.add(tags, typedTag, known) ?: tags
        vm.save(noteId, title.trim(), description.text.toString().trim(), dueDate, starred, finalTags, pasted)
        onDone()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (noteId == null) "New note" else "Edit note") },
                navigationIcon = { BackButton(onDone) },
                actions = {
                    IconButton(onClick = { starred = !starred }) {
                        AppIcon(
                            if (starred) "star-filled" else "star",
                            if (starred) "Remove the star" else "Mark as important (star)",
                            tint = if (starred) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                        )
                    }
                    TextButton(enabled = loaded && title.isNotBlank(), onClick = { save() }) {
                        Text(if (noteId == null) "Add" else "Save")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp)) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                state = description,
                label = { Text("Description") },
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 4),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                supportingText = if (pasteNotice.isEmpty()) null else { { Text(pasteNotice) } },
                isError = pasteNotice.isNotEmpty() && !pasteNotice.endsWith("…"),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                    // pictures pasted from the clipboard or sent by the keyboard; text goes on as normal text
                    .contentReceiver { content ->
                        if (!content.hasMediaType(MediaType.Image)) content
                        else content.consume { item ->
                            val uri = item.uri
                            if (uri != null) pastePicture(uri)
                            uri != null
                        }
                    },
            )
            TagEditor(
                tags = tags,
                onTagsChange = { tagsJson = NoteFields.tagsJson(it) },
                known = known,
                typed = typedTag,
                onTypedChange = { typedTag = it },
                usedElsewhere = { vm.tagUsedElsewhere(it, noteId) },
                modifier = Modifier.padding(top = 12.dp),
            )
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { picking = true }) {
                    AppIcon("calendar", modifier = Modifier.padding(end = 8.dp))
                    Text(dueDate?.let { "Deadline: ${Dates.format(it)}" } ?: "Add deadline")
                }
                if (dueDate != null)
                    IconButton(onClick = { dueDate = null }) {
                        AppIcon("x-circle", "Remove deadline")
                    }
            }
        }
    }

    if (picking) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = dueDate?.let { Dates.dueToPicker(it) })
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    enabled = picker.selectedDateMillis != null,
                    onClick = {
                        picker.selectedDateMillis?.let { dueDate = Dates.pickerToDue(it) }
                        picking = false
                    },
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = picker)
        }
    }
}
