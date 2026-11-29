package com.chaosnoteviewer.sync

import com.chaosnoteviewer.data.NoteEntity
import com.chaosnoteviewer.data.NoteFields
import com.chaosnoteviewer.data.RemoteNote
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// The note as it is encrypted into the cloud: the same JSON as desktop (Sync.js _encode / _parse).
// The note id is not inside (it is the document name and the authenticated data of the encryption).
// "starred", "tags" and "images" are optional when reading: a note written before they existed (or by an older
// client) has no star, no tags, no pictures. Of the wrong type they make the note unreadable, like on desktop;
// single tags or pictures that break the rules (NoteFields) are dropped.
// [n] must come with its pictures (NoteDao.dirtyRows / get, not a list query).
object NoteJson {
    fun encode(n: NoteEntity): String = JSONObject().apply {
        put("title", n.title)
        put("description", n.description)
        put("completed", n.completed)
        put("starred", n.starred)
        put("tags", JSONArray(NoteFields.parseTags(n.tags)))
        put("images", JSONObject(NoteFields.parseImages(n.images) as Map<*, *>))
        put("position", n.position)
        put("dueDate", n.dueDate ?: JSONObject.NULL)
        put("createdAt", n.createdAt)
        put("updatedAt", n.updatedAt)
    }.toString()

    // null when it is not a note this version understands (strict like desktop, nothing is guessed)
    fun parse(json: String): RemoteNote? = try {
        val o = JSONObject(json)
        val title = o.opt("title") as? String
        val description = o.opt("description") as? String
        val completed = o.opt("completed") as? Boolean
        val position = (o.opt("position") as? Number)?.toDouble()
        val createdAt = (o.opt("createdAt") as? Number)?.toLong()
        val updatedAt = (o.opt("updatedAt") as? Number)?.toLong()
        val dueRaw = o.opt("dueDate")
        val dueOk = dueRaw == null || dueRaw == JSONObject.NULL || dueRaw is Number
        val starredRaw = o.opt("starred")
        val starredOk = starredRaw == null || starredRaw is Boolean      // a value of another type: not a note we understand
        val tagsRaw = o.opt("tags")
        val tagsOk = tagsRaw == null || (tagsRaw is JSONArray && (0 until tagsRaw.length()).all { tagsRaw.opt(it) is String })
        val imagesRaw = o.opt("images")
        val imagesOk = imagesRaw == null || (imagesRaw is JSONObject && imagesRaw.keys().asSequence().all { imagesRaw.opt(it) is String })
        if (title == null || description == null || completed == null || position == null || !position.isFinite() ||
            createdAt == null || updatedAt == null || !dueOk || !starredOk || !tagsOk || !imagesOk
        ) null
        else RemoteNote(
            title, description, completed, starredRaw == true, position, (dueRaw as? Number)?.toLong(), createdAt, updatedAt,
            tags = (tagsRaw as? JSONArray)?.let { a -> NoteFields.cleanTags(List(a.length()) { a.opt(it) }) } ?: emptyList(),
            images = (imagesRaw as? JSONObject)?.let { o2 -> NoteFields.cleanImages(o2.keys().asSequence().associateWith { o2.opt(it) }) }
                ?: emptyMap(),
        )
    } catch (e: JSONException) {
        null
    }
}
