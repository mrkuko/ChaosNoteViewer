package com.chaosnoteviewer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// The same results as desktop/shared/ImagePaste.js.
class ImagePasteTest {
    private val png = "data:image/png;base64,iVBORw0KGgo="
    private val jpg = "data:image/jpeg;base64,/9j/4AAQ"

    @Test fun names() {
        assertEquals("img01.png", ImagePaste.nextName(emptyMap(), png))
        assertEquals("img08.jpg", ImagePaste.nextName(mapOf("img01.png" to png, "img07.jpg" to jpg, "other.png" to png), jpg))
        assertEquals("img100.png", ImagePaste.nextName(mapOf("img99.png" to png), png))
    }

    @Test fun usedKeepsOnlyNamedPictures() = assertEquals(
        mapOf("img01.png" to png),
        ImagePaste.used("a\n![img01.png](img01.png)", mapOf("img01.png" to png, "img02.png" to png)),
    )

    @Test fun sizeLimit() {
        assertTrue(ImagePaste.fits("x", emptyMap(), "img01.png", png))
        assertFalse(ImagePaste.fits("x".repeat(649_990), emptyMap(), "img01.png", png))
        val big = "data:image/png;base64," + "A".repeat(340_000)
        val text = "![img01.png](img01.png)"
        assertFalse("a second big picture doesn't fit", ImagePaste.fits(text, mapOf("img01.png" to big), "img02.png", big))
        assertTrue("an unused one doesn't count", ImagePaste.fits("", mapOf("img01.png" to big), "img02.png", big))
    }

    @Test fun snippetIsOnALineOfItsOwn() {
        assertEquals("![img01.png](img01.png)\n", ImagePaste.snippet("", 0, 0, "img01.png"))
        assertEquals("\n![img01.png](img01.png)\n", ImagePaste.snippet("abc", 3, 3, "img01.png"))
        assertEquals("![img01.png](img01.png)", ImagePaste.snippet("a\n\nb", 2, 2, "img01.png"))
        assertEquals("\n![img01.png](img01.png)\n", ImagePaste.snippet("abc def", 3, 4, "img01.png"))   // in place of " "
    }
}
