package com.example.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.data.model.CodeLanguage
import com.example.data.model.EditorSettings

object AutoBlockCompleter {

    private val VOID_HTML_TAGS = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr"
    )

    private val MARKUP_LANGUAGES = setOf(
        CodeLanguage.HTML,
        CodeLanguage.JSX,
        CodeLanguage.TSX,
        CodeLanguage.XML,
        CodeLanguage.SVG,
        CodeLanguage.VUE,
        CodeLanguage.SVELTE
    )

    private val BRACE_BLOCK_LANGUAGES = setOf(
        CodeLanguage.CSS,
        CodeLanguage.SCSS,
        CodeLanguage.JAVASCRIPT,
        CodeLanguage.TYPESCRIPT,
        CodeLanguage.JSX,
        CodeLanguage.TSX,
        CodeLanguage.JAVA,
        CodeLanguage.KOTLIN,
        CodeLanguage.C,
        CodeLanguage.CPP,
        CodeLanguage.CSHARP,
        CodeLanguage.GO,
        CodeLanguage.RUST,
        CodeLanguage.SWIFT,
        CodeLanguage.DART,
        CodeLanguage.PHP,
        CodeLanguage.SCALA,
        CodeLanguage.GRAPHQL,
        CodeLanguage.POWERSHELL,
        CodeLanguage.JSON
    )

    private val COLON_INDENT_LANGUAGES = setOf(
        CodeLanguage.PYTHON,
        CodeLanguage.YAML
    )

    private val OPEN_TO_CLOSE = mapOf(
        '{' to '}',
        '(' to ')',
        '[' to ']',
        '"' to '"',
        '\'' to '\'',
        '`' to '`'
    )

    private val OPEN_TAG_REGEX = Regex("""<([a-zA-Z][a-zA-Z0-9:-]*)(?:\s+[^<>]*)?>$""")
    private val CLOSING_TAG_PREFIX_REGEX = Regex("""^</([a-zA-Z][a-zA-Z0-9:-]*)\s*>""")
    private val ALLOWED_AFTER_AUTO_CLOSE = setOf(')', '}', ']', ';', ',', '>', ' ', '\t', '\n', '\r')

    fun processEdit(
        oldValue: TextFieldValue,
        newValue: TextFieldValue,
        language: CodeLanguage,
        settings: EditorSettings
    ): TextFieldValue {
        if (!newValue.selection.collapsed) return newValue
        val oldText = oldValue.text
        val newText = newValue.text
        if (oldText == newText) return newValue

        val pos = newValue.selection.start.coerceIn(0, newText.length)
        val delta = newText.length - oldText.length

        // Smart backspace: deleting opening char of an empty pair `{|}`, `(|)`, `[|]`, `"|"`, `'|'`, `` `|` ``
        if (delta == -1 && settings.autoCloseBrackets && oldValue.selection.collapsed) {
            val oldPos = oldValue.selection.start
            if (oldPos in 1 until oldText.length && pos == oldPos - 1) {
                val deletedChar = oldText[oldPos - 1]
                val nextChar = oldText[oldPos]
                if (OPEN_TO_CLOSE[deletedChar] == nextChar) {
                    val merged = newText.substring(0, pos) + newText.substring(pos + 1)
                    return TextFieldValue(merged, TextRange(pos), composition = null)
                }
            }
            return newValue
        }

        if (delta <= 0 || pos <= 0) return newValue

        val insertedChar = newText[pos - 1]

        // Skip-over when typing a closing bracket/quote that is already immediately ahead of cursor
        if (delta == 1 && settings.autoCloseBrackets && pos < newText.length) {
            val isCloser = insertedChar == '}' || insertedChar == ')' || insertedChar == ']' ||
                insertedChar == '"' || insertedChar == '\'' || insertedChar == '`'
            if (isCloser && newText[pos] == insertedChar) {
                val oldCursor = oldValue.selection.start
                if (oldValue.selection.collapsed && oldCursor < oldText.length && oldText[oldCursor] == insertedChar) {
                    // Undo the duplicate insertion and just advance cursor past the existing closer
                    return TextFieldValue(oldText, TextRange(oldCursor + 1), composition = null)
                }
            }
        }

        // 1. Enter / Newline: Auto Block Expansion & Auto Block Complete & Smart Indent
        if (insertedChar == '\n' && (settings.autoIndent || settings.autoCloseBrackets)) {
            return handleNewline(newText, pos, language, settings)
        }

        // 2. HTML / XML / JSX / Vue / Svelte: Auto-close opening tag when typing '>'
        if (insertedChar == '>' && settings.autoCloseBrackets && language in MARKUP_LANGUAGES) {
            val closed = tryAutoCloseMarkupTag(newText, pos)
            if (closed != null) return closed
        }

        // 3. Auto-close brackets & quotes (works even if IME committed composing text alongside the char)
        if (settings.autoCloseBrackets) {
            val closer = OPEN_TO_CLOSE[insertedChar]
            if (closer != null) {
                val nextChar = newText.getOrNull(pos)
                val prevChar = if (pos >= 2) newText[pos - 2] else null
                val isQuote = insertedChar == '"' || insertedChar == '\'' || insertedChar == '`'
                val quoteAllowed = !isQuote || (
                    prevChar != '\\' &&
                        (prevChar == null || (!prevChar.isLetterOrDigit() && prevChar != insertedChar))
                    )
                val nextAllowed = nextChar == null || nextChar in ALLOWED_AFTER_AUTO_CLOSE
                if (quoteAllowed && nextAllowed) {
                    val merged = newText.substring(0, pos) + closer + newText.substring(pos)
                    return TextFieldValue(merged, TextRange(pos), composition = null)
                }
            }
        }

        return newValue
    }

    private fun handleNewline(
        newText: String,
        pos: Int,
        language: CodeLanguage,
        settings: EditorSettings
    ): TextFieldValue {
        val lineEndIdx = pos - 1 // index of '\n'
        val prevLineStart = if (lineEndIdx <= 0) {
            0
        } else {
            newText.lastIndexOf('\n', lineEndIdx - 1) + 1
        }
        val prevLine = if (prevLineStart <= lineEndIdx) {
            newText.substring(prevLineStart, lineEndIdx)
        } else {
            ""
        }
        val baseIndent = prevLine.takeWhile { it == ' ' || it == '\t' }
        val indentUnit = " ".repeat(settings.tabSize.coerceIn(2, 8))
        val trimmedPrev = prevLine.trimEnd()
        val afterCursor = newText.substring(pos)
        val nextNonSpaceChar = afterCursor.firstOrNull { it != ' ' && it != '\t' }

        // Case A: Cursor is between matching pair `{|}`, `(|)`, `[|]` -> expand into 3-line indented block
        val lastPrevChar = trimmedPrev.lastOrNull()
        val matchingCloser = when (lastPrevChar) {
            '{' -> '}'
            '(' -> ')'
            '[' -> ']'
            else -> null
        }
        if (matchingCloser != null && nextNonSpaceChar == matchingCloser) {
            val closerOffset = afterCursor.indexOf(matchingCloser)
            val restFromCloser = afterCursor.substring(closerOffset)
            val innerIndent = baseIndent + indentUnit
            val insertion = "$innerIndent\n$baseIndent"
            val merged = newText.substring(0, pos) + insertion + restFromCloser
            val cursorPos = pos + innerIndent.length
            return TextFieldValue(merged, TextRange(cursorPos), composition = null)
        }

        // Case B: Cursor is between matching HTML/JSX tags `<div>|</div>` -> expand into 3-line block
        if (language in MARKUP_LANGUAGES && trimmedPrev.endsWith(">") && !trimmedPrev.endsWith("/>")) {
            val openTag = OPEN_TAG_REGEX.find(trimmedPrev)?.groupValues?.get(1)
            val closeTag = CLOSING_TAG_PREFIX_REGEX.find(afterCursor.trimStart())?.groupValues?.get(1)
            if (openTag != null && closeTag != null && openTag.equals(closeTag, ignoreCase = true)) {
                val closeStart = afterCursor.indexOf("</")
                val restFromClose = if (closeStart >= 0) afterCursor.substring(closeStart) else afterCursor
                val innerIndent = baseIndent + indentUnit
                val insertion = "$innerIndent\n$baseIndent"
                val merged = newText.substring(0, pos) + insertion + restFromClose
                val cursorPos = pos + innerIndent.length
                return TextFieldValue(merged, TextRange(cursorPos), composition = null)
            }
        }

        // Case C: Auto-complete missing closing `}` when pressing Enter after an unclosed `{`
        if (settings.autoCloseBrackets && lastPrevChar == '{' && language in BRACE_BLOCK_LANGUAGES) {
            if (hasUnclosedBrace(newText)) {
                val innerIndent = baseIndent + indentUnit
                val insertion = "$innerIndent\n$baseIndent}"
                val merged = newText.substring(0, pos) + insertion + afterCursor
                val cursorPos = pos + innerIndent.length
                return TextFieldValue(merged, TextRange(cursorPos), composition = null)
            }
        }

        // Case D: Auto-indent after block openers (`{`, `(`, `[`, Python/YAML `:`, or open HTML tag)
        val shouldExtraIndent = when {
            lastPrevChar == '{' || lastPrevChar == '(' || lastPrevChar == '[' -> true
            lastPrevChar == ':' && language in COLON_INDENT_LANGUAGES -> true
            language in MARKUP_LANGUAGES && isUnclosedOpeningTagLine(trimmedPrev) -> true
            else -> false
        }

        val fullIndent = if (shouldExtraIndent) baseIndent + indentUnit else baseIndent
        if (fullIndent.isEmpty()) return TextFieldValue(newText, TextRange(pos), composition = null)

        val merged = newText.substring(0, pos) + fullIndent + afterCursor
        return TextFieldValue(merged, TextRange(pos + fullIndent.length), composition = null)
    }

    private fun tryAutoCloseMarkupTag(newText: String, pos: Int): TextFieldValue? {
        val before = newText.substring(0, pos)
        if (before.endsWith("/>") || before.endsWith("-->")) return null
        val match = OPEN_TAG_REGEX.find(before) ?: return null
        val tagName = match.groupValues[1]
        if (tagName.lowercase() in VOID_HTML_TAGS) return null
        val closingTag = "</$tagName>"
        // Don't double-insert if the closing tag is already right after cursor
        if (newText.substring(pos).startsWith(closingTag, ignoreCase = true)) return null
        val merged = before + closingTag + newText.substring(pos)
        return TextFieldValue(merged, TextRange(pos), composition = null)
    }

    private fun isUnclosedOpeningTagLine(trimmedLine: String): Boolean {
        if (!trimmedLine.endsWith(">") || trimmedLine.endsWith("/>") || trimmedLine.startsWith("</")) return false
        val openMatch = OPEN_TAG_REGEX.find(trimmedLine) ?: return false
        val tag = openMatch.groupValues[1].lowercase()
        if (tag in VOID_HTML_TAGS) return false
        return !trimmedLine.contains("</$tag>", ignoreCase = true)
    }

    private fun hasUnclosedBrace(text: String): Boolean {
        var balance = 0
        var inSingle = false
        var inDouble = false
        var inBacktick = false
        var prev = ' '
        for (ch in text) {
            if (!inDouble && !inBacktick && ch == '\'' && prev != '\\') inSingle = !inSingle
            else if (!inSingle && !inBacktick && ch == '"' && prev != '\\') inDouble = !inDouble
            else if (!inSingle && !inDouble && ch == '`' && prev != '\\') inBacktick = !inBacktick
            else if (!inSingle && !inDouble && !inBacktick) {
                if (ch == '{') balance++
                else if (ch == '}') balance--
            }
            prev = ch
        }
        return balance > 0
    }
}
