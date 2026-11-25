package dev.kosuke.kitbag.core

/**
 * UTF-16 code unit range `(location, length)`.
 */
data class TextRange(
    val location: Int,
    val length: Int,
)

/**
 * Result of an editor transformation containing updated text and cursor/selection range.
 */
data class TextEdit(
    val text: String,
    val selection: TextRange,
)

/**
 * Line-level Markdown block metadata parsed from a single line of text.
 */
data class MarkdownBlock(
    val kind: Kind,
    val indentLength: Int,
    val markerLength: Int,
    val markerCharacter: Char? = null,
) {
    sealed interface Kind {
        data object Text : Kind
        data class Heading(val level: Int) : Kind
        data object Bullet : Kind
        data class Numbered(val number: Int) : Kind
        data class Checkbox(val done: Boolean) : Kind
        data object Quote : Kind
    }

    fun content(of: String): String =
        if (markerLength >= of.length) "" else of.substring(markerLength)

    companion object {
        fun parse(line: String): MarkdownBlock {
            if (line.isEmpty()) {
                return MarkdownBlock(Kind.Text, indentLength = 0, markerLength = 0)
            }

            var indent = 0
            while (indent < line.length && (line[indent] == ' ' || line[indent] == '\t')) {
                indent += 1
            }
            if (indent >= line.length) {
                return MarkdownBlock(Kind.Text, indentLength = 0, markerLength = 0)
            }

            val rest = line.substring(indent)

            // ATX Heading (1..6 '#' followed by space, unindented)
            if (indent == 0 && rest.startsWith('#')) {
                var hashes = 0
                while (hashes < rest.length && rest[hashes] == '#') {
                    hashes += 1
                }
                if (hashes in 1..6 && hashes < rest.length && rest[hashes] == ' ') {
                    return MarkdownBlock(
                        kind = Kind.Heading(hashes),
                        indentLength = 0,
                        markerLength = hashes + 1,
                        markerCharacter = null,
                    )
                }
            }

            // Checkbox or Bullet (- / * / +)
            val first = rest[0]
            if ((first == '-' || first == '*' || first == '+') && rest.length >= 2 && rest[1] == ' ') {
                if (rest.length >= 5 && rest[2] == '[' && rest[4] == ']') {
                    val state = rest[3]
                    if ((state == ' ' || state == 'x' || state == 'X') &&
                        (rest.length == 5 || rest[5] == ' ' || rest[5] == '\t')
                    ) {
                        val extraSpace = if (rest.length > 5 && (rest[5] == ' ' || rest[5] == '\t')) 1 else 0
                        return MarkdownBlock(
                            kind = Kind.Checkbox(done = state == 'x' || state == 'X'),
                            indentLength = indent,
                            markerLength = indent + 5 + extraSpace,
                            markerCharacter = first,
                        )
                    }
                }
                return MarkdownBlock(
                    kind = Kind.Bullet,
                    indentLength = indent,
                    markerLength = indent + 2,
                    markerCharacter = first,
                )
            }

            // Numbered list (<digits>.<space> or <digits>)<space>)
            if (first in '0'..'9') {
                var digitsEnd = 0
                while (digitsEnd < rest.length && rest[digitsEnd] in '0'..'9') {
                    digitsEnd += 1
                }
                if (digitsEnd + 1 < rest.length &&
                    (rest[digitsEnd] == '.' || rest[digitsEnd] == ')') &&
                    rest[digitsEnd + 1] == ' '
                ) {
                    val number = rest.substring(0, digitsEnd).toIntOrNull()
                    if (number != null) {
                        return MarkdownBlock(
                            kind = Kind.Numbered(number),
                            indentLength = indent,
                            markerLength = indent + digitsEnd + 2,
                            markerCharacter = rest[digitsEnd],
                        )
                    }
                }
            }

            // Blockquote
            if (first == '>') {
                val spaceLen = if (rest.length >= 2 && rest[1] == ' ') 1 else 0
                return MarkdownBlock(
                    kind = Kind.Quote,
                    indentLength = indent,
                    markerLength = indent + 1 + spaceLen,
                    markerCharacter = null,
                )
            }

            return MarkdownBlock(Kind.Text, indentLength = 0, markerLength = 0)
        }
    }
}

