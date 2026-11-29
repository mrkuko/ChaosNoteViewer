package com.chaosnoteviewer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.chaosnoteviewer.data.NoteFields
import com.chaosnoteviewer.data.Tags
import kotlinx.coroutines.launch

// One tag as a small rounded label, the look of desktop/shared/TagChip.qml: a light fill and a thin border in the
// accent color. [onRemove] adds an × (always shown, a phone has no hover), [onClick] makes the whole chip a button.
@Composable
fun TagChip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = if (selected) 0.55f else 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = if (selected) 1f else 0.5f)),
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onSurface else accent,
                modifier = Modifier.padding(start = 9.dp, end = if (onRemove != null) 2.dp else 9.dp, top = 2.dp, bottom = 2.dp),
            )
            if (onRemove != null)
                Text(
                    "×",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.clickable(onClick = onRemove).padding(start = 4.dp, end = 9.dp),
                )
        }
    }
}

// The tags of a note: in the list only as many as fit on one line ([oneLine]), in the detail all of them.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagList(tags: List<String>, modifier: Modifier = Modifier, oneLine: Boolean = false) {
    if (tags.isEmpty()) return
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        maxLines = if (oneLine) 1 else Int.MAX_VALUE,
    ) {
        tags.forEach { TagChip(it) }
    }
}

// The tags of a note being created or edited, like desktop/shared/TagEditor.qml. × removes a tag; removing the
// last use of a tag (no other note has it, not a default) asks first, because the tag then disappears from the
// known tags. "+ New tag" opens a field: type a name and press Done, or pick one of the known tags under it.
// [typed] is owned by the screen, so Save can add a name still in the field (Tags.add).
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagEditor(
    tags: List<String>,
    onTagsChange: (List<String>) -> Unit,
    known: List<String>,
    typed: String,
    onTypedChange: (String) -> Unit,
    usedElsewhere: suspend (String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var pendingRemove by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }

    fun add(name: String) {
        Tags.add(tags, name, known)?.let { onTagsChange(it); onTypedChange("") }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            tags.forEach { t ->
                TagChip(t, onRemove = {
                    scope.launch {
                        val isKnown = Tags.has(known, t)
                        if (isKnown && !usedElsewhere(t)) pendingRemove = t else onTagsChange(tags - t)
                    }
                })
            }
            if (!adding)
                TagChip("+ New tag", Modifier.alpha(0.8f), onClick = { adding = true })
        }

        if (adding) {
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(
                value = typed,
                onValueChange = { onTypedChange(Tags.typeable(it)) },
                label = { Text("Tag name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (typed.isBlank()) adding = false else add(typed)
                }),
                supportingText = if (typed.isNotBlank() && !NoteFields.isValidTag(typed.trim())) {
                    { Text("A tag has 1 to ${NoteFields.TAG_MAX} characters: letters, digits, spaces and signs (ASCII).") }
                } else null,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
            val suggestions = Tags.suggestions(known, tags, typed)
            if (suggestions.isNotEmpty())
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    suggestions.forEach { s -> TagChip(s, Modifier.alpha(0.7f), onClick = { add(s) }) }
                }
        }

        pendingRemove?.let { t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "No other note has the tag “$t”. Remove it and the tag is gone.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onTagsChange(tags - t); pendingRemove = null }) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = { pendingRemove = null }) { Text("Keep") }
            }
        }
    }
}
