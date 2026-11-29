package com.chaosnoteviewer.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// The rules of the two JSON columns of a note, the same as desktop/shared/NoteStore.js.
//   tags   (004_tags.sql)   a JSON array of strings, e.g. ["work","home"]
//   images (005_images.sql) a JSON object from a short name to a data URL, e.g. {"img01.png":"data:image/png;base64,..."}
// Anything that breaks a rule is dropped, never an error: a tag or picture this version can't show just goes.
object NoteFields {
    const val TAG_MAX = 15
    const val NO_TAGS = "[]"
    const val NO_IMAGES = "{}"

    private val tagRule = Regex("^[!-~](?:[ -~]{0,13}[!-~])?$")
    private val imageNameRule = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,39}$")
    private val imageDataRule = Regex("^data:image/(png|jpeg|gif|webp);base64,[A-Za-z0-9+/]*={0,2}$")

    // 1 to 15 printable ASCII characters, no space at either end
    fun isValidTag(t: String): Boolean = tagRule.matches(t)

    // the valid tags, each once (compared without case, the first spelling wins), order kept
    fun cleanTags(list: List<Any?>): List<String> {
        val seen = HashSet<String>()
        return list.filterIsInstance<String>().filter { isValidTag(it) && seen.add(it.lowercase()) }
    }

    fun tagsJson(tags: List<String>): String = JSONArray(cleanTags(tags)).toString()

    // the tags column as a list, empty when it is empty or broken
    fun parseTags(text: String?): List<String> = try {
        val a = JSONArray(text ?: NO_TAGS)
        cleanTags(List(a.length()) { a.opt(it) })
    } catch (e: JSONException) {
        emptyList()
    }

    // 1 to 40 characters of A-Z a-z 0-9 . _ -, starting with a letter or digit
    fun isValidImageName(name: String): Boolean = imageNameRule.matches(name)

    fun isValidImageData(url: String): Boolean = imageDataRule.matches(url)

    // only the valid entries, in name order (the same pictures always give the same JSON)
    fun cleanImages(map: Map<String, Any?>): Map<String, String> =
        map.entries
            .filter { (k, v) -> v is String && isValidImageName(k) && isValidImageData(v) }
            .associate { (k, v) -> k to v as String }
            .toSortedMap()

    fun imagesJson(images: Map<String, String>): String = JSONObject(cleanImages(images) as Map<*, *>).toString()

    // the images column as a map, empty when it is empty or broken
    fun parseImages(text: String?): Map<String, String> = try {
        val o = JSONObject(text ?: NO_IMAGES)
        cleanImages(o.keys().asSequence().associateWith { o.opt(it) })
    } catch (e: JSONException) {
        emptyMap()
    }
}
