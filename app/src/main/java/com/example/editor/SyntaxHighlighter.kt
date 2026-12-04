package com.example.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.data.model.CodeLanguage
import com.example.ui.theme.SyntaxPalette
import com.example.util.DevicePerformanceProfile
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class SyntaxHighlightTransformation(
    private val language: CodeLanguage,
    private val palette: SyntaxPalette,
    private val searchHighlightQuery: String = "",
    private val searchCaseSensitive: Boolean = false
) : VisualTransformation {

    private var cachedText: String? = null
    private var cachedResult: TransformedText? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val prev = cachedResult
        if (prev != null && (cachedText === raw || (cachedText?.length == raw.length && cachedText == raw))) {
            return prev
        }
        val highlighted = SyntaxHighlighter.highlight(
            code = raw,
            language = language,
            palette = palette,
            searchQuery = searchHighlightQuery,
            caseSensitive = searchCaseSensitive
        )
        val transformed = TransformedText(highlighted, OffsetMapping.Identity)
        cachedText = raw
        cachedResult = transformed
        return transformed
    }
}

/**
 * Ultra-fast single-pass O(n) syntax highlighter using color-only SpanStyles.
 *
 * Performance properties:
 * - Zero regex passes on the UI thread during typing (1 linear character scan).
 * - Color-only spans (no Bold/Italic typeface switching) keep the entire code buffer
 *   in a single Skia/HWUI monospace glyph atlas with minimal GPU texture work.
 * - Hard span cap prevents MultiParagraph layout stalls on large source files.
 */
object SyntaxHighlighter {

    private class PaletteStyles(palette: SyntaxPalette) {
        val keyword = SpanStyle(color = palette.keyword)
        val number = SpanStyle(color = palette.number)
        val string = SpanStyle(color = palette.string)
        val attribute = SpanStyle(color = palette.attribute)
        val comment = SpanStyle(color = palette.comment)
        val tag = SpanStyle(color = palette.tag)
        val accent = SpanStyle(color = palette.accent)
        val function = SpanStyle(color = palette.function)
        val type = SpanStyle(color = palette.type)
        val diffAdd = SpanStyle(color = palette.diffAddText, background = palette.diffAddBg)
        val diffDel = SpanStyle(color = palette.diffRemoveText, background = palette.diffRemoveBg)
        val searchMatch = SpanStyle(background = Color(0x66FBBF24), color = palette.textPrimary)
    }

    private class FastLanguageTables(
        val keywords: Set<String>,
        val types: Set<String>,
        val caseInsensitive: Boolean
    )

    @Volatile
    private var cachedPaletteRef: SyntaxPalette? = null

    @Volatile
    private var cachedStyles: PaletteStyles? = null

    private val langTableCache = ConcurrentHashMap<CodeLanguage, FastLanguageTables>()

    private val TEMPLATE_CODE_LANGS = setOf(
        CodeLanguage.JSX, CodeLanguage.TSX, CodeLanguage.VUE, CodeLanguage.SVELTE
    )
    private val SKIP_PASCAL_TYPE_LANGS = setOf(
        CodeLanguage.CSS, CodeLanguage.SCSS, CodeLanguage.SQL,
        CodeLanguage.DOCKERFILE, CodeLanguage.SHELL
    )
    private val JSON_KEYWORDS = setOf("true", "false", "null")
    private val YAML_KEYWORDS = setOf("true", "false", "yes", "no", "null", "TRUE", "FALSE", "NULL")

    private fun stylesFor(palette: SyntaxPalette): PaletteStyles {
        val existing = cachedStyles
        if (existing != null && cachedPaletteRef == palette) return existing
        val created = PaletteStyles(palette)
        cachedPaletteRef = palette
        cachedStyles = created
        return created
    }

