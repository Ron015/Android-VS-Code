package com.example.editor

import com.example.data.model.CodeLanguage
import com.example.data.model.CodeSnippet
import com.example.data.model.CompletionItem

data class LanguageSyntaxSpec(
    val keywords: Set<String> = emptySet(),
    val builtInTypes: Set<String> = emptySet(),
    val caseInsensitiveKeywords: Boolean = false,
    val supportsSlashComments: Boolean = true,
    val supportsBlockComments: Boolean = true,
    val supportsHashComments: Boolean = false,
    val supportsDashComments: Boolean = false,
    val supportsHtmlTags: Boolean = false,
    val supportsCssRules: Boolean = false,
    val supportsAnnotations: Boolean = false,
    val supportsPreprocessor: Boolean = false,
    val supportsDollarVars: Boolean = false,
    val supportsRustMacros: Boolean = false
)

object LanguageCatalog {

    private val syntaxSpecs: Map<CodeLanguage, LanguageSyntaxSpec> = mapOf(
        CodeLanguage.HTML to LanguageSyntaxSpec(supportsSlashComments = false, supportsBlockComments = false, supportsHtmlTags = true),
        CodeLanguage.XML to LanguageSyntaxSpec(supportsSlashComments = false, supportsBlockComments = false, supportsHtmlTags = true),
        CodeLanguage.SVG to LanguageSyntaxSpec(supportsSlashComments = false, supportsBlockComments = false, supportsHtmlTags = true),
        CodeLanguage.CSS to LanguageSyntaxSpec(supportsCssRules = true, supportsSlashComments = true, supportsBlockComments = true),
        CodeLanguage.SCSS to LanguageSyntaxSpec(
            keywords = setOf("@import", "@use", "@forward", "@mixin", "@include", "@extend", "@if", "@else", "@for", "@each", "@while", "@return", "@media", "@keyframes", "!important", "!default"),
            supportsCssRules = true,
            supportsDollarVars = true
        ),
        CodeLanguage.JAVASCRIPT to LanguageSyntaxSpec(
            keywords = setOf("async", "await", "break", "case", "catch", "class", "const", "continue", "debugger", "default", "delete", "do", "else", "export", "extends", "false", "finally", "for", "from", "function", "if", "import", "in", "instanceof", "let", "new", "null", "of", "return", "static", "super", "switch", "this", "throw", "true", "try", "typeof", "undefined", "var", "void", "while", "with", "yield"),
            builtInTypes = setOf("Array", "Object", "String", "Number", "Boolean", "Promise", "Map", "Set", "Date", "RegExp", "Error", "Math", "JSON", "Symbol", "BigInt", "HTMLElement", "Window", "Document", "console")
        ),
        CodeLanguage.TYPESCRIPT to LanguageSyntaxSpec(
            keywords = setOf("abstract", "as", "asserts", "async", "await", "break", "case", "catch", "class", "const", "continue", "debugger", "declare", "default", "delete", "do", "else", "enum", "export", "extends", "false", "finally", "for", "from", "function", "get", "if", "implements", "import", "in", "infer", "instanceof", "interface", "is", "keyof", "let", "module", "namespace", "never", "new", "null", "of", "override", "package", "private", "protected", "public", "readonly", "return", "satisfies", "set", "static", "super", "switch", "this", "throw", "true", "try", "type", "typeof", "undefined", "unique", "unknown", "var", "void", "while", "yield"),
            builtInTypes = setOf("string", "number", "boolean", "any", "unknown", "never", "void", "object", "Record", "Partial", "Required", "Readonly", "Pick", "Omit", "Promise", "Array", "Map", "Set"),
            supportsAnnotations = true
        ),
        CodeLanguage.JSX to LanguageSyntaxSpec(
            keywords = setOf("async", "await", "break", "case", "catch", "class", "const", "continue", "default", "else", "export", "extends", "false", "finally", "for", "from", "function", "if", "import", "in", "let", "new", "null", "of", "return", "static", "super", "switch", "this", "throw", "true", "try", "typeof", "undefined", "var", "while"),
            builtInTypes = setOf("React", "Fragment", "Component", "Promise", "Array", "Object", "Map", "Set"),
            supportsHtmlTags = true
        ),
        CodeLanguage.TSX to LanguageSyntaxSpec(
            keywords = setOf("as", "async", "await", "break", "case", "catch", "class", "const", "continue", "default", "else", "enum", "export", "extends", "false", "finally", "for", "from", "function", "if", "implements", "import", "in", "interface", "keyof", "let", "new", "null", "of", "private", "protected", "public", "readonly", "return", "static", "super", "switch", "this", "throw", "true", "try", "type", "typeof", "undefined", "void", "while"),
            builtInTypes = setOf("React", "FC", "ReactNode", "JSX", "string", "number", "boolean", "Promise", "Record", "Partial"),
            supportsHtmlTags = true
        ),
        CodeLanguage.VUE to LanguageSyntaxSpec(
            keywords = setOf("const", "let", "var", "function", "return", "import", "export", "default", "from", "if", "else", "for", "of", "in", "async", "await", "true", "false", "null", "ref", "reactive", "computed", "watch", "onMounted", "defineProps", "defineEmits"),
            supportsHtmlTags = true,
            supportsCssRules = true
        ),
        CodeLanguage.SVELTE to LanguageSyntaxSpec(
            keywords = setOf("const", "let", "var", "function", "return", "import", "export", "default", "from", "if", "else", "each", "await", "then", "catch", "true", "false", "null", "async", "onMount"),
            supportsHtmlTags = true,
            supportsCssRules = true
        ),
        CodeLanguage.PYTHON to LanguageSyntaxSpec(
            keywords = setOf("and", "as", "assert", "async", "await", "break", "case", "class", "continue", "def", "del", "elif", "else", "except", "False", "finally", "for", "from", "global", "if", "import", "in", "is", "lambda", "match", "None", "nonlocal", "not", "or", "pass", "raise", "return", "True", "try", "while", "with", "yield"),
            builtInTypes = setOf("int", "float", "str", "bool", "list", "dict", "set", "tuple", "bytes", "object", "type", "Exception", "ValueError", "TypeError", "KeyError", "Optional", "List", "Dict", "Any", "Self", "print", "len", "range", "enumerate", "zip"),
            supportsSlashComments = false,
            supportsBlockComments = false,
            supportsHashComments = true,
            supportsAnnotations = true
        ),
        CodeLanguage.JAVA to LanguageSyntaxSpec(
            keywords = setOf("abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class", "const", "continue", "default", "do", "double", "else", "enum", "extends", "false", "final", "finally", "float", "for", "if", "implements", "import", "instanceof", "int", "interface", "long", "native", "new", "null", "package", "private", "protected", "public", "record", "return", "sealed", "short", "static", "super", "switch", "synchronized", "this", "throw", "throws", "transient", "true", "try", "var", "void", "volatile", "while", "yield"),
            builtInTypes = setOf("String", "Integer", "Long", "Double", "Boolean", "Object", "List", "ArrayList", "Map", "HashMap", "Set", "Optional", "Stream", "System", "Math", "Exception", "RuntimeException", "Runnable", "Thread"),
            supportsAnnotations = true
        ),
        CodeLanguage.KOTLIN to LanguageSyntaxSpec(
            keywords = setOf("abstract", "actual", "annotation", "as", "break", "by", "catch", "class", "companion", "const", "constructor", "continue", "crossinline", "data", "do", "else", "enum", "expect", "external", "false", "final", "finally", "for", "fun", "if", "import", "in", "infix", "init", "inline", "inner", "interface", "internal", "is", "lateinit", "noinline", "null", "object", "open", "operator", "out", "override", "package", "private", "protected", "public", "reified", "return", "sealed", "super", "suspend", "tailrec", "this", "throw", "true", "try", "typealias", "val", "var", "vararg", "when", "where", "while"),
            builtInTypes = setOf("String", "Int", "Long", "Float", "Double", "Boolean", "Char", "Unit", "Any", "Nothing", "List", "MutableList", "Map", "MutableMap", "Set", "Flow", "StateFlow", "Result", "Pair", "Triple"),
            supportsAnnotations = true
        ),
        CodeLanguage.C to LanguageSyntaxSpec(
            keywords = setOf("auto", "break", "case", "char", "const", "continue", "default", "do", "double", "else", "enum", "extern", "float", "for", "goto", "if", "inline", "int", "long", "register", "restrict", "return", "short", "signed", "sizeof", "static", "struct", "switch", "typedef", "union", "unsigned", "void", "volatile", "while", "NULL", "true", "false"),
            builtInTypes = setOf("size_t", "int8_t", "int16_t", "int32_t", "int64_t", "uint8_t", "uint32_t", "uint64_t", "bool", "FILE", "ptrdiff_t"),
            supportsPreprocessor = true
        ),
        CodeLanguage.CPP to LanguageSyntaxSpec(
            keywords = setOf("alignas", "alignof", "auto", "bool", "break", "case", "catch", "char", "class", "co_await", "co_return", "co_yield", "concept", "const", "consteval", "constexpr", "constinit", "continue", "decltype", "default", "delete", "do", "double", "dynamic_cast", "else", "enum", "explicit", "export", "extern", "false", "float", "for", "friend", "goto", "if", "inline", "int", "long", "mutable", "namespace", "new", "noexcept", "nullptr", "operator", "override", "private", "protected", "public", "requires", "return", "short", "signed", "sizeof", "static", "static_cast", "struct", "switch", "template", "this", "throw", "true", "try", "typedef", "typename", "union", "unsigned", "using", "virtual", "void", "volatile", "while"),
            builtInTypes = setOf("std", "string", "vector", "map", "unordered_map", "set", "unique_ptr", "shared_ptr", "optional", "variant", "pair", "tuple", "size_t", "cout", "cin", "endl"),
            supportsPreprocessor = true
        ),
        CodeLanguage.CSHARP to LanguageSyntaxSpec(
            keywords = setOf("abstract", "as", "async", "await", "base", "bool", "break", "byte", "case", "catch", "char", "checked", "class", "const", "continue", "decimal", "default", "delegate", "do", "double", "else", "enum", "event", "explicit", "extern", "false", "finally", "fixed", "float", "for", "foreach", "goto", "if", "implicit", "in", "int", "interface", "internal", "is", "lock", "long", "namespace", "new", "null", "object", "operator", "out", "override", "params", "partial", "private", "protected", "public", "readonly", "record", "ref", "return", "sealed", "short", "sizeof", "static", "string", "struct", "switch", "this", "throw", "true", "try", "typeof", "uint", "ulong", "unchecked", "unsafe", "using", "var", "virtual", "void", "while", "yield"),
            builtInTypes = setOf("Console", "Task", "List", "Dictionary", "IEnumerable", "Action", "Func", "DateTime", "Guid", "Exception", "StringBuilder", "Math"),
            supportsPreprocessor = true
        ),
        CodeLanguage.GO to LanguageSyntaxSpec(
            keywords = setOf("break", "case", "chan", "const", "continue", "default", "defer", "else", "fallthrough", "for", "func", "go", "goto", "if", "import", "interface", "map", "package", "range", "return", "select", "struct", "switch", "type", "var", "true", "false", "nil", "iota"),
            builtInTypes = setOf("string", "int", "int8", "int16", "int32", "int64", "uint", "uint8", "uint32", "uint64", "float32", "float64", "bool", "byte", "rune", "error", "any", "fmt", "context", "http", "make", "append", "len", "cap", "panic", "recover")
        ),
        CodeLanguage.RUST to LanguageSyntaxSpec(
            keywords = setOf("as", "async", "await", "break", "const", "continue", "crate", "dyn", "else", "enum", "extern", "false", "fn", "for", "if", "impl", "in", "let", "loop", "match", "mod", "move", "mut", "pub", "ref", "return", "self", "Self", "static", "struct", "super", "trait", "true", "type", "unsafe", "use", "where", "while"),
            builtInTypes = setOf("i8", "i16", "i32", "i64", "i128", "isize", "u8", "u16", "u32", "u64", "u128", "usize", "f32", "f64", "bool", "char", "str", "String", "Vec", "Option", "Result", "Box", "Rc", "Arc", "HashMap", "Some", "None", "Ok", "Err"),
            supportsRustMacros = true
        ),
        CodeLanguage.SWIFT to LanguageSyntaxSpec(
            keywords = setOf("actor", "any", "as", "associatedtype", "async", "await", "break", "case", "catch", "class", "continue", "default", "defer", "deinit", "do", "else", "enum", "extension", "fallthrough", "false", "fileprivate", "for", "func", "guard", "if", "import", "in", "init", "inout", "internal", "is", "let", "mutating", "nil", "nonisolated", "open", "operator", "override", "private", "protocol", "public", "repeat", "rethrows", "return", "self", "Self", "some", "static", "struct", "subscript", "super", "switch", "throw", "throws", "true", "try", "typealias", "var", "where", "while"),
            builtInTypes = setOf("String", "Int", "Double", "Float", "Bool", "Array", "Dictionary", "Set", "Optional", "Result", "Task", "View", "State", "Binding", "ObservableObject", "print"),
            supportsAnnotations = true
        ),
        CodeLanguage.DART to LanguageSyntaxSpec(
            keywords = setOf("abstract", "as", "assert", "async", "await", "base", "break", "case", "catch", "class", "const", "continue", "covariant", "default", "deferred", "do", "dynamic", "else", "enum", "export", "extends", "extension", "external", "factory", "false", "final", "finally", "for", "Function", "get", "hide", "if", "implements", "import", "in", "interface", "is", "late", "library", "mixin", "new", "null", "on", "operator", "part", "required", "rethrow", "return", "sealed", "set", "show", "static", "super", "switch", "sync", "this", "throw", "true", "try", "typedef", "var", "void", "when", "while", "with", "yield"),
            builtInTypes = setOf("String", "int", "double", "num", "bool", "List", "Map", "Set", "Future", "Stream", "Widget", "BuildContext", "StatelessWidget", "StatefulWidget", "State", "print"),
            supportsAnnotations = true
        ),
        CodeLanguage.PHP to LanguageSyntaxSpec(
            keywords = setOf("abstract", "and", "array", "as", "break", "callable", "case", "catch", "class", "clone", "const", "continue", "declare", "default", "do", "echo", "else", "elseif", "empty", "enum", "extends", "false", "final", "finally", "fn", "for", "foreach", "function", "global", "if", "implements", "include", "include_once", "instanceof", "interface", "isset", "list", "match", "namespace", "new", "null", "or", "print", "private", "protected", "public", "readonly", "require", "require_once", "return", "static", "switch", "throw", "trait", "true", "try", "unset", "use", "var", "while", "yield"),
            builtInTypes = setOf("string", "int", "float", "bool", "void", "mixed", "object", "iterable", "PDO", "DateTime", "Exception", "stdClass"),
            supportsHashComments = true,
            supportsDollarVars = true
        ),
        CodeLanguage.RUBY to LanguageSyntaxSpec(
            keywords = setOf("alias", "and", "begin", "break", "case", "class", "def", "defined?", "do", "else", "elsif", "end", "ensure", "false", "for", "if", "in", "module", "next", "nil", "not", "or", "redo", "rescue", "retry", "return", "self", "super", "then", "true", "undef", "unless", "until", "when", "while", "yield", "require", "require_relative", "include", "extend", "attr_reader", "attr_writer", "attr_accessor", "puts", "print"),
            builtInTypes = setOf("String", "Integer", "Float", "Array", "Hash", "Symbol", "Struct", "Enumerable", "File", "Dir", "Time", "StandardError"),
            supportsSlashComments = false,
            supportsBlockComments = false,
            supportsHashComments = true
        ),
        CodeLanguage.SQL to LanguageSyntaxSpec(
            keywords = setOf("SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE", "TABLE", "ALTER", "DROP", "INDEX", "VIEW", "JOIN", "INNER", "LEFT", "RIGHT", "FULL", "OUTER", "ON", "AS", "GROUP", "BY", "HAVING", "ORDER", "ASC", "DESC", "LIMIT", "OFFSET", "DISTINCT", "UNION", "ALL", "AND", "OR", "NOT", "IN", "IS", "NULL", "LIKE", "ILIKE", "BETWEEN", "CASE", "WHEN", "THEN", "ELSE", "END", "PRIMARY", "KEY", "FOREIGN", "REFERENCES", "UNIQUE", "DEFAULT", "CHECK", "CONSTRAINT", "WITH", "RECURSIVE", "EXPLAIN", "BEGIN", "COMMIT", "ROLLBACK", "EXISTS", "TRUE", "FALSE"),
            builtInTypes = setOf("INT", "INTEGER", "BIGINT", "SMALLINT", "VARCHAR", "CHAR", "TEXT", "BOOLEAN", "BOOL", "DATE", "TIMESTAMP", "TIME", "DECIMAL", "NUMERIC", "FLOAT", "DOUBLE", "REAL", "JSON", "JSONB", "UUID", "BLOB", "SERIAL", "COUNT", "SUM", "AVG", "MIN", "MAX", "COALESCE"),
            caseInsensitiveKeywords = true,
            supportsSlashComments = false,
            supportsDashComments = true
        ),
        CodeLanguage.GRAPHQL to LanguageSyntaxSpec(
            keywords = setOf("query", "mutation", "subscription", "fragment", "on", "type", "interface", "union", "enum", "input", "scalar", "extend", "schema", "directive", "implements", "true", "false", "null"),
            builtInTypes = setOf("ID", "String", "Int", "Float", "Boolean"),
            supportsSlashComments = false,
            supportsBlockComments = false,
            supportsHashComments = true,
            supportsAnnotations = true,
            supportsDollarVars = true
        ),
        CodeLanguage.SHELL to LanguageSyntaxSpec(
            keywords = setOf("if", "then", "else", "elif", "fi", "for", "while", "until", "do", "done", "case", "esac", "in", "function", "return", "exit", "export", "local", "readonly", "unset", "source", "alias", "echo", "printf", "read", "cd", "pwd", "ls", "cp", "mv", "rm", "mkdir", "chmod", "chown", "grep", "sed", "awk", "find", "xargs", "curl", "wget", "tar", "git", "npm", "npx", "node", "python3", "docker", "true", "false"),
            supportsSlashComments = false,
            supportsBlockComments = false,
            supportsHashComments = true,
            supportsDollarVars = true
        ),
        CodeLanguage.POWERSHELL to LanguageSyntaxSpec(
            keywords = setOf("function", "param", "if", "elseif", "else", "switch", "foreach", "for", "while", "do", "until", "break", "continue", "return", "try", "catch", "finally", "throw", "class", "enum", "using", "begin", "process", "end", "Write-Host", "Write-Output", "Get-Item", "Get-ChildItem", "Set-Location", "Invoke-RestMethod"),
            caseInsensitiveKeywords = true,
            supportsSlashComments = false,
            supportsBlockComments = false,
            supportsHashComments = true,
            supportsDollarVars = true
        ),
        CodeLanguage.LUA to LanguageSyntaxSpec(
            keywords = setOf("and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in", "local", "nil", "not", "or", "repeat", "return", "then", "true", "until", "while"),
            builtInTypes = setOf("print", "pairs", "ipairs", "require", "table", "string", "math", "io", "os", "coroutine", "tonumber", "tostring", "type", "pcall", "xpcall"),
            supportsSlashComments = false,
            supportsBlockComments = false,
            supportsDashComments = true
        ),
        CodeLanguage.R to LanguageSyntaxSpec(
            keywords = setOf("if", "else", "repeat", "while", "function", "for", "in", "next", "break", "TRUE", "FALSE", "NULL", "Inf", "NaN", "NA", "library", "require", "return"),
            builtInTypes = setOf("c", "list", "data.frame", "matrix", "vector", "factor", "mean", "sum", "length", "nrow", "ncol", "summary", "print", "ggplot", "mutate", "filter", "select"),
            supportsSlashComments = false,
            supportsBlockComments = false,
            supportsHashComments = true
        ),
        CodeLanguage.SCALA to LanguageSyntaxSpec(
            keywords = setOf("abstract", "case", "catch", "class", "def", "do", "else", "enum", "export", "extends", "false", "final", "finally", "for", "given", "if", "implicit", "import", "lazy", "match", "new", "null", "object", "override", "package", "private", "protected", "return", "sealed", "super", "then", "this", "throw", "trait", "true", "try", "type", "using", "val", "var", "while", "with", "yield"),
            builtInTypes = setOf("String", "Int", "Long", "Double", "Boolean", "Unit", "Any", "Option", "Some", "None", "Either", "List", "Seq", "Map", "Set", "Future", "Try"),
            supportsAnnotations = true
        ),
        CodeLanguage.ELIXIR to LanguageSyntaxSpec(
            keywords = setOf("def", "defp", "defmodule", "defstruct", "defprotocol", "defimpl", "defmacro", "do", "end", "fn", "if", "else", "unless", "case", "cond", "with", "for", "in", "when", "try", "rescue", "catch", "after", "raise", "alias", "import", "require", "use", "true", "false", "nil", "and", "or", "not"),
            builtInTypes = setOf("Enum", "List", "Map", "Keyword", "String", "IO", "Kernel", "GenServer", "Task", "Agent", "Supervisor", "Stream", "File", "Path"),
            supportsSlashComments = false,
            supportsBlockComments = false,
            supportsHashComments = true,
            supportsAnnotations = true
        ),
        CodeLanguage.DOCKERFILE to LanguageSyntaxSpec(
            keywords = setOf("FROM", "RUN", "CMD", "LABEL", "MAINTAINER", "EXPOSE", "ENV", "ADD", "COPY", "ENTRYPOINT", "VOLUME", "USER", "WORKDIR", "ARG", "ONBUILD", "STOPSIGNAL", "HEALTHCHECK", "SHELL", "AS"),
            caseInsensitiveKeywords = true,
            supportsSlashComments = false,
            supportsBlockComments = false,
            supportsHashComments = true,
            supportsDollarVars = true
        ),
        CodeLanguage.MAKEFILE to LanguageSyntaxSpec(
            keywords = setOf("ifeq", "ifneq", "ifdef", "ifndef", "else", "endif", "include", "define", "endef", "export", "unexport", "override", ".PHONY", ".DEFAULT_GOAL"),
            supportsSlashComments = false,
            supportsBlockComments = false,
            supportsHashComments = true,
            supportsDollarVars = true
        )
    )

