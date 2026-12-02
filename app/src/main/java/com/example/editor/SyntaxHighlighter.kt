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

    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = SyntaxHighlighter.highlight(
            code = text.text,
            language = language,
            palette = palette,
            searchQuery = searchHighlightQuery,
            caseSensitive = searchCaseSensitive
        )
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

object SyntaxHighlighter {

    private val JS_KEYWORDS = Regex(
        """\b(async|await|break|case|catch|class|const|continue|debugger|default|delete|do|else|enum|export|extends|false|finally|for|from|function|if|implements|import|in|instanceof|interface|let|new|null|of|package|private|protected|public|readonly|return|static|super|switch|this|throw|true|try|type|typeof|undefined|var|void|while|with|yield|as|keyof|infer|declare|namespace)\b"""
    )

    private val PYTHON_KEYWORDS = Regex(
        """\b(and|as|assert|async|await|break|class|continue|def|del|elif|else|except|False|finally|for|from|global|if|import|in|is|lambda|None|nonlocal|not|or|pass|raise|return|True|try|while|with|yield)\b"""
    )

    private val KOTLIN_KEYWORDS = Regex(
        """\b(abstract|actual|annotation|as|break|by|catch|class|companion|const|constructor|continue|crossinline|data|do|else|enum|expect|external|false|final|finally|for|fun|if|import|in|infix|init|inline|inner|interface|internal|is|lateinit|noinline|null|object|open|operator|out|override|package|private|protected|public|reified|return|sealed|super|suspend|tailrec|this|throw|true|try|typealias|val|var|vararg|when|where|while)\b"""
    )

    private val SHELL_KEYWORDS = Regex(
        """\b(if|then|else|elif|fi|for|while|do|done|case|esac|in|function|return|export|local|echo|cd|ls|mkdir|rm|cp|mv|git|npm|node|npx|curl)\b"""
    )

    private val STRING_REGEX = Regex(""""(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|`(?:\\.|[^`\\])*`""")
    private val NUMBER_REGEX = Regex("""\b0x[0-9a-fA-F]+\b|\b\d+(?:\.\d+)?(?:px|rem|em|vh|vw|%|ms|s|deg)?\b""")
    private val LINE_COMMENT_REGEX = Regex("""//[^\n]*""")
    private val HASH_COMMENT_REGEX = Regex("""#[^\n]*""")
    private val BLOCK_COMMENT_REGEX = Regex("""/\*[\s\S]*?\*/""")
    private val HTML_COMMENT_REGEX = Regex("""<!--[\s\S]*?-->""")
    private val HTML_TAG_REGEX = Regex("""</?[a-zA-Z][a-zA-Z0-9:-]*""")
    private val HTML_ATTR_REGEX = Regex("""\s([a-zA-Z:@_-][a-zA-Z0-9:._-]*)(?=\s*=)""")
    private val CSS_PROPERTY_REGEX = Regex("""([a-zA-Z-]+)(?=\s*:)""")
    private val CSS_SELECTOR_REGEX = Regex("""([.#][a-zA-Z_-][a-zA-Z0-9_-]*|:[a-zA-Z-]+|@[a-zA-Z-]+)""")
    private val CSS_HEX_COLOR_REGEX = Regex("""#[0-9a-fA-F]{3,8}\b""")
    private val FUNCTION_CALL_REGEX = Regex("""\b([a-zA-Z_$][a-zA-Z0-9_$]*)(?=\s*\()""")
    private val TYPE_NAME_REGEX = Regex("""\b([A-Z][a-zA-Z0-9_]*)\b""")
    private val JSON_KEY_REGEX = Regex(""""(?:\\.|[^"\\])*"(?=\s*:)""")
    private val MD_HEADING_REGEX = Regex("""(?m)^#{1,6}\s+.*$""")
    private val MD_CODE_REGEX = Regex("""`[^`\n]+`""")
    private val MD_BOLD_REGEX = Regex("""\*\*[^*\n]+\*\*""")
    private val MD_LINK_REGEX = Regex("""\[[^\]]+\]\([^)]+\)""")
    private val MD_QUOTE_REGEX = Regex("""(?m)^>\s+.*$""")

