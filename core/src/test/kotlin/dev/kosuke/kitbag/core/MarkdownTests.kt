package dev.kosuke.kitbag.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class MarkdownTests {
    @Nested
    inner class MarkdownBlockTests {
        @Test
        fun readsHeadings() {
            assertEquals(MarkdownBlock.Kind.Heading(1), MarkdownBlock.parse("# Title").kind)
            assertEquals(2, MarkdownBlock.parse("# Title").markerLength)
            assertEquals(MarkdownBlock.Kind.Heading(6), MarkdownBlock.parse("###### Six").kind)
            assertEquals(MarkdownBlock.Kind.Text, MarkdownBlock.parse("####### Seven").kind)
            assertEquals(MarkdownBlock.Kind.Text, MarkdownBlock.parse("#hashtag").kind)
        }

        @Test
        fun readsBulletsAndCheckboxes() {
            assertEquals(MarkdownBlock.Kind.Bullet, MarkdownBlock.parse("- item").kind)
            assertEquals('*', MarkdownBlock.parse("* item").markerCharacter)
            assertEquals(MarkdownBlock.Kind.Bullet, MarkdownBlock.parse("+ item").kind)
            val nested = MarkdownBlock.parse("  - nested")
            assertEquals(MarkdownBlock.Kind.Bullet, nested.kind)
            assertEquals(2, nested.indentLength)
            assertEquals(4, nested.markerLength)
            assertEquals(MarkdownBlock.Kind.Checkbox(done = false), MarkdownBlock.parse("- [ ] todo").kind)
            assertEquals(6, MarkdownBlock.parse("- [ ] todo").markerLength)
            assertEquals(MarkdownBlock.Kind.Checkbox(done = true), MarkdownBlock.parse("- [x] done").kind)
            assertEquals(MarkdownBlock.Kind.Checkbox(done = true), MarkdownBlock.parse("- [X] done").kind)
            assertEquals(MarkdownBlock.Kind.Checkbox(done = false), MarkdownBlock.parse("- [ ]").kind)
            assertEquals(MarkdownBlock.Kind.Bullet, MarkdownBlock.parse("- [y] no").kind)
        }

        @Test
        fun readsNumbersAndQuotes() {
            assertEquals(MarkdownBlock.Kind.Numbered(1), MarkdownBlock.parse("1. one").kind)
            assertEquals(3, MarkdownBlock.parse("1. one").markerLength)
            assertEquals(MarkdownBlock.Kind.Numbered(12), MarkdownBlock.parse("12) twelve").kind)
            assertEquals(')', MarkdownBlock.parse("12) twelve").markerCharacter)
            assertEquals(MarkdownBlock.Kind.Text, MarkdownBlock.parse("1.5 liters").kind)
            assertEquals(MarkdownBlock.Kind.Text, MarkdownBlock.parse("2024").kind)
            assertEquals(MarkdownBlock.Kind.Quote, MarkdownBlock.parse("> quote").kind)
            assertEquals(2, MarkdownBlock.parse("> quote").markerLength)
            assertEquals(1, MarkdownBlock.parse(">tight").markerLength)
        }

        @Test
        fun leavesOtherLinesAlone() {
            for (line in listOf("", "---", "***", "-no space", "plain words", "   ")) {
                assertEquals(MarkdownBlock.Kind.Text, MarkdownBlock.parse(line).kind, line)
            }
        }
    }

    @Nested
    inner class MarkdownPlainTests {
        @Test
        fun removesMarks() {
            assertEquals("Due Friday", Markdown.plain("## **Due** [Friday](https://x.test)"))
            assertEquals("old code alt", Markdown.plain("~~old~~ `code` ![alt](x.png)"))
            assertEquals("slanted and also", Markdown.plain("_slanted_ and *also*"))
        }

        @Test
        fun keepsWhatIsNotAMark() {
            assertEquals("snake_case_name stays", Markdown.plain("snake_case_name stays"))
            assertEquals("2 * 3 * 4", Markdown.plain("2 * 3 * 4"))
        }

        @Test
        fun decoratesListItemsOnRequest() {
            assertEquals("Buy notebook", Markdown.plain("- [ ] Buy *notebook*"))
            assertEquals("☐ Buy notebook", Markdown.plain("- [ ] Buy *notebook*", decorated = true))
            assertEquals("☑ Done", Markdown.plain("- [x] Done", decorated = true))
            assertEquals("• item", Markdown.plain("- item", decorated = true))
            assertEquals("1. first", Markdown.plain("1. first", decorated = true))
        }
    }

    @Nested
    inner class MarkdownInlineTests {
        @Test
        fun wrapsTheSelection() {
            val result = MarkdownEditing.toggleInline("**", "hello world", TextRange(6, 5))
            assertEquals("hello **world**", result.text)
            assertEquals(TextRange(8, 5), result.selection)
        }

        @Test
        fun unwrapsWhenTheMarksAreOutsideOrInside() {
            val outside = MarkdownEditing.toggleInline("**", "hello **world**", TextRange(8, 5))
            assertEquals("hello world", outside.text)
            assertEquals(TextRange(6, 5), outside.selection)
            val inside = MarkdownEditing.toggleInline("**", "hello **world**", TextRange(6, 9))
            assertEquals("hello world", inside.text)
            assertEquals(TextRange(6, 5), inside.selection)
        }

        @Test
        fun putsAPairDownWithNothingSelected() {
            val result = MarkdownEditing.toggleInline("**", "ab", TextRange(1, 0))
            assertEquals("a****b", result.text)
            assertEquals(TextRange(3, 0), result.selection)
            val again = MarkdownEditing.toggleInline("**", result.text, result.selection)
            assertEquals("ab", again.text)
        }

        @Test
        fun tellsItalicFromBold() {
            val both = MarkdownEditing.toggleInline("*", "**bold**", TextRange(2, 4))
            assertEquals("***bold***", both.text)
            assertEquals(TextRange(3, 4), both.selection)
            val off = MarkdownEditing.toggleInline("*", "*it*", TextRange(1, 2))
            assertEquals("it", off.text)
            assertEquals(TextRange(0, 2), off.selection)
        }

        @Test
        fun countsUTF16Units() {
            val kana = MarkdownEditing.toggleInline("**", "日本語 テスト", TextRange(4, 3))
            assertEquals("日本語 **テスト**", kana.text)
            assertEquals(TextRange(6, 3), kana.selection)
            val emoji = MarkdownEditing.toggleInline("**", "😀 hi", TextRange(3, 2))
            assertEquals("😀 **hi**", emoji.text)
            assertEquals(TextRange(5, 2), emoji.selection)
        }
    }

    @Nested
    inner class MarkdownLineTests {
        @Test
        fun addsAndRemovesABullet() {
            val added = MarkdownEditing.toggleLine(MarkdownEditing.LineStyle.Bullet, "buy milk", TextRange(3, 0))
            assertEquals("- buy milk", added.text)
            assertEquals(TextRange(5, 0), added.selection)
            val removed = MarkdownEditing.toggleLine(MarkdownEditing.LineStyle.Bullet, added.text, added.selection)
            assertEquals("buy milk", removed.text)
            assertEquals(TextRange(3, 0), removed.selection)
        }

        @Test
        fun putsTheCaretAfterTheMarkerWhenItWasInFront() {
            val result = MarkdownEditing.toggleLine(MarkdownEditing.LineStyle.Bullet, "buy milk", TextRange(0, 0))
            assertEquals(TextRange(2, 0), result.selection)
            val empty = MarkdownEditing.toggleLine(MarkdownEditing.LineStyle.Bullet, "", TextRange(0, 0))
            assertEquals("- ", empty.text)
            assertEquals(TextRange(2, 0), empty.selection)
        }

        @Test
        fun marksEveryLineOfASelection() {
            val bullets = MarkdownEditing.toggleLine(MarkdownEditing.LineStyle.Bullet, "a\nb\nc", TextRange(0, 5))
            assertEquals("- a\n- b\n- c", bullets.text)
            assertEquals(TextRange(0, 11), bullets.selection)
            val numbers = MarkdownEditing.toggleLine(MarkdownEditing.LineStyle.Numbered, "a\nb", TextRange(0, 3))
            assertEquals("1. a\n2. b", numbers.text)
        }

        @Test
        fun leavesTheNextLineAloneWhenTheSelectionEndsAfterABreak() {
            val result = MarkdownEditing.toggleLine(MarkdownEditing.LineStyle.Bullet, "a\nb", TextRange(0, 2))
            assertEquals("- a\nb", result.text)
            assertEquals(TextRange(0, 3), result.selection)
        }

        @Test
        fun replacesAnotherMarker() {
            val heading = MarkdownEditing.toggleLine(MarkdownEditing.LineStyle.Heading(2), "- item", TextRange(6, 0))
            assertEquals("## item", heading.text)
            assertEquals(TextRange(7, 0), heading.selection)
            val same = MarkdownEditing.toggleLine(MarkdownEditing.LineStyle.Heading(2), "## item", TextRange(7, 0))
            assertEquals("item", same.text)
            val other = MarkdownEditing.toggleLine(MarkdownEditing.LineStyle.Heading(1), "## item", TextRange(7, 0))
            assertEquals("# item", other.text)
        }

        @Test
        fun keepsTheIndentOfAList() {
            val result = MarkdownEditing.toggleLine(MarkdownEditing.LineStyle.Bullet, "  - x", TextRange(5, 0))
            assertEquals("  x", result.text)
            val checkbox = MarkdownEditing.toggleLine(MarkdownEditing.LineStyle.Checkbox, "  task", TextRange(6, 0))
            assertEquals("  - [ ] task", checkbox.text)
        }
    }

    @Nested
    inner class MarkdownReturnTests {
        @Test
        fun continuesABullet() {
            val result = MarkdownEditing.continueList("- one", at = 5)
            assertEquals("- one\n- ", result?.text)
            assertEquals(TextRange(8, 0), result?.selection)
        }

        @Test
        fun countsUpAndStartsCheckboxesUnchecked() {
            assertEquals("1. one\n2. ", MarkdownEditing.continueList("1. one", at = 6)?.text)
            assertEquals("9) nine\n10) ", MarkdownEditing.continueList("9) nine", at = 7)?.text)
            val box = MarkdownEditing.continueList("- [x] done", at = 10)
            assertEquals("- [x] done\n- [ ] ", box?.text)
            assertEquals(TextRange(17, 0), box?.selection)
            assertEquals("> hi\n> ", MarkdownEditing.continueList("> hi", at = 4)?.text)
        }

        @Test
        fun splitsAnItemAtTheCaret() {
            val result = MarkdownEditing.continueList("- ab", at = 3)
            assertEquals("- a\n- b", result?.text)
            assertEquals(TextRange(6, 0), result?.selection)
        }

        @Test
        fun endsTheListOnAnEmptyItem() {
            val result = MarkdownEditing.continueList("- one\n- ", at = 8)
            assertEquals("- one\n", result?.text)
            assertEquals(TextRange(6, 0), result?.selection)
            assertEquals("", MarkdownEditing.continueList("  - ", at = 4)?.text)
        }

        @Test
        fun leavesReturnAloneElsewhere() {
            assertNull(MarkdownEditing.continueList("- one", at = 1))
            assertNull(MarkdownEditing.continueList("- one", at = 0))
            assertNull(MarkdownEditing.continueList("hello", at = 5))
            assertNull(MarkdownEditing.continueList("# Title", at = 7))
            assertEquals("x\n- two\n- ", MarkdownEditing.continueList("x\n- two", at = 7)?.text)
        }

        @Test
        fun togglesACheckbox() {
            val text = "- [ ] a\n- [x] b"
            assertEquals("- [x] a\n- [x] b", MarkdownEditing.toggleCheckbox(text, at = 2)?.text)
            assertEquals("- [ ] a\n- [ ] b", MarkdownEditing.toggleCheckbox(text, at = 10)?.text)
            assertNull(MarkdownEditing.toggleCheckbox("- item", at = 2))
        }

        @Test
        fun findsTheBoxForATap() {
            assertEquals(TextRange(12, 3), MarkdownEditing.checkboxRange("- [ ] a", lineStart = 10))
            assertEquals(TextRange(4, 3), MarkdownEditing.checkboxRange("  - [x] a", lineStart = 0))
            assertNull(MarkdownEditing.checkboxRange("- a", lineStart = 0))
        }
    }
}
