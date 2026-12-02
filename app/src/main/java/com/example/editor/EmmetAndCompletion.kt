package com.example.editor

import com.example.data.model.CodeLanguage
import com.example.data.model.CodeSnippet
import com.example.data.model.CompletionItem
import com.example.data.model.DiagnosticIssue
import org.json.JSONArray
import org.json.JSONObject

object EmmetAndCompletion {

    val builtInSnippets: List<CodeSnippet> = listOf(
        CodeSnippet(
            id = "builtin_html5",
            prefix = "!",
            title = "HTML5 Document Boilerplate",
            language = CodeLanguage.HTML,
            body = """<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Document</title>
</head>
<body>
  
</body>
</html>"""
        ),
        CodeSnippet(
            id = "builtin_html_card",
            prefix = "card",
            title = "Responsive Card Component",
            language = CodeLanguage.HTML,
            body = """<article class="card">
  <h2>Card Title</h2>
  <p>Description text goes here.</p>
  <button class="btn">Action</button>
</article>"""
        ),
        CodeSnippet(
            id = "builtin_css_flex",
            prefix = "flexc",
            title = "Flexbox Center Layout",
            language = CodeLanguage.CSS,
            body = """display: flex;
align-items: center;
justify-content: center;
gap: 12px;"""
        ),
        CodeSnippet(
            id = "builtin_css_grid",
            prefix = "grid2",
            title = "Responsive 2-Column Grid",
            language = CodeLanguage.CSS,
            body = """display: grid;
grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
gap: 16px;"""
        ),
        CodeSnippet(
            id = "builtin_js_fetch",
            prefix = "fetchjson",
            title = "Async Fetch JSON Request",
            language = CodeLanguage.JAVASCRIPT,
            body = """async function loadData(url) {
  try {
    const res = await fetch(url);
    const data = await res.json();
    console.log(data);
    return data;
  } catch (err) {
    console.error('Fetch failed:', err);
  }
}"""
        ),
        CodeSnippet(
            id = "builtin_js_listener",
            prefix = "ael",
            title = "DOM addEventListener",
            language = CodeLanguage.JAVASCRIPT,
            body = """document.querySelector('#btn').addEventListener('click', (event) => {
  console.log('Clicked!', event);
});"""
        ),
        CodeSnippet(
            id = "builtin_react_comp",
            prefix = "rfc",
            title = "React Functional Component",
            language = CodeLanguage.JSX,
            body = """function Component() {
  const [value, setValue] = React.useState(0);
  return (
    <div>
      <h2>Count: {value}</h2>
      <button onClick={() => setValue(v => v + 1)}>Increment</button>
    </div>
  );
}"""
        ),
        CodeSnippet(
            id = "builtin_ts_iface",
            prefix = "iface",
            title = "TypeScript Interface",
            language = CodeLanguage.TYPESCRIPT,
            body = """interface Item {
  id: string;
  title: string;
  createdAt: number;
}"""
        )
    )

    private val VOID_HTML_TAGS = setOf("img", "input", "br", "hr", "meta", "link", "source", "area", "base", "col", "embed", "track", "wbr")

