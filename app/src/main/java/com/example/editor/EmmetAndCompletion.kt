package com.example.editor

import com.example.data.model.CodeLanguage
import com.example.data.model.CodeSnippet
import com.example.data.model.CompletionItem
import com.example.data.model.DiagnosticIssue
import org.json.JSONArray
import org.json.JSONObject

object EmmetAndCompletion {

    val builtInSnippets: List<CodeSnippet>
        get() = LanguageCatalog.builtInSnippets

    private val VOID_HTML_TAGS = setOf(
        "img", "input", "br", "hr", "meta", "link", "source", "area", "base", "col", "embed", "track", "wbr"
    )
    private val IDENTIFIER_REGEX = Regex("""\b[a-zA-Z_][a-zA-Z0-9_-]{2,40}\b""")

    private val BRACE_LANGUAGES = setOf(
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
        CodeLanguage.R
    )

    private val MARKUP_LANGUAGES = setOf(
        CodeLanguage.HTML,
        CodeLanguage.XML,
        CodeLanguage.SVG,
        CodeLanguage.VUE,
        CodeLanguage.SVELTE
    )

    fun expandEmmet(abbreviation: String, language: CodeLanguage): String? {
        val abbr = abbreviation.trim()
        if (abbr.isEmpty()) return null

        if (language == CodeLanguage.CSS || language == CodeLanguage.SCSS) {
            return when (abbr) {
                "df", "flex" -> "display: flex;"
                "dg", "grid" -> "display: grid;"
                "dn" -> "display: none;"
                "db" -> "display: block;"
                "aic" -> "align-items: center;"
                "jcc" -> "justify-content: center;"
                "jcsb" -> "justify-content: space-between;"
                "fdc" -> "flex-direction: column;"
                "w100" -> "width: 100%;"
                "h100" -> "height: 100%;"
                "m0" -> "margin: 0;"
                "p0" -> "padding: 0;"
                "tac" -> "text-align: center;"
                "posr" -> "position: relative;"
                "posa" -> "position: absolute;"
                "br" -> "border-radius: 12px;"
                else -> null
            }
        }

        if (language !in setOf(CodeLanguage.HTML, CodeLanguage.JSX, CodeLanguage.TSX, CodeLanguage.XML, CodeLanguage.VUE, CodeLanguage.SVELTE)) {
            return null
        }

        when (abbr) {
            "!", "html:5" -> return builtInSnippets.first { it.prefix == "!" }.body
            "link:css" -> return """<link rel="stylesheet" href="style.css" />"""
            "script:src" -> return """<script src="main.js"></script>"""
            "a" -> return """<a href=""></a>"""
            "img" -> return """<img src="" alt="" />"""
            "btn" -> return """<button type="button"></button>"""
            "input:text" -> return """<input type="text" placeholder="" />"""
            "input:email" -> return """<input type="email" placeholder="" />"""
            "input:btn" -> return """<input type="button" value="" />"""
        }

        if (!abbr.matches(Regex("""^[a-zA-Z0-9.#>+*_-]+$"""))) return null
        if (abbr.length < 2 && abbr !in setOf("p", "a", "h1")) return null

        return runCatching { expandEmmetExpression(abbr, 0) }.getOrNull()
    }

    private fun expandEmmetExpression(expr: String, indentLevel: Int): String {
        val indent = "  ".repeat(indentLevel)
        val childIdx = expr.indexOf('>')
        if (childIdx > 0) {
            val parentSpec = expr.substring(0, childIdx)
            val childExpr = expr.substring(childIdx + 1)
            val (tag, attrs, count) = parseSingleNode(parentSpec)
            val inner = expandEmmetExpression(childExpr, indentLevel + 1)
            return (1..count).joinToString("\n") {
                "$indent<$tag$attrs>\n$inner\n$indent</$tag>"
            }
        }

        if ('+' in expr) {
            return expr.split('+').filter { it.isNotBlank() }
                .joinToString("\n") { expandEmmetExpression(it, indentLevel) }
        }

        val (tag, attrs, count) = parseSingleNode(expr)
        return (1..count).joinToString("\n") {
            if (tag in VOID_HTML_TAGS) {
                "$indent<$tag$attrs />"
            } else {
                "$indent<$tag$attrs></$tag>"
            }
        }
    }

    private fun parseSingleNode(spec: String): Triple<String, String, Int> {
        val multParts = spec.split('*')
        val base = multParts[0]
        val count = multParts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 20) ?: 1

