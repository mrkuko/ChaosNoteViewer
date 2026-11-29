package com.chaosnoteviewer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The same results as desktop AppController.qml (knownTags, tagUsedElsewhere) and TagEditor.qml (add, suggestions).
class TagsTest {
    private fun note(id: String, vararg tags: String) =
        NoteEntity(id = id, title = id, position = 1.0, createdAt = 1, updatedAt = 1, tags = NoteFields.tagsJson(tags.toList()))

    @Test fun knownTagsAreSortedOnceEachWithIdeaAlways() {
        assertEquals(listOf("Idea"), Tags.known(emptyList()))
        assertEquals(
            listOf("home", "Idea", "Work"),
            Tags.known(listOf(note("a", "Work", "home"), note("b", "work", "idea"))),
        )
    }

    @Test fun usedElsewhere() {
        val notes = listOf(note("a", "work", "solo"), note("b", "Work"))
        assertTrue(Tags.usedElsewhere("work", "a", notes))
        assertFalse(Tags.usedElsewhere("solo", "a", notes))
        assertTrue("a new note: any note that has it counts", Tags.usedElsewhere("solo", null, notes))
        assertTrue("Idea never disappears", Tags.usedElsewhere("idea", "a", notes))
    }

    @Test fun addKeepsTheKnownSpellingAndNeverTwice() {
        val known = listOf("Idea", "Work")
        assertEquals(listOf("Work"), Tags.add(emptyList(), " work ", known))
        assertEquals(listOf("Work"), Tags.add(listOf("Work"), "WORK", known))
        assertEquals(listOf("Work", "new one"), Tags.add(listOf("Work"), "new one", known))
        assertNull(Tags.add(emptyList(), "", known))
        assertNull(Tags.add(emptyList(), "x".repeat(16), known))
    }

    @Test fun suggestionsLeaveOutWhatTheNoteHas() {
        val known = listOf("home", "Idea", "Work")
        assertEquals(listOf("home", "Idea"), Tags.suggestions(known, listOf("work"), ""))
        assertEquals(listOf("home"), Tags.suggestions(known, emptyList(), "OM"))
    }

    @Test fun typeableKeepsPrintableAsciiUpTo15() {
        assertEquals("aj", Tags.typeable("čaj"))
        assertEquals("x".repeat(15), Tags.typeable("x".repeat(20)))
        assertEquals("a b", Tags.typeable("a b\n"))
    }
}
