package dev.kosuke.kitbag.notes

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import dev.kosuke.kitbag.R
import dev.kosuke.kitbag.core.MarkdownBlock
import dev.kosuke.kitbag.core.MarkdownEditing
import dev.kosuke.kitbag.core.TextEdit
import dev.kosuke.kitbag.core.TextRange
import dev.kosuke.kitbag.theme.LocalKitbagColors
import dev.kosuke.kitbag.theme.LocalKitbagTitleFont
import java.util.Locale
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.text.TextRange as ComposeTextRange

/**
 * Interactive targets inside rendered Markdown text.
 */
sealed interface MarkdownTapTarget {
    data class Checkbox(val offset: Int) : MarkdownTapTarget
    data class Link(val url: String) : MarkdownTapTarget
}

internal data class LinkSpan(
    val start: Int,
    val end: Int,
    val url: String,
    val labelStart: Int,
    val labelEnd: Int,
    val isMarkdownLink: Boolean,
)

/**
 * Styles Markdown source text into an [AnnotatedString] with strict 1:1 UTF-16 character length
 * parity so [OffsetMapping.Identity] remains exact across Japanese IME composition and emoji.
 */
object MarkdownStyler {
    const val LINK_TAG = "kitbag_link"

    private val CODE_REGEX = Regex("`([^`\\n]+)`")
    private val MARKDOWN_LINK_REGEX = Regex("(?<!!)\\[([^\\]\\n]+)]\\(([^)\\s\\n]+)\\)")
    private val BARE_URL_REGEX = Regex("https?://[^\\s<>()\\[\\]]+")
    private val STRIKE_REGEX = Regex("~~(\\S(?:.*?\\S)?)~~")
    private val BOLD_STAR_REGEX = Regex("\\*\\*(\\S(?:.*?\\S)?)\\*\\*")
    private val ITALIC_STAR_REGEX = Regex("(?<!\\*)\\*(\\S(?:[^*]*?\\S)?)\\*(?!\\*)")
    private val BOLD_UNDER_REGEX = Regex("(?<!\\w)__(\\S(?:.*?\\S)?)__(?!\\w)")
    private val ITALIC_UNDER_REGEX = Regex("(?<!\\w)_(\\S(?:[^_]*?\\S)?)_(?!\\w)")

    fun style(
        text: String,
        ink: Color,
        secondary: Color,
        accent: Color,
        codeBackground: Color,
        headingFont: FontFamily,
    ): AnnotatedString {
        val builder = AnnotatedString.Builder(text.length)
        builder.append(text)
        if (text.isEmpty()) return builder.toAnnotatedString()

        val dimmedSyntax = secondary.copy(alpha = 0.6f)
        var lineStart = 0
        while (lineStart <= text.length) {
            val newlineIdx = text.indexOf('\n', lineStart)
            val lineEnd = if (newlineIdx < 0) text.length else newlineIdx
            if (lineEnd > lineStart) {
                styleLine(
                    builder = builder,
                    text = text,
                    lineStart = lineStart,
                    lineEnd = lineEnd,
                    ink = ink,
                    secondary = secondary,
                    dimmedSyntax = dimmedSyntax,
                    accent = accent,
                    codeBackground = codeBackground,
                    headingFont = headingFont,
                )
            }
            if (newlineIdx < 0) break
            lineStart = newlineIdx + 1
        }
        return builder.toAnnotatedString()
    }

    internal fun findLinks(text: String): List<LinkSpan> {
        if (text.isEmpty()) return emptyList()
        val spans = ArrayList<LinkSpan>()
        var lineStart = 0
        while (lineStart <= text.length) {
            val newlineIdx = text.indexOf('\n', lineStart)
            val lineEnd = if (newlineIdx < 0) text.length else newlineIdx
            if (lineEnd > lineStart) {
                val line = text.substring(lineStart, lineEnd)
                val block = MarkdownBlock.parse(line)
                val contentStart = lineStart + block.markerLength
                if (contentStart < lineEnd) {
                    val codeRanges = CODE_REGEX.findAll(text.substring(contentStart, lineEnd))
                        .map { (contentStart + it.range.first)..(contentStart + it.range.last) }
                        .toList()
                    collectLineLinks(
                        text = text,
                        contentStart = contentStart,
                        lineEnd = lineEnd,
                        codeRanges = codeRanges,
                        out = spans,
                    )
                }
            }
            if (newlineIdx < 0) break
            lineStart = newlineIdx + 1
        }
        return spans
    }