        val idRegex = Regex("""#([a-zA-Z0-9_-]+)""")
        val classRegex = Regex("""\.([a-zA-Z0-9_-]+)""")
        val tag = base.substringBefore('#').substringBefore('.').ifEmpty { "div" }
        val id = idRegex.find(base)?.groupValues?.get(1)
        val classes = classRegex.findAll(base).map { it.groupValues[1] }.toList()

        val attrs = buildString {
            if (!id.isNullOrEmpty()) append(""" id="$id"""")
            if (classes.isNotEmpty()) append(""" class="${classes.joinToString(" ")}"""")
        }
        return Triple(tag, attrs, count)
    }

    fun getCompletions(
        text: String,
        cursorPos: Int,
        language: CodeLanguage,
        customSnippets: List<CodeSnippet>
    ): List<CompletionItem> {
        val safeCursor = cursorPos.coerceIn(0, text.length)
        val beforeCursor = text.substring(0, safeCursor)
        val token = beforeCursor.takeLastWhile {
            it.isLetterOrDigit() || it in setOf('-', '_', '.', '#', ':', '!', '>', '+', '*', '@', '$', '<', '?')
        }
        if (token.isEmpty()) return emptyList()

        val results = mutableListOf<CompletionItem>()

        // 1. Live Emmet expansion suggestion
        val emmetExpanded = expandEmmet(token, language)
        if (emmetExpanded != null) {
            results.add(
                CompletionItem(
                    label = "⚡ $token",
                    insertText = emmetExpanded,
                    detail = "Emmet Expand",
                    kind = "EMMET"
                )
            )
        }

        // 2. Custom & built-in snippets for this language
        (customSnippets + builtInSnippets)
            .filter {
                (it.language == language || (language == CodeLanguage.TSX && it.language == CodeLanguage.JSX)) &&
                    it.prefix.startsWith(token, ignoreCase = true)
            }
            .forEach { snippet ->
                results.add(
                    CompletionItem(
                        label = snippet.prefix,
                        insertText = snippet.body,
                        detail = snippet.title,
                        kind = "SNIP"
                    )
                )
            }

        // 3. Curated language APIs & idioms
        val pool = LanguageCatalog.completionsFor(language)
        pool.filter { it.label.startsWith(token, ignoreCase = true) }
            .take(10)
            .forEach { results.add(it) }

        // 4. Language keywords & built-in types from LanguageCatalog spec
        val spec = LanguageCatalog.specFor(language)
        spec.keywords
            .filter { it.startsWith(token, ignoreCase = true) && !it.equals(token, ignoreCase = true) }
            .sorted()
            .take(6)
            .forEach { kw ->
                results.add(CompletionItem(label = kw, insertText = kw, detail = "${language.shortBadge} keyword", kind = "KW"))
            }
        spec.builtInTypes
            .filter { it.startsWith(token, ignoreCase = true) && !it.equals(token, ignoreCase = true) }
            .sorted()
            .take(6)
            .forEach { tp ->
                results.add(CompletionItem(label = tp, insertText = tp, detail = "${language.shortBadge} built-in", kind = "TYPE"))
            }

        // 5. Live document symbol harvesting (variables, functions, classes already in current file)
        if (token.length >= 2 && text.length <= 40_000) {
            val docSymbols = harvestDocumentIdentifiers(text, token)
            docSymbols.take(6).forEach { sym ->
                results.add(
                    CompletionItem(
                        label = sym,
                        insertText = sym,
                        detail = "In-file symbol",
                        kind = "SYM"
                    )
                )
            }
        }

        return results.distinctBy { it.label }.take(14)
    }

    private fun harvestDocumentIdentifiers(text: String, prefix: String): List<String> {
        val seen = LinkedHashSet<String>()
        IDENTIFIER_REGEX.findAll(text).forEach { match ->
            val word = match.value
            if (word.length > prefix.length && word.startsWith(prefix, ignoreCase = true)) {
                seen.add(word)
                if (seen.size >= 12) return seen.toList()
            }
        }
        return seen.toList()
    }

    fun formatCode(code: String, language: CodeLanguage, tabSize: Int): String {
        val indentUnit = " ".repeat(tabSize.coerceIn(2, 4))
        return when {
            language == CodeLanguage.JSON -> formatJson(code, tabSize)
            language in MARKUP_LANGUAGES -> formatHtmlLike(code, indentUnit)
            language in BRACE_LANGUAGES -> formatBraceLanguage(code, indentUnit)
            else -> code.lines().joinToString("\n") { it.trimEnd() }
        }
    }

    private fun formatJson(code: String, tabSize: Int): String {
        val trimmed = code.trim()
        return runCatching {
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed).toString(tabSize)
                trimmed.startsWith("[") -> JSONArray(trimmed).toString(tabSize)
                else -> code
            }
        }.getOrDefault(code)
    }

    private fun formatBraceLanguage(code: String, indentUnit: String): String {
        val out = StringBuilder()
        var level = 0
        code.lines().forEachIndexed { idx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) {
                if (idx > 0) out.append('\n')
                return@forEachIndexed
            }
            if (line.startsWith("}") || line.startsWith("]") || line.startsWith(")")) {
                level = (level - 1).coerceAtLeast(0)
            }
            if (idx > 0) out.append('\n')
            out.append(indentUnit.repeat(level)).append(line)
            val opens = line.count { it == '{' }
            val closes = line.count { it == '}' }
            val net = opens - closes
            if (net > 0) {
                level += net
            } else if (net < 0 && !line.startsWith("}")) {
                level = (level + net).coerceAtLeast(0)
            }
        }
        return out.toString()
    }

    private fun formatHtmlLike(code: String, indentUnit: String): String {
        val out = StringBuilder()
        var level = 0
        code.lines().forEachIndexed { idx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) {
                if (idx > 0) out.append('\n')
                return@forEachIndexed
            }
            val isClosing = line.startsWith("</")
            if (isClosing) level = (level - 1).coerceAtLeast(0)
            if (idx > 0) out.append('\n')
            out.append(indentUnit.repeat(level)).append(line)

            val isOpeningTag = line.startsWith("<") &&
                !line.startsWith("</") &&
                !line.startsWith("<!") &&
                !line.endsWith("/>") &&
                !line.contains("</")
            val tagName = Regex("""^<([a-zA-Z0-9:-]+)""").find(line)?.groupValues?.get(1)?.lowercase()
            if (isOpeningTag && tagName != null && tagName !in VOID_HTML_TAGS) {
                level++
            }
        }
        return out.toString()
    }

    fun analyzeDiagnostics(code: String, language: CodeLanguage): List<DiagnosticIssue> {
        if (code.isBlank()) return emptyList()
        val issues = mutableListOf<DiagnosticIssue>()

        if (language == CodeLanguage.JSON) {
            val trimmed = code.trim()
            val error = runCatching {
                if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
                null
            }.getOrElse { it.message }
            if (error != null) {
                issues.add(DiagnosticIssue(1, "Invalid JSON: $error", isError = true))
            }
            return issues
        }

        if (language in BRACE_LANGUAGES || language in setOf(CodeLanguage.PYTHON, CodeLanguage.RUBY, CodeLanguage.LUA, CodeLanguage.ELIXIR)) {
            val stack = ArrayDeque<Pair<Char, Int>>()
            var inSingle = false
            var inDouble = false
            var inTemplate = false
            var line = 1
            var prev = ' '

            for (ch in code) {
                if (ch == '\n') line++
                if (!inDouble && !inTemplate && ch == '\'' && prev != '\\') inSingle = !inSingle
                else if (!inSingle && !inTemplate && ch == '"' && prev != '\\') inDouble = !inDouble
                else if (!inSingle && !inDouble && ch == '`' && prev != '\\') inTemplate = !inTemplate
                else if (!inSingle && !inDouble && !inTemplate) {
                    when (ch) {
                        '{', '(', '[' -> stack.addLast(ch to line)
                        '}', ')', ']' -> {
                            val expected = when (ch) {
                                '}' -> '{'
                                ')' -> '('
                                else -> '['
                            }
                            if (stack.isEmpty() || stack.last().first != expected) {
                                issues.add(DiagnosticIssue(line, "Unexpected closing '$ch'", isError = true))
                            } else {
                                stack.removeLast()
                            }
                        }
                    }
                }
                prev = ch
                if (issues.size >= 5) break
            }
            if (stack.isNotEmpty()) {
                val (openCh, openLine) = stack.last()
                issues.add(DiagnosticIssue(openLine, "Unclosed '$openCh' opened on line $openLine", isError = true))
            }
        }
        return issues
    }
}
