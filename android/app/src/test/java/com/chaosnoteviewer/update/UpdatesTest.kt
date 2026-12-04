package com.chaosnoteviewer.update

import com.chaosnoteviewer.data.StateKeys
import com.chaosnoteviewer.data.StateStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    private class MemoryStore : StateStore {
        val map = mutableMapOf<String, String>()
        override suspend fun getState(key: String) = map[key] ?: ""
        override suspend fun setState(key: String, value: String) { map[key] = value }
    }

    private val day = UpdateCheck.DAY_MS
    private var clock = 10 * day
    private var requests = 0
    private var answer: String? = """[
        {"tag_name": "android-v0.3.0", "draft": false, "prerelease": false, "html_url": "https://x/android-v0.3.0"},
        {"tag_name": "android-v0.3.1", "draft": false, "prerelease": true, "html_url": "https://x/android-v0.3.1"},
        {"tag_name": "desktop-v0.9.0", "draft": false, "prerelease": false, "html_url": "https://x/desktop-v0.9.0"}
    ]"""
    private val store = MemoryStore()

    private fun updates(version: String = "0.2.0") = Updates(store, version, now = { clock }) {
        requests++
        answer ?: error("offline")
    }

    @Test
    fun findsANewerReleaseAndKeepsIt() = runTest {
        val u = updates()
        u.load()
        u.checkIfDue()
        assertEquals(1, requests)
        assertEquals(FoundUpdate("android-v0.3.0", "0.3.0", "https://x/android-v0.3.0"), u.state.value.update)
        assertTrue(u.state.value.shown)
        // the next start the same day shows the stored result without asking GitHub
        val again = updates()
        again.load()
        again.checkIfDue()
        assertEquals(1, requests)
        assertEquals("0.3.0", again.state.value.update?.version)
    }

    @Test
    fun asksAgainOnlyAfterADay() = runTest {
        val u = updates()
        u.load()
        u.checkIfDue()
        clock += day - 1
        u.checkIfDue()
        assertEquals(1, requests)
        clock += 1
        u.checkIfDue()
        assertEquals(2, requests)
    }

    @Test
    fun aFailedRequestIsNotTheLastCheck() = runTest {
        answer = null
        val u = updates()
        u.load()
        u.checkIfDue()
        assertEquals("", store.map[StateKeys.UPDATE_LAST_CHECK] ?: "")
        u.checkIfDue()
        assertEquals(2, requests)
        u.checkNow()
        assertEquals("failed", u.state.value.status)
    }

    @Test
    fun laterHidesThisVersionOnly() = runTest {
        val u = updates()
        u.load()
        u.checkNow()
        u.dismiss()
        assertFalse(u.state.value.shown)
        answer = """[{"tag_name": "android-v0.4.0", "draft": false, "html_url": "y"}]"""
        u.checkNow()
        assertTrue(u.state.value.shown)
    }

    @Test
    fun nightlySwitch() = runTest {
        val u = updates("0.3.0")
        u.load()
        u.checkNow()
        assertNull(u.state.value.update)
        assertEquals("newest", u.state.value.status)
        u.setNightly(true)
        assertEquals("android-v0.3.1", u.state.value.update?.tag)
        // off again: the nightly is no longer offered, at once
        answer = null
        u.setNightly(false)
        assertNull(u.state.value.update)
    }

    @Test
    fun afterTheUpdateTheStoredReleaseIsGone() = runTest {
        updates("0.2.0").apply { load(); checkNow() }
        val updated = updates("0.3.0")
        updated.load()
        assertNull(updated.state.value.update)
    }

    @Test
    fun switchedOffNothingIsAsked() = runTest {
        val u = updates()
        u.load()
        u.setCheck(false)
        val before = requests
        clock += 5 * day
        u.checkIfDue()
        assertEquals(before, requests)
        assertFalse(u.state.value.shown)
    }

    @Test
    fun aVersionThatIsNotXyzNeverAsks() = runTest {
        val u = updates("0.3.0-dev")
        u.load()
        u.checkIfDue()
        u.checkNow()
        assertEquals(0, requests)
    }
}