    private fun styleLine(
        builder: AnnotatedString.Builder,
        text: String,
        lineStart: Int,
        lineEnd: Int,
        ink: Color,
        secondary: Color,
        dimmedSyntax: Color,
        accent: Color,
        codeBackground: Color,
        headingFont: FontFamily,
    ) {
        val line = text.substring(lineStart, lineEnd)
        val block = MarkdownBlock.parse(line)
        val markerEnd = lineStart + block.markerLength
        val contentStart = markerEnd
        val markerHighlightStart = lineStart + block.indentLength

        when (val kind = block.kind) {
            is MarkdownBlock.Kind.Heading -> {
                if (markerEnd > lineStart) {
                    builder.addStyle(
                        SpanStyle(color = dimmedSyntax, fontWeight = FontWeight.Normal),
                        lineStart,
                        markerEnd,
                    )
                }
                if (lineEnd > contentStart) {
                    val size = when (kind.level) {
                        1 -> 28.sp
                        2 -> 22.sp
                        3 -> 20.sp
                        else -> 17.sp
                    }
                    builder.addStyle(
                        SpanStyle(
                            color = ink,
                            fontSize = size,
                            fontWeight = FontWeight.Bold,
                            fontFamily = headingFont,
                        ),
                        contentStart,
                        lineEnd,
                    )
                }
            }

            MarkdownBlock.Kind.Bullet,
            is MarkdownBlock.Kind.Numbered,
            -> {
                if (markerEnd > markerHighlightStart) {
                    builder.addStyle(
                        SpanStyle(color = accent, fontWeight = FontWeight.Bold),
                        markerHighlightStart,
                        markerEnd,
                    )
                }
            }

            is MarkdownBlock.Kind.Checkbox -> {
                if (markerEnd > markerHighlightStart) {
                    builder.addStyle(
                        SpanStyle(color = accent, fontWeight = FontWeight.Bold),
                        markerHighlightStart,
                        markerEnd,
                    )
                }
                if (kind.done && lineEnd > contentStart) {
                    builder.addStyle(
                        SpanStyle(
                            color = secondary,
                            textDecoration = TextDecoration.LineThrough,
                        ),
                        contentStart,
                        lineEnd,
                    )
                }
            }

            MarkdownBlock.Kind.Quote -> {
                if (markerEnd > markerHighlightStart) {
                    builder.addStyle(
                        SpanStyle(color = accent, fontWeight = FontWeight.Bold),
                        markerHighlightStart,
                        markerEnd,
                    )
                }
                if (lineEnd > contentStart) {
                    builder.addStyle(
                        SpanStyle(color = secondary, fontStyle = FontStyle.Italic),
                        contentStart,
                        lineEnd,
                    )
                }
            }

            MarkdownBlock.Kind.Text -> Unit
        }

        if (contentStart >= lineEnd) return
        val content = text.substring(contentStart, lineEnd)

        val protectedRanges = ArrayList<IntRange>()

        for (match in CODE_REGEX.findAll(content)) {
            val start = contentStart + match.range.first
            val end = contentStart + match.range.last + 1
            protectedRanges.add(start until end)
            builder.addStyle(
                SpanStyle(
                    fontFamily = FontFamily.Monospace,
                    background = codeBackground,
                ),
                start,
                end,
            )
            builder.addStyle(SpanStyle(color = dimmedSyntax), start, start + 1)
            builder.addStyle(SpanStyle(color = dimmedSyntax), end - 1, end)
        }

        val linkSpans = ArrayList<LinkSpan>()
        collectLineLinks(
            text = text,
            contentStart = contentStart,
            lineEnd = lineEnd,
            codeRanges = protectedRanges,
            out = linkSpans,
        )
        for (link in linkSpans) {
            protectedRanges.add(link.start until link.end)
            builder.addStringAnnotation(
                tag = LINK_TAG,
                annotation = link.url,
                start = link.start,
                end = link.end,
            )
            if (link.isMarkdownLink) {
                builder.addStyle(SpanStyle(color = dimmedSyntax), link.start, link.labelStart)
                builder.addStyle(
                    SpanStyle(color = accent, textDecoration = TextDecoration.Underline),
                    link.labelStart,
                    link.labelEnd,
                )
                builder.addStyle(SpanStyle(color = dimmedSyntax), link.labelEnd, link.end)
            } else {
                builder.addStyle(
                    SpanStyle(color = accent, textDecoration = TextDecoration.Underline),
                    link.start,
                    link.end,
                )
            }
        }

        styleInlineDelimited(
            builder = builder,
            content = content,
            baseOffset = contentStart,
            regex = STRIKE_REGEX,
            delimiterLength = 2,
            dimmedSyntax = dimmedSyntax,
            protectedRanges = protectedRanges,
            contentStyle = SpanStyle(textDecoration = TextDecoration.LineThrough),
        )
        styleInlineDelimited(
            builder = builder,
            content = content,
            baseOffset = contentStart,
            regex = BOLD_STAR_REGEX,
            delimiterLength = 2,
            dimmedSyntax = dimmedSyntax,
            protectedRanges = protectedRanges,
            contentStyle = SpanStyle(fontWeight = FontWeight.Bold),
        )
        styleInlineDelimited(
            builder = builder,
            content = content,
            baseOffset = contentStart,
            regex = BOLD_UNDER_REGEX,
            delimiterLength = 2,
            dimmedSyntax = dimmedSyntax,
            protectedRanges = protectedRanges,
            contentStyle = SpanStyle(fontWeight = FontWeight.Bold),
        )
        styleInlineDelimited(
            builder = builder,
            content = content,
            baseOffset = contentStart,
            regex = ITALIC_STAR_REGEX,
            delimiterLength = 1,
            dimmedSyntax = dimmedSyntax,
            protectedRanges = protectedRanges,
            contentStyle = SpanStyle(fontStyle = FontStyle.Italic),
        )
        styleInlineDelimited(
            builder = builder,
            content = content,
            baseOffset = contentStart,
            regex = ITALIC_UNDER_REGEX,
            delimiterLength = 1,
            dimmedSyntax = dimmedSyntax,
            protectedRanges = protectedRanges,
            contentStyle = SpanStyle(fontStyle = FontStyle.Italic),
        )
    }

