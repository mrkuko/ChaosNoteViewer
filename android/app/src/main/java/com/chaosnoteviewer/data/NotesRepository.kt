package com.chaosnoteviewer.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

// The only way the app changes notes. Every change bumps updated_at and sets dirty (queued for sync);
// a delete hides the note (deleted_at) until the sync removed it on the server.
// [now] is replaceable so tests control time.
class NotesRepository(
    private val db: AppDatabase,
    private val now: () -> Long = System::currentTimeMillis,
) : com.chaosnoteviewer.account.AccountStore, SyncStore {
    private val notes = db.notes()
    private val state = db.syncState()

    // live notes in queue order
    val alive: Flow<List<NoteEntity>> = notes.observeAlive()

    // notes changed here and not synced yet; changes by a pull don't count (they are not dirty)
    val dirtyCount: Flow<Int> = notes.observeDirtyCount()

    suspend fun dirtyCountNow(): Int = notes.dirtyCount()

    fun observe(id: String): Flow<NoteEntity?> = notes.observe(id)

    // the pictures of a note (the list rows don't carry them, see NoteEntity.images)
    suspend fun imagesOf(id: String): Map<String, String> = NoteFields.parseImages(notes.images(id))
    fun observeImages(id: String): Flow<Map<String, String>> = notes.observeImages(id).map { NoteFields.parseImages(it) }

    suspend fun get(id: String): NoteEntity? = notes.get(id)

    // New note at the end of the queue. dueDate: local midnight of the deadline day, null = none.
    suspend fun add(
        title: String,
        description: String = "",
        dueDate: Long? = null,
        starred: Boolean = false,
        tags: List<String> = emptyList(),
        // pictures pasted in the editor; the ones the text doesn't name are left out
        images: Map<String, String> = emptyMap(),
    ): NoteEntity =
        db.withTransaction {
            val t = now()
            val note = NoteEntity(
                id = UUID.randomUUID().toString(),
                // once the database is bound to an account every note is that account's, signed in or not
                authorId = state.get(StateKeys.UID)?.takeIf { it.isNotEmpty() },
                title = title,
                description = description,
                starred = starred,
                tags = NoteFields.tagsJson(tags),
                images = NoteFields.imagesJson(ImagePaste.used(description, images)),
                position = notes.nextPosition(),
                dueDate = dueDate,
                createdAt = t,
                updatedAt = t,
                dirty = true,
            )
            notes.insert(note)
            note
        }

    // A picture whose ![name](name) is gone from the text goes with it, like on desktop (ImagePaste.used).
    // starred and tags: null = left as they are. added: pictures pasted in the editor, joined to the note's own.
    suspend fun update(
        id: String,
        title: String,
        description: String,
        dueDate: Long?,
        starred: Boolean? = null,
        tags: List<String>? = null,
        added: Map<String, String> = emptyMap(),
    ) = db.withTransaction {
        val t = now()
        notes.updateText(id, title, description, dueDate, t)
        if (starred != null) notes.setStarred(id, starred, t)
        if (tags != null) notes.setTags(id, NoteFields.tagsJson(tags), t)
        val images = imagesOf(id)
        val used = ImagePaste.used(description, images + added)
        if (used != images) notes.setImages(id, NoteFields.imagesJson(used), t)
    }

    suspend fun setCompleted(id: String, completed: Boolean) =
        notes.setCompleted(id, completed, now())

    suspend fun setStarred(id: String, starred: Boolean) =
        notes.setStarred(id, starred, now())

    // invalid tags are dropped (NoteFields.cleanTags)
    suspend fun setTags(id: String, tags: List<String>) =
        notes.setTags(id, NoteFields.tagsJson(tags), now())

    // invalid entries are dropped (NoteFields.cleanImages)
    suspend fun setImages(id: String, images: Map<String, String>) =
        notes.setImages(id, NoteFields.imagesJson(images), now())

    // A note that was never on the server is removed, a synced one is hidden and queued for the sync.
    suspend fun delete(id: String) = db.withTransaction {
        notes.deleteUnsynced(id)
        notes.markDeleted(id, now())
    }

    suspend fun deleteCompleted() = db.withTransaction {
        notes.completedIds().forEach { delete(it) }
    }

    // Moves the note shown at row [from] of [visible] to row [to]; renumbers first when the neighbours
    // are too close together.
    suspend fun move(visible: List<NoteEntity>, from: Int, to: Int) = db.withTransaction {
        when (val drop = Positions.drop(visible.map { it.position }, from, to)) {
            Positions.Drop.Unchanged -> Unit
            is Positions.Drop.At -> notes.setPosition(visible[from].id, drop.position, now())
            Positions.Drop.NeedsRenumber -> {
                renumber()
                val fresh = visible.map { v -> notes.get(v.id)!!.position }
                val again = Positions.drop(fresh, from, to)
                if (again is Positions.Drop.At)
                    notes.setPosition(visible[from].id, again.position, now())
            }
        }
    }

    // Renumbers live notes 1, 2, 3, ... keeping their order.
    suspend fun renumber() = db.withTransaction {
        val t = now()
        notes.alive().forEachIndexed { i, n -> notes.setPosition(n.id, (i + 1).toDouble(), t) }
    }

    // ---- sync ----

    // Before this app knew stars, tags and pictures it read notes without them and moved its pull cursor past
    // those notes, so what other devices set was lost here for good. Once, the cursor goes back to the start: the
    // next sync reads every note again and takes those fields over (applyRemote). Does nothing on a new install
    // (no cursor). The stars had their own run (STARS_PULLED), this one covers them too.
    suspend fun repairPulledFieldsOnce() {
        if (state.get(StateKeys.TAGS_IMAGES_PULLED) == "1") return
        db.withTransaction {
            state.clear(StateKeys.CURSOR_TS)
            state.clear(StateKeys.CURSOR_ID)
            state.set(SyncStateEntity(StateKeys.STARS_PULLED, "1"))
            state.set(SyncStateEntity(StateKeys.TAGS_IMAGES_PULLED, "1"))
        }
    }

    override suspend fun dirtyRows(): List<NoteEntity> = notes.dirtyRows()
    override suspend fun markPushed(id: String, updatedAt: Long, remoteMs: Long) = notes.markPushed(id, updatedAt, remoteMs)
    override suspend fun purge(id: String, updatedAt: Long) = notes.purge(id, updatedAt)
    override suspend fun syncedIds(): List<String> = notes.syncedIds()
    override suspend fun reupload(id: String) = notes.reupload(id)

    override suspend fun applyRemote(items: List<RemoteItem>, uid: String): Int = db.withTransaction {
        var changed = 0
        for (item in items) {
            val n = item.note ?: continue
            val local = notes.get(item.id)
            when {
                local == null -> {
                    notes.insert(
                        NoteEntity(
                            id = item.id, authorId = uid, title = n.title, description = n.description,
                            completed = n.completed, starred = n.starred, tags = NoteFields.tagsJson(n.tags),
                            images = NoteFields.imagesJson(n.images), position = n.position, dueDate = n.dueDate,
                            createdAt = n.createdAt, updatedAt = n.updatedAt, deletedAt = null,
                            dirty = false, remoteUpdatedAt = item.tsMs,
                        ),
                    )
                    changed++
                }
                // the local version is newer or the same (e.g. our own push coming back)
                local.updatedAt >= n.updatedAt -> if (!local.dirty) {
                    notes.setRemoteUpdatedAt(item.id, item.tsMs)
                    // The same version, but with a star, tags or pictures this phone did not know about when it first
                    // read the note (before the update that brought them): take them over. Nothing else differs, so
                    // the time stays. local comes from get(), so it has its pictures.
                    if (local.updatedAt == n.updatedAt) {
                        val tags = NoteFields.tagsJson(n.tags)
                        val images = NoteFields.imagesJson(n.images)
                        if (local.starred != n.starred || local.tags != tags || local.images != images) {
                            notes.setFieldsFromRemote(item.id, n.starred, tags, images)
                            changed++
                        }
                    }
                }
                else -> {
                    notes.overwriteFromRemote(
                        item.id, n.title, n.description, n.completed, n.starred, NoteFields.tagsJson(n.tags),
                        NoteFields.imagesJson(n.images), n.position, n.dueDate, n.updatedAt, item.tsMs,
                    )
                    changed++
                }
            }
        }
        items.lastOrNull()?.let {
            state.set(SyncStateEntity(StateKeys.CURSOR_TS, it.tsRaw))
            state.set(SyncStateEntity(StateKeys.CURSOR_ID, it.id))
        }
        changed
    }

    override suspend fun forgetRemote() = db.withTransaction {
        notes.deleteAllDeleted()
        notes.markAllForUpload()
        state.clear(StateKeys.CURSOR_TS)
        state.clear(StateKeys.CURSOR_ID)
    }

    override suspend fun markAllDirty() = notes.markAllDirty()

    override suspend fun claimNotes(uid: String) = db.withTransaction {
        notes.claimUnsynced(uid, now())
        notes.claimSynced(uid)
    }
    override suspend fun rebindNotes(oldUid: String, newUid: String) = notes.rebind(oldUid, newUid, now())

    override suspend fun getState(key: String): String = state.get(key) ?: ""
    override suspend fun setState(key: String, value: String) = state.set(SyncStateEntity(key, value))
    suspend fun clearState(key: String) = state.clear(key)
}