/**
 * Strips Markdown formatting from a single line for plain previews and titles.
 */
object Markdown {
    private val IMAGE_REGEX = Regex("!\\[([^\\]]*)\\]\\([^)]+\\)")
    private val LINK_REGEX = Regex("\\[([^\\]]+)\\]\\([^)]+\\)")
    private val CODE_REGEX = Regex("`([^`]+)`")
    private val STRIKE_REGEX = Regex("~~(\\S(?:.*?\\S)?)~~")
    private val BOLD_STAR_REGEX = Regex("\\*\\*(\\S(?:.*?\\S)?)\\*\\*")
    private val ITALIC_STAR_REGEX = Regex("(?<!\\*)\\*(\\S(?:[^*]*?\\S)?)\\*(?!\\*)")
    private val BOLD_UNDER_REGEX = Regex("(?<!\\w)__(\\S(?:.*?\\S)?)__(?!\\w)")
    private val ITALIC_UNDER_REGEX = Regex("(?<!\\w)_(\\S(?:[^_]*?\\S)?)_(?!\\w)")

    fun plain(line: String, decorated: Boolean = false): String {
        val block = MarkdownBlock.parse(line)
        var text = block.content(line)
        text = IMAGE_REGEX.replace(text, "$1")
        text = LINK_REGEX.replace(text, "$1")
        text = CODE_REGEX.replace(text, "$1")
        text = STRIKE_REGEX.replace(text, "$1")
        text = BOLD_STAR_REGEX.replace(text, "$1")
        text = ITALIC_STAR_REGEX.replace(text, "$1")
        text = BOLD_UNDER_REGEX.replace(text, "$1")
        text = ITALIC_UNDER_REGEX.replace(text, "$1")

        if (!decorated) return text

        return when (val kind = block.kind) {
            is MarkdownBlock.Kind.Checkbox ->
                (if (kind.done) "\u2611 " else "\u2610 ") + text
            MarkdownBlock.Kind.Bullet -> "\u2022 $text"
            is MarkdownBlock.Kind.Numbered -> "${kind.number}. $text"
            else -> text
        }
    }
}

/**
 * UTF-16 offset Markdown editing operations safe for IME and multi-line selections.
 */
object MarkdownEditing {
    sealed interface LineStyle {
        data class Heading(val level: Int) : LineStyle
        data object Bullet : LineStyle
        data object Numbered : LineStyle
        data object Checkbox : LineStyle
        data object Quote : LineStyle
    }

    private data class LineSpan(val start: Int, val end: Int)

    fun toggleInline(mark: String, text: String, selection: TextRange): TextEdit {
        if (mark.isEmpty()) return TextEdit(text, selection)
        val start = selection.location.coerceIn(0, text.length)
        val end = (selection.location + selection.length).coerceIn(start, text.length)
        val len = mark.length

        // Check outside wrap first
        if (hasOutsideWrap(mark, text, start, end)) {
            val newText = text.substring(0, start - len) +
                text.substring(start, end) +
                text.substring(end + len)
            return TextEdit(newText, TextRange(start - len, end - start))
        }

        // Check inside wrap
        if (end - start >= 2 * len && hasInsideWrap(mark, text.substring(start, end))) {
            val inner = text.substring(start + len, end - len)
            val newText = text.substring(0, start) + inner + text.substring(end)
            return TextEdit(newText, TextRange(start, inner.length))
        }

        // Wrap selection
        val newText = text.substring(0, start) + mark + text.substring(start, end) + mark + text.substring(end)
        return TextEdit(newText, TextRange(start + len, end - start))
    }