    private fun styleInlineDelimited(
        builder: AnnotatedString.Builder,
        content: String,
        baseOffset: Int,
        regex: Regex,
        delimiterLength: Int,
        dimmedSyntax: Color,
        protectedRanges: List<IntRange>,
        contentStyle: SpanStyle,
    ) {
        for (match in regex.findAll(content)) {
            val start = baseOffset + match.range.first
            val end = baseOffset + match.range.last + 1
            if (overlapsAny(start until end, protectedRanges)) continue
            val innerStart = start + delimiterLength
            val innerEnd = end - delimiterLength
            if (innerEnd <= innerStart) continue
            builder.addStyle(SpanStyle(color = dimmedSyntax), start, innerStart)
            builder.addStyle(contentStyle, innerStart, innerEnd)
            builder.addStyle(SpanStyle(color = dimmedSyntax), innerEnd, end)
        }
    }

    private fun collectLineLinks(
        text: String,
        contentStart: Int,
        lineEnd: Int,
        codeRanges: List<IntRange>,
        out: MutableList<LinkSpan>,
    ) {
        val content = text.substring(contentStart, lineEnd)
        val matchedRanges = ArrayList<IntRange>(codeRanges)

        for (match in MARKDOWN_LINK_REGEX.findAll(content)) {
            val start = contentStart + match.range.first
            val end = contentStart + match.range.last + 1
            if (overlapsAny(start until end, matchedRanges)) continue
            val labelGroup = match.groups[1] ?: continue
            val urlGroup = match.groups[2] ?: continue
            val cleanUrl = sanitizeLinkUrl(urlGroup.value) ?: continue
            matchedRanges.add(start until end)
            out.add(
                LinkSpan(
                    start = start,
                    end = end,
                    url = cleanUrl,
                    labelStart = contentStart + labelGroup.range.first,
                    labelEnd = contentStart + labelGroup.range.last + 1,
                    isMarkdownLink = true,
                ),
            )
        }

        for (match in BARE_URL_REGEX.findAll(content)) {
            var start = contentStart + match.range.first
            var end = contentStart + match.range.last + 1
            var rawUrl = match.value
            while (rawUrl.isNotEmpty() && rawUrl.last() in TRAILING_URL_PUNCTUATION) {
                rawUrl = rawUrl.dropLast(1)
                end -= 1
            }
            if (rawUrl.isEmpty() || end <= start) continue
            if (overlapsAny(start until end, matchedRanges)) continue
            val cleanUrl = sanitizeLinkUrl(rawUrl) ?: continue
            matchedRanges.add(start until end)
            out.add(
                LinkSpan(
                    start = start,
                    end = end,
                    url = cleanUrl,
                    labelStart = start,
                    labelEnd = end,
                    isMarkdownLink = false,
                ),
            )
        }
        out.sortBy { it.start }
    }