    private fun tablesFor(language: CodeLanguage, spec: LanguageSyntaxSpec): FastLanguageTables {
        return langTableCache.getOrPut(language) {
            if (spec.caseInsensitiveKeywords) {
                FastLanguageTables(
                    keywords = spec.keywords.mapTo(HashSet(spec.keywords.size)) { it.lowercase(Locale.US) },
                    types = spec.builtInTypes.mapTo(HashSet(spec.builtInTypes.size)) { it.lowercase(Locale.US) },
                    caseInsensitive = true
                )
            } else {
                FastLanguageTables(
                    keywords = HashSet(spec.keywords),
                    types = HashSet(spec.builtInTypes),
                    caseInsensitive = false
                )
            }
        }
    }

    fun trimMemory() {
        langTableCache.clear()
        cachedPaletteRef = null
        cachedStyles = null
    }

    fun highlight(
        code: String,
        language: CodeLanguage,
        palette: SyntaxPalette,
        searchQuery: String = "",
        caseSensitive: Boolean = false
    ): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")
        val maxChars = DevicePerformanceProfile.maxSyntaxHighlightChars
        if (code.length > maxChars && searchQuery.isEmpty()) {
            return AnnotatedString(code)
        }

        val styles = stylesFor(palette)
        val builder = AnnotatedString.Builder(code)
        val maxSpans = if (DevicePerformanceProfile.isLowEndDevice) 1100 else 2200

        if (code.length <= maxChars) {
            when (language) {
                CodeLanguage.PLAIN_TEXT -> Unit
                CodeLanguage.DIFF -> highlightDiff(builder, code, styles, maxSpans)
                CodeLanguage.MARKDOWN -> highlightMarkdown(builder, code, styles, maxSpans)
                CodeLanguage.JSON -> highlightJson(builder, code, styles, maxSpans)
                CodeLanguage.YAML -> highlightYaml(builder, code, styles, maxSpans)
                CodeLanguage.TOML, CodeLanguage.INI -> highlightIniToml(builder, code, styles, maxSpans)
                else -> highlightCodeSinglePass(builder, code, language, styles, maxSpans)
            }
        }

        if (searchQuery.isNotEmpty()) {
            val ignoreCase = !caseSensitive
            var idx = code.indexOf(searchQuery, 0, ignoreCase = ignoreCase)
            var hits = 0
            while (idx >= 0 && hits < 300) {
                builder.addStyle(styles.searchMatch, idx, idx + searchQuery.length)
                idx = code.indexOf(searchQuery, idx + searchQuery.length, ignoreCase = ignoreCase)
                hits++
            }
        }