    fun specFor(language: CodeLanguage): LanguageSyntaxSpec =
        syntaxSpecs[language] ?: LanguageSyntaxSpec(supportsSlashComments = false, supportsBlockComments = false)

    fun completionsFor(language: CodeLanguage): List<CompletionItem> =
        languageCompletions[language] ?: emptyList()

    val builtInSnippets: List<CodeSnippet> = listOf(
        CodeSnippet("builtin_html5", "!", "HTML5 Document Boilerplate", CodeLanguage.HTML,
            "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"UTF-8\" />\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\" />\n  <title>Document</title>\n</head>\n<body>\n  \n</body>\n</html>"),
        CodeSnippet("builtin_html_card", "card", "Responsive Card Component", CodeLanguage.HTML,
            "<article class=\"card\">\n  <h2>Card Title</h2>\n  <p>Description text goes here.</p>\n  <button class=\"btn\">Action</button>\n</article>"),
        CodeSnippet("builtin_css_flex", "flexc", "Flexbox Center Layout", CodeLanguage.CSS,
            "display: flex;\nalign-items: center;\njustify-content: center;\ngap: 12px;"),
        CodeSnippet("builtin_css_grid", "grid2", "Responsive Grid Layout", CodeLanguage.CSS,
            "display: grid;\ngrid-template-columns: repeat(auto-fit, minmax(220px, 1fr));\ngap: 16px;"),
        CodeSnippet("builtin_js_fetch", "fetchjson", "Async Fetch JSON Request", CodeLanguage.JAVASCRIPT,
            "async function loadData(url) {\n  try {\n    const res = await fetch(url);\n    const data = await res.json();\n    console.log(data);\n    return data;\n  } catch (err) {\n    console.error('Fetch failed:', err);\n  }\n}"),
        CodeSnippet("builtin_js_listener", "ael", "DOM addEventListener", CodeLanguage.JAVASCRIPT,
            "document.querySelector('#btn').addEventListener('click', (event) => {\n  console.log('Clicked!', event);\n});"),
        CodeSnippet("builtin_react_comp", "rfc", "React Functional Component", CodeLanguage.JSX,
            "function Component() {\n  const [value, setValue] = React.useState(0);\n  return (\n    <div>\n      <h2>Count: {value}</h2>\n      <button onClick={() => setValue(v => v + 1)}>Increment</button>\n    </div>\n  );\n}"),
        CodeSnippet("builtin_ts_iface", "iface", "TypeScript Interface", CodeLanguage.TYPESCRIPT,
            "interface Item {\n  id: string;\n  title: string;\n  createdAt: number;\n}"),
        CodeSnippet("builtin_py_main", "pymain", "Python Main Entrypoint", CodeLanguage.PYTHON,
            "def main() -> None:\n    print(\"Hello from Python\")\n\nif __name__ == \"__main__\":\n    main()"),
        CodeSnippet("builtin_py_class", "pyclass", "Python Dataclass", CodeLanguage.PYTHON,
            "from dataclasses import dataclass\n\n@dataclass\nclass Item:\n    id: int\n    name: str"),
        CodeSnippet("builtin_kt_main", "ktmain", "Kotlin Data Class + Main", CodeLanguage.KOTLIN,
            "data class User(val id: String, val name: String)\n\nfun main() {\n    println(User(\"1\", \"Spck\"))\n}"),
        CodeSnippet("builtin_java_main", "psvm", "Java Main Class", CodeLanguage.JAVA,
            "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hello, Java!\");\n    }\n}"),
        CodeSnippet("builtin_cpp_main", "cppmain", "C++ Main Boilerplate", CodeLanguage.CPP,
            "#include <iostream>\n#include <vector>\n\nint main() {\n    std::cout << \"Hello, C++!\" << std::endl;\n    return 0;\n}"),
        CodeLanguage.C.let {
            CodeSnippet("builtin_c_main", "cmain", "C Main Boilerplate", it,
                "#include <stdio.h>\n\nint main(void) {\n    printf(\"Hello, C!\\n\");\n    return 0;\n}")
        },
        CodeSnippet("builtin_cs_main", "csclass", "C# Record & Async Method", CodeLanguage.CSHARP,
            "public record Item(int Id, string Title);\n\npublic async Task RunAsync() {\n    Console.WriteLine(\"Ready\");\n}"),
        CodeSnippet("builtin_go_main", "gomain", "Go HTTP Server / Main", CodeLanguage.GO,
            "package main\n\nimport \"fmt\"\n\nfunc main() {\n\tfmt.Println(\"Hello, Go!\")\n}"),
        CodeSnippet("builtin_rs_main", "rsmain", "Rust Main + Struct", CodeLanguage.RUST,
            "#[derive(Debug)]\nstruct App {\n    name: String,\n}\n\nfn main() {\n    let app = App { name: String::from(\"Spck\") };\n    println!(\"{:?}\", app);\n}"),
        CodeSnippet("builtin_swift_view", "swview", "SwiftUI View Struct", CodeLanguage.SWIFT,
            "import SwiftUI\n\nstruct ContentView: View {\n    var body: some View {\n        Text(\"Hello, Swift!\")\n    }\n}"),
        CodeSnippet("builtin_dart_widget", "stless", "Flutter StatelessWidget", CodeLanguage.DART,
            "class MyWidget extends StatelessWidget {\n  const MyWidget({super.key});\n\n  @override\n  Widget build(BuildContext context) {\n    return const Text('Hello, Dart!');\n  }\n}"),
        CodeSnippet("builtin_php_class", "phpcls", "PHP 8 Class", CodeLanguage.PHP,
            "<?php\n\nclass Service {\n    public function __construct(private string \$name) {}\n\n    public function greet(): string {\n        return \"Hello, {\$this->name}\";\n    }\n}"),
        CodeSnippet("builtin_rb_class", "rbcls", "Ruby Class", CodeLanguage.RUBY,
            "class Service\n  def initialize(name)\n    @name = name\n  end\n\n  def greet\n    puts \"Hello, #{@name}\"\n  end\nend"),
        CodeSnippet("builtin_sql_select", "sel", "SQL Filtered Select Query", CodeLanguage.SQL,
            "SELECT id, name, created_at\nFROM users\nWHERE active = TRUE\nORDER BY created_at DESC\nLIMIT 20;"),
        CodeSnippet("builtin_sh_script", "bash", "Bash Strict Script Header", CodeLanguage.SHELL,
            "#!/usr/bin/env bash\nset -euo pipefail\n\necho \"Running script...\""),
        CodeSnippet("builtin_docker_node", "docknode", "Node.js Dockerfile", CodeLanguage.DOCKERFILE,
            "FROM node:20-alpine\nWORKDIR /app\nCOPY package*.json ./\nRUN npm ci\nCOPY . .\nEXPOSE 3000\nCMD [\"npm\", \"start\"]"),
        CodeSnippet("builtin_vue_sfc", "vbase", "Vue 3 Single File Component", CodeLanguage.VUE,
            "<script setup>\nimport { ref } from 'vue'\nconst count = ref(0)\n</script>\n\n<template>\n  <button @click=\"count++\">Count: {{ count }}</button>\n</template>\n\n<style scoped>\nbutton { padding: 8px 16px; }\n</style>")
    )