    private fun sanitizeLinkUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.any { it.isWhitespace() || it < '\u0020' }) return null
        val lower = trimmed.lowercase(Locale.ROOT)
        val schemeLength = when {
            lower.startsWith("https://") -> 8
            lower.startsWith("http://") -> 7
            else -> return null
        }
        val afterScheme = trimmed.substring(schemeLength)
        val authority = afterScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('@')
        if (authority.isEmpty()) return null
        val host = if (authority.startsWith('[')) {
            val closeBracket = authority.indexOf(']')
            if (closeBracket <= 1) return null
            authority.substring(1, closeBracket)
        } else {
            authority.substringBefore(':')
        }
        if (host.isEmpty() || host.startsWith('.') || host.endsWith('.') || host.contains("..")) return null
        if (!host.any { it.isLetterOrDigit() }) return null
        return trimmed
    }

    private fun overlapsAny(candidate: IntRange, ranges: List<IntRange>): Boolean =
        ranges.any { candidate.first <= it.last && it.first <= candidate.last }

    private val TRAILING_URL_PUNCTUATION = setOf('.', ',', ';', ':', '!', '?')
}

/**
 * Pure-logic helpers for IME-safe newline list continuation and checkbox/link hit-testing.
 */
object MarkdownEditorLogic {
    fun shouldInterceptEdit(hasComposition: Boolean): Boolean = !hasComposition

    fun handleNewlineInsertion(
        previousText: String,
        previousSelectionStart: Int,
        previousSelectionEnd: Int,
        newText: String,
        hasComposition: Boolean,
    ): TextEdit? {
        if (!shouldInterceptEdit(hasComposition)) return null
        if (previousSelectionStart != previousSelectionEnd) return null
        if (previousSelectionStart < 0 || previousSelectionStart > previousText.length) return null
        if (newText.length != previousText.length + 1) return null
        val at = previousSelectionStart
        if (newText[at] != '\n') return null
        val prefixMatches = newText.regionMatches(0, previousText, 0, at)
        val suffixMatches = newText.regionMatches(
            thisOffset = at + 1,
            other = previousText,
            otherOffset = at,
            length = previousText.length - at,
        )
        if (!prefixMatches || !suffixMatches) return null
        return MarkdownEditing.continueList(previousText, at)
    }

