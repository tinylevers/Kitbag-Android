package dev.kosuke.kitbag

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import dev.kosuke.kitbag.notes.MarkdownEditorLogic
import dev.kosuke.kitbag.notes.MarkdownStyler
import dev.kosuke.kitbag.notes.MarkdownTapTarget
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MarkdownLiveFormattingTests {

    @Test
    fun stylesHeadingsInlineMarksLinksAndJapaneseTextWithoutLengthMismatch() {
        val sample = """
            # 見出しテスト
            **太字** と *斜体* と ~~取消~~ と `code`
            - [x] 終わったタスク
            - [ ] まだのタスク [Kitbag](https://example.edu/kitbag) https://open-meteo.com/
        """.trimIndent()

        val styled = MarkdownStyler.style(
            text = sample,
            ink = Color(0xFF1F1C18),
            secondary = Color(0xFF6A6153),
            accent = Color(0xFF8C2F39),
            codeBackground = Color(0x22000000),
            headingFont = FontFamily.Serif,
        )

        // VisualTransformation requires strict 1:1 character length parity for OffsetMapping.Identity
        assertEquals(sample.length, styled.text.length)
        assertTrue(styled.spanStyles.any { it.item.fontWeight == FontWeight.Bold })
        assertTrue(styled.spanStyles.any { it.item.fontStyle == FontStyle.Italic })
        assertTrue(styled.spanStyles.any { it.item.textDecoration == TextDecoration.LineThrough })
        assertTrue(styled.spanStyles.any { it.item.fontFamily == FontFamily.Monospace })

        val links = styled.getStringAnnotations(MarkdownStyler.LINK_TAG, 0, styled.length)
        assertEquals(2, links.size)
        assertEquals("https://example.edu/kitbag", links[0].item)
        assertEquals("https://open-meteo.com/", links[1].item)
    }

    @Test
    fun preservesJapaneseImeCompositionOnEnterAndCheckboxChecks() {
        val text = "- アイテム"
        // While IME composition is active, Enter MUST NOT intercept or rewrite text
        assertFalse(MarkdownEditorLogic.shouldInterceptEdit(hasComposition = true))
        assertNull(
            MarkdownEditorLogic.handleNewlineInsertion(
                previousText = text,
                previousSelectionStart = text.length,
                previousSelectionEnd = text.length,
                newText = "$text\n",
                hasComposition = true,
            ),
        )

        // When composition is inactive, Enter continues the bullet list
        assertTrue(MarkdownEditorLogic.shouldInterceptEdit(hasComposition = false))
        val continued = MarkdownEditorLogic.handleNewlineInsertion(
            previousText = text,
            previousSelectionStart = text.length,
            previousSelectionEnd = text.length,
            newText = "$text\n",
            hasComposition = false,
        )
        assertNotNull(continued)
        assertEquals("- アイテム\n- ", continued!!.text)
    }

    @Test
    fun hitTestsCheckboxAndLinkTargets() {
        val text = "- [ ] Submit report\nSee https://example.edu/docs"
        // Offset 3 is inside `[ ]`
        val boxTarget = MarkdownEditorLogic.tapTarget(text = text, offset = 3, isFocused = true)
        assertTrue(boxTarget is MarkdownTapTarget.Checkbox)

        // Link opens only when not focused for editing
        val linkOffset = text.indexOf("https://") + 4
        assertNull(MarkdownEditorLogic.tapTarget(text = text, offset = linkOffset, isFocused = true))
        val linkTarget = MarkdownEditorLogic.tapTarget(text = text, offset = linkOffset, isFocused = false)
        assertEquals(MarkdownTapTarget.Link("https://example.edu/docs"), linkTarget)
    }
}
