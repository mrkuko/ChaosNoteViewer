package com.chaosnoteviewer.update

import com.chaosnoteviewer.data.StateKeys
import com.chaosnoteviewer.data.StateStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// The release to offer: its tag, the version shown ("0.3.0") and the release page.
data class FoundUpdate(val tag: String, val version: String, val url: String)

data class UpdateState(
    val check: Boolean = true,              // "Check for a new version once a day", on by default
    val nightly: Boolean = false,           // "Include nightly builds"
    val update: FoundUpdate? = null,
    val dismissed: String = "",             // the tag hidden with "Later"
    val busy: Boolean = false,
    val status: String = "",                // result of "Check now": "newest", "available", "failed"
    val loaded: Boolean = false,
) {
    val shown get() = check && update != null && update.tag != dismissed
}

// Is a newer Android release on GitHub? (core/updates/README.md) Android only links to the release page, the APK is
// installed by the user. Settings and the result are kept on this device (sync_state update_*, the same keys as on
// desktop), not synced. One unauthenticated request to the public GitHub API, nothing else is sent.
class Updates(
    private val store: StateStore,
    private val currentVersion: String,
    private val now: () -> Long = System::currentTimeMillis,
    private val fetch: suspend () -> String = ::download,
) {
    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private val lock = Mutex()

    suspend fun load() {
        val nightly = store.getState(StateKeys.UPDATE_NIGHTLY) == "1"
        val found = runCatching {
            store.getState(StateKeys.UPDATE_FOUND).takeIf { it.isNotEmpty() }?.let { JSONObject(it) }
                ?.let { FoundUpdate(it.getString("tag"), it.getString("version"), it.getString("url")) }
        }.getOrNull()
        _state.value = _state.value.copy(
            check = store.getState(StateKeys.UPDATE_CHECK) != "0",
            nightly = nightly,
            dismissed = store.getState(StateKeys.UPDATE_DISMISSED),
            update = found?.takeIf { stillNewer(it, nightly) },
            loaded = true,
        )
    }

    // a stored release is still worth offering (after an update it no longer is)
    private fun stillNewer(found: FoundUpdate, nightly: Boolean): Boolean {
        val running = UpdateCheck.parseVersion(currentVersion) ?: return false
        val t = UpdateCheck.parseTag(found.tag, UpdateCheck.PREFIX) ?: return false
        return (!t.nightly || nightly) && UpdateCheck.compareVersions(t.version, running) > 0
    }

    // At app start: asks GitHub when the check is on and the last successful check is more than a day old.
    suspend fun checkIfDue() {
        if (!_state.value.check) return
        val last = store.getState(StateKeys.UPDATE_LAST_CHECK).toLongOrNull() ?: 0L
        if (now() - last < UpdateCheck.DAY_MS) return
        ask(manual = false)
    }

    // "Check now" or a changed setting: asks GitHub at once
    suspend fun checkNow() = ask(manual = true)

    private suspend fun ask(manual: Boolean) {
        if (UpdateCheck.parseVersion(currentVersion) == null) return
        if (!lock.tryLock()) return
        try {
            _state.value = _state.value.copy(busy = true)
            val releases = runCatching { UpdateCheck.parseReleases(fetch()) }.getOrNull()
            if (releases == null) {
                _state.value = _state.value.copy(busy = false, status = if (manual) "failed" else _state.value.status)
                return
            }
            val r = UpdateCheck.pickUpdate(releases, UpdateCheck.PREFIX, currentVersion, _state.value.nightly)
            val found = r?.let { FoundUpdate(it.tag, it.tag.removePrefix(UpdateCheck.PREFIX), it.url) }
            store.setState(StateKeys.UPDATE_LAST_CHECK, now().toString())
            store.setState(StateKeys.UPDATE_FOUND, found?.let {
                JSONObject().put("tag", it.tag).put("version", it.version).put("url", it.url).toString()
            } ?: "")
            _state.value = _state.value.copy(
                busy = false, update = found,
                status = if (!manual) "" else if (found != null) "available" else "newest",
            )
        } finally {
            lock.unlock()
        }
    }

    suspend fun setCheck(on: Boolean) {
        store.setState(StateKeys.UPDATE_CHECK, if (on) "1" else "0")
        _state.value = _state.value.copy(check = on, status = "")
        if (on) checkNow()
    }

    suspend fun setNightly(on: Boolean) {
        store.setState(StateKeys.UPDATE_NIGHTLY, if (on) "1" else "0")
        val s = _state.value
        _state.value = s.copy(nightly = on, update = s.update?.takeIf { stillNewer(it, on) })
        if (s.check) checkNow()
    }

    // "Later": this version is not offered again, a newer one is
    suspend fun dismiss() {
        val tag = _state.value.update?.tag ?: return
        store.setState(StateKeys.UPDATE_DISMISSED, tag)
        _state.value = _state.value.copy(dismissed = tag)
    }

    companion object {
        suspend fun download(): String = withContext(Dispatchers.IO) {
            val conn = URL(UpdateCheck.RELEASES_URL).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 20_000
                conn.readTimeout = 20_000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "ChaosNoteViewer")
                if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
    }
}
