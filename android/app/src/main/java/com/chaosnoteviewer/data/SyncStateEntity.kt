package com.chaosnoteviewer.data

import androidx.room.Entity
import androidx.room.PrimaryKey

// Key/value table `sync_state` (002_sync.sql): account binding, sync cursor and per-device settings.
@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val key: String,
    val value: String,
)

// Reads and writes the key/value table sync_state.
interface StateStore {
    // "" when there is no such key
    suspend fun getState(key: String): String
    suspend fun setState(key: String, value: String)
}

// Keys used in sync_state, the same ones the desktop app uses.
object StateKeys {
    const val UID = "uid"
    const val EMAIL = "email"
    // the sign-in session (account/RestAuthGateway): the refresh token wrapped by the Android Keystore, and whose it is
    const val REFRESH_TOKEN = "refresh_token"
    const val SESSION_USER = "session_user"
    // the user's own Firebase project (account/FirebaseSettings): same key name as on desktop, plus the project id
    const val API_KEY = "api_key"
    const val PROJECT_ID = "project_id"
    // the first-start setup was shown (saved or skipped), the app opens on the notes from then on
    const val SETUP_SEEN = "setup_seen"
    const val CURSOR_TS = "cursor_ts"
    const val CURSOR_ID = "cursor_id"
    const val SORT_FIELD = "sort_field"
    const val SORT_DESC = "sort_desc"
    // the Important list keeps its own sort (UPCOMING is only valid there); the other lists share sort_field/sort_desc
    const val IMPORTANT_SORT_FIELD = "important_sort_field"
    const val IMPORTANT_SORT_DESC = "important_sort_desc"
    // per-device switch (not synced): starred notes first, in front of whatever order is chosen; "1" = on
    const val STARRED_FIRST = "starred_first"
    // the encryption key of the cloud copy, wrapped by the Android Keystore (crypto/KeyStorage.kt), and whether
    // the user saw it and confirmed they saved it; same names as on desktop, other content
    const val ENC_KEY = "enc_key"
    const val KEY_CONFIRMED = "key_confirmed"
    // per-device switch (not synced): the morning reminders about notes due today or overdue
    // (an old "count_badge" row of the removed open-notes count may still be in the table, nothing reads it)
    const val REMINDERS = "reminders"
    // set once this device re-read the notes after it learned about stars (NotesRepository.repairStarsOnce)
    const val STARS_PULLED = "stars_pulled"
    // the same for tags and pictures (NotesRepository.repairPulledFieldsOnce)
    const val TAGS_IMAGES_PULLED = "tags_images_pulled"
    // the update check (update/Updates.kt), per device, the same names as on desktop: the switches ("0"/"1"), the time of
    // the last successful check (ms), the release found then (JSON, "" = none) and the tag hidden with "Later"
    const val UPDATE_CHECK = "update_check"
    const val UPDATE_NIGHTLY = "update_nightly"
    const val UPDATE_LAST_CHECK = "update_last_check"
    const val UPDATE_FOUND = "update_found"
    const val UPDATE_DISMISSED = "update_dismissed"
    // sync while the app is closed (WorkManager); on unless "0"
    const val BG_SYNC = "bg_sync"
}
