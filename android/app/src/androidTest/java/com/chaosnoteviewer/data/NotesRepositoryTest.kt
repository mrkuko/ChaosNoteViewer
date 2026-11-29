package com.chaosnoteviewer.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotesRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: NotesRepository
    private var clock = 1_000L

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
        repo = NotesRepository(db) { clock }
    }

    @After fun close() = db.close()

    private suspend fun alive() = repo.alive.first()

    @Test fun addSetsIdTimesAndDirty() = runTest {
        val n = repo.add("First", "text", dueDate = 86_400_000L)
        val row = repo.get(n.id)!!
        assertEquals(4, row.id.split("-")[2].length)
        assertEquals('4', row.id.split("-")[2][0])          // UUID version 4
        assertEquals("First", row.title)
        assertEquals("text", row.description)
        assertEquals(86_400_000L, row.dueDate)
        assertEquals(1_000L, row.createdAt)
        assertEquals(1_000L, row.updatedAt)
        assertTrue(row.dirty)
        assertFalse(row.completed)
        assertNull(row.authorId)
        assertNull(row.deletedAt)
        assertNull(row.remoteUpdatedAt)
    }

    @Test fun newNotesGoToTheEndOfTheQueue() = runTest {
        repo.add("a"); repo.add("b"); repo.add("c")
        assertEquals(listOf("a", "b", "c"), alive().map { it.title })
        assertEquals(listOf(1.0, 2.0, 3.0), alive().map { it.position })
    }

    @Test fun updateBumpsUpdatedAtAndDirty() = runTest {
        val n = repo.add("a")
        db.openHelper.writableDatabase.execSQL("UPDATE notes SET dirty = 0")
        clock = 2_000L
        repo.update(n.id, "b", "desc", null)
        val row = repo.get(n.id)!!
        assertEquals("b", row.title)
        assertEquals("desc", row.description)
        assertEquals(1_000L, row.createdAt)
        assertEquals(2_000L, row.updatedAt)
        assertTrue(row.dirty)
    }

    @Test fun setCompletedBumpsUpdatedAt() = runTest {
        val n = repo.add("a")
        clock = 3_000L
        repo.setCompleted(n.id, true)
        assertTrue(repo.get(n.id)!!.completed)
        assertEquals(3_000L, repo.get(n.id)!!.updatedAt)
    }

    @Test fun aStarIsSetAndRemovedAndQueuedForTheSync() = runTest {
        val n = repo.add("a")
        assertFalse(repo.get(n.id)!!.starred)
        db.notes().markPushed(n.id, repo.get(n.id)!!.updatedAt, 500L)               // clean, like after a sync
        clock = 4_000L
        repo.setStarred(n.id, true)
        val row = repo.get(n.id)!!
        assertTrue(row.starred)
        assertEquals(4_000L, row.updatedAt)
        assertTrue("the star has to go up with the next sync", row.dirty)
        repo.setStarred(n.id, false)
        assertFalse(repo.get(n.id)!!.starred)
    }

    @Test fun theRepairResetsThePullCursorOnlyOnce() = runTest {
        repo.setState(StateKeys.CURSOR_TS, "2026-11-17T22:20:57.775Z"); repo.setState(StateKeys.CURSOR_ID, "abc")
        repo.repairPulledFieldsOnce()
        assertEquals("", repo.getState(StateKeys.CURSOR_TS))
        assertEquals("", repo.getState(StateKeys.CURSOR_ID))

        repo.setState(StateKeys.CURSOR_TS, "2026-11-18T08:00:00Z")                  // a later sync moved the cursor
        repo.repairPulledFieldsOnce()
        assertEquals("the second call leaves it alone", "2026-11-18T08:00:00Z", repo.getState(StateKeys.CURSOR_TS))
    }

    // a phone that already re-read the notes for the stars has to do it again for tags and pictures
    @Test fun theRepairRunsAfterTheOldStarRepair() = runTest {
        repo.setState(StateKeys.STARS_PULLED, "1")
        repo.setState(StateKeys.CURSOR_TS, "2026-11-20T10:00:00Z")
        repo.repairPulledFieldsOnce()
        assertEquals("", repo.getState(StateKeys.CURSOR_TS))
    }

    @Test fun tagsAreCleanedAndQueuedForTheSync() = runTest {
        val n = repo.add("a")
        db.notes().markPushed(n.id, repo.get(n.id)!!.updatedAt, 500L)
        clock = 4_000L
        repo.setTags(n.id, listOf("work", "Work", " bad", "this one is too long", "Idea"))
        val row = repo.get(n.id)!!
        assertEquals(listOf("work", "Idea"), NoteFields.parseTags(row.tags))
        assertEquals(4_000L, row.updatedAt)
        assertTrue(row.dirty)
    }

    @Test fun aNewNoteCanStartWithAStarAndTags() = runTest {
        val n = repo.add("a", starred = true, tags = listOf("work", "WORK", "Idea"))
        val row = repo.get(n.id)!!
        assertTrue(row.starred)
        assertEquals(listOf("work", "Idea"), NoteFields.parseTags(row.tags))
    }

    @Test fun anEditSetsStarAndTagsOrLeavesThem() = runTest {
        val n = repo.add("a", starred = true, tags = listOf("work"))
        repo.update(n.id, "b", "", null)
        assertTrue("null leaves the star", repo.get(n.id)!!.starred)
        assertEquals(listOf("work"), NoteFields.parseTags(repo.get(n.id)!!.tags))
        clock = 7_000L
        repo.update(n.id, "c", "", null, starred = false, tags = listOf("home"))
        val row = repo.get(n.id)!!
        assertFalse(row.starred)
        assertEquals(listOf("home"), NoteFields.parseTags(row.tags))
        assertEquals(7_000L, row.updatedAt)
        assertTrue(row.dirty)
    }

    @Test fun anEditDropsThePicturesTheTextNoLongerNames() = runTest {
        val png = "data:image/png;base64,iVBORw0KGgo="
        val n = repo.add("a", "![img01.png](img01.png)\n![img02.png](img02.png)")
        repo.setImages(n.id, mapOf("img01.png" to png, "img02.png" to png))
        repo.update(n.id, "a", "![img02.png](img02.png) and text", null)
        assertEquals(mapOf("img02.png" to png), repo.imagesOf(n.id))
        repo.update(n.id, "b", "![img02.png](img02.png) still", null)
        assertEquals("an edit that keeps the name keeps the picture", mapOf("img02.png" to png), repo.imagesOf(n.id))
    }

    @Test fun pastedPicturesAreJoinedOnSaveOnlyWhenTheTextNamesThem() = runTest {
        val png = "data:image/png;base64,iVBORw0KGgo="
        val jpg = "data:image/jpeg;base64,/9j/4AAQ"
        val n = repo.add("a", "![img01.png](img01.png)", images = mapOf("img01.png" to png, "img09.png" to png))
        assertEquals("a new note keeps only what its text names", mapOf("img01.png" to png), repo.imagesOf(n.id))
        repo.update(n.id, "a", "![img01.png](img01.png)\n![img02.jpg](img02.jpg)", null, added = mapOf("img02.jpg" to jpg, "img03.png" to png))
        assertEquals(mapOf("img01.png" to png, "img02.jpg" to jpg), repo.imagesOf(n.id))
    }

    @Test fun picturesAreKeptButNotInTheList() = runTest {
        val png = "data:image/png;base64,iVBORw0KGgo="
        val n = repo.add("a", "![img01.png](img01.png)")
        db.notes().markPushed(n.id, repo.get(n.id)!!.updatedAt, 500L)
        clock = 4_000L
        repo.setImages(n.id, mapOf("img01.png" to png, "bad name" to png, "img02.png" to "not a picture"))
        assertEquals(mapOf("img01.png" to png), repo.imagesOf(n.id))
        assertEquals(mapOf("img01.png" to png), repo.observeImages(n.id).first())
        assertTrue(repo.get(n.id)!!.dirty)
        assertEquals(4_000L, repo.get(n.id)!!.updatedAt)
        assertEquals("the list leaves the pictures out", NoteFields.NO_IMAGES, alive().single().images)
        assertEquals("a single note has them", repo.get(n.id)!!.images, NoteFields.imagesJson(mapOf("img01.png" to png)))
    }

    @Test fun deleteOfUnsyncedNoteRemovesTheRow() = runTest {
        val n = repo.add("a")
        repo.delete(n.id)
        assertNull(repo.get(n.id))
    }

    @Test fun deleteOfSyncedNoteIsSoft() = runTest {
        val n = repo.add("a")
        repo.add("b")
        db.openHelper.writableDatabase.execSQL("UPDATE notes SET dirty = 0, remote_updated_at = 500 WHERE id = '${n.id}'")
        clock = 4_000L
        repo.delete(n.id)
        val row = repo.get(n.id)
        assertNotNull(row)
        assertEquals(4_000L, row!!.deletedAt)
        assertEquals(4_000L, row.updatedAt)
        assertTrue(row.dirty)
        assertEquals(listOf("b"), alive().map { it.title })      // hidden from the list
    }

    @Test fun deleteCompletedOnlyDeletesCompleted() = runTest {
        val a = repo.add("a"); repo.add("b"); val c = repo.add("c")
        repo.setCompleted(a.id, true); repo.setCompleted(c.id, true)
        repo.deleteCompleted()
        assertEquals(listOf("b"), alive().map { it.title })
    }

    @Test fun moveBetweenTwoNotesWritesOnlyTheMovedOne() = runTest {
        repo.add("a"); repo.add("b"); repo.add("c")
        db.openHelper.writableDatabase.execSQL("UPDATE notes SET dirty = 0")
        clock = 5_000L
        repo.move(alive(), from = 2, to = 1)                    // c between a and b
        val list = alive()
        assertEquals(listOf("a", "c", "b"), list.map { it.title })
        assertEquals(1.5, list[1].position, 0.0)
        assertEquals(listOf(false, true, false), list.map { it.dirty })
    }

    @Test fun moveToTopAndBottom() = runTest {
        repo.add("a"); repo.add("b"); repo.add("c")
        repo.move(alive(), from = 2, to = 0)
        assertEquals(listOf("c", "a", "b"), alive().map { it.title })
        repo.move(alive(), from = 0, to = 2)
        assertEquals(listOf("a", "b", "c"), alive().map { it.title })
    }

    @Test fun moveRenumbersWhenNeighboursAreTooClose() = runTest {
        repo.add("a"); repo.add("b"); repo.add("c")
        val a = alive()[0]
        db.openHelper.writableDatabase.execSQL("UPDATE notes SET position = 1.0000000000001 WHERE title = 'b'")
        repo.move(alive(), from = 2, to = 1)                    // c between a and b, too close
        assertEquals(listOf("a", "c", "b"), alive().map { it.title })
        assertEquals(1.0, repo.get(a.id)!!.position, 0.0)
    }

    @Test fun claimNotesGivesUnownedNotesToTheAccountAndQueuesThem() = runTest {
        val a = repo.add("a"); val b = repo.add("b")
        db.openHelper.writableDatabase.execSQL("UPDATE notes SET dirty = 0, author_id = 'other' WHERE id = '${b.id}'")
        db.openHelper.writableDatabase.execSQL("UPDATE notes SET dirty = 0 WHERE id = '${a.id}'")
        clock = 6_000L
        repo.claimNotes("uid-1")
        assertEquals("uid-1", repo.get(a.id)!!.authorId)
        assertTrue(repo.get(a.id)!!.dirty)
        assertEquals(6_000L, repo.get(a.id)!!.updatedAt)
        assertEquals("other", repo.get(b.id)!!.authorId)         // somebody else's note is left alone
        assertFalse(repo.get(b.id)!!.dirty)
    }

    @Test fun claimingNeverTouchesANoteThatIsAlreadyInTheCloud() = runTest {
        val synced = repo.add("synced"); val local = repo.add("never synced")
        db.openHelper.writableDatabase.execSQL("UPDATE notes SET dirty = 0, remote_updated_at = 500 WHERE id = '${synced.id}'")
        db.openHelper.writableDatabase.execSQL("UPDATE notes SET dirty = 0 WHERE id = '${local.id}'")
        clock = 9_000L
        repo.claimNotes("uid-1")                                  // the app does this at every start
        val s = repo.get(synced.id)!!
        assertEquals("uid-1", s.authorId)
        assertEquals("its updated_at stays: it must not beat a newer edit from another device", 1_000L, s.updatedAt)
        assertFalse("and it is not sent again", s.dirty)
        val l = repo.get(local.id)!!
        assertEquals("uid-1", l.authorId)
        assertEquals(9_000L, l.updatedAt)                         // a note the cloud has never seen is queued
        assertTrue(l.dirty)
        repo.claimNotes("uid-1")                                  // and again: nothing changes
        assertEquals(1_000L, repo.get(synced.id)!!.updatedAt)
    }

    @Test fun aNewNoteBelongsToTheBoundAccount() = runTest {
        assertNull(repo.add("before any sign-in").authorId)
        repo.setState(StateKeys.UID, "uid-1")
        assertEquals("uid-1", repo.add("after").authorId)
        assertEquals("uid-1", repo.get(repo.add("again").id)!!.authorId)
    }

    @Test fun rebindNotesMovesNotesToTheNewUid() = runTest {
        val a = repo.add("a"); val b = repo.add("b")
        db.openHelper.writableDatabase.execSQL("UPDATE notes SET author_id = 'old' WHERE id = '${a.id}'")
        db.openHelper.writableDatabase.execSQL("UPDATE notes SET author_id = 'other', dirty = 0 WHERE id = '${b.id}'")
        repo.rebindNotes("old", "new")
        assertEquals("new", repo.get(a.id)!!.authorId)
        assertTrue(repo.get(a.id)!!.dirty)
        assertEquals("other", repo.get(b.id)!!.authorId)
    }

    @Test fun stateKeyValue() = runTest {
        assertEquals("", repo.getState(StateKeys.UID))
        repo.setState(StateKeys.UID, "u1")
        repo.setState(StateKeys.UID, "u2")
        assertEquals("u2", repo.getState(StateKeys.UID))
        repo.clearState(StateKeys.UID)
        assertEquals("", repo.getState(StateKeys.UID))
    }
}