    fun tapTarget(text: String, offset: Int, isFocused: Boolean): MarkdownTapTarget? {
        if (offset < 0 || offset > text.length) return null

        val lineStart = text.lastIndexOf('\n', (offset - 1).coerceAtLeast(0))
            .let { idx -> if (offset == 0 || idx < 0) 0 else idx + 1 }
        val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
        val line = text.substring(lineStart, lineEnd)
        val checkboxRange = MarkdownEditing.checkboxRange(line, lineStart)
        if (checkboxRange != null && offset in checkboxRange.location..(checkboxRange.location + checkboxRange.length)) {
            return MarkdownTapTarget.Checkbox(checkboxRange.location)
        }

        if (isFocused) return null

        val links = MarkdownStyler.findLinks(text)
        val hit = links.firstOrNull { offset in it.start until it.end } ?: return null
        return MarkdownTapTarget.Link(hit.url)
    }
}

private class MarkdownVisualTransformation(
    private val ink: Color,
    private val secondary: Color,
    private val accent: Color,
    private val codeBackground: Color,
    private val headingFont: FontFamily,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val styled = MarkdownStyler.style(
            text = text.text,
            ink = ink,
            secondary = secondary,
            accent = accent,
            codeBackground = codeBackground,
            headingFont = headingFont,
        )
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

/**
 * Live-styled Markdown editor preserving Android IME composition (including Japanese kana/kanji)
 * with tap-to-toggle checkboxes, unfocused link opening, and an IME-padded formatting toolbar.
 */
@Composable
fun MarkdownEditor(
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onPickPhoto: (() -> Unit)? = null,
    onPickFile: (() -> Unit)? = null,
    attachmentStrip: (@Composable () -> Unit)? = null,
) {
    val colors = LocalKitbagColors.current
    val headingFont = LocalKitbagTitleFont.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    var fieldValue by remember { mutableStateOf(TextFieldValue(text = text)) }
    var lastPropText by remember { mutableStateOf(text) }
    val pendingLocalEmissions = remember { ArrayDeque<String>() }
    var isFocused by remember { mutableStateOf(false) }
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    LaunchedEffect(text) {
        if (text == lastPropText) return@LaunchedEffect
        lastPropText = text
        val matchIdx = pendingLocalEmissions.indexOfFirst { it == text }
        if (matchIdx >= 0) {
            repeat(matchIdx + 1) { pendingLocalEmissions.removeFirst() }
            return@LaunchedEffect
        }
        pendingLocalEmissions.clear()
        if (text != fieldValue.text) {
            val clampedStart = fieldValue.selection.start.coerceIn(0, text.length)
            val clampedEnd = fieldValue.selection.end.coerceIn(0, text.length)
            fieldValue = TextFieldValue(
                text = text,
                selection = ComposeTextRange(clampedStart, clampedEnd),
            )
        }
    }

    val visualTransformation = remember(
        colors.ink,
        colors.inkSecondary,
        colors.accent,
        colors.surfaceElevated,
        headingFont,
    ) {
        MarkdownVisualTransformation(
            ink = colors.ink,
            secondary = colors.inkSecondary,
            accent = colors.accent,
            codeBackground = colors.surfaceElevated,
            headingFont = headingFont,
        )
    }

    fun emitLocalText(updatedText: String) {
        if (pendingLocalEmissions.size >= 64) {
            pendingLocalEmissions.removeFirst()
        }
        pendingLocalEmissions.addLast(updatedText)
        onTextChange(updatedText)
    }

    fun applyEdit(edit: TextEdit) {
        val nextRange = ComposeTextRange(
            edit.selection.location.coerceIn(0, edit.text.length),
            (edit.selection.location + edit.selection.length).coerceIn(0, edit.text.length),
        )
        fieldValue = TextFieldValue(
            text = edit.text,
            selection = nextRange,
            composition = null,
        )
        emitLocalText(edit.text)
    }

    fun applyInline(mark: String) {
        val sel = fieldValue.selection
        val start = sel.min.coerceIn(0, fieldValue.text.length)
        val end = sel.max.coerceIn(start, fieldValue.text.length)
        applyEdit(
            MarkdownEditing.toggleInline(
                mark = mark,
                text = fieldValue.text,
                selection = TextRange(start, end - start),
            ),
        )
    }

    fun applyLine(style: MarkdownEditing.LineStyle) {
        val sel = fieldValue.selection
        val start = sel.min.coerceIn(0, fieldValue.text.length)
        val end = sel.max.coerceIn(start, fieldValue.text.length)
        applyEdit(
            MarkdownEditing.toggleLine(
                style = style,
                text = fieldValue.text,
                selection = TextRange(start, end - start),
            ),
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            BasicTextField(
                value = fieldValue,
                onValueChange = { incoming ->
                    val previousText = fieldValue.text
                    val hasComposition = fieldValue.composition != null || incoming.composition != null
                    val continued = MarkdownEditorLogic.handleNewlineInsertion(
                        previousText = previousText,
                        previousSelectionStart = fieldValue.selection.min,
                        previousSelectionEnd = fieldValue.selection.max,
                        newText = incoming.text,
                        hasComposition = hasComposition,
                    )
                    if (continued != null) {
                        applyEdit(continued)
                    } else {
                        fieldValue = incoming
                        if (incoming.text != previousText) {
                            emitLocalText(incoming.text)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = 280.dp)
                    .focusRequester(focusRequester)
                    .onFocusChanged { state -> isFocused = state.isFocused }
                    .pointerInput(fieldValue.text, isFocused) {
                        awaitEachGesture {
                            val down = awaitFirstDown(
                                requireUnconsumed = false,
                                pass = PointerEventPass.Initial,
                            )
                            var upChange: PointerInputChange? = null
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    val dist = (change.position - down.position).getDistance()
                                    if (!change.isConsumed && dist <= viewConfiguration.touchSlop) {
                                        upChange = change
                                    }
                                    break
                                }
                                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                    break
                                }
                            }
                            val tap = upChange ?: return@awaitEachGesture
                            val layout = layoutResult ?: return@awaitEachGesture
                            val offset = layout.getOffsetForPosition(tap.position)
                            val lineIdx = layout.getLineForOffset(offset)
                            if (tap.position.x > layout.getLineRight(lineIdx) + viewConfiguration.touchSlop) {
                                return@awaitEachGesture
                            }
                            val target = MarkdownEditorLogic.tapTarget(
                                text = fieldValue.text,
                                offset = offset,
                                isFocused = isFocused,
                            ) ?: return@awaitEachGesture

                            when (target) {
                                is MarkdownTapTarget.Checkbox -> {
                                    val toggled = MarkdownEditing.toggleCheckbox(
                                        text = fieldValue.text,
                                        at = target.offset,
                                    )
                                    if (toggled != null) {
                                        tap.consume()
                                        applyEdit(toggled)
                                    }
                                }

                                is MarkdownTapTarget.Link -> {
                                    val lower = target.url.lowercase(Locale.ROOT)
                                    if (lower.startsWith("http://") || lower.startsWith("https://")) {
                                        tap.consume()
                                        try {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, target.url.toUri()),
                                            )
                                        } catch (_: ActivityNotFoundException) {
                                            // No browser available.
                                        }
                                    }
                                }
                            }
                        }
                    },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = colors.ink,
                    fontSize = 17.sp,
                    lineHeight = TextUnit.Unspecified,
                ),
                cursorBrush = SolidColor(colors.accent),
                visualTransformation = visualTransformation,
                onTextLayout = { layoutResult = it },
                decorationBox = { innerTextField ->
                    Box {
                        if (fieldValue.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.notes_editor_placeholder),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
                                color = colors.inkMuted,
                            )
                        }
                        innerTextField()
                    }
                },
            )
        }

        if (attachmentStrip != null) {
            attachmentStrip()
        }

        if (isFocused) {
            MarkdownFormatToolbar(
                onBold = { applyInline("**") },
                onItalic = { applyInline("*") },
                onHeading = { level -> applyLine(MarkdownEditing.LineStyle.Heading(level)) },
                onBullet = { applyLine(MarkdownEditing.LineStyle.Bullet) },
                onChecklist = { applyLine(MarkdownEditing.LineStyle.Checkbox) },
                onNumbered = { applyLine(MarkdownEditing.LineStyle.Numbered) },
                onPickPhoto = onPickPhoto,
                onPickFile = onPickFile,
                onStrike = { applyInline("~~") },
                onCode = { applyInline("`") },
                onQuote = { applyLine(MarkdownEditing.LineStyle.Quote) },
                onHideKeyboard = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                },
            )
        }
    }
}

