package com.chaosnoteviewer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.chaosnoteviewer.ui.Markdown.Block

// A text part of a note's description drawn as Markdown (Markdown.parse), the way the desktop note detail shows it:
// headings, lists with a small hanging indent, quotes with a bar, code on a tinted background, tables as a grid
// (scrolls sideways when wider than the screen).
@Composable
fun MarkdownView(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge) {
    val blocks = remember(text) { Markdown.parse(text) }
    val link = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val line = MaterialTheme.colorScheme.outlineVariant
    fun inline(s: String) = Markdown.inline(s, link, codeBg)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (b in blocks) when (b) {
            is Block.Paragraph -> Text(inline(b.lines.joinToString("\n")), style = style)
            is Block.Heading -> Text(
                inline(b.text),
                style = when (b.level) {
                    2 -> MaterialTheme.typography.titleLarge
                    3 -> MaterialTheme.typography.titleMedium
                    else -> MaterialTheme.typography.titleSmall
                }.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(top = 4.dp),
            )
            Block.Rule -> HorizontalDivider(Modifier.padding(vertical = 4.dp), color = line)
            is Block.Code -> Text(
                b.lines.joinToString("\n"),
                style = style.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth()
                    .background(codeBg, RoundedCornerShape(6.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(8.dp),
            )
            is Block.Item -> Row(Modifier.padding(start = (b.depth * 16).dp)) {
                Text(b.marker, style = style, modifier = Modifier.widthIn(min = 16.dp).padding(end = 6.dp))
                Text(inline(b.text), style = style, modifier = Modifier.weight(1f))
            }
            is Block.Quote -> Row(Modifier.height(IntrinsicSize.Min).padding(start = 4.dp)) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(line))
                Text(
                    inline(b.lines.joinToString("\n")),
                    style = style,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            is Block.Table -> Box(Modifier.horizontalScroll(rememberScrollState())) {
                TableGrid(columns = b.head.size, rows = b.rows.size + 1, line = line) { r, c ->
                    Text(
                        inline(if (r == 0) b.head[c] else b.rows[r - 1][c]),
                        style = if (r == 0) style.copy(fontWeight = FontWeight.Bold) else style,
                        textAlign = when (b.aligns[c]) {
                            Markdown.Align.LEFT -> TextAlign.Start
                            Markdown.Align.CENTER -> TextAlign.Center
                            Markdown.Align.RIGHT -> TextAlign.End
                        },
                        // the whole width of the cell, so the alignment of the column shows
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

// A grid whose columns are as wide as their widest cell (64 to 220 dp, longer text wraps) and whose rows are as high
// as their highest cell, with lines around every cell.
@Composable
private fun TableGrid(columns: Int, rows: Int, line: Color, cell: @Composable (row: Int, column: Int) -> Unit) {
    Layout(
        content = {
            for (r in 0 until rows) for (c in 0 until columns)
                Box(Modifier.border(0.5.dp, line)) { cell(r, c) }
        },
        modifier = Modifier.border(1.dp, line),
    ) { measurables, _ ->
        val minW = 64.dp.roundToPx()
        val maxW = 220.dp.roundToPx()
        val widths = IntArray(columns) { c ->
            (0 until rows).maxOf { r -> measurables[r * columns + c].maxIntrinsicWidth(Int.MAX_VALUE) }.coerceIn(minW, maxW)
        }
        val heights = IntArray(rows) { r ->
            (0 until columns).maxOf { c -> measurables[r * columns + c].minIntrinsicHeight(widths[c]) }
        }
        val placeables = measurables.mapIndexed { i, m ->
            m.measure(Constraints.fixed(widths[i % columns], heights[i / columns]))
        }
        layout(widths.sum(), heights.sum()) {
            var y = 0
            for (r in 0 until rows) {
                var x = 0
                for (c in 0 until columns) {
                    placeables[r * columns + c].placeRelative(x, y)
                    x += widths[c]
                }
                y += heights[r]
            }
        }
    }
}