        return builder.toAnnotatedString()
    }

    private fun highlightDiff(
        builder: AnnotatedString.Builder,
        code: String,
        styles: PaletteStyles,
        maxSpans: Int
    ) {
        val len = code.length
        var i = 0
        var spans = 0
        while (i < len && spans < maxSpans) {
            val lineEnd = code.indexOf('\n', i).let { if (it < 0) len else it }
            if (lineEnd > i) {
                when (code[i]) {
                    '+' -> { builder.addStyle(styles.diffAdd, i, lineEnd); spans++ }
                    '-' -> { builder.addStyle(styles.diffDel, i, lineEnd); spans++ }
                    '@' -> if (i + 1 < lineEnd && code[i + 1] == '@') {
                        builder.addStyle(styles.accent, i, lineEnd); spans++
                    }
                }
            }
            i = lineEnd + 1
        }
    }

    private fun highlightMarkdown(
        builder: AnnotatedString.Builder,
        code: String,
        styles: PaletteStyles,
        maxSpans: Int
    ) {
        val len = code.length
        var i = 0
        var spans = 0
        var inFence = false
        while (i < len && spans < maxSpans) {
            val lineEnd = code.indexOf('\n', i).let { if (it < 0) len else it }
            val lineStart = i
            if (lineEnd - lineStart >= 3 && code[lineStart] == '`' && code[lineStart + 1] == '`' && code[lineStart + 2] == '`') {
                inFence = !inFence
                builder.addStyle(styles.string, lineStart, lineEnd)
                spans++
            } else if (inFence) {
                builder.addStyle(styles.string, lineStart, lineEnd)
                spans++
            } else if (lineStart < lineEnd) {
                when (code[lineStart]) {
                    '#' -> { builder.addStyle(styles.accent, lineStart, lineEnd); spans++ }
                    '>' -> { builder.addStyle(styles.comment, lineStart, lineEnd); spans++ }
                    else -> {
                        var j = lineStart
                        while (j < lineEnd && spans < maxSpans) {
                            val ch = code[j]
                            if (ch == '`') {
                                val close = code.indexOf('`', j + 1)
                                if (close in (j + 1) until lineEnd) {
                                    builder.addStyle(styles.string, j, close + 1)
                                    spans++
                                    j = close + 1
                                    continue
                                }
                            } else if (ch == '*' && j + 1 < lineEnd && code[j + 1] == '*') {
                                val close = code.indexOf("**", j + 2)
                                if (close in (j + 2) until lineEnd) {
                                    builder.addStyle(styles.tag, j, close + 2)
                                    spans++
                                    j = close + 2
                                    continue
                                }
                            } else if (ch == '[') {
                                val rb = code.indexOf("](", j + 1)
                                if (rb in (j + 1) until lineEnd) {
                                    val rp = code.indexOf(')', rb + 2)
                                    if (rp in (rb + 2) until lineEnd) {
                                        builder.addStyle(styles.function, j, rp + 1)
                                        spans++
                                        j = rp + 1
                                        continue
                                    }
                                }
                            }
                            j++
                        }
                    }
                }
            }
            i = lineEnd + 1
        }
    }

    private fun highlightJson(
        builder: AnnotatedString.Builder,
        code: String,
        styles: PaletteStyles,
        maxSpans: Int
    ) {
        val len = code.length
        var i = 0
        var spans = 0
        while (i < len && spans < maxSpans) {
            val ch = code[i]
            when {
                ch == '"' -> {
                    val end = scanQuotedString(code, i, '"', multiline = false)
                    var k = end
                    while (k < len && (code[k] == ' ' || code[k] == '\t')) k++
                    val style = if (k < len && code[k] == ':') styles.attribute else styles.string
                    builder.addStyle(style, i, end)
                    spans++
                    i = end
                }
                ch == '/' && i + 1 < len && code[i + 1] == '/' -> {
                    val end = code.indexOf('\n', i + 2).let { if (it < 0) len else it }
                    builder.addStyle(styles.comment, i, end)
                    spans++
                    i = end
                }
                ch in '0'..'9' || (ch == '-' && i + 1 < len && code[i + 1] in '0'..'9') -> {
                    val end = scanNumber(code, i)
                    builder.addStyle(styles.number, i, end)
                    spans++
                    i = end
                }
                ch in 'a'..'z' -> {
                    val end = scanWord(code, i)
                    if (code.substring(i, end) in JSON_KEYWORDS) {
                        builder.addStyle(styles.keyword, i, end)
                        spans++
                    }
                    i = end
                }
                else -> i++
            }
        }
    }

    private fun highlightYaml(
        builder: AnnotatedString.Builder,
        code: String,
        styles: PaletteStyles,
        maxSpans: Int
    ) {
        val len = code.length
        var i = 0
        var spans = 0
        while (i < len && spans < maxSpans) {
            val lineEnd = code.indexOf('\n', i).let { if (it < 0) len else it }
            var j = i
            while (j < lineEnd && (code[j] == ' ' || code[j] == '\t' || code[j] == '-')) j++
            if (j < lineEnd && code[j] == '#') {
                builder.addStyle(styles.comment, j, lineEnd)
                spans++
            } else {
                val colon = code.indexOf(':', j)
                if (colon in (j + 1) until lineEnd && (colon + 1 == lineEnd || code[colon + 1] == ' ' || code[colon + 1] == '\t')) {
                    builder.addStyle(styles.attribute, j, colon)
                    spans++
                    j = colon + 1
                }
                while (j < lineEnd && spans < maxSpans) {
                    val ch = code[j]
                    when {
                        ch == '#' -> {
                            builder.addStyle(styles.comment, j, lineEnd)
                            spans++
                            j = lineEnd
                        }
                        ch == '"' || ch == '\'' -> {
                            val end = scanQuotedString(code, j, ch, multiline = false).coerceAtMost(lineEnd)
                            builder.addStyle(styles.string, j, end)
                            spans++
                            j = end
                        }
                        ch in '0'..'9' -> {
                            val end = scanNumber(code, j).coerceAtMost(lineEnd)
                            builder.addStyle(styles.number, j, end)
                            spans++
                            j = end
                        }
                        isIdentStart(ch) -> {
                            val end = scanWord(code, j).coerceAtMost(lineEnd)
                            if (code.substring(j, end) in YAML_KEYWORDS) {
                                builder.addStyle(styles.keyword, j, end)
                                spans++
                            }
                            j = end
                        }
                        else -> j++
                    }
                }
            }
            i = lineEnd + 1
        }
    }

    private fun highlightIniToml(
        builder: AnnotatedString.Builder,
        code: String,
        styles: PaletteStyles,
        maxSpans: Int
    ) {
        val len = code.length
        var i = 0
        var spans = 0
        while (i < len && spans < maxSpans) {
            val lineEnd = code.indexOf('\n', i).let { if (it < 0) len else it }
            var j = i
            while (j < lineEnd && (code[j] == ' ' || code[j] == '\t')) j++
            if (j < lineEnd) {
                when (code[j]) {
                    '#', ';' -> { builder.addStyle(styles.comment, j, lineEnd); spans++ }
                    '[' -> { builder.addStyle(styles.tag, j, lineEnd); spans++ }
                    else -> {
                        val eq = code.indexOf('=', j)
                        if (eq in (j + 1) until lineEnd) {
                            builder.addStyle(styles.attribute, j, eq)
                            spans++
                            j = eq + 1
                        }
                        while (j < lineEnd && spans < maxSpans) {
                            val ch = code[j]
                            when {
                                ch == '#' -> { builder.addStyle(styles.comment, j, lineEnd); spans++; j = lineEnd }
                                ch == '"' || ch == '\'' -> {
                                    val end = scanQuotedString(code, j, ch, multiline = false).coerceAtMost(lineEnd)
                                    builder.addStyle(styles.string, j, end); spans++; j = end
                                }
                                ch in '0'..'9' -> {
                                    val end = scanNumber(code, j).coerceAtMost(lineEnd)
                                    builder.addStyle(styles.number, j, end); spans++; j = end
                                }
                                else -> j++
                            }
                        }
                    }
                }
            }
            i = lineEnd + 1
        }
    }

    private fun highlightCodeSinglePass(
        builder: AnnotatedString.Builder,
        code: String,
        language: CodeLanguage,
        styles: PaletteStyles,
        maxSpans: Int
    ) {
        val spec = LanguageCatalog.specFor(language)
        val tables = tablesFor(language, spec)
        val allowPascalTypes = (!spec.supportsHtmlTags || language in TEMPLATE_CODE_LANGS) &&
            language !in SKIP_PASCAL_TYPE_LANGS
        val allowFunctionCalls = !spec.supportsHtmlTags || language in TEMPLATE_CODE_LANGS
        val len = code.length
        var i = 0
        var spans = 0
        var atLineStart = true
        var insideHtmlTag = false

        while (i < len && spans < maxSpans) {
            val ch = code[i]
            if (ch == '\n') {
                atLineStart = true
                i++
                continue
            }
            if (ch == ' ' || ch == '\t' || ch == '\r') {
                i++
                continue
            }

            // Comments first (highest priority, skips everything inside)
            if (spec.supportsHtmlTags && ch == '<' && i + 3 < len &&
                code[i + 1] == '!' && code[i + 2] == '-' && code[i + 3] == '-'
            ) {
                val end = code.indexOf("-->", i + 4).let { if (it < 0) len else it + 3 }
                builder.addStyle(styles.comment, i, end)
                spans++
                i = end
                atLineStart = false
                continue
            }
            if (spec.supportsSlashComments && ch == '/' && i + 1 < len && code[i + 1] == '/') {
                val end = code.indexOf('\n', i + 2).let { if (it < 0) len else it }
                builder.addStyle(styles.comment, i, end)
                spans++
                i = end
                atLineStart = false
                continue
            }
            if (spec.supportsBlockComments && ch == '/' && i + 1 < len && code[i + 1] == '*') {
                val end = code.indexOf("*/", i + 2).let { if (it < 0) len else it + 2 }
                builder.addStyle(styles.comment, i, end)
                spans++
                i = end
                atLineStart = false
                continue
            }
            if (spec.supportsDashComments && ch == '-' && i + 1 < len && code[i + 1] == '-') {
                val end = code.indexOf('\n', i + 2).let { if (it < 0) len else it }
                builder.addStyle(styles.comment, i, end)
                spans++
                i = end
                atLineStart = false
                continue
            }
            if (ch == '#') {
                if (spec.supportsPreprocessor && atLineStart) {
                    val end = code.indexOf('\n', i + 1).let { if (it < 0) len else it }
                    builder.addStyle(styles.keyword, i, end)
                    spans++
                    i = end
                    atLineStart = false
                    continue
                }
                if (spec.supportsHashComments) {
                    val end = code.indexOf('\n', i + 1).let { if (it < 0) len else it }
                    builder.addStyle(styles.comment, i, end)
                    spans++
                    i = end
                    atLineStart = false
                    continue
                }
                if (spec.supportsCssRules) {
                    val end = scanHexOrIdent(code, i + 1)
                    if (end > i + 1) {
                        builder.addStyle(styles.type, i, end)
                        spans++
                        i = end
                        atLineStart = false
                        continue
                    }
                }
            }

            atLineStart = false

            // Strings
            if (ch == '"' || ch == '\'' || ch == '`') {
                val end = scanQuotedString(code, i, ch, multiline = (ch == '`'))
                builder.addStyle(styles.string, i, end)
                spans++
                i = end
                continue
            }

            // HTML / XML / JSX tags
            if (spec.supportsHtmlTags && ch == '<') {
                val nextIdx = if (i + 1 < len && code[i + 1] == '/') i + 2 else i + 1
                if (nextIdx < len && isAsciiLetter(code[nextIdx])) {
                    var end = nextIdx + 1
                    while (end < len && isTagNameChar(code[end])) end++
                    builder.addStyle(styles.tag, i, end)
                    spans++
                    insideHtmlTag = true
                    i = end
                    continue
                }
            }
            if (insideHtmlTag && ch == '>') {
                insideHtmlTag = false
                i++
                continue
            }

            // Annotations / CSS at-rules
            if (ch == '@' && (spec.supportsAnnotations || spec.supportsCssRules)) {
                var end = i + 1
                while (end < len && (isIdentPart(code[end]) || code[end] == '-' || code[end] == '.')) end++
                if (end > i + 1) {
                    builder.addStyle(if (spec.supportsCssRules) styles.tag else styles.attribute, i, end)
                    spans++
                    i = end
                    continue
                }
            }

            // Dollar variables ($HOME, ${var}, $price)
            if (ch == '$' && spec.supportsDollarVars) {
                var end = i + 1
                if (end < len && code[end] == '{') {
                    val close = code.indexOf('}', end + 1)
                    end = if (close > end) close + 1 else end + 1
                } else {
                    while (end < len && isIdentPart(code[end])) end++
                }
                if (end > i + 1) {
                    builder.addStyle(styles.attribute, i, end)
                    spans++
                    i = end
                    continue
                }
            }

            // Numbers
            if (ch in '0'..'9') {
                val end = scanNumber(code, i)
                builder.addStyle(styles.number, i, end)
                spans++
                i = end
                continue
            }

            // Identifiers, keywords, types, function calls, HTML attributes, CSS properties
            if (isIdentStart(ch)) {
                val end = scanWord(code, i)
                val word = code.substring(i, end)
                val lookup = if (tables.caseInsensitive) word.lowercase(Locale.US) else word

                if (insideHtmlTag) {
                    var k = end
                    while (k < len && (code[k] == ' ' || code[k] == '\t')) k++
                    if (k < len && code[k] == '=') {
                        builder.addStyle(styles.attribute, i, end)
                        spans++
                        i = end
                        continue
                    }
                }

                if (spec.supportsCssRules) {
                    var k = end
                    while (k < len && code[k] == '-') {
                        k = scanWord(code, k + 1)
                    }
                    val fullEnd = k
                    var after = fullEnd
                    while (after < len && (code[after] == ' ' || code[after] == '\t')) after++
                    if (after < len && code[after] == ':') {
                        builder.addStyle(styles.attribute, i, fullEnd)
                        spans++
                        i = fullEnd
                        continue
                    }
                }

                val style = when {
                    spec.supportsRustMacros && end < len && code[end] == '!' -> styles.function
                    lookup in tables.keywords -> styles.keyword
                    lookup in tables.types -> styles.type
                    allowFunctionCalls && isFollowedByParen(code, end) -> styles.function
                    allowPascalTypes && ch in 'A'..'Z' -> styles.type
                    else -> null
                }
                if (style != null) {
                    val spanEnd = if (spec.supportsRustMacros && end < len && code[end] == '!') end + 1 else end
                    builder.addStyle(style, i, spanEnd)
                    spans++
                    i = spanEnd
                } else {
                    i = end
                }
                continue
            }

            i++
        }
    }

    private fun scanQuotedString(code: String, start: Int, quote: Char, multiline: Boolean): Int {
        val len = code.length
        var i = start + 1
        while (i < len) {
            val c = code[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (c == quote) return i + 1
            if (!multiline && c == '\n') return i
            i++
        }
        return len
    }

    private fun scanNumber(code: String, start: Int): Int {
        val len = code.length
        var i = start
        if (code[i] == '-') i++
        if (i + 1 < len && code[i] == '0' && (code[i + 1] == 'x' || code[i + 1] == 'X' || code[i + 1] == 'b' || code[i + 1] == 'B')) {
            i += 2
            while (i < len && (code[i] in '0'..'9' || code[i] in 'a'..'f' || code[i] in 'A'..'F' || code[i] == '_')) i++
            return i
        }
        while (i < len && (code[i] in '0'..'9' || code[i] == '_' || code[i] == '.')) i++
        if (i < len && (code[i] == 'e' || code[i] == 'E')) {
            i++
            if (i < len && (code[i] == '+' || code[i] == '-')) i++
            while (i < len && code[i] in '0'..'9') i++
        }
        while (i < len && (code[i] in 'a'..'z' || code[i] in 'A'..'Z' || code[i] == '%')) i++
        return i
    }

    private fun scanWord(code: String, start: Int): Int {
        val len = code.length
        var i = start
        while (i < len && isIdentPart(code[i])) i++
        return i
    }

    private fun scanHexOrIdent(code: String, start: Int): Int {
        val len = code.length
        var i = start
        while (i < len && (isIdentPart(code[i]) || code[i] == '-')) i++
        return i
    }

    private fun isFollowedByParen(code: String, start: Int): Boolean {
        val len = code.length
        var i = start
        while (i < len && (code[i] == ' ' || code[i] == '\t')) i++
        return i < len && code[i] == '('
    }

    private fun isAsciiLetter(c: Char): Boolean = (c in 'a'..'z') || (c in 'A'..'Z')
    private fun isIdentStart(c: Char): Boolean = isAsciiLetter(c) || c == '_'
    private fun isIdentPart(c: Char): Boolean = isAsciiLetter(c) || (c in '0'..'9') || c == '_'
    private fun isTagNameChar(c: Char): Boolean = isIdentPart(c) || c == '-' || c == ':' || c == '.'
}