    /**
     * Expands common Emmet abbreviations such as:
     * - `!` / `html:5`
     * - `div.card>h2.title+p`
     * - `ul.list>li.item*3`
     * - `a`, `img`, `link:css`, `script:src`, `input:text`, `btn`
     */
    fun expandEmmet(abbreviation: String, language: CodeLanguage): String? {
        val abbr = abbreviation.trim()
        if (abbr.isEmpty()) return null

        if (language == CodeLanguage.CSS) {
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

        if (language !in setOf(CodeLanguage.HTML, CodeLanguage.JSX, CodeLanguage.TSX, CodeLanguage.XML)) {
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

        // Parse simple Emmet tree with >, +, and *N
        if (!abbr.matches(Regex("""^[a-zA-Z0-9.#>+*_-]+$"""))) return null
        if (abbr.length < 2 && abbr !in setOf("p", "a", "h1")) return null

        return runCatching { expandEmmetExpression(abbr, 0) }.getOrNull()
    }

    private fun expandEmmetExpression(expr: String, indentLevel: Int): String {
        val indent = "  ".repeat(indentLevel)
        // Handle child combinator `>`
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

        // Handle sibling combinator `+`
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
        val token = beforeCursor.takeLastWhile { it.isLetterOrDigit() || it in setOf('-', '_', '.', '#', ':', '!', '>', '+', '*') }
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

        // 2. Custom & built-in snippets
        (customSnippets + builtInSnippets)
            .filter { (it.language == language || language == CodeLanguage.HTML) && it.prefix.startsWith(token, ignoreCase = true) }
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

        // 3. Language-specific context completions
        val pool: List<CompletionItem> = when (language) {
            CodeLanguage.HTML, CodeLanguage.JSX, CodeLanguage.TSX -> HTML_COMPLETIONS
            CodeLanguage.CSS -> CSS_COMPLETIONS
            CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT -> JS_COMPLETIONS
            CodeLanguage.JSON -> JSON_COMPLETIONS
            else -> emptyList()
        }

        pool.filter { it.label.startsWith(token, ignoreCase = true) }
            .take(8)
            .forEach { results.add(it) }

        return results.distinctBy { it.label }.take(10)
    }

    fun formatCode(code: String, language: CodeLanguage, tabSize: Int): String {
        val indentUnit = " ".repeat(tabSize.coerceIn(2, 4))
        return when (language) {
            CodeLanguage.JSON -> formatJson(code, tabSize)
            CodeLanguage.HTML, CodeLanguage.XML, CodeLanguage.SVG -> formatHtmlLike(code, indentUnit)
            CodeLanguage.CSS, CodeLanguage.JAVASCRIPT, CodeLanguage.TYPESCRIPT, CodeLanguage.JSX, CodeLanguage.TSX, CodeLanguage.KOTLIN ->
                formatBraceLanguage(code, indentUnit)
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

        if (language in setOf(
                CodeLanguage.JAVASCRIPT,
                CodeLanguage.TYPESCRIPT,
                CodeLanguage.JSX,
                CodeLanguage.TSX,
                CodeLanguage.CSS,
                CodeLanguage.KOTLIN
            )
        ) {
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

    private val HTML_COMPLETIONS = listOf(
        CompletionItem("div", "<div></div>", "HTML container", "TAG", 6),
        CompletionItem("section", "<section></section>", "Semantic section", "TAG", 10),
        CompletionItem("header", "<header></header>", "Page header", "TAG", 9),
        CompletionItem("main", "<main></main>", "Main landmark", "TAG", 7),
        CompletionItem("footer", "<footer></footer>", "Footer landmark", "TAG", 9),
        CompletionItem("button", "<button></button>", "Interactive button", "TAG", 9),
        CompletionItem("input", "<input type=\"text\" />", "Form input", "TAG", 3),
        CompletionItem("span", "<span></span>", "Inline span", "TAG", 7),
        CompletionItem("h1", "<h1></h1>", "Heading 1", "TAG", 5),
        CompletionItem("h2", "<h2></h2>", "Heading 2", "TAG", 5),
        CompletionItem("p", "<p></p>", "Paragraph", "TAG", 4),
        CompletionItem("ul", "<ul>\n  <li></li>\n</ul>", "Unordered list", "TAG", 11),
        CompletionItem("a", "<a href=\"\"></a>", "Anchor link", "TAG", 6),
        CompletionItem("img", "<img src=\"\" alt=\"\" />", "Image element", "TAG", 11),
        CompletionItem("script", "<script src=\"\"></script>", "Script include", "TAG", 11),
        CompletionItem("link", "<link rel=\"stylesheet\" href=\"\" />", "Stylesheet link", "TAG", 4),
        CompletionItem("canvas", "<canvas id=\"stage\"></canvas>", "2D/WebGL Canvas", "TAG", 9),
        CompletionItem("class", "class=\"\"", "CSS class attribute", "ATTR", 1),
        CompletionItem("style", "style=\"\"", "Inline CSS attribute", "ATTR", 1)
    )

    private val CSS_COMPLETIONS = listOf(
        CompletionItem("display", "display: flex;", "Layout display mode", "PROP"),
        CompletionItem("background", "background: #141824;", "Background fill", "PROP"),
        CompletionItem("color", "color: #ffffff;", "Foreground text color", "PROP"),
        CompletionItem("padding", "padding: 16px;", "Inner spacing", "PROP"),
        CompletionItem("margin", "margin: 0 auto;", "Outer spacing", "PROP"),
        CompletionItem("border-radius", "border-radius: 12px;", "Corner rounding", "PROP"),
        CompletionItem("border", "border: 1px solid #334155;", "Element border", "PROP"),
        CompletionItem("justify-content", "justify-content: space-between;", "Flex main axis", "PROP"),
        CompletionItem("align-items", "align-items: center;", "Flex cross axis", "PROP"),
        CompletionItem("flex-direction", "flex-direction: column;", "Flex orientation", "PROP"),
        CompletionItem("grid-template-columns", "grid-template-columns: repeat(2, 1fr);", "Grid columns", "PROP"),
        CompletionItem("font-size", "font-size: 16px;", "Typography size", "PROP"),
        CompletionItem("font-weight", "font-weight: 600;", "Typography weight", "PROP"),
        CompletionItem("transition", "transition: all 0.2s ease;", "CSS transition", "PROP"),
        CompletionItem("box-shadow", "box-shadow: 0 8px 24px rgba(0,0,0,0.25);", "Drop shadow", "PROP"),
        CompletionItem("position", "position: relative;", "Positioning scheme", "PROP")
    )

    private val JS_COMPLETIONS = listOf(
        CompletionItem("console.log", "console.log()", "Log to JS console", "FN", 1),
        CompletionItem("console.error", "console.error()", "Log error", "FN", 1),
        CompletionItem("document.getElementById", "document.getElementById('')", "Select by ID", "DOM", 2),
        CompletionItem("document.querySelector", "document.querySelector('')", "Select by CSS", "DOM", 2),
        CompletionItem("addEventListener", "addEventListener('click', () => {\n  \n})", "Event handler", "DOM", 2),
        CompletionItem("function", "function name() {\n  \n}", "Function declaration", "KW", 2),
        CompletionItem("const", "const value = ", "Constant binding", "KW"),
        CompletionItem("async", "async function run() {\n  \n}", "Async function", "KW", 2),
        CompletionItem("fetch", "fetch('').then(r => r.json())", "HTTP Fetch API", "API", 22),
        CompletionItem("setTimeout", "setTimeout(() => {\n  \n}, 1000)", "Delayed timer", "API", 8),
        CompletionItem("setInterval", "setInterval(() => {\n  \n}, 1000)", "Repeating timer", "API", 8),
        CompletionItem("requestAnimationFrame", "requestAnimationFrame()", "60fps render loop", "API", 1),
        CompletionItem("useState", "const [state, setState] = useState()", "React state hook", "HOOK", 1),
        CompletionItem("useEffect", "useEffect(() => {\n  \n}, [])", "React effect hook", "HOOK", 6),
        CompletionItem("JSON.stringify", "JSON.stringify(, null, 2)", "Serialize JSON", "API", 10),
        CompletionItem("return", "return ", "Return statement", "KW")
    )

    private val JSON_COMPLETIONS = listOf(
        CompletionItem("name", "\"name\": \"\"", "Package/project name", "KEY", 1),
        CompletionItem("version", "\"version\": \"1.0.0\"", "Semver version", "KEY"),
        CompletionItem("scripts", "\"scripts\": {\n  \"start\": \"\"\n}", "NPM scripts", "KEY")
    )
}