@Composable
private fun MarkdownFormatToolbar(
    onBold: () -> Unit,
    onItalic: () -> Unit,
    onHeading: (Int) -> Unit,
    onBullet: () -> Unit,
    onChecklist: () -> Unit,
    onNumbered: () -> Unit,
    onPickPhoto: (() -> Unit)?,
    onPickFile: (() -> Unit)?,
    onStrike: () -> Unit,
    onCode: () -> Unit,
    onQuote: () -> Unit,
    onHideKeyboard: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    var showHeadingMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surface,
        contentColor = colors.ink,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 1.dp, color = colors.rule)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ToolbarIconButton(
                    icon = Icons.Rounded.FormatBold,
                    contentDescription = stringResource(R.string.notes_fmt_bold),
                    onClick = onBold,
                )
                ToolbarIconButton(
                    icon = Icons.Rounded.FormatItalic,
                    contentDescription = stringResource(R.string.notes_fmt_italic),
                    onClick = onItalic,
                )
                Box {
                    ToolbarIconButton(
                        icon = Icons.Rounded.Title,
                        contentDescription = stringResource(R.string.notes_fmt_heading),
                        onClick = { showHeadingMenu = true },
                    )
                    DropdownMenu(
                        expanded = showHeadingMenu,
                        onDismissRequest = { showHeadingMenu = false },
                    ) {
                        for (level in 1..3) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.notes_fmt_heading_fmt, level)) },
                                onClick = {
                                    showHeadingMenu = false
                                    onHeading(level)
                                },
                            )
                        }
                    }
                }
                ToolbarIconButton(
                    icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                    contentDescription = stringResource(R.string.notes_fmt_bullet),
                    onClick = onBullet,
                )
                ToolbarIconButton(
                    icon = Icons.Rounded.CheckBox,
                    contentDescription = stringResource(R.string.notes_fmt_checklist),
                    onClick = onChecklist,
                )
                ToolbarIconButton(
                    icon = Icons.Rounded.FormatListNumbered,
                    contentDescription = stringResource(R.string.notes_fmt_numbered),
                    onClick = onNumbered,
                )
                if (onPickPhoto != null) {
                    ToolbarIconButton(
                        icon = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = stringResource(R.string.notes_add_photo),
                        onClick = onPickPhoto,
                    )
                }
                if (onPickFile != null) {
                    ToolbarIconButton(
                        icon = Icons.Rounded.AttachFile,
                        contentDescription = stringResource(R.string.notes_attach_file),
                        onClick = onPickFile,
                    )
                }
                ToolbarIconButton(
                    icon = Icons.Rounded.FormatStrikethrough,
                    contentDescription = stringResource(R.string.notes_fmt_strike),
                    onClick = onStrike,
                )
                ToolbarIconButton(
                    icon = Icons.Rounded.Code,
                    contentDescription = stringResource(R.string.notes_fmt_code),
                    onClick = onCode,
                )
                ToolbarIconButton(
                    icon = Icons.Rounded.FormatQuote,
                    contentDescription = stringResource(R.string.notes_fmt_quote),
                    onClick = onQuote,
                )
                ToolbarIconButton(
                    icon = Icons.Rounded.KeyboardHide,
                    contentDescription = stringResource(R.string.notes_fmt_hide_keyboard),
                    onClick = onHideKeyboard,
                )
            }
        }
    }
}

@Composable
private fun ToolbarIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val colors = LocalKitbagColors.current
    IconButton(
        onClick = onClick,
        modifier = Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.ink,
            modifier = Modifier.size(20.dp),
        )
    }
}