    private val htmlItems = listOf(
        CompletionItem("div", "<div></div>", "HTML container", "TAG", 6),
        CompletionItem("section", "<section></section>", "Semantic section", "TAG", 10),
        CompletionItem("article", "<article></article>", "Self-contained article", "TAG", 10),
        CompletionItem("header", "<header></header>", "Page header", "TAG", 9),
        CompletionItem("nav", "<nav></nav>", "Navigation bar", "TAG", 6),
        CompletionItem("main", "<main></main>", "Main landmark", "TAG", 7),
        CompletionItem("footer", "<footer></footer>", "Footer landmark", "TAG", 9),
        CompletionItem("button", "<button type=\"button\"></button>", "Interactive button", "TAG", 9),
        CompletionItem("form", "<form action=\"\" method=\"post\">\n  \n</form>", "HTML form", "TAG", 8),
        CompletionItem("input", "<input type=\"text\" placeholder=\"\" />", "Form input", "TAG", 4),
        CompletionItem("textarea", "<textarea rows=\"4\"></textarea>", "Multiline input", "TAG", 11),
        CompletionItem("select", "<select>\n  <option value=\"\"></option>\n</select>", "Dropdown select", "TAG", 20),
        CompletionItem("label", "<label for=\"\"></label>", "Input label", "TAG", 8),
        CompletionItem("span", "<span></span>", "Inline span", "TAG", 7),
        CompletionItem("h1", "<h1></h1>", "Heading 1", "TAG", 5),
        CompletionItem("h2", "<h2></h2>", "Heading 2", "TAG", 5),
        CompletionItem("h3", "<h3></h3>", "Heading 3", "TAG", 5),
        CompletionItem("p", "<p></p>", "Paragraph", "TAG", 4),
        CompletionItem("ul", "<ul>\n  <li></li>\n</ul>", "Unordered list", "TAG", 11),
        CompletionItem("ol", "<ol>\n  <li></li>\n</ol>", "Ordered list", "TAG", 11),
        CompletionItem("li", "<li></li>", "List item", "TAG", 5),
        CompletionItem("table", "<table>\n  <thead><tr><th></th></tr></thead>\n  <tbody><tr><td></td></tr></tbody>\n</table>", "HTML table", "TAG", 0),
        CompletionItem("a", "<a href=\"\"></a>", "Anchor link", "TAG", 6),
        CompletionItem("img", "<img src=\"\" alt=\"\" />", "Image element", "TAG", 11),
        CompletionItem("video", "<video controls src=\"\"></video>", "Video player", "TAG", 10),
        CompletionItem("script", "<script src=\"\"></script>", "Script include", "TAG", 11),
        CompletionItem("link", "<link rel=\"stylesheet\" href=\"\" />", "Stylesheet link", "TAG", 4),
        CompletionItem("style", "<style>\n  \n</style>", "Embedded CSS", "TAG", 9),
        CompletionItem("canvas", "<canvas id=\"stage\"></canvas>", "2D/WebGL Canvas", "TAG", 9),
        CompletionItem("class", "class=\"\"", "CSS class attribute", "ATTR", 1),
        CompletionItem("id", "id=\"\"", "Element ID attribute", "ATTR", 1),
        CompletionItem("placeholder", "placeholder=\"\"", "Input hint", "ATTR", 1),
        CompletionItem("onclick", "onclick=\"\"", "Click handler", "ATTR", 1)
    )

