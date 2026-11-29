package com.chaosnoteviewer.ui

import com.chaosnoteviewer.ui.NoteText.Part.Picture
import com.chaosnoteviewer.ui.NoteText.Part.Text
import org.junit.Assert.assertEquals
import org.junit.Test

// The same results as desktop/shared/Markdown.js split().
class NoteTextTest {
    private val png = "data:image/png;base64,iVBORw0KGgo="

    @Test fun textOnly() = assertEquals(listOf(Text("just text\nsecond line")), NoteText.split("just text\nsecond line"))

    @Test fun nothing() = assertEquals(emptyList<NoteText.Part>(), NoteText.split(""))

    @Test fun aNamedPictureBetweenText() = assertEquals(
        listOf(Text("Shopping list"), Picture("img01.png", png), Text("and more")),
        NoteText.split("Shopping list\n![img01.png](img01.png)\nand more", mapOf("img01.png" to png)),
    )

    // only one line break next to a picture is dropped, an empty line stays
    @Test fun anEmptyLineAfterAPictureStays() = assertEquals(
        listOf(Picture("a", png), Text("\nafter")),
        NoteText.split("![a](img01.png)\n\nafter", mapOf("img01.png" to png)),
    )

    @Test fun aNameTheNoteDoesNotHaveIsMissing() =
        assertEquals(listOf(Picture("x", "")), NoteText.split("![x](img09.png)", mapOf("img01.png" to png)))

    @Test fun webAndInlinePictures() = assertEquals(
        listOf(Picture("w", "https://example.com/a.png"), Picture("", png)),
        NoteText.split("![w](https://example.com/a.png)\n![]($png)"),
    )

    @Test fun windowsLineBreaks() = assertEquals(
        listOf(Text("a"), Picture("p", png), Text("b")),
        NoteText.split("a\r\n![p](img01.png)\r\nb", mapOf("img01.png" to png)),
    )

    // a link is not a picture, and a name with a space is not a name
    @Test fun notPictures() {
        assertEquals(listOf(Text("[a](https://x.org)")), NoteText.split("[a](https://x.org)"))
        assertEquals(listOf(Text("![a](my picture.png)")), NoteText.split("![a](my picture.png)"))
    }

    @Test fun withoutImagesKeepsTheText() {
        assertEquals("Shopping list\nand more", NoteText.withoutImages("Shopping list\n![img01.png](img01.png)\nand more"))
        assertEquals("", NoteText.withoutImages("![img01.png](img01.png)"))
        assertEquals("", NoteText.withoutImages("![](${png}AAAA)"))
    }

    @Test fun twoPicturesWithTextAfterEach() = assertEquals(
        "Measure the wall first.\nThen buy the brackets.",
        NoteText.withoutImages("Measure the wall first.\n![img01.png](img01.png)\nThen buy the brackets.\n![img02.png](img02.png)"),
    )

    @Test fun sampleSizeKeepsAtLeastTheShownWidth() {
        assertEquals(1, Pictures.sampleSize(800, 1080))
        assertEquals(1, Pictures.sampleSize(1600, 1080))
        assertEquals(2, Pictures.sampleSize(2400, 1080))
        assertEquals(4, Pictures.sampleSize(4000, 1000))
    }
}