    fun toggleLine(style: LineStyle, text: String, selection: TextRange): TextEdit {
        val selStart = selection.location.coerceIn(0, text.length)
        val selEnd = (selection.location + selection.length).coerceIn(selStart, text.length)
        val effectiveEnd = if (selEnd > selStart && text[selEnd - 1] == '\n') selEnd - 1 else selEnd

        val spans = lineSpans(text)
        val firstLineIdx = spans.indexOfFirst { selStart in it.start..it.end }.coerceAtLeast(0)
        val lastLineIdx = if (selStart == selEnd) {
            firstLineIdx
        } else {
            spans.indexOfLast { it.start <= effectiveEnd }.coerceAtLeast(firstLineIdx)
        }

        val affectedBlocks = (firstLineIdx..lastLineIdx).map { idx ->
            val span = spans[idx]
            val line = text.substring(span.start, span.end)
            Triple(span, line, MarkdownBlock.parse(line))
        }

        val allMatch = affectedBlocks.all { (_, _, block) -> matchesStyle(block.kind, style) }

        val out = StringBuilder(text.length + 16)
        out.append(text, 0, spans[firstLineIdx].start)

        var newCaret = selStart
        var lastLineNewEnd = spans[lastLineIdx].end
        val firstLineNewStart = out.length

        for (i in affectedBlocks.indices) {
            if (i > 0) out.append('\n')
            val (span, line, block) = affectedBlocks[i]
            val lineNewStart = out.length

            val indent: String
            val body: String
            if (block.kind == MarkdownBlock.Kind.Text) {
                var ws = 0
                while (ws < line.length && (line[ws] == ' ' || line[ws] == '\t')) {
                    ws += 1
                }
                indent = line.substring(0, ws)
                body = line.substring(ws)
            } else {
                indent = line.substring(0, block.indentLength)
                body = block.content(line)
            }

            val transformed = if (allMatch) {
                indent + body
            } else {
                val targetIndent = if (style is LineStyle.Heading) "" else indent
                val marker = when (style) {
                    is LineStyle.Heading -> "#".repeat(style.level.coerceIn(1, 6)) + " "
                    LineStyle.Bullet -> "- "
                    LineStyle.Numbered -> "${i + 1}. "
                    LineStyle.Checkbox -> "- [ ] "
                    LineStyle.Quote -> "> "
                }
                targetIndent + marker + body
            }

            out.append(transformed)
            lastLineNewEnd = out.length

            if (selection.length == 0 && i == 0) {
                val oldMarkerLen = if (block.kind == MarkdownBlock.Kind.Text) indent.length else block.markerLength
                val newMarkerLen = transformed.length - body.length
                val caretInLine = selStart - span.start
                val delta = newMarkerLen - oldMarkerLen
                val newInLine = if (allMatch) {
                    maxOf(indent.length, caretInLine + delta)
                } else {
                    maxOf(newMarkerLen, caretInLine + delta)
                }.coerceIn(0, transformed.length)
                newCaret = lineNewStart + newInLine
            }
        }

        out.append(text, spans[lastLineIdx].end, text.length)
        val finalSelection = if (selection.length == 0) {
            TextRange(newCaret, 0)
        } else {
            TextRange(firstLineNewStart, lastLineNewEnd - firstLineNewStart)
        }
        return TextEdit(out.toString(), finalSelection)
    }

    fun continueList(text: String, at: Int): TextEdit? {
        if (at < 0 || at > text.length) return null
        val spans = lineSpans(text)
        val span = spans.firstOrNull { at in it.start..it.end } ?: return null
        val line = text.substring(span.start, span.end)
        val block = MarkdownBlock.parse(line)

        val isContinuable = when (block.kind) {
            MarkdownBlock.Kind.Bullet,
            is MarkdownBlock.Kind.Numbered,
            is MarkdownBlock.Kind.Checkbox,
            MarkdownBlock.Kind.Quote,
            -> true
            MarkdownBlock.Kind.Text,
            is MarkdownBlock.Kind.Heading,
            -> false
        }
        if (!isContinuable) return null
        if (at < span.start + block.markerLength) return null

        val content = block.content(line)
        if (content.isEmpty() && at == span.end) {
            val newText = text.substring(0, span.start) + text.substring(span.end)
            return TextEdit(newText, TextRange(span.start, 0))
        }

        val indent = line.substring(0, block.indentLength)
        val nextMarker = when (val kind = block.kind) {
            MarkdownBlock.Kind.Bullet -> "${block.markerCharacter ?: '-'} "
            is MarkdownBlock.Kind.Numbered -> "${kind.number.toLong() + 1L}${block.markerCharacter ?: '.'} "
            is MarkdownBlock.Kind.Checkbox -> "${block.markerCharacter ?: '-'} [ ] "
            MarkdownBlock.Kind.Quote -> "> "
            MarkdownBlock.Kind.Text, is MarkdownBlock.Kind.Heading -> return null
        }

        val insertion = "\n" + indent + nextMarker
        val newText = text.substring(0, at) + insertion + text.substring(at)
        return TextEdit(newText, TextRange(at + insertion.length, 0))
    }

