package com.chaosnoteviewer.update

import org.json.JSONArray

// Is there a newer release? The rules are core/updates/README.md, the same for every client, checked by the shared cases
// in core/updates/versions.json (UpdateCheckTest). These are the same few functions as core/updates/reference.mjs.
object UpdateCheck {
    const val RELEASES_URL = "https://api.github.com/repos/mrkuko/ChaosNoteViewer/releases?per_page=50"
    const val PREFIX = "android-v"
    const val DAY_MS = 24L * 60 * 60 * 1000

    // one release of the GitHub list, only what the check reads
    data class Release(val tag: String, val draft: Boolean, val url: String)

    data class Tag(val version: List<Int>, val nightly: Boolean)

    private val versionRe = Regex("""^(\d+)\.(\d+)\.(\d+)$""")
    private val tagRe = Regex("""^(\d+)\.(\d+)\.(\d+)(-[0-9A-Za-z.-]+)?$""")
    private val sumRe = Regex("""^([0-9A-Fa-f]{64}) [ *](.+?)\r?$""")

    // "1.2.3" -> [1, 2, 3], anything else -> null
    fun parseVersion(text: String): List<Int>? =
        versionRe.matchEntire(text)?.groupValues?.drop(1)?.map { it.toIntOrNull() ?: return null }

    // -1, 0 or 1, number by number
    fun compareVersions(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until 3) if (a[i] != b[i]) return if (a[i] < b[i]) -1 else 1
        return 0
    }

    // "android-v0.4.1-alpha" -> version [0, 4, 1], nightly; a tag of another product or form -> null
    fun parseTag(tag: String, prefix: String): Tag? {
        if (!tag.startsWith(prefix)) return null
        val m = tagRe.matchEntire(tag.substring(prefix.length)) ?: return null
        val version = (1..3).map { m.groupValues[it].toIntOrNull() ?: return null }
        return Tag(version, version[2] != 0)
    }

    // the release to offer or null
    fun pickUpdate(releases: List<Release>, prefix: String, current: String, nightly: Boolean): Release? {
        val running = parseVersion(current) ?: return null
        var best: Release? = null
        var bestVersion: List<Int>? = null
        for (r in releases) {
            if (r.draft) continue
            val t = parseTag(r.tag, prefix) ?: continue
            if (t.nightly && !nightly) continue
            if (bestVersion == null || compareVersions(t.version, bestVersion) > 0) {
                best = r
                bestVersion = t.version
            }
        }
        return if (best != null && compareVersions(bestVersion!!, running) > 0) best else null
    }

    // the SHA-256 (lower case hex) of `file` in a SHA256SUMS text, or null (part of the shared rules, Android only links)
    fun checksumOf(sums: String, file: String): String? =
        sums.split("\n").firstNotNullOfOrNull { line ->
            sumRe.matchEntire(line)?.takeIf { it.groupValues[2] == file }?.groupValues?.get(1)?.lowercase()
        }

    // the GitHub API answer; an entry without a tag or with a draft flag that is not false never counts
    fun parseReleases(json: String): List<Release> {
        val list = JSONArray(json)
        return (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val tag = o.optString("tag_name", "")
            if (tag.isEmpty()) null
            else Release(tag, draft = o.opt("draft") != false, url = o.optString("html_url", ""))
        }
    }
}