    private val cssItems = listOf(
        CompletionItem("display", "display: flex;", "Layout display mode", "PROP"),
        CompletionItem("background", "background: #141824;", "Background fill", "PROP"),
        CompletionItem("background-color", "background-color: transparent;", "Background color", "PROP"),
        CompletionItem("color", "color: #ffffff;", "Foreground text color", "PROP"),
        CompletionItem("padding", "padding: 16px;", "Inner spacing", "PROP"),
        CompletionItem("margin", "margin: 0 auto;", "Outer spacing", "PROP"),
        CompletionItem("width", "width: 100%;", "Element width", "PROP"),
        CompletionItem("height", "height: 100%;", "Element height", "PROP"),
        CompletionItem("max-width", "max-width: 1200px;", "Maximum width", "PROP"),
        CompletionItem("gap", "gap: 12px;", "Flex/Grid gap", "PROP"),
        CompletionItem("border-radius", "border-radius: 12px;", "Corner rounding", "PROP"),
        CompletionItem("border", "border: 1px solid #334155;", "Element border", "PROP"),
        CompletionItem("justify-content", "justify-content: space-between;", "Flex main axis", "PROP"),
        CompletionItem("align-items", "align-items: center;", "Flex cross axis", "PROP"),
        CompletionItem("flex-direction", "flex-direction: column;", "Flex orientation", "PROP"),
        CompletionItem("flex-wrap", "flex-wrap: wrap;", "Flex line wrapping", "PROP"),
        CompletionItem("grid-template-columns", "grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));", "Grid columns", "PROP"),
        CompletionItem("font-family", "font-family: system-ui, sans-serif;", "Font stack", "PROP"),
        CompletionItem("font-size", "font-size: 16px;", "Typography size", "PROP"),
        CompletionItem("font-weight", "font-weight: 600;", "Typography weight", "PROP"),
        CompletionItem("line-height", "line-height: 1.5;", "Line height", "PROP"),
        CompletionItem("text-align", "text-align: center;", "Text alignment", "PROP"),
        CompletionItem("transition", "transition: all 0.2s ease;", "CSS transition", "PROP"),
        CompletionItem("transform", "transform: translateY(-2px);", "2D/3D transform", "PROP"),
        CompletionItem("box-shadow", "box-shadow: 0 8px 24px rgba(0, 0, 0, 0.25);", "Drop shadow", "PROP"),
        CompletionItem("position", "position: relative;", "Positioning scheme", "PROP"),
        CompletionItem("z-index", "z-index: 10;", "Stack order", "PROP"),
        CompletionItem("overflow", "overflow: hidden;", "Overflow handling", "PROP"),
        CompletionItem("cursor", "cursor: pointer;", "Pointer cursor", "PROP"),
        CompletionItem("@media", "@media (max-width: 768px) {\n  \n}", "Responsive media query", "AT", 2),
        CompletionItem("@keyframes", "@keyframes fadeIn {\n  from { opacity: 0; }\n  to { opacity: 1; }\n}", "CSS animation", "AT")
    )