    fun checkboxRange(line: String, lineStart: Int = 0): TextRange? {
        val block = MarkdownBlock.parse(line)
        if (block.kind !is MarkdownBlock.Kind.Checkbox) return null
        return TextRange(lineStart + block.indentLength + 2, 3)
    }

    fun toggleCheckbox(text: String, at: Int): TextEdit? {
        if (at < 0 || at > text.length) return null
        val spans = lineSpans(text)
        val span = spans.firstOrNull { at in it.start..it.end } ?: return null
        val line = text.substring(span.start, span.end)
        val block = MarkdownBlock.parse(line)
        val checkbox = block.kind as? MarkdownBlock.Kind.Checkbox ?: return null
        val range = checkboxRange(line, span.start) ?: return null
        val replacement = if (checkbox.done) "[ ]" else "[x]"
        val newText = text.substring(0, range.location) +
            replacement +
            text.substring(range.location + range.length)
        return TextEdit(newText, TextRange(at.coerceIn(0, newText.length), 0))
    }

    private fun hasOutsideWrap(mark: String, text: String, start: Int, end: Int): Boolean {
        val len = mark.length
        if (start < len || end + len > text.length) return false
        if (text.substring(start - len, start) != mark || text.substring(end, end + len) != mark) {
            return false
        }
        if (mark == "*" || mark == "_") {
            val ch = mark[0]
            val beforeCount = countRepeatedBackward(text, start, ch)
            val afterCount = countRepeatedForward(text, end, ch)
            return beforeCount % 2 == 1 && afterCount % 2 == 1
        }
        return true
    }

    private fun hasInsideWrap(mark: String, selected: String): Boolean {
        if (!selected.startsWith(mark) || !selected.endsWith(mark)) return false
        if (mark == "*" || mark == "_") {
            val ch = mark[0]
            val leading = countRepeatedForward(selected, 0, ch)
            val trailing = countRepeatedBackward(selected, selected.length, ch)
            return leading % 2 == 1 && trailing % 2 == 1
        }
        return true
    }

    private fun countRepeatedBackward(text: String, exclusiveEnd: Int, ch: Char): Int {
        var count = 0
        var idx = exclusiveEnd - 1
        while (idx >= 0 && text[idx] == ch) {
            count += 1
            idx -= 1
        }
        return count
    }

    private fun countRepeatedForward(text: String, start: Int, ch: Char): Int {
        var count = 0
        var idx = start
        while (idx < text.length && text[idx] == ch) {
            count += 1
            idx += 1
        }
        return count
    }

    private fun lineSpans(text: String): List<LineSpan> {
        val spans = ArrayList<LineSpan>()
        var lineStart = 0
        for (i in text.indices) {
            if (text[i] == '\n') {
                spans.add(LineSpan(lineStart, i))
                lineStart = i + 1
            }
        }
        spans.add(LineSpan(lineStart, text.length))
        return spans
    }

    private fun matchesStyle(kind: MarkdownBlock.Kind, style: LineStyle): Boolean = when (style) {
        is LineStyle.Heading -> kind is MarkdownBlock.Kind.Heading && kind.level == style.level
        LineStyle.Bullet -> kind == MarkdownBlock.Kind.Bullet
        LineStyle.Numbered -> kind is MarkdownBlock.Kind.Numbered
        LineStyle.Checkbox -> kind is MarkdownBlock.Kind.Checkbox
        LineStyle.Quote -> kind == MarkdownBlock.Kind.Quote
    }
}
