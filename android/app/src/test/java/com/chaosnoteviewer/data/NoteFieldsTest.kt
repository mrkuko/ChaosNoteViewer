package com.chaosnoteviewer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The same rules as desktop/shared/NoteStore.js (isValidTag, cleanTags, cleanImages).
class NoteFieldsTest {
    private val png = "data:image/png;base64,iVBORw0KGgo="

    @Test fun tagRules() {
        for (good in listOf("a", "work", "Idea", "a b", "x".repeat(15), "!~", "C++"))
            assertTrue(good, NoteFields.isValidTag(good))
        for (bad in listOf("", " a", "a ", "x".repeat(16), "čaj", "a\tb", "emoji😀"))
            assertFalse(bad, NoteFields.isValidTag(bad))
    }

    @Test fun tagsAreCleanedOnceEachFirstSpellingWins() =
        assertEquals(listOf("Work", "home"), NoteFields.cleanTags(listOf("Work", "home", "work", 5, null, " x")))

    @Test fun brokenColumnsGiveNothing() {
        assertEquals(emptyList<String>(), NoteFields.parseTags("not json"))
        assertEquals(emptyList<String>(), NoteFields.parseTags(null))
        assertEquals(emptyMap<String, String>(), NoteFields.parseImages("[1]"))
        assertEquals(emptyMap<String, String>(), NoteFields.parseImages(null))
    }

    @Test fun imageRules() {
        assertTrue(NoteFields.isValidImageName("img01.png"))
        assertTrue(NoteFields.isValidImageName("a_b-c.JPG"))
        assertFalse(NoteFields.isValidImageName(".hidden"))
        assertFalse(NoteFields.isValidImageName("a b.png"))
        assertFalse(NoteFields.isValidImageName("x".repeat(41)))
        assertTrue(NoteFields.isValidImageData(png))
        assertTrue(NoteFields.isValidImageData("data:image/jpeg;base64,/9j/4AAQ"))
        assertFalse(NoteFields.isValidImageData("data:image/svg+xml;base64,PHN2Zz4="))
        assertFalse(NoteFields.isValidImageData("https://example.com/a.png"))
        assertFalse(NoteFields.isValidImageData("data:image/png;base64,not base64!"))
    }

    @Test fun picturesRoundTripThroughTheColumn() {
        val images = mapOf("img02.jpg" to "data:image/jpeg;base64,/9j/4AAQ", "img01.png" to png)
        assertEquals(images, NoteFields.parseImages(NoteFields.imagesJson(images)))
        assertEquals(mapOf("img01.png" to png), NoteFields.parseImages("""{"img01.png":"$png","bad name":"$png","x.png":5}"""))
    }
}
