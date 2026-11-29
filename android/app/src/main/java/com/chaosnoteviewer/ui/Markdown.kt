package com.chaosnoteviewer.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle

// The little bit of Markdown the notes understand, the same subset as desktop/shared/Markdown.js toHtml():
// headings, bullet and numbered lists (nested), task lists, tables, quotes, fenced code, rules, and inline
// **bold**, *italic*, ~~strike~~, `code`. Addresses become links (Links). Pictures are cut out before (NoteText).
object Markdown {
    enum class Align { LEFT, CENTER, RIGHT }

    sealed interface Block {
        // lines of one paragraph, shown with their line breaks
        data class Paragraph(val lines: List<String>) : Block
        // level 2 to 4: # -> 2, ## -> 3, ### and deeper -> 4 (like desktop)
        data class Heading(val level: Int, val text: String) : Block
        data object Rule : Block
        data class Code(val lines: List<String>) : Block
        // depth 0 = top level; marker "•", "◦" or the number as written ("1.", "2)")
        data class Item(val depth: Int, val marker: String, val text: String) : Block
        data class Quote(val lines: List<String>) : Block
        data class Table(val head: List<String>, val aligns: List<Align>, val rows: List<List<String>>) : Block
    }

    private val fence = Regex("^ {0,3}(```|~~~)")
    private val heading = Regex("^ {0,3}(#{1,6})[ \\t]+(.*?)[ \\t]*#*[ \\t]*$")
    private val rule = Regex("^ {0,3}([-*_])( *\\1){2,} *$")
    private val separator = Regex("^ *\\|? *:?-+:? *(\\| *:?-+:? *)*\\|? *$")
    private val item = Regex("^([ \\t]*)([-*+]|\\d{1,9}[.)])[ \\t]+(.*)$")
    private val quote = Regex("^ {0,3}>")
    private val quoteMark = Regex("^ {0,3}> ?")
    private val task = Regex("^\\[([ xX])][ \\t]+")

    private fun cells(line: String): List<String> =
        line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

    private fun indentOf(ws: String) = ws.replace("\t", "    ").length

