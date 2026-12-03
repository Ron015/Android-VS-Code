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

    private const val MAX_FULL_HIGHLIGHT_CHARS = 25_000
    private val keywordRegexCache = mutableMapOf<CodeLanguage, Regex>()
    private val typeRegexCache = mutableMapOf<CodeLanguage, Regex>()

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

    fun highlight(
        code: String,
        language: CodeLanguage,
        palette: SyntaxPalette,
        searchQuery: String = "",
        caseSensitive: Boolean = false
    ): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")
        if (code.length > MAX_FULL_HIGHLIGHT_CHARS && searchQuery.isEmpty()) {
            return AnnotatedString(code)
        }

        val builder = AnnotatedString.Builder(code)

        if (code.length <= MAX_FULL_HIGHLIGHT_CHARS) {
            when (language) {
                CodeLanguage.JSON -> {
                    applyRegex(builder, code, JSON_BOOL_NULL_REGEX, SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold))
                    applyRegex(builder, code, NUMBER_REGEX, SpanStyle(color = palette.number))
                    applyRegex(builder, code, STRING_REGEX, SpanStyle(color = palette.string))
                    applyRegex(builder, code, JSON_KEY_REGEX, SpanStyle(color = palette.attribute))
                    applyRegex(builder, code, LINE_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
                }

                CodeLanguage.MARKDOWN -> {
                    applyRegex(builder, code, MD_FENCE_REGEX, SpanStyle(color = palette.string, background = palette.surfaceElevated))
                    applyRegex(builder, code, MD_HEADING_REGEX, SpanStyle(color = palette.accent, fontWeight = FontWeight.Bold))
                    applyRegex(builder, code, MD_BOLD_REGEX, SpanStyle(color = palette.tag, fontWeight = FontWeight.Bold))
                    applyRegex(builder, code, MD_CODE_REGEX, SpanStyle(color = palette.string, background = palette.surfaceElevated))
                    applyRegex(builder, code, MD_LINK_REGEX, SpanStyle(color = palette.function))
                    applyRegex(builder, code, MD_QUOTE_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
                }

                CodeLanguage.YAML -> {
                    applyGroupRegex(builder, code, YAML_KEY_REGEX, 2, SpanStyle(color = palette.attribute, fontWeight = FontWeight.Medium))
                    applyRegex(builder, code, YAML_BOOL_NULL_REGEX, SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold))
                    applyRegex(builder, code, NUMBER_REGEX, SpanStyle(color = palette.number))
                    applyRegex(builder, code, STRING_REGEX, SpanStyle(color = palette.string))
                    applyRegex(builder, code, HASH_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
                }

                CodeLanguage.TOML, CodeLanguage.INI -> {
                    applyRegex(builder, code, TOML_SECTION_REGEX, SpanStyle(color = palette.tag, fontWeight = FontWeight.Bold))
                    applyGroupRegex(builder, code, KEY_EQUALS_REGEX, 1, SpanStyle(color = palette.attribute))
                    applyRegex(builder, code, TOML_BOOL_REGEX, SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold))
                    applyRegex(builder, code, NUMBER_REGEX, SpanStyle(color = palette.number))
                    applyRegex(builder, code, STRING_REGEX, SpanStyle(color = palette.string))
                    applyRegex(builder, code, HASH_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
                }

                CodeLanguage.DIFF -> {
                    applyRegex(builder, code, DIFF_HUNK_REGEX, SpanStyle(color = palette.accent, fontWeight = FontWeight.Bold))
                    applyRegex(builder, code, DIFF_ADD_REGEX, SpanStyle(color = palette.diffAddText, background = palette.diffAddBg))
                    applyRegex(builder, code, DIFF_DEL_REGEX, SpanStyle(color = palette.diffRemoveText, background = palette.diffRemoveBg))
                }

                CodeLanguage.PLAIN_TEXT -> Unit

                else -> highlightWithSpec(builder, code, language, palette)
            }
        }

        if (searchQuery.isNotEmpty()) {
            val options = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            val queryRegex = runCatching { Regex(Regex.escape(searchQuery), options) }.getOrNull()
            queryRegex?.findAll(code)?.forEach { m ->
                builder.addStyle(
                    SpanStyle(
                        background = Color(0x66FBBF24),
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold
                    ),
                    m.range.first,
                    m.range.last + 1
                )
            }
        }

        return builder.toAnnotatedString()
    }

    private fun highlightWithSpec(
        builder: AnnotatedString.Builder,
        code: String,
        language: CodeLanguage,
        palette: SyntaxPalette
    ) {
        val spec = LanguageCatalog.specFor(language)

        if (spec.supportsCssRules) {
            applyRegex(builder, code, CSS_SELECTOR_REGEX, SpanStyle(color = palette.tag, fontWeight = FontWeight.Medium))
            applyGroupRegex(builder, code, CSS_PROPERTY_REGEX, 1, SpanStyle(color = palette.attribute))
            applyRegex(builder, code, CSS_HEX_COLOR_REGEX, SpanStyle(color = palette.type, fontWeight = FontWeight.SemiBold))
        }

        if (spec.supportsHtmlTags) {
            applyRegex(builder, code, HTML_TAG_REGEX, SpanStyle(color = palette.tag, fontWeight = FontWeight.SemiBold))
            applyGroupRegex(builder, code, HTML_ATTR_REGEX, 1, SpanStyle(color = palette.attribute))
        }

        if (language == CodeLanguage.MAKEFILE) {
            applyGroupRegex(builder, code, MAKE_TARGET_REGEX, 1, SpanStyle(color = palette.function, fontWeight = FontWeight.Bold))
        }

        if (!spec.supportsHtmlTags || language in setOf(CodeLanguage.JSX, CodeLanguage.TSX, CodeLanguage.VUE, CodeLanguage.SVELTE)) {
            if (language !in setOf(CodeLanguage.CSS, CodeLanguage.SCSS, CodeLanguage.SQL, CodeLanguage.DOCKERFILE, CodeLanguage.SHELL)) {
                applyRegex(builder, code, PASCAL_TYPE_REGEX, SpanStyle(color = palette.type))
            }
            applyGroupRegex(builder, code, FUNCTION_CALL_REGEX, 1, SpanStyle(color = palette.function))
        }

        if (spec.supportsAnnotations) {
            applyRegex(builder, code, ANNOTATION_REGEX, SpanStyle(color = palette.attribute, fontWeight = FontWeight.Medium))
        }

        if (spec.supportsDollarVars) {
            applyRegex(builder, code, DOLLAR_VAR_REGEX, SpanStyle(color = palette.attribute))
        }

        if (spec.supportsRustMacros) {
            applyRegex(builder, code, RUST_MACRO_REGEX, SpanStyle(color = palette.function, fontWeight = FontWeight.SemiBold))
        }

        if (language == CodeLanguage.RUBY || language == CodeLanguage.ELIXIR) {
            applyRegex(builder, code, RUBY_SYMBOL_REGEX, SpanStyle(color = palette.type))
        }

        typeRegexFor(language, spec)?.let { regex ->
            applyRegex(builder, code, regex, SpanStyle(color = palette.type))
        }

        keywordRegexFor(language, spec)?.let { regex ->
            applyRegex(builder, code, regex, SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold))
        }

        if (spec.supportsPreprocessor) {
            applyRegex(builder, code, PREPROCESSOR_REGEX, SpanStyle(color = palette.keyword, fontWeight = FontWeight.Medium))
        }

        applyRegex(builder, code, NUMBER_REGEX, SpanStyle(color = palette.number))
        applyRegex(builder, code, STRING_REGEX, SpanStyle(color = palette.string))

        if (spec.supportsHtmlTags) {
            applyRegex(builder, code, HTML_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
        }
        if (spec.supportsBlockComments) {
            applyRegex(builder, code, BLOCK_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
        }
        if (spec.supportsSlashComments) {
            applyRegex(builder, code, LINE_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
        }
        if (spec.supportsHashComments) {
            applyRegex(builder, code, HASH_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
        }
        if (spec.supportsDashComments) {
            applyRegex(builder, code, DASH_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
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