    private val jsItems = listOf(
        CompletionItem("console.log", "console.log()", "Log to console", "FN", 1),
        CompletionItem("console.error", "console.error()", "Log error", "FN", 1),
        CompletionItem("console.table", "console.table()", "Tabular console log", "FN", 1),
        CompletionItem("document.getElementById", "document.getElementById('')", "Select by ID", "DOM", 2),
        CompletionItem("document.querySelector", "document.querySelector('')", "Select by CSS", "DOM", 2),
        CompletionItem("document.querySelectorAll", "document.querySelectorAll('')", "Select all matching", "DOM", 2),
        CompletionItem("document.createElement", "document.createElement('')", "Create DOM node", "DOM", 2),
        CompletionItem("addEventListener", "addEventListener('click', (e) => {\n  \n})", "Event listener", "DOM", 2),
        CompletionItem("function", "function name() {\n  \n}", "Function declaration", "KW", 2),
        CompletionItem("const", "const value = ", "Constant binding", "KW"),
        CompletionItem("let", "let value = ", "Mutable binding", "KW"),
        CompletionItem("async", "async function run() {\n  \n}", "Async function", "KW", 2),
        CompletionItem("await", "await ", "Await Promise", "KW"),
        CompletionItem("fetch", "fetch('').then(r => r.json())", "HTTP Fetch API", "API", 22),
        CompletionItem("Promise", "new Promise((resolve, reject) => {\n  \n})", "Create Promise", "TYPE", 2),
        CompletionItem("setTimeout", "setTimeout(() => {\n  \n}, 1000)", "Delayed timer", "API", 8),
        CompletionItem("setInterval", "setInterval(() => {\n  \n}, 1000)", "Repeating timer", "API", 8),
        CompletionItem("requestAnimationFrame", "requestAnimationFrame()", "60fps render loop", "API", 1),
        CompletionItem("localStorage.setItem", "localStorage.setItem('key', 'value')", "Store locally", "API"),
        CompletionItem("localStorage.getItem", "localStorage.getItem('key')", "Read storage", "API"),
        CompletionItem("JSON.stringify", "JSON.stringify(, null, 2)", "Serialize JSON", "API", 10),
        CompletionItem("JSON.parse", "JSON.parse()", "Parse JSON string", "API", 1),
        CompletionItem("try", "try {\n  \n} catch (err) {\n  console.error(err);\n}", "Try/Catch block", "KW", 36),
        CompletionItem("class", "class Name {\n  constructor() {\n    \n  }\n}", "ES6 Class", "KW", 7),
        CompletionItem("import", "import { } from ''", "ES module import", "KW", 1),
        CompletionItem("export", "export default ", "ES module export", "KW"),
        CompletionItem("map", "map((item) => )", "Array map transform", "FN", 1),
        CompletionItem("filter", "filter((item) => )", "Array filter", "FN", 1),
        CompletionItem("reduce", "reduce((acc, item) => acc + item, 0)", "Array reduce", "FN"),
        CompletionItem("useState", "const [state, setState] = useState()", "React state hook", "HOOK", 1),
        CompletionItem("useEffect", "useEffect(() => {\n  \n}, [])", "React effect hook", "HOOK", 6),
        CompletionItem("useMemo", "useMemo(() => , [])", "React memo hook", "HOOK", 5),
        CompletionItem("useCallback", "useCallback(() => {\n  \n}, [])", "React callback hook", "HOOK", 6),
        CompletionItem("useRef", "const ref = useRef(null)", "React ref hook", "HOOK")
    )

    private val tsExtraItems = listOf(
        CompletionItem("interface", "interface Name {\n  id: string;\n}", "TS interface", "KW", 2),
        CompletionItem("type", "type Alias = ", "TS type alias", "KW"),
        CompletionItem("enum", "enum Status {\n  Active,\n  Done\n}", "TS enum", "KW"),
        CompletionItem("Record", "Record<string, unknown>", "TS Record utility", "TYPE"),
        CompletionItem("Partial", "Partial<>", "TS Partial utility", "TYPE", 1),
        CompletionItem("readonly", "readonly ", "Readonly modifier", "KW")
    )

