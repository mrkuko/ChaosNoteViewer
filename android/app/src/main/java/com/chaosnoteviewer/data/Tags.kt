package com.chaosnoteviewer.data

// What the tag editor and the lists need, the same rules as desktop/shared/AppController.qml (knownTags,
// tagUsedElsewhere) and TagEditor.qml. There is no list of tags of its own: a tag exists while a note has it.
object Tags {
    // always known, even when no note has it, and the tag of the Ideas view. Nothing puts it on a note by itself.
    const val IDEA = "Idea"
    val DEFAULTS = listOf(IDEA)

    // every tag a live note carries plus the defaults, each once (compared without case, the first spelling
    // wins, the defaults come first), sorted A-Z without case
    fun known(notes: List<NoteEntity>): List<String> {
        val seen = HashMap<String, String>()
        for (t in DEFAULTS) seen.putIfAbsent(t.lowercase(), t)
        for (n in notes) for (t in NoteFields.parseTags(n.tags)) seen.putIfAbsent(t.lowercase(), t)
        return seen.values.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    fun has(tags: List<String>, tag: String): Boolean = tags.any { it.equals(tag, ignoreCase = true) }

    // true when the tag stays known after [noteId] lets go of it: another note has it or it is a default
    fun usedElsewhere(tag: String, noteId: String?, notes: List<NoteEntity>): Boolean =
        has(DEFAULTS, tag) || notes.any { it.id != noteId && has(NoteFields.parseTags(it.tags), tag) }

    // The tags with [typed] added (a known tag keeps its known spelling, one the note has is not added twice);
    // null when it is not a valid tag.
    fun add(tags: List<String>, typed: String, known: List<String>): List<String>? {
        val t = typed.trim()
        if (!NoteFields.isValidTag(t)) return null
        if (has(tags, t)) return tags
        return tags + (known.firstOrNull { it.equals(t, ignoreCase = true) } ?: t)
    }

    // the known tags the note doesn't have, narrowed by what is typed
    fun suggestions(known: List<String>, tags: List<String>, typed: String): List<String> {
        val q = typed.trim()
        return known.filter { !has(tags, it) && (q.isEmpty() || it.contains(q, ignoreCase = true)) }
    }

    // what the tag field lets through while typing: printable ASCII, at most TAG_MAX characters
    fun typeable(text: String): String = text.filter { it in ' '..'~' }.take(NoteFields.TAG_MAX)
}
