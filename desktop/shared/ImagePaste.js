.pragma library
// Ctrl+V of a picture in the note text. The picture is kept with the note under a short name (its "images",
// core/storage/migrations/005_images.sql) as a data URL, and the description only names it in Markdown:
// ![img01.png](img01.png). Markdown.split() shows it as the picture. The clipboard is read by ClipboardImage
// (C++ in the tray app, QML in the widget), this file has the rules both share.
// Shared by the tray app and the Plasma widget.

// longest side of a pasted picture in pixels, it is shrunk to that
var MAX_SIDE = 1600
// length of one picture's data URL; it is shrunk further until it fits. About 260 KB of picture.
var MAX_IMAGE_CHARS = 350000
// description and all pictures of a note together. The encrypted note grows by a third again and a Firestore
// document holds at most 1 MiB, so a note keeps room for two or three pictures.
var MAX_NOTE_CHARS = 650000

// the next free name for a picture: img01.png, img02.jpg, ... (one more than the highest number used so far)
function nextName(images, dataUrl) {
    var highest = 0
    for (var name in images) {
        var m = /^img(\d+)\./.exec(name)
        if (m)
            highest = Math.max(highest, parseInt(m[1], 10))
    }
    var n = highest + 1
    var type = /^data:image\/([a-z]+)/.exec(dataUrl)
    var ext = !type ? "png" : type[1] === "jpeg" ? "jpg" : type[1]
    return "img" + (n < 10 ? "0" + n : String(n)) + "." + ext
}

// whether one more picture still fits the note, counting the text and the pictures the text names
function fits(text, images, name, dataUrl) {
    var kept = used(text, images)
    var total = text.length + name.length * 2 + 6 + name.length + dataUrl.length
    for (var n in kept)
        total += n.length + kept[n].length
    return total <= MAX_NOTE_CHARS
}

// only the pictures the text still names (a picture whose line was deleted goes away with the next save)
function used(text, images) {
    var out = {}
    for (var name in images) {
        if (text.indexOf("](" + name + ")") >= 0)
            out[name] = images[name]
    }
    return out
}

// Puts ![name](name) into a TextArea in place of its selection, on a line of its own, and leaves the cursor after it.
function insertInto(field, name) {
    var text = field.text
    var start = field.selectionStart
    var end = field.selectionEnd
    var piece = "![" + name + "](" + name + ")"
    if (start > 0 && text.charAt(start - 1) !== "\n")
        piece = "\n" + piece
    if (text.charAt(end) !== "\n")
        piece = piece + "\n"
    if (end > start)
        field.remove(start, end)
    field.insert(start, piece)
    field.cursorPosition = start + piece.length
}
