package com.chaosnoteviewer.data

// Pasting a picture into the description, the same rules as desktop/shared/ImagePaste.js. The picture is kept with
// the note under a short name (NoteEntity.images) as a data URL, the description only names it:
// ![img01.png](img01.png). The picture itself is shrunk and encoded by ui/PictureEncoder.kt.
object ImagePaste {
    // longest side of a pasted picture in pixels, it is shrunk to that
    const val MAX_SIDE = 1600
    // length of one picture's data URL; it is shrunk further until it fits. About 260 KB of picture.
    const val MAX_IMAGE_CHARS = 350_000
    // description and all pictures of a note together. The encrypted note grows by a third again and a Firestore
    // document holds at most 1 MiB, so a note keeps room for two or three pictures.
    const val MAX_NOTE_CHARS = 650_000

    private val numbered = Regex("^img(\\d+)\\.")
    private val type = Regex("^data:image/([a-z]+)")

    // the next free name: img01.png, img02.jpg, ... (one more than the highest number used so far)
    fun nextName(images: Map<String, String>, dataUrl: String): String {
        val highest = images.keys.mapNotNull { numbered.find(it)?.groupValues?.get(1)?.toIntOrNull() }.maxOrNull() ?: 0
        val ext = when (val t = type.find(dataUrl)?.groupValues?.get(1)) {
            null -> "png"
            "jpeg" -> "jpg"
            else -> t
        }
        return "img" + (highest + 1).toString().padStart(2, '0') + "." + ext
    }

    // only the pictures the text still names (a picture whose line was deleted goes away with the next save)
    fun used(text: String, images: Map<String, String>): Map<String, String> =
        images.filterKeys { text.contains("]($it)") }

    // whether one more picture still fits the note, counting the text and the pictures the text names
    fun fits(text: String, images: Map<String, String>, name: String, dataUrl: String): Boolean {
        var total = text.length.toLong() + name.length * 3 + 6 + dataUrl.length
        for ((n, url) in used(text, images)) total += n.length + url.length
        return total <= MAX_NOTE_CHARS
    }

    // What to put in place of the selection [start, end) of [text]: ![name](name) on a line of its own.
    fun snippet(text: String, start: Int, end: Int, name: String): String {
        var piece = "![$name]($name)"
        if (start > 0 && text[start - 1] != '\n') piece = "\n" + piece
        if (end >= text.length || text[end] != '\n') piece += "\n"
        return piece
    }
}
