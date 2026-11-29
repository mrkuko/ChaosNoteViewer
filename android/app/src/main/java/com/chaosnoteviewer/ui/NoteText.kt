package com.chaosnoteviewer.ui

// The pictures in a note's description, the same rules as desktop/shared/Markdown.js split():
//   ![alt](https://...)       a picture from the web
//   ![alt](img01.png)         one of the note's own pictures (NoteEntity.images, 005_images.sql)
//   ![alt](data:image/...)    a picture written right into the text (desktop builds of 2026-11-29 before the names)
object NoteText {
    sealed interface Part {
        data class Text(val text: String) : Part
        // url "" = the note has no picture of that name (e.g. removed by a client that didn't know pictures)
        data class Picture(val alt: String, val url: String) : Part
    }

    private val picture = Regex(
        """!\[([^\]\n]*)]\(\s*((?:https?://|data:image/)[^\s)]+|[A-Za-z0-9][A-Za-z0-9._-]{0,39})\s*\)""",
        RegexOption.IGNORE_CASE,
    )
    private val hasScheme = Regex("^(https?:|data:)", RegexOption.IGNORE_CASE)

    // The description as text and pictures in the order they appear. A single line break next to a picture is
    // dropped (on both sides, a Compose Text would show it as an empty line), and text that is only white space
    // is skipped.
    fun split(description: String, images: Map<String, String> = emptyMap()): List<Part> {
        val parts = mutableListOf<Part>()
        var last = 0
        for (m in picture.findAll(description)) {
            addText(parts, description.substring(last, m.range.first), afterPicture = last > 0, beforePicture = true)
            val target = m.groupValues[2]
            val url = if (hasScheme.containsMatchIn(target)) target else images[target].orEmpty()
            parts += Part.Picture(m.groupValues[1], url)
            last = m.range.last + 1
        }
        addText(parts, description.substring(last), afterPicture = parts.isNotEmpty(), beforePicture = false)
        return parts
    }

    // The description with the pictures left out, for places that only show text (list row, reminders).
    fun withoutImages(description: String): String =
        split(description).filterIsInstance<Part.Text>().joinToString("\n") { it.text }

    private fun addText(parts: MutableList<Part>, raw: String, afterPicture: Boolean, beforePicture: Boolean) {
        var t = raw
        if (afterPicture) t = when {
            t.startsWith("\r\n") -> t.substring(2)
            t.startsWith("\n") -> t.substring(1)
            else -> t
        }
        if (beforePicture && t.endsWith("\n")) t = t.dropLast(1).removeSuffix("\r")
        if (t.isNotBlank()) parts += Part.Text(t)
    }
}