    fun parse(text: String): List<Block> {
        val lines = text.split(Regex("\r?\n"))
        val out = mutableListOf<Block>()
        val para = mutableListOf<String>()
        val lists = ArrayDeque<Int>()          // indents of the open list levels

        fun flush() {
            if (para.isNotEmpty()) out += Block.Paragraph(para.toList())
            para.clear()
        }
        fun closeLists(toIndent: Int? = null) {
            while (lists.isNotEmpty() && (toIndent == null || toIndent < lists.last())) lists.removeLast()
        }

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            when {
                fence.containsMatchIn(line) -> {
                    flush(); closeLists()
                    val code = mutableListOf<String>()
                    i++
                    while (i < lines.size && !fence.containsMatchIn(lines[i])) code += lines[i++]
                    out += Block.Code(code)
                }
                line.isBlank() -> { flush(); closeLists() }
                heading.matches(line) -> {
                    flush(); closeLists()
                    val m = heading.find(line)!!
                    out += Block.Heading(minOf(m.groupValues[1].length + 1, 4), m.groupValues[2])
                }
                rule.matches(line) -> { flush(); closeLists(); out += Block.Rule }
                '|' in line && i + 1 < lines.size && '-' in lines[i + 1] && '|' in lines[i + 1] && separator.matches(lines[i + 1]) -> {
                    flush(); closeLists()
                    val head = cells(line)
                    val aligns = cells(lines[i + 1]).map {
                        when {
                            Regex("^:-*:$").matches(it) -> Align.CENTER
                            it.endsWith("-:") -> Align.RIGHT
                            else -> Align.LEFT
                        }
                    }
                    val rows = mutableListOf<List<String>>()
                    i += 2
                    while (i < lines.size && lines[i].isNotBlank() && '|' in lines[i]) {
                        val row = cells(lines[i++])
                        rows += List(head.size) { row.getOrElse(it) { "" } }
                    }
                    i--
                    out += Block.Table(head, List(head.size) { aligns.getOrElse(it) { Align.LEFT } }, rows)
                }
                item.matches(line) -> {
                    flush()
                    val m = item.find(line)!!
                    val indent = indentOf(m.groupValues[1])
                    val ordered = m.groupValues[2][0].isDigit()
                    closeLists(indent)
                    if (lists.isEmpty() || indent > lists.last()) lists.addLast(indent)
                    var body = m.groupValues[3]
                    task.find(body)?.let { t -> body = (if (t.groupValues[1] == " ") "☐ " else "☑ ") + body.substring(t.range.last + 1) }
                    val depth = lists.size - 1
                    out += Block.Item(depth, if (ordered) m.groupValues[2] else if (depth == 0) "•" else "◦", body)
                }
                quote.containsMatchIn(line) -> {
                    flush(); closeLists()
                    val q = mutableListOf<String>()
                    while (i < lines.size && quote.containsMatchIn(lines[i])) q += quoteMark.replaceFirst(lines[i++], "")
                    i--
                    out += Block.Quote(q)
                }
                else -> { closeLists(); para += line }
            }
            i++
        }
        flush()
        return out
    }

    private val codeSpan = Regex("`[^`]+`")
    private val bold = Regex("\\*\\*(?=\\S)(.+?\\S|\\S)\\*\\*")
    private val italic = Regex("\\*(?=\\S)([^*]*?\\S|\\S)\\*")
    private val strike = Regex("~~(?=\\S)(.+?\\S|\\S)~~")

    // One line or block of text with links, `code` and the emphasis marks (applied outside links and code only).
    fun inline(text: String, linkColor: Color, codeBackground: Color = Color.Unspecified): AnnotatedString = buildAnnotatedString {
        val codes = codeSpan.findAll(text).map { it.range }.toList()
        val links = Links.find(text).filter { l -> codes.none { c -> l.range.first <= c.last && c.first <= l.range.last } }
        val pieces = (codes.map { it to null } + links.map { it.range to it.url }).sortedBy { it.first.first }
        val styles = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
        var at = 0
        for ((range, url) in pieces) {
            if (range.first < at) continue
            emphasis(text.substring(at, range.first))
            if (url != null) withLink(LinkAnnotation.Url(url, styles)) { append(text.substring(range)) }
            else withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground)) {
                append(text.substring(range.first + 1, range.last))
            }
            at = range.last + 1
        }
        emphasis(text.substring(at))
    }

    // Like the desktop's replace chain: bold over the whole piece first, then italic over what is left, then
    // strike. Each pass drops its marks and gives the characters between them its style, so ***x*** is both.
    private fun AnnotatedString.Builder.emphasis(s: String) {
        if (s.isEmpty()) return
        var text = s
        var flags = IntArray(s.length)
        for ((rx, flag) in listOf(bold to 1, italic to 2, strike to 4)) {
            val sb = StringBuilder()
            val fl = ArrayList<Int>(text.length)
            var at = 0
            for (m in rx.findAll(text)) {
                for (k in at until m.range.first) { sb.append(text[k]); fl += flags[k] }
                for (k in m.groups[1]!!.range) { sb.append(text[k]); fl += flags[k] or flag }
                at = m.range.last + 1
            }
            for (k in at until text.length) { sb.append(text[k]); fl += flags[k] }
            text = sb.toString()
            flags = fl.toIntArray()
        }
        var start = 0
        while (start < text.length) {
            var end = start
            while (end < text.length && flags[end] == flags[start]) end++
            val f = flags[start]
            if (f == 0) append(text.substring(start, end))
            else withStyle(
                SpanStyle(
                    fontWeight = if (f and 1 != 0) FontWeight.Bold else null,
                    fontStyle = if (f and 2 != 0) FontStyle.Italic else null,
                    textDecoration = if (f and 4 != 0) TextDecoration.LineThrough else null,
                ),
            ) { append(text.substring(start, end)) }
            start = end
        }
    }

    // The whole text as one string for a short preview (the notes list): headings bold, list markers kept,
    // quotes with a bar, table rows with " · " between the cells, rules left out. A Text with maxLines cuts it.
    fun preview(text: String, linkColor: Color): AnnotatedString = buildAnnotatedString {
        var first = true
        fun line(content: AnnotatedString) {
            if (!first) append("\n")
            first = false
            append(content)
        }
        for (b in parse(text)) when (b) {
            is Block.Paragraph -> b.lines.forEach { line(inline(it, linkColor)) }
            is Block.Heading -> line(buildAnnotatedString { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(inline(b.text, linkColor)) } })
            Block.Rule -> Unit
            is Block.Code -> b.lines.forEach { line(buildAnnotatedString { withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(it) } }) }
            is Block.Item -> line(buildAnnotatedString { append("  ".repeat(b.depth) + b.marker + " "); append(inline(b.text, linkColor)) })
            is Block.Quote -> b.lines.forEach { line(buildAnnotatedString { append("│ "); append(inline(it, linkColor)) }) }
            is Block.Table -> (listOf(b.head) + b.rows).forEach { row -> line(inline(row.joinToString(" · "), linkColor)) }
        }
    }
}
