package com.chaosnoteviewer.update

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

// The shared update check cases (core/updates/versions.json), the same that desktop/tests/updates.mjs runs.
class UpdateCheckTest {
    // gradle runs the tests in android/app
    private val cases = JSONObject(File("../../core/updates/versions.json").readText())

    @Test
    fun compare() {
        val list = cases.getJSONArray("compare")
        for (i in 0 until list.length()) {
            val c = list.getJSONObject(i)
            val a = UpdateCheck.parseVersion(c.getString("a"))!!
            val b = UpdateCheck.parseVersion(c.getString("b"))!!
            assertEquals("compare ${c.getString("a")} ${c.getString("b")}", c.getInt("result"), UpdateCheck.compareVersions(a, b))
        }
    }

    @Test
    fun parse() {
        val list = cases.getJSONArray("parse")
        for (i in 0 until list.length()) {
            val c = list.getJSONObject(i)
            val t = UpdateCheck.parseTag(c.getString("tag"), c.getString("prefix"))
            if (c.isNull("version")) assertEquals("parse ${c.getString("tag")}", null, t)
            else {
                assertEquals("parse ${c.getString("tag")}", c.getString("version"), t!!.version.joinToString("."))
                assertEquals("nightly ${c.getString("tag")}", c.getBoolean("nightly"), t.nightly)
            }
        }
    }

    @Test
    fun pick() {
        val list = cases.getJSONArray("pick")
        for (i in 0 until list.length()) {
            val c = list.getJSONObject(i)
            val releases = UpdateCheck.parseReleases(c.getJSONArray("releases").toString())
            val r = UpdateCheck.pickUpdate(releases, c.getString("prefix"), c.getString("current"), c.getBoolean("nightly"))
            assertEquals("pick: ${c.getString("name")}", if (c.isNull("update")) null else c.getString("update"), r?.tag)
        }
    }

    @Test
    fun checksum() {
        val list = cases.getJSONArray("checksum")
        for (i in 0 until list.length()) {
            val c = list.getJSONObject(i)
            val expected = if (c.isNull("sha256")) null else c.getString("sha256")
            assertEquals("checksum: ${c.getString("name")}", expected, UpdateCheck.checksumOf(c.getString("sums"), c.getString("file")))
        }
    }

    @Test
    fun androidReadsAndroidTags() = assertEquals("android-v", UpdateCheck.PREFIX)

    @Test
    fun aListThatIsNotTheApiAnswerIsAnError() {
        val failed = runCatching { UpdateCheck.parseReleases("{\"message\": \"API rate limit exceeded\"}") }.isFailure
        assertEquals(true, failed)
    }
}
