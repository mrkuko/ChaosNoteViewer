package com.chaosnoteviewer.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.chaosnoteviewer.ui.Markdown.Align
import com.chaosnoteviewer.ui.Markdown.Block
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The same subset as desktop/shared/Markdown.js toHtml(), one test per construct.
class MarkdownTest {
    private fun parse(s: String) = Markdown.parse(s)

    @Test fun paragraphsKeepTheirLineBreaksAndBlankLinesSplitThem() = assertEquals(
        listOf(Block.Paragraph(listOf("one", "two")), Block.Paragraph(listOf("three"))),
        parse("one\ntwo\n\nthree"),
    )

    @Test fun headingsAreLevel2To4() = assertEquals(
        listOf(Block.Heading(2, "Big"), Block.Heading(3, "Mid"), Block.Heading(4, "Small"), Block.Heading(4, "Tiny")),
        parse("# Big\n## Mid ##\n### Small\n###### Tiny"),
    )

    @Test fun notAHeadingWithoutASpace() = assertEquals(listOf(Block.Paragraph(listOf("#hashtag"))), parse("#hashtag"))

    @Test fun rules() = assertEquals(listOf(Block.Rule, Block.Rule, Block.Rule), parse("---\n* * *\n___"))

    @Test fun nestedListsAndNumbers() = assertEquals(
        listOf(
            Block.Item(0, "•", "milk"),
            Block.Item(1, "◦", "whole"),
            Block.Item(0, "•", "bread"),
            Block.Item(0, "1.", "first"),
            Block.Item(0, "2)", "second"),
        ),
        parse("- milk\n  - whole\n* bread\n1. first\n2) second"),
    )

    @Test fun taskLists() = assertEquals(
        listOf(Block.Item(0, "•", "☐ open"), Block.Item(0, "•", "☑ done")),
        parse("- [ ] open\n- [x] done"),
    )

    @Test fun quotes() = assertEquals(listOf(Block.Quote(listOf("a", "b")), Block.Paragraph(listOf("c"))), parse("> a\n>b\n\nc"))

    @Test fun fencedCodeIsKeptAsItIs() = assertEquals(
        listOf(Block.Code(listOf("  **not bold**", "x")), Block.Paragraph(listOf("after"))),
        parse("```\n  **not bold**\nx\n```\nafter"),
    )

    @Test fun tablesWithAlignment() = assertEquals(
        listOf(Block.Table(listOf("Item", "Qty", "Note"), listOf(Align.LEFT, Align.RIGHT, Align.CENTER),
            listOf(listOf("milk", "2", ""), listOf("eggs", "10", "free range")))),
        parse("| Item | Qty | Note |\n|---|--:|:-:|\n| milk | 2 |\n| eggs | 10 | free range |"),
    )

    @Test fun aPipeWithoutSeparatorIsText() = assertEquals(listOf(Block.Paragraph(listOf("a | b"))), parse("a | b"))

    @Test fun inlineStyles() {
        val s = Markdown.inline("**bold** *it* ~~gone~~ `co*de*` and ***both***", Color.Blue)
        assertEquals("bold it gone co*de* and both", s.text)
        fun styleAt(i: Int) = s.spanStyles.filter { i >= it.start && i < it.end }.map { it.item }
        assertTrue(styleAt(0).any { it.fontWeight == FontWeight.Bold })
        assertTrue(styleAt(5).any { it.fontStyle == FontStyle.Italic })
        assertTrue(styleAt(8).any { it.textDecoration == TextDecoration.LineThrough })
        assertTrue("no emphasis inside code", styleAt(15).all { it.fontStyle == null } && styleAt(15).any { it.fontFamily == FontFamily.Monospace })
        val both = s.text.indexOf("both")
        assertTrue(styleAt(both).any { it.fontWeight == FontWeight.Bold } && styleAt(both).any { it.fontStyle == FontStyle.Italic })
    }

    @Test fun linksStayLinksAndKeepTheirStars() {
        val s = Markdown.inline("see https://example.com/a*b*c and **x**", Color.Blue)
        assertEquals("see https://example.com/a*b*c and x", s.text)
        val link = s.getLinkAnnotations(0, s.length).single()
        assertEquals("https://example.com/a*b*c", (link.item as LinkAnnotation.Url).url)
    }

    @Test fun previewIsOneTextWithMarkers() = assertEquals(
        "Title\n• milk\n  ◦ whole\n│ quoted\nA · B\n1 · 2",
        Markdown.preview("# Title\n- milk\n  - whole\n\n> quoted\n\n---\n| A | B |\n|---|---|\n| 1 | 2 |", Color.Blue).text,
    )
}