    fun highlight(
        code: String,
        language: CodeLanguage,
        palette: SyntaxPalette,
        searchQuery: String = "",
        caseSensitive: Boolean = false
    ): AnnotatedString {
        if (code.isEmpty()) return AnnotatedString("")
        // Protect huge files from excessive regex spans during rapid typing
        val safeCode = if (code.length > 60_000) return AnnotatedString(code) else code

        val builder = AnnotatedString.Builder(safeCode)

        when (language) {
            CodeLanguage.HTML, CodeLanguage.XML, CodeLanguage.SVG -> {
                applyRegex(builder, safeCode, HTML_TAG_REGEX, SpanStyle(color = palette.tag, fontWeight = FontWeight.SemiBold))
                applyGroupRegex(builder, safeCode, HTML_ATTR_REGEX, 1, SpanStyle(color = palette.attribute))
                applyRegex(builder, safeCode, STRING_REGEX, SpanStyle(color = palette.string))
                applyRegex(builder, safeCode, HTML_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
            }

            CodeLanguage.CSS -> {
                applyRegex(builder, safeCode, CSS_SELECTOR_REGEX, SpanStyle(color = palette.tag, fontWeight = FontWeight.Medium))
                applyGroupRegex(builder, safeCode, CSS_PROPERTY_REGEX, 1, SpanStyle(color = palette.attribute))
                applyRegex(builder, safeCode, NUMBER_REGEX, SpanStyle(color = palette.number))
                applyRegex(builder, safeCode, CSS_HEX_COLOR_REGEX, SpanStyle(color = palette.type, fontWeight = FontWeight.SemiBold))
                applyRegex(builder, safeCode, STRING_REGEX, SpanStyle(color = palette.string))
                applyRegex(builder, safeCode, BLOCK_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
                applyRegex(builder, safeCode, LINE_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
            }

            CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT, CodeLanguage.JSX, CodeLanguage.TSX -> {
                applyRegex(builder, safeCode, TYPE_NAME_REGEX, SpanStyle(color = palette.type))
                applyGroupRegex(builder, safeCode, FUNCTION_CALL_REGEX, 1, SpanStyle(color = palette.function))
                if (language == CodeLanguage.JSX || language == CodeLanguage.TSX) {
                    applyRegex(builder, safeCode, HTML_TAG_REGEX, SpanStyle(color = palette.tag))
                }
                applyRegex(builder, safeCode, JS_KEYWORDS, SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold))
                applyRegex(builder, safeCode, NUMBER_REGEX, SpanStyle(color = palette.number))
                applyRegex(builder, safeCode, STRING_REGEX, SpanStyle(color = palette.string))
                applyRegex(builder, safeCode, BLOCK_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
                applyRegex(builder, safeCode, LINE_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
            }

            CodeLanguage.JSON -> {
                applyRegex(builder, safeCode, Regex("""\b(true|false|null)\b"""), SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold))
                applyRegex(builder, safeCode, NUMBER_REGEX, SpanStyle(color = palette.number))
                applyRegex(builder, safeCode, STRING_REGEX, SpanStyle(color = palette.string))
                applyRegex(builder, safeCode, JSON_KEY_REGEX, SpanStyle(color = palette.attribute))
            }

            CodeLanguage.MARKDOWN -> {
                applyRegex(builder, safeCode, MD_HEADING_REGEX, SpanStyle(color = palette.accent, fontWeight = FontWeight.Bold))
                applyRegex(builder, safeCode, MD_BOLD_REGEX, SpanStyle(color = palette.tag, fontWeight = FontWeight.Bold))
                applyRegex(builder, safeCode, MD_CODE_REGEX, SpanStyle(color = palette.string, background = palette.surfaceElevated))
                applyRegex(builder, safeCode, MD_LINK_REGEX, SpanStyle(color = palette.function))
                applyRegex(builder, safeCode, MD_QUOTE_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
            }

            CodeLanguage.PYTHON -> {
                applyGroupRegex(builder, safeCode, FUNCTION_CALL_REGEX, 1, SpanStyle(color = palette.function))
                applyRegex(builder, safeCode, PYTHON_KEYWORDS, SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold))
                applyRegex(builder, safeCode, NUMBER_REGEX, SpanStyle(color = palette.number))
                applyRegex(builder, safeCode, STRING_REGEX, SpanStyle(color = palette.string))
                applyRegex(builder, safeCode, HASH_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
            }

            CodeLanguage.KOTLIN -> {
                applyRegex(builder, safeCode, TYPE_NAME_REGEX, SpanStyle(color = palette.type))
                applyGroupRegex(builder, safeCode, FUNCTION_CALL_REGEX, 1, SpanStyle(color = palette.function))
                applyRegex(builder, safeCode, KOTLIN_KEYWORDS, SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold))
                applyRegex(builder, safeCode, NUMBER_REGEX, SpanStyle(color = palette.number))
                applyRegex(builder, safeCode, STRING_REGEX, SpanStyle(color = palette.string))
                applyRegex(builder, safeCode, BLOCK_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
                applyRegex(builder, safeCode, LINE_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
            }

            CodeLanguage.SHELL -> {
                applyRegex(builder, safeCode, SHELL_KEYWORDS, SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold))
                applyRegex(builder, safeCode, STRING_REGEX, SpanStyle(color = palette.string))
                applyRegex(builder, safeCode, HASH_COMMENT_REGEX, SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic))
            }

            CodeLanguage.PLAIN_TEXT -> Unit
        }

        if (searchQuery.isNotEmpty()) {
            val options = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            val queryRegex = runCatching { Regex(Regex.escape(searchQuery), options) }.getOrNull()
            queryRegex?.findAll(safeCode)?.forEach { m ->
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