    private val languageCompletions: Map<CodeLanguage, List<CompletionItem>> = mapOf(
        CodeLanguage.HTML to htmlItems,
        CodeLanguage.XML to listOf(
            CompletionItem("xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>", "XML declaration", "TAG"),
            CompletionItem("item", "<item></item>", "XML item node", "TAG", 7),
            CompletionItem("resources", "<resources>\n  \n</resources>", "Android resources", "TAG", 13)
        ),
        CodeLanguage.SVG to listOf(
            CompletionItem("svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 100 100\">\n  \n</svg>", "SVG root", "TAG", 7),
            CompletionItem("rect", "<rect x=\"0\" y=\"0\" width=\"100\" height=\"100\" rx=\"12\" fill=\"#38bdf8\" />", "Rectangle", "TAG"),
            CompletionItem("circle", "<circle cx=\"50\" cy=\"50\" r=\"40\" fill=\"#818cf8\" />", "Circle", "TAG"),
            CompletionItem("path", "<path d=\"M10 10 L90 90\" stroke=\"#fff\" stroke-width=\"4\" fill=\"none\" />", "Vector path", "TAG"),
            CompletionItem("linearGradient", "<linearGradient id=\"g\" x1=\"0%\" y1=\"0%\" x2=\"100%\" y2=\"100%\">\n  <stop offset=\"0%\" stop-color=\"#38bdf8\" />\n  <stop offset=\"100%\" stop-color=\"#818cf8\" />\n</linearGradient>", "SVG gradient", "TAG"),
            CompletionItem("animateTransform", "<animateTransform attributeName=\"transform\" type=\"rotate\" from=\"0 50 50\" to=\"360 50 50\" dur=\"8s\" repeatCount=\"indefinite\" />", "SVG rotation", "TAG")
        ),
        CodeLanguage.CSS to cssItems,
        CodeLanguage.SCSS to cssItems + listOf(
            CompletionItem("@mixin", "@mixin name() {\n  \n}", "SCSS Mixin", "AT", 2),
            CompletionItem("@include", "@include ;", "Include Mixin", "AT", 1),
            CompletionItem("@use", "@use '' as *;", "SCSS Module Use", "AT", 7),
            CompletionItem("@each", "@each \$item in \$list {\n  \n}", "SCSS Loop", "AT", 2)
        ),
        CodeLanguage.JAVASCRIPT to jsItems,
        CodeLanguage.TYPESCRIPT to jsItems + tsExtraItems,
        CodeLanguage.JSX to jsItems + htmlItems.take(18),
        CodeLanguage.TSX to jsItems + tsExtraItems + htmlItems.take(18),
        CodeLanguage.VUE to htmlItems.take(14) + listOf(
            CompletionItem("ref", "const value = ref()", "Vue reactive ref", "VUE", 1),
            CompletionItem("reactive", "const state = reactive({\n  \n})", "Vue reactive object", "VUE", 2),
            CompletionItem("computed", "const derived = computed(() => )", "Vue computed prop", "VUE", 1),
            CompletionItem("watch", "watch(source, (newVal, oldVal) => {\n  \n})", "Vue watcher", "VUE", 2),
            CompletionItem("onMounted", "onMounted(() => {\n  \n})", "Lifecycle hook", "VUE", 2),
            CompletionItem("v-for", "v-for=\"item in items\" :key=\"item.id\"", "Vue list directive", "ATTR"),
            CompletionItem("v-if", "v-if=\"\"", "Vue conditional", "ATTR", 1),
            CompletionItem("v-model", "v-model=\"\"", "Two-way binding", "ATTR", 1)
        ),
        CodeLanguage.SVELTE to htmlItems.take(14) + listOf(
            CompletionItem("#each", "{#each items as item}\n  \n{/each}", "Svelte each block", "SVLT", 8),
            CompletionItem("#if", "{#if condition}\n  \n{/if}", "Svelte if block", "SVLT", 6),
            CompletionItem("onMount", "onMount(() => {\n  \n});", "Svelte mount hook", "SVLT", 3),
            CompletionItem("bind:value", "bind:value={}", "Two-way binding", "ATTR", 1)
        ),
        CodeLanguage.JSON to listOf(
            CompletionItem("name", "\"name\": \"\"", "Project/package name", "KEY", 1),
            CompletionItem("version", "\"version\": \"1.0.0\"", "Semver version", "KEY"),
            CompletionItem("scripts", "\"scripts\": {\n  \"dev\": \"\",\n  \"build\": \"\"\n}", "NPM scripts", "KEY"),
            CompletionItem("dependencies", "\"dependencies\": {\n  \n}", "Dependencies block", "KEY", 2),
            CompletionItem("compilerOptions", "\"compilerOptions\": {\n  \"target\": \"ES2020\",\n  \"strict\": true\n}", "TS compiler config", "KEY")
        ),
        CodeLanguage.MARKDOWN to listOf(
            CompletionItem("#", "# Heading 1", "H1 title", "MD"),
            CompletionItem("##", "## Heading 2", "H2 section", "MD"),
            CompletionItem("```", "```javascript\n\n```", "Fenced code block", "MD", 4),
            CompletionItem("link", "[label](https://)", "Markdown hyperlink", "MD", 1),
            CompletionItem("table", "| Column A | Column B |\n| --- | --- |\n| Value 1 | Value 2 |", "Markdown table", "MD"),
            CompletionItem("task", "- [ ] Task item", "Checklist item", "MD")
        ),
        CodeLanguage.YAML to listOf(
            CompletionItem("name", "name: ", "YAML name field", "KEY"),
            CompletionItem("version", "version: \"1.0.0\"", "Version field", "KEY"),
            CompletionItem("services", "services:\n  app:\n    image: ", "Compose services", "KEY"),
            CompletionItem("jobs", "jobs:\n  build:\n    runs-on: ubuntu-latest\n    steps:\n      - uses: actions/checkout@v4", "GitHub Actions job", "KEY"),
            CompletionItem("env", "env:\n  NODE_ENV: production", "Environment variables", "KEY")
        ),
        CodeLanguage.TOML to listOf(
            CompletionItem("[package]", "[package]\nname = \"app\"\nversion = \"0.1.0\"\nedition = \"2021\"", "Cargo package section", "SEC"),
            CompletionItem("[dependencies]", "[dependencies]\n", "Dependencies section", "SEC"),
            CompletionItem("[tool]", "[tool.project]\nname = \"\"", "PyProject tool section", "SEC", 1)
        ),
        CodeLanguage.INI to listOf(
            CompletionItem("PORT", "PORT=3000", "Server port", "ENV"),
            CompletionItem("NODE_ENV", "NODE_ENV=development", "Node environment", "ENV"),
            CompletionItem("DATABASE_URL", "DATABASE_URL=", "DB connection string", "ENV")
        ),
        CodeLanguage.PYTHON to listOf(
            CompletionItem("def", "def function_name(arg):\n    pass", "Function definition", "KW"),
            CompletionItem("async def", "async def fetch_data():\n    return None", "Async coroutine", "KW"),
            CompletionItem("class", "class MyClass:\n    def __init__(self):\n        pass", "Python class", "KW"),
            CompletionItem("ifmain", "if __name__ == \"__main__\":\n    main()", "Entry point guard", "SNIP"),
            CompletionItem("for", "for item in items:\n    ", "For loop", "KW"),
            CompletionItem("with", "with open('file.txt', 'r', encoding='utf-8') as f:\n    data = f.read()", "Context manager", "KW"),
            CompletionItem("try", "try:\n    \nexcept Exception as e:\n    print(e)", "Try/except block", "KW", 34),
            CompletionItem("print", "print(f\"\")", "Formatted print", "FN", 2),
            CompletionItem("import", "import ", "Import module", "KW"),
            CompletionItem("from", "from  import ", "Import symbol", "KW", 8),
            CompletionItem("lambda", "lambda x: x", "Anonymous lambda", "KW"),
            CompletionItem("enumerate", "enumerate()", "Index + value iterator", "FN", 1),
            CompletionItem("range", "range()", "Integer sequence", "FN", 1),
            CompletionItem("@dataclass", "@dataclass\nclass Model:\n    id: int", "Dataclass decorator", "DEC"),
            CompletionItem("listcomp", "[x for x in items]", "List comprehension", "SNIP")
        ),
        CodeLanguage.JAVA to listOf(
            CompletionItem("public class", "public class Main {\n    \n}", "Public class", "KW", 2),
            CompletionItem("main", "public static void main(String[] args) {\n    \n}", "Main entrypoint", "SNIP", 2),
            CompletionItem("sout", "System.out.println();", "Print line", "FN", 2),
            CompletionItem("for", "for (int i = 0; i < n; i++) {\n    \n}", "Indexed for loop", "KW", 2),
            CompletionItem("foreach", "for (var item : items) {\n    \n}", "Enhanced for loop", "KW", 2),
            CompletionItem("try", "try {\n    \n} catch (Exception e) {\n    e.printStackTrace();\n}", "Try/catch block", "KW", 49),
            CompletionItem("ArrayList", "List<String> list = new ArrayList<>();", "ArrayList declaration", "TYPE"),
            CompletionItem("HashMap", "Map<String, Object> map = new HashMap<>();", "HashMap declaration", "TYPE"),
            CompletionItem("record", "public record Item(int id, String name) {}", "Java record", "KW"),
            CompletionItem("@Override", "@Override\n", "Override annotation", "DEC")
        ),
        CodeLanguage.KOTLIN to listOf(
            CompletionItem("fun", "fun name() {\n    \n}", "Function declaration", "KW", 2),
            CompletionItem("suspend fun", "suspend fun load() {\n    \n}", "Coroutine function", "KW", 2),
            CompletionItem("data class", "data class Item(val id: String, val title: String)", "Kotlin data class", "KW"),
            CompletionItem("sealed interface", "sealed interface UiState {\n    data object Loading : UiState\n}", "Sealed hierarchy", "KW"),
            CompletionItem("when", "when (value) {\n    else -> Unit\n}", "When expression", "KW"),
            CompletionItem("println", "println()", "Print line", "FN", 1),
            CompletionItem("val", "val name = ", "Immutable variable", "KW"),
            CompletionItem("var", "var name = ", "Mutable variable", "KW"),
            CompletionItem("MutableStateFlow", "MutableStateFlow()", "Coroutines StateFlow", "TYPE", 1),
            CompletionItem("listOf", "listOf()", "Immutable list", "FN", 1),
            CompletionItem("mapOf", "mapOf()", "Immutable map", "FN", 1),
            CompletionItem("@Composable", "@Composable\nfun Screen() {\n    \n}", "Jetpack Compose UI", "DEC", 2)
        ),
        CodeLanguage.C to listOf(
            CompletionItem("#include", "#include <stdio.h>", "Include header", "PREP"),
            CompletionItem("#define", "#define MAX_SIZE 100", "Macro constant", "PREP"),
            CompletionItem("printf", "printf(\"%s\\n\", );", "Formatted stdout", "FN", 2),
            CompletionItem("scanf", "scanf(\"%d\", &value);", "Read stdin", "FN"),
            CompletionItem("malloc", "malloc(sizeof(int) * n)", "Heap allocation", "FN"),
            CompletionItem("struct", "typedef struct {\n    int id;\n} Item;", "Typedef struct", "KW"),
            CompletionItem("for", "for (int i = 0; i < n; i++) {\n    \n}", "For loop", "KW", 2),
            CompletionItem("switch", "switch (val) {\n    case 0:\n        break;\n    default:\n        break;\n}", "Switch statement", "KW")
        ),
        CodeLanguage.CPP to listOf(
            CompletionItem("#include", "#include <iostream>", "Include STL header", "PREP"),
            CompletionItem("std::cout", "std::cout <<  << std::endl;", "Standard output", "API", 14),
            CompletionItem("std::vector", "std::vector<int> items;", "Dynamic array", "TYPE"),
            CompletionItem("std::string", "std::string text = \"\";", "STL string", "TYPE", 2),
            CompletionItem("std::unordered_map", "std::unordered_map<std::string, int> map;", "Hash map", "TYPE"),
            CompletionItem("std::unique_ptr", "std::make_unique<>()", "Smart pointer", "TYPE", 3),
            CompletionItem("class", "class MyClass {\npublic:\n    MyClass() = default;\nprivate:\n    \n};", "C++ class", "KW", 3),
            CompletionItem("template", "template <typename T>\n", "Generic template", "KW"),
            CompletionItem("for", "for (const auto& item : items) {\n    \n}", "Range-based for", "KW", 2),
            CompletionItem("namespace", "namespace app {\n\n}", "Namespace block", "KW", 2)
        ),
        CodeLanguage.CSHARP to listOf(
            CompletionItem("Console.WriteLine", "Console.WriteLine();", "Write to console", "FN", 2),
            CompletionItem("public class", "public class Service\n{\n    \n}", "Public class", "KW", 2),
            CompletionItem("async Task", "public async Task RunAsync()\n{\n    await Task.CompletedTask;\n}", "Async Task method", "KW"),
            CompletionItem("foreach", "foreach (var item in items)\n{\n    \n}", "Foreach loop", "KW", 2),
            CompletionItem("record", "public record Model(int Id, string Name);", "C# record", "KW"),
            CompletionItem("List", "var list = new List<string>();", "Generic List", "TYPE"),
            CompletionItem("Dictionary", "var dict = new Dictionary<string, object>();", "Generic Dictionary", "TYPE"),
            CompletionItem("using", "using System;\n", "Namespace import", "KW")
        ),
        CodeLanguage.GO to listOf(
            CompletionItem("func", "func name() error {\n\treturn nil\n}", "Function declaration", "KW"),
            CompletionItem("fmt.Println", "fmt.Println()", "Print line", "FN", 1),
            CompletionItem("fmt.Printf", "fmt.Printf(\"%v\\n\", )", "Formatted print", "FN", 1),
            CompletionItem("iferr", "if err != nil {\n\treturn err\n}", "Idiomatic error check", "SNIP"),
            CompletionItem("struct", "type Item struct {\n\tID string `json:\"id\"`\n}", "Go struct with tag", "KW"),
            CompletionItem("interface", "type Runner interface {\n\tRun() error\n}", "Go interface", "KW"),
            CompletionItem("forr", "for i, v := range items {\n\t\n}", "For-range loop", "KW", 2),
            CompletionItem("go", "go func() {\n\t\n}()", "Launch goroutine", "KW", 4),
            CompletionItem("defer", "defer ", "Defer cleanup", "KW"),
            CompletionItem("make", "make([]string, 0)", "Allocate slice/map/chan", "FN")
        ),
        CodeLanguage.RUST to listOf(
            CompletionItem("fn", "fn name() {\n    \n}", "Rust function", "KW", 2),
            CompletionItem("println!", "println!(\"{}\", );", "Print macro", "MAC", 2),
            CompletionItem("format!", "format!(\"{}\", )", "Format macro", "MAC", 1),
            CompletionItem("vec!", "vec![]", "Vec literal macro", "MAC", 1),
            CompletionItem("struct", "#[derive(Debug, Clone)]\nstruct Item {\n    id: u64,\n}", "Rust struct", "KW"),
            CompletionItem("impl", "impl Item {\n    pub fn new() -> Self {\n        \n    }\n}", "Implementation block", "KW", 7),
            CompletionItem("match", "match value {\n    Some(v) => v,\n    None => todo!(),\n}", "Pattern match", "KW"),
            CompletionItem("enum", "enum Status {\n    Active,\n    Done,\n}", "Rust enum", "KW"),
            CompletionItem("Result", "Result<T, Box<dyn std::error::Error>>", "Result return type", "TYPE"),
            CompletionItem("Option", "Option<>", "Optional type", "TYPE", 1),
            CompletionItem("let mut", "let mut value = ", "Mutable binding", "KW")
        ),
        CodeLanguage.SWIFT to listOf(
            CompletionItem("func", "func name() {\n    \n}", "Swift function", "KW", 2),
            CompletionItem("struct", "struct Model: Codable {\n    let id: String\n}", "Codable struct", "KW"),
            CompletionItem("guard", "guard let value = optional else { return }", "Guard unwrap", "KW"),
            CompletionItem("if let", "if let value = optional {\n    \n}", "Optional binding", "KW", 2),
            CompletionItem("switch", "switch value {\ndefault:\n    break\n}", "Switch statement", "KW"),
            CompletionItem("print", "print()", "Console print", "FN", 1),
            CompletionItem("Task", "Task {\n    \n}", "Async Task", "API", 2),
            CompletionItem("@State", "@State private var value = ", "SwiftUI state", "DEC")
        ),
        CodeLanguage.DART to listOf(
            CompletionItem("void main", "void main() {\n  print('Hello');\n}", "Dart entrypoint", "KW"),
            CompletionItem("Future", "Future<void> load() async {\n  \n}", "Async Future", "TYPE", 2),
            CompletionItem("class", "class Model {\n  final String id;\n  const Model(this.id);\n}", "Dart class", "KW"),
            CompletionItem("print", "print('');", "Print to console", "FN", 3),
            CompletionItem("StatelessWidget", "class MyView extends StatelessWidget {\n  const MyView({super.key});\n  @override\n  Widget build(BuildContext context) => const SizedBox();\n}", "Flutter widget", "TYPE"),
            CompletionItem("setState", "setState(() {\n  \n});", "Update Flutter state", "FN", 3)
        ),
        CodeLanguage.PHP to listOf(
            CompletionItem("<?php", "<?php\n\n", "PHP opening tag", "TAG"),
            CompletionItem("function", "function name(): void {\n    \n}", "PHP function", "KW", 2),
            CompletionItem("echo", "echo \"\\n\";", "Output text", "KW", 4),
            CompletionItem("foreach", "foreach (\$items as \$key => \$value) {\n    \n}", "Foreach loop", "KW", 2),
            CompletionItem("class", "class Service {\n    public function __construct() {}\n}", "PHP class", "KW"),
            CompletionItem("array_map", "array_map(fn(\$x) => \$x, \$items)", "Map array", "FN"),
            CompletionItem("json_encode", "json_encode(\$data, JSON_PRETTY_PRINT)", "Encode JSON", "FN")
        ),
        CodeLanguage.RUBY to listOf(
            CompletionItem("def", "def method_name\n  \nend", "Method definition", "KW", 4),
            CompletionItem("class", "class MyClass\n  def initialize\n    \n  end\nend", "Ruby class", "KW", 10),
            CompletionItem("each", "each do |item|\n  \nend", "Each block", "FN", 4),
            CompletionItem("map", "map { |item| item }", "Map transform", "FN"),
            CompletionItem("puts", "puts \"\"", "Print line", "FN", 1),
            CompletionItem("attr_accessor", "attr_accessor :", "Getter/setter", "KW"),
            CompletionItem("begin", "begin\n  \nrescue StandardError => e\n  puts e.message\nend", "Rescue block", "KW", 48)
        ),
        CodeLanguage.SQL to listOf(
            CompletionItem("SELECT", "SELECT * FROM  WHERE ;", "Select query", "KW", 8),
            CompletionItem("INSERT", "INSERT INTO table_name (col1, col2)\nVALUES (val1, val2);", "Insert row", "KW"),
            CompletionItem("UPDATE", "UPDATE table_name\nSET col1 = val1\nWHERE id = 1;", "Update rows", "KW"),
            CompletionItem("DELETE", "DELETE FROM table_name WHERE id = 1;", "Delete rows", "KW"),
            CompletionItem("CREATE TABLE", "CREATE TABLE items (\n  id SERIAL PRIMARY KEY,\n  name TEXT NOT NULL,\n  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP\n);", "Create table DDL", "KW"),
            CompletionItem("LEFT JOIN", "LEFT JOIN other_table ON table.id = other_table.ref_id", "Left outer join", "KW"),
            CompletionItem("GROUP BY", "GROUP BY  HAVING COUNT(*) > 1", "Group aggregation", "KW", 21),
            CompletionItem("ORDER BY", "ORDER BY created_at DESC LIMIT 25;", "Sort & limit", "KW"),
            CompletionItem("WITH", "WITH cte AS (\n  SELECT *\n  FROM items\n)\nSELECT * FROM cte;", "Common Table Expression", "KW")
        ),
        CodeLanguage.GRAPHQL to listOf(
            CompletionItem("query", "query GetItems {\n  items {\n    id\n    name\n  }\n}", "GraphQL query", "KW"),
            CompletionItem("mutation", "mutation CreateItem(\$input: ItemInput!) {\n  createItem(input: \$input) {\n    id\n  }\n}", "GraphQL mutation", "KW"),
            CompletionItem("type", "type User {\n  id: ID!\n  name: String!\n}", "Schema object type", "KW"),
            CompletionItem("input", "input ItemInput {\n  name: String!\n}", "Input type", "KW"),
            CompletionItem("fragment", "fragment UserFields on User {\n  id\n  name\n}", "Reusable fragment", "KW")
        ),
        CodeLanguage.SHELL to listOf(
            CompletionItem("shebang", "#!/usr/bin/env bash\nset -euo pipefail\n", "Strict bash header", "SNIP"),
            CompletionItem("if", "if [ -f \"\$file\" ]; then\n  \nfi", "If file exists", "KW", 3),
            CompletionItem("for", "for item in *; do\n  echo \"\$item\"\ndone", "For loop", "KW"),
            CompletionItem("function", "my_func() {\n  local arg=\"\$1\"\n  echo \"\$arg\"\n}", "Shell function", "KW"),
            CompletionItem("echo", "echo \"\"", "Print string", "FN", 1),
            CompletionItem("curl", "curl -sS -H \"Accept: application/json\" \"\"", "HTTP request", "API", 1)
        ),
        CodeLanguage.POWERSHELL to listOf(
            CompletionItem("function", "function Invoke-Task {\n    param([string]\$Name)\n    Write-Host \$Name\n}", "PowerShell function", "KW"),
            CompletionItem("foreach", "foreach (\$item in \$items) {\n    \n}", "Foreach loop", "KW", 2),
            CompletionItem("Write-Host", "Write-Host \"\"", "Print message", "FN", 1),
            CompletionItem("Invoke-RestMethod", "Invoke-RestMethod -Uri \"\" -Method Get", "HTTP REST call", "API", 14)
        ),
        CodeLanguage.LUA to listOf(
            CompletionItem("function", "local function name()\n  \nend", "Local function", "KW", 4),
            CompletionItem("forp", "for k, v in pairs(tbl) do\n  print(k, v)\nend", "Pairs table loop", "KW"),
            CompletionItem("fori", "for i, v in ipairs(list) do\n  print(i, v)\nend", "Ipairs array loop", "KW"),
            CompletionItem("if", "if condition then\n  \nend", "If block", "KW", 4),
            CompletionItem("print", "print()", "Console print", "FN", 1)
        ),
        CodeLanguage.R to listOf(
            CompletionItem("function", "my_fn <- function(x) {\n  return(x)\n}", "R function", "KW"),
            CompletionItem("data.frame", "df <- data.frame(id = 1:3, val = c(10, 20, 30))", "Data frame", "TYPE"),
            CompletionItem("library", "library()", "Load package", "FN", 1),
            CompletionItem("ggplot", "ggplot(df, aes(x = id, y = val)) + geom_line()", "ggplot2 chart", "API")
        ),
        CodeLanguage.SCALA to listOf(
            CompletionItem("def", "def name(x: Int): Int = {\n  x\n}", "Scala method", "KW"),
            CompletionItem("case class", "case class Item(id: String, count: Int)", "Case class", "KW"),
            CompletionItem("match", "value match {\n  case Some(v) => v\n  case None => 0\n}", "Pattern match", "KW"),
            CompletionItem("println", "println()", "Print line", "FN", 1)
        ),
        CodeLanguage.ELIXIR to listOf(
            CompletionItem("defmodule", "defmodule App.Worker do\n  def run do\n    :ok\n  end\nend", "Elixir module", "KW"),
            CompletionItem("def", "def name(arg) do\n  \nend", "Public function", "KW", 4),
            CompletionItem("IO.puts", "IO.puts(\"\")", "Print line", "FN", 2),
            CompletionItem("Enum.map", "Enum.map(list, fn x -> x end)", "Map enumerable", "FN")
        ),
        CodeLanguage.DOCKERFILE to listOf(
            CompletionItem("FROM", "FROM node:20-alpine", "Base image", "KW"),
            CompletionItem("WORKDIR", "WORKDIR /app", "Working directory", "KW"),
            CompletionItem("COPY", "COPY . .", "Copy files", "KW"),
            CompletionItem("RUN", "RUN ", "Execute build command", "KW"),
            CompletionItem("ENV", "ENV NODE_ENV=production", "Environment variable", "KW"),
            CompletionItem("EXPOSE", "EXPOSE 8080", "Exposed port", "KW"),
            CompletionItem("CMD", "CMD [\"npm\", \"start\"]", "Container entrypoint", "KW")
        ),
        CodeLanguage.MAKEFILE to listOf(
            CompletionItem(".PHONY", ".PHONY: build test clean\n", "Phony targets", "KW"),
            CompletionItem("build", "build:\n\t@echo \"Building...\"", "Build target", "SNIP"),
            CompletionItem("clean", "clean:\n\trm -rf dist build", "Clean target", "SNIP")
        )
    )
}
