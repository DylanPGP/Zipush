package com.zipush.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import com.zipush.app.core.Highlighter
import com.zipush.app.core.Lang
import com.zipush.app.core.Match
import com.zipush.app.core.Span
import com.zipush.app.core.Tok
import com.zipush.app.ui.theme.CodeColors
import com.zipush.app.ui.theme.LocalCodeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class CodeDoc(val lines: List<String>, val spans: List<List<Span>>, val lang: Lang)

@Composable
fun rememberCodeDoc(text: String, fileName: String): State<CodeDoc?> =
    produceState<CodeDoc?>(null, text, fileName) {
        value = withContext(Dispatchers.Default) {
            val lang = Highlighter.langFor(fileName)
            val lines = text.split('\n').map { it.trimEnd('\r') }
            CodeDoc(lines, Highlighter.highlight(text, lang), lang)
        }
    }

fun tokenStyle(tok: Tok, c: CodeColors): SpanStyle? = when (tok) {
    Tok.Plain -> null
    Tok.Comment -> SpanStyle(color = c.comment, fontStyle = FontStyle.Italic)
    Tok.Str -> SpanStyle(color = c.string)
    Tok.Number -> SpanStyle(color = c.number)
    Tok.Keyword -> SpanStyle(color = c.keyword)
    Tok.Type -> SpanStyle(color = c.type)
    Tok.Heading -> SpanStyle(color = c.heading, fontWeight = FontWeight.Bold)
    Tok.Bold -> SpanStyle(color = c.bold, fontWeight = FontWeight.Bold)
    Tok.Code -> SpanStyle(color = c.code)
    Tok.Key -> SpanStyle(color = c.key)
    Tok.Punct -> SpanStyle(color = c.punct)
    Tok.Link -> SpanStyle(color = c.link, textDecoration = TextDecoration.Underline)
    Tok.Meta -> SpanStyle(color = c.meta)
}

private fun styled(line: String, spans: List<Span>, c: CodeColors, matches: List<IndexedValue<Match>>, current: Int): AnnotatedString =
    buildAnnotatedString {
        append(if (line.isEmpty()) " " else line)
        for (s in spans) tokenStyle(s.tok, c)?.let { if (s.start < line.length) addStyle(it, s.start, s.end.coerceAtMost(line.length)) }
        for ((idx, m) in matches) {
            if (m.start < line.length) addStyle(SpanStyle(background = if (idx == current) c.matchCurrent else c.match), m.start, m.end.coerceAtMost(line.length))
        }
    }

private const val MAX_LINE = 4000

private class HScroll {
    var x by mutableFloatStateOf(0f)
    var max = 0f
    val scrollable = ScrollableState { delta ->
        val old = x
        x = (old - delta).coerceIn(0f, max)
        old - x
    }
}

@Composable
fun CodeView(
    doc: CodeDoc,
    wrap: Boolean,
    matches: List<Match>,
    currentMatch: Int,
    selectedLine: Int,
    onSelectLine: (Int) -> Unit,
    state: LazyListState,
    modifier: Modifier = Modifier
) {
    val colors = LocalCodeColors.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val background = MaterialTheme.colorScheme.background
    val density = LocalDensity.current
    val style = remember(onSurface) {
        TextStyle(
            fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 21.sp, color = onSurface,

            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
        )
    }
    val numStyle = remember(muted) { style.copy(color = muted, textAlign = TextAlign.End) }
    val numSelected = remember(style) { style.copy(textAlign = TextAlign.End) }
    val measurer = rememberTextMeasurer()
    val charPx = remember(style, density) { measurer.measure("MMMMMMMMMM", style).size.width / 10f }
    val maxLen = remember(doc) { minOf(doc.lines.maxOfOrNull { it.length } ?: 0, MAX_LINE) }
    val digits = maxOf(doc.lines.size.toString().length, 2)
    val gutterPx = charPx * digits + with(density) { 22.dp.toPx() }
    val gutter = with(density) { gutterPx.toDp() }
    val rowHeight = with(density) { 21.sp.toDp() }
    val h = remember(doc) { HScroll() }
    val byLine = remember(matches) { matches.withIndex().groupBy { it.value.line } }
    val select by rememberUpdatedState(onSelectLine)
    val gutterSelected = remember(colors, background) { colors.lineHighlight.compositeOver(background) }

    val gestures = Modifier
        .onSizeChanged { h.max = maxOf(0f, gutterPx + charPx * (maxLen + 2) - it.width); h.x = h.x.coerceIn(0f, h.max) }
        .then(if (wrap) Modifier else Modifier.scrollable(h.scrollable, Orientation.Horizontal))
        .pointerInput(state) {
            detectTapGestures { p ->
                val y = p.y + state.layoutInfo.viewportStartOffset
                state.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }?.let { select(it.index) }
            }
        }

    LazyColumn(state = state, modifier = modifier.clipToBounds().then(gestures)) {
        items(doc.lines.size, key = { it }, contentType = { 0 }) { i ->
            val here = byLine[i].orEmpty()
            val selected = i == selectedLine
            val rowColor = if (selected) colors.lineHighlight else Color.Transparent
            if (wrap) {
                Row(Modifier.fillMaxWidth().background(rowColor)) {
                    BasicText("${i + 1}", Modifier.width(gutter).padding(end = 12.dp), style = if (selected) numSelected else numStyle, maxLines = 1)
                    LineText(doc, i, Int.MAX_VALUE, here, currentMatch, colors, style, true, Modifier.weight(1f).padding(end = 12.dp))
                }
            } else {
                Box(Modifier.fillMaxWidth().height(rowHeight).background(rowColor)) {
                    LineText(
                        doc, i, MAX_LINE, here, currentMatch, colors, style, false,
                        Modifier.layout { m, c ->
                            val p = m.measure(Constraints(maxHeight = c.maxHeight))
                            layout(c.maxWidth, c.maxHeight) { p.place((gutterPx - h.x).roundToInt(), 0) }
                        }
                    )

                    BasicText(
                        "${i + 1}", Modifier.width(gutter).fillMaxHeight().background(if (selected) gutterSelected else background).padding(end = 12.dp),
                        style = if (selected) numSelected else numStyle, maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun LineText(
    doc: CodeDoc, index: Int, limit: Int, matches: List<IndexedValue<Match>>, currentMatch: Int,
    colors: CodeColors, style: TextStyle, wrap: Boolean, modifier: Modifier
) {
    val line = doc.lines[index].let { if (it.length > limit) it.substring(0, limit) + " …" else it }
    val spans = doc.spans.getOrElse(index) { emptyList() }
    if (spans.isEmpty() && matches.isEmpty()) {
        BasicText(line, modifier, style = style, softWrap = wrap)
    } else {
        val text = remember(line, spans, matches, currentMatch, colors) { styled(line, spans, colors, matches, currentMatch) }
        BasicText(text, modifier, style = style, softWrap = wrap)
    }
}

class SyntaxTransformation(private val lang: Lang, private val colors: CodeColors) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val src = text.text
        val lines = src.split('\n')
        val spans = Highlighter.highlight(src, lang)
        val out = buildAnnotatedString {
            append(src)
            var offset = 0
            for ((i, l) in lines.withIndex()) {
                for (s in spans[i]) tokenStyle(s.tok, colors)?.let { addStyle(it, offset + s.start, offset + minOf(s.end, l.length)) }
                offset += l.length + 1
            }
        }
        return TransformedText(out, OffsetMapping.Identity)
    }
}
