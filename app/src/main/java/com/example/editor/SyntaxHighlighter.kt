package com.example.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.data.model.CodeLanguage
import com.example.ui.theme.SyntaxPalette
import com.example.util.DevicePerformanceProfile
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

object SyntaxHighlighter {

    private class PaletteStyles(palette: SyntaxPalette) {
        val keyword = SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold)
        val keywordMedium = SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium)
        val number = SpanStyle(color = palette.number)
        val string = SpanStyle(color = palette.string)
        val stringBg = SpanStyle(color = palette.string, background = palette.surfaceElevated)
        val attribute = SpanStyle(color = palette.attribute)
        val attributeMedium = SpanStyle(color = palette.attribute, fontWeight = FontWeight.Medium)
        val comment = SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)
        val tagBold = SpanStyle(color = palette.tag, fontWeight = FontWeight.Bold)
        val tagSemiBold = SpanStyle(color = palette.tag, fontWeight = FontWeight.SemiBold)
        val tagMedium = SpanStyle(color = palette.tag, fontWeight = FontWeight.Medium)
        val accentBold = SpanStyle(color = palette.accent, fontWeight = FontWeight.Bold)
        val function = SpanStyle(color = palette.function)
        val functionBold = SpanStyle(color = palette.function, fontWeight = FontWeight.Bold)
        val functionSemiBold = SpanStyle(color = palette.function, fontWeight = FontWeight.SemiBold)
        val type = SpanStyle(color = palette.type)
        val typeSemiBold = SpanStyle(color = palette.type, fontWeight = FontWeight.SemiBold)
        val diffAdd = SpanStyle(color = palette.diffAddText, background = palette.diffAddBg)
        val diffDel = SpanStyle(color = palette.diffRemoveText, background = palette.diffRemoveBg)
        val searchMatch = SpanStyle(
            background = Color(0x66FBBF24),
            color = palette.textPrimary,
            fontWeight = FontWeight.Bold
        )
    }

    @Volatile
    private var cachedPaletteRef: SyntaxPalette? = null

    @Volatile
    private var cachedStyles: PaletteStyles? = null

    private fun stylesFor(palette: SyntaxPalette): PaletteStyles {
        val existing = cachedStyles
        if (existing != null && cachedPaletteRef == palette) return existing
        val created = PaletteStyles(palette)
        cachedPaletteRef = palette
        cachedStyles = created
        return created
    }

    private val keywordRegexCache = ConcurrentHashMap<CodeLanguage, Regex>()
    private val typeRegexCache = ConcurrentHashMap<CodeLanguage, Regex>()

    private val TEMPLATE_CODE_LANGS = setOf(
        CodeLanguage.JSX, CodeLanguage.TSX, CodeLanguage.VUE, CodeLanguage.SVELTE
    )
    private val SKIP_PASCAL_TYPE_LANGS = setOf(
        CodeLanguage.CSS, CodeLanguage.SCSS, CodeLanguage.SQL,
        CodeLanguage.DOCKERFILE, CodeLanguage.SHELL
    )

    private val JSON_BOOL_NULL_REGEX = Regex("""\b(true|false|null)\b""")
    private val TOML_BOOL_REGEX = Regex("""\b(true|false)\b""")
    private val STRING_REGEX = Regex(""""(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])*'|`(?:\\.|[^`\\])*`""")
    private val NUMBER_REGEX = Regex("""\b0x[0-9a-fA-F_]+\b|\b0b[01_]+\b|\b\d[\d_]*(?:\.[\d_]+)?(?:[eE][+-]?\d+)?(?:px|rem|em|vh|vw|%|ms|s|deg|f|L|u|ul|ull)?\b""")
    private val LINE_COMMENT_REGEX = Regex("""//[^\n]*""")
    private val HASH_COMMENT_REGEX = Regex("""#[^\n]*""")
    private val DASH_COMMENT_REGEX = Regex("""--[^\n]*""")
    private val BLOCK_COMMENT_REGEX = Regex("""/\*[^*]*\*+(?:[^/*][^*]*\*+)*/""")
    private val HTML_COMMENT_REGEX = Regex("""<!--[\s\S]*?-->""")
    private val HTML_TAG_REGEX = Regex("""</?[a-zA-Z][a-zA-Z0-9:._-]*""")
    private val HTML_ATTR_REGEX = Regex("""\s([@:#]?[a-zA-Z_][a-zA-Z0-9:._-]*)(?=\s*=)""")
    private val CSS_PROPERTY_REGEX = Regex("""(?m)^\s*([a-zA-Z-]+)(?=\s*:)""")
    private val CSS_SELECTOR_REGEX = Regex("""([.#][a-zA-Z_-][a-zA-Z0-9_-]*|:[a-zA-Z-]+|@[a-zA-Z-]+)""")
    private val CSS_HEX_COLOR_REGEX = Regex("""#[0-9a-fA-F]{3,8}\b""")
    private val FUNCTION_CALL_REGEX = Regex("""\b([a-zA-Z_][a-zA-Z0-9_]*)(?=\s*\()""")
    private val PASCAL_TYPE_REGEX = Regex("""\b([A-Z][a-zA-Z0-9_]*)\b""")
    private val ANNOTATION_REGEX = Regex("""@[a-zA-Z_][a-zA-Z0-9_.]*""")
    private val PREPROCESSOR_REGEX = Regex("""(?m)^\s*#\s*[a-zA-Z_]+\b[^\n]*""")
    private val DOLLAR_VAR_REGEX = Regex("""\$\{?[a-zA-Z_][a-zA-Z0-9_]*\}?""")
    private val RUST_MACRO_REGEX = Regex("""\b[a-zA-Z_][a-zA-Z0-9_]*!""")
    private val RUBY_SYMBOL_REGEX = Regex("""(?<!:):[a-zA-Z_][a-zA-Z0-9_]*""")
    private val JSON_KEY_REGEX = Regex(""""(?:\\.|[^"\\\n])*"(?=\s*:)""")
    private val YAML_KEY_REGEX = Regex("""(?m)^(\s*-?\s*)([a-zA-Z0-9_.-]+)(?=\s*:)""")
    private val YAML_BOOL_NULL_REGEX = Regex("""\b(true|false|yes|no|null|~)\b""", RegexOption.IGNORE_CASE)
    private val TOML_SECTION_REGEX = Regex("""(?m)^\s*\[{1,2}[^\]]+\]{1,2}""")
    private val KEY_EQUALS_REGEX = Regex("""(?m)^\s*([a-zA-Z0-9_.-]+)(?=\s*=)""")
    private val MAKE_TARGET_REGEX = Regex("""(?m)^([a-zA-Z0-9_.-]+)(?=\s*:)""")
    private val MD_HEADING_REGEX = Regex("""(?m)^#{1,6}\s+.*$""")
    private val MD_CODE_REGEX = Regex("""`[^`\n]+`""")
    private val MD_FENCE_REGEX = Regex("""(?s)```[^\n]*\n[\s\S]*?```""")
    private val MD_BOLD_REGEX = Regex("""\*\*[^*\n]+\*\*""")
    private val MD_LINK_REGEX = Regex("""\[[^\]]+\]\([^)]+\)""")
    private val MD_QUOTE_REGEX = Regex("""(?m)^>\s+.*$""")
    private val DIFF_ADD_REGEX = Regex("""(?m)^\+.*$""")
    private val DIFF_DEL_REGEX = Regex("""(?m)^-.*$""")
    private val DIFF_HUNK_REGEX = Regex("""(?m)^@@.*@@.*$""")

    fun trimMemory() {
        keywordRegexCache.clear()
        typeRegexCache.clear()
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

        if (code.length <= maxChars) {
            when (language) {
                CodeLanguage.JSON -> {
                    applyRegex(builder, code, JSON_BOOL_NULL_REGEX, styles.keyword)
                    applyRegex(builder, code, NUMBER_REGEX, styles.number)
                    if (code.indexOf('"') >= 0) {
                        applyRegex(builder, code, STRING_REGEX, styles.string)
                        applyRegex(builder, code, JSON_KEY_REGEX, styles.attribute)
                    }
                    if (code.contains("//")) {
                        applyRegex(builder, code, LINE_COMMENT_REGEX, styles.comment)
                    }
                }

                CodeLanguage.MARKDOWN -> {
                    if (code.contains("```")) applyRegex(builder, code, MD_FENCE_REGEX, styles.stringBg)
                    if (code.indexOf('#') >= 0) applyRegex(builder, code, MD_HEADING_REGEX, styles.accentBold)
                    if (code.contains("**")) applyRegex(builder, code, MD_BOLD_REGEX, styles.tagBold)
                    if (code.indexOf('`') >= 0) applyRegex(builder, code, MD_CODE_REGEX, styles.stringBg)
                    if (code.indexOf('[') >= 0) applyRegex(builder, code, MD_LINK_REGEX, styles.function)
                    if (code.indexOf('>') >= 0) applyRegex(builder, code, MD_QUOTE_REGEX, styles.comment)
                }

                CodeLanguage.YAML -> {
                    if (code.indexOf(':') >= 0) applyGroupRegex(builder, code, YAML_KEY_REGEX, 2, styles.attributeMedium)
                    applyRegex(builder, code, YAML_BOOL_NULL_REGEX, styles.keyword)
                    applyRegex(builder, code, NUMBER_REGEX, styles.number)
                    if (hasQuote(code)) applyRegex(builder, code, STRING_REGEX, styles.string)
                    if (code.indexOf('#') >= 0) applyRegex(builder, code, HASH_COMMENT_REGEX, styles.comment)
                }

                CodeLanguage.TOML, CodeLanguage.INI -> {
                    if (code.indexOf('[') >= 0) applyRegex(builder, code, TOML_SECTION_REGEX, styles.tagBold)
                    if (code.indexOf('=') >= 0) applyGroupRegex(builder, code, KEY_EQUALS_REGEX, 1, styles.attribute)
                    applyRegex(builder, code, TOML_BOOL_REGEX, styles.keyword)
                    applyRegex(builder, code, NUMBER_REGEX, styles.number)
                    if (hasQuote(code)) applyRegex(builder, code, STRING_REGEX, styles.string)
                    if (code.indexOf('#') >= 0) applyRegex(builder, code, HASH_COMMENT_REGEX, styles.comment)
                }

                CodeLanguage.DIFF -> {
                    applyRegex(builder, code, DIFF_HUNK_REGEX, styles.accentBold)
                    applyRegex(builder, code, DIFF_ADD_REGEX, styles.diffAdd)
                    applyRegex(builder, code, DIFF_DEL_REGEX, styles.diffDel)
                }

                CodeLanguage.PLAIN_TEXT -> Unit

                else -> highlightWithSpec(builder, code, language, styles)
            }
        }

        if (searchQuery.isNotEmpty()) {
            val ignoreCase = !caseSensitive
            var idx = code.indexOf(searchQuery, 0, ignoreCase = ignoreCase)
            var hits = 0
            while (idx >= 0 && hits < 400) {
                builder.addStyle(styles.searchMatch, idx, idx + searchQuery.length)
                idx = code.indexOf(searchQuery, idx + searchQuery.length, ignoreCase = ignoreCase)
                hits++
            }
        }

        return builder.toAnnotatedString()
    }

    private fun hasQuote(code: String): Boolean =
        code.indexOf('"') >= 0 || code.indexOf('\'') >= 0 || code.indexOf('`') >= 0

    private fun highlightWithSpec(
        builder: AnnotatedString.Builder,
        code: String,
        language: CodeLanguage,
        styles: PaletteStyles
    ) {
        val spec = LanguageCatalog.specFor(language)

        if (spec.supportsCssRules) {
            applyRegex(builder, code, CSS_SELECTOR_REGEX, styles.tagMedium)
            if (code.indexOf(':') >= 0) applyGroupRegex(builder, code, CSS_PROPERTY_REGEX, 1, styles.attribute)
            if (code.indexOf('#') >= 0) applyRegex(builder, code, CSS_HEX_COLOR_REGEX, styles.typeSemiBold)
        }

        if (spec.supportsHtmlTags && code.indexOf('<') >= 0) {
            applyRegex(builder, code, HTML_TAG_REGEX, styles.tagSemiBold)
            if (code.indexOf('=') >= 0) applyGroupRegex(builder, code, HTML_ATTR_REGEX, 1, styles.attribute)
        }

        if (language == CodeLanguage.MAKEFILE && code.indexOf(':') >= 0) {
            applyGroupRegex(builder, code, MAKE_TARGET_REGEX, 1, styles.functionBold)
        }

        if (!spec.supportsHtmlTags || language in TEMPLATE_CODE_LANGS) {
            if (language !in SKIP_PASCAL_TYPE_LANGS) {
                applyRegex(builder, code, PASCAL_TYPE_REGEX, styles.type)
            }
            if (code.indexOf('(') >= 0) {
                applyGroupRegex(builder, code, FUNCTION_CALL_REGEX, 1, styles.function)
            }
        }

        if (spec.supportsAnnotations && code.indexOf('@') >= 0) {
            applyRegex(builder, code, ANNOTATION_REGEX, styles.attributeMedium)
        }

        if (spec.supportsDollarVars && code.indexOf('$') >= 0) {
            applyRegex(builder, code, DOLLAR_VAR_REGEX, styles.attribute)
        }

        if (spec.supportsRustMacros && code.indexOf('!') >= 0) {
            applyRegex(builder, code, RUST_MACRO_REGEX, styles.functionSemiBold)
        }

        if ((language == CodeLanguage.RUBY || language == CodeLanguage.ELIXIR) && code.indexOf(':') >= 0) {
            applyRegex(builder, code, RUBY_SYMBOL_REGEX, styles.type)
        }

        typeRegexFor(language, spec)?.let { regex ->
            applyRegex(builder, code, regex, styles.type)
        }

        keywordRegexFor(language, spec)?.let { regex ->
            applyRegex(builder, code, regex, styles.keyword)
        }

        if (spec.supportsPreprocessor && code.indexOf('#') >= 0) {
            applyRegex(builder, code, PREPROCESSOR_REGEX, styles.keywordMedium)
        }

        applyRegex(builder, code, NUMBER_REGEX, styles.number)
        if (hasQuote(code)) {
            applyRegex(builder, code, STRING_REGEX, styles.string)
        }

        if (spec.supportsHtmlTags && code.contains("<!--")) {
            applyRegex(builder, code, HTML_COMMENT_REGEX, styles.comment)
        }
        if (spec.supportsBlockComments && code.contains("/*")) {
            applyRegex(builder, code, BLOCK_COMMENT_REGEX, styles.comment)
        }
        if (spec.supportsSlashComments && code.contains("//")) {
            applyRegex(builder, code, LINE_COMMENT_REGEX, styles.comment)
        }
        if (spec.supportsHashComments && code.indexOf('#') >= 0) {
            applyRegex(builder, code, HASH_COMMENT_REGEX, styles.comment)
        }
        if (spec.supportsDashComments && code.contains("--")) {
            applyRegex(builder, code, DASH_COMMENT_REGEX, styles.comment)
        }
    }

    private fun keywordRegexFor(language: CodeLanguage, spec: LanguageSyntaxSpec): Regex? {
        if (spec.keywords.isEmpty()) return null
        return keywordRegexCache.getOrPut(language) {
            val wordKeywords = spec.keywords.filter { it.first().isLetterOrDigit() || it.first() == '_' }
            val specialKeywords = spec.keywords.filterNot { it.first().isLetterOrDigit() || it.first() == '_' }
            val parts = buildList {
                if (wordKeywords.isNotEmpty()) {
                    add("""\b(?:${wordKeywords.joinToString("|") { Regex.escape(it) }})\b""")
                }
                if (specialKeywords.isNotEmpty()) {
                    add("""(?:${specialKeywords.joinToString("|") { Regex.escape(it) }})""")
                }
            }
            val options = if (spec.caseInsensitiveKeywords) setOf(RegexOption.IGNORE_CASE) else emptySet()
            Regex(parts.joinToString("|"), options)
        }
    }

    private fun typeRegexFor(language: CodeLanguage, spec: LanguageSyntaxSpec): Regex? {
        if (spec.builtInTypes.isEmpty()) return null
        return typeRegexCache.getOrPut(language) {
            val options = if (spec.caseInsensitiveKeywords) setOf(RegexOption.IGNORE_CASE) else emptySet()
            Regex("""\b(?:${spec.builtInTypes.joinToString("|") { Regex.escape(it) }})\b""", options)
        }
    }

    private fun applyRegex(
        builder: AnnotatedString.Builder,
        text: String,
        regex: Regex,
        style: SpanStyle
    ) {
        regex.findAll(text).forEach { match ->
            builder.addStyle(style, match.range.first, match.range.last + 1)
        }
    }

    private fun applyGroupRegex(
        builder: AnnotatedString.Builder,
        text: String,
        regex: Regex,
        groupIndex: Int,
        style: SpanStyle
    ) {
        regex.findAll(text).forEach { match ->
            val group = match.groups[groupIndex] ?: return@forEach
            builder.addStyle(style, group.range.first, group.range.last + 1)
        }
    }
}
