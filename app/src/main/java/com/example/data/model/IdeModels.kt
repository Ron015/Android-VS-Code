package com.example.data.model

import androidx.compose.ui.text.input.TextFieldValue

enum class CodeLanguage(
    val displayName: String,
    val shortBadge: String,
    val extensions: List<String>
) {
    HTML("HTML", "HTML", listOf("html", "htm")),
    CSS("CSS", "CSS", listOf("css", "scss", "less")),
    JAVASCRIPT("JavaScript", "JS", listOf("js", "mjs", "cjs")),
    TYPESCRIPT("TypeScript", "TS", listOf("ts")),
    JSX("JSX / React", "JSX", listOf("jsx")),
    TSX("TSX / React", "TSX", listOf("tsx")),
    JSON("JSON", "JSON", listOf("json")),
    MARKDOWN("Markdown", "MD", listOf("md", "markdown")),
    SVG("SVG", "SVG", listOf("svg")),
    XML("XML", "XML", listOf("xml")),
    PYTHON("Python", "PY", listOf("py")),
    KOTLIN("Kotlin", "KT", listOf("kt", "kts")),
    SHELL("Shell", "SH", listOf("sh", "bash")),
    PLAIN_TEXT("Plain Text", "TXT", listOf("txt", "gitignore", "env", "log"));

    companion object {
        fun fromFileName(name: String): CodeLanguage {
            val lower = name.lowercase()
            if (lower == ".gitignore" || lower == ".env") return PLAIN_TEXT
            val ext = lower.substringAfterLast('.', "")
            return entries.firstOrNull { ext in it.extensions } ?: PLAIN_TEXT
        }
    }
}

enum class EditorThemeId(val displayName: String, val isDark: Boolean) {
    SPCK_DARK("Spck Dark", true),
    DRACULA("Dracula", true),
    MONOKAI("Monokai", true),
    ONE_DARK("One Dark Pro", true),
    AYU_DARK("Ayu Dark", true),
    OLED_BLACK("OLED Black", true),
    GITHUB_LIGHT("GitHub Light", false),
    XCODE_LIGHT("Xcode Light", false)
}

enum class EditorFontChoice(val displayName: String) {
    JETBRAINS_MONO("JetBrains Mono"),
    ROBOTO_MONO("Roboto Mono"),
    SYSTEM_MONO("System Monospace")
}

enum class DrawerTab(val label: String) {
    FILES("Files"),
    PROJECTS("Projects"),
    SEARCH("Search"),
    GIT("Git"),
    SNIPPETS("Snippets")
}

enum class ViewportMode(val label: String, val widthDp: Int?) {
    FULL("Responsive", null),
    MOBILE("Mobile 375", 375),
    TABLET("Tablet 768", 768),
    DESKTOP("Desktop 1280", 1280)
}

enum class ConsoleLevel(val label: String) {
    LOG("LOG"),
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERR"),
    RESULT("RET")
}

enum class GitFileStatus(val badge: String) {
    MODIFIED("M"),
    ADDED("A"),
    DELETED("D")
}

enum class DiffLineType {
    CONTEXT,
    ADDED,
    REMOVED,
    HEADER
}

enum class ProjectTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val defaultEntryFile: String
) {
    HTML5_STARTER("html5", "HTML5 / CSS3 / JS", "Interactive modern web starter with live DOM & styling", "HTML5", "index.html"),
    REACT_APP("react", "React (JSX)", "Component-based React 18 starter with hooks & Babel", "REACT", "index.html"),
    VUE_APP("vue", "Vue 3", "Reactive Vue 3 Composition API starter app", "VUE 3", "index.html"),
    TYPESCRIPT("typescript", "TypeScript", "Typed TypeScript starter with in-browser transpiler", "TS", "index.html"),
    TAILWIND("tailwind", "Tailwind CSS", "Utility-first responsive landing page with Tailwind CDN", "TWCSS", "index.html"),
    BOOTSTRAP("bootstrap", "Bootstrap 5", "Responsive dashboard cards & navbar with Bootstrap 5", "BS 5", "index.html"),
    CANVAS_LAB("canvas", "Canvas 2D Lab", "Interactive 60fps HTML5 Canvas particle playground", "2D", "index.html"),
    MARKDOWN_DOCS("markdown", "Markdown Docs", "Structured technical README with live Markdown preview", "MD", "README.md"),
    SVG_STUDIO("svg", "SVG Vector Art", "Animated vector graphics with CSS keyframes", "SVG", "graphic.svg"),
    BLANK("blank", "Blank Project", "Minimal empty index.html ready from scratch", "EMPTY", "index.html")
}

data class ProjectInfo(
    val id: String,
    val name: String,
    val rootPath: String,
    val templateBadge: String,
    val fileCount: Int,
    val lastModified: Long,
    val hasGit: Boolean = false,
    val currentBranch: String = "main",
    val remoteUrl: String = ""
)

data class FileNode(
    val name: String,
    val relativePath: String,
    val absolutePath: String,
    val isDirectory: Boolean,
    val depth: Int,
    val language: CodeLanguage = CodeLanguage.fromFileName(name),
    val sizeBytes: Long = 0L,
    val children: List<FileNode> = emptyList(),
    val gitStatus: GitFileStatus? = null
)

data class OpenTab(
    val relativePath: String,
    val name: String,
    val language: CodeLanguage,
    val content: TextFieldValue,
    val savedContent: String,
    val undoStack: List<TextFieldValue> = emptyList(),
    val redoStack: List<TextFieldValue> = emptyList()
) {
    val isDirty: Boolean get() = content.text != savedContent
}

data class SearchMatch(
    val relativePath: String,
    val fileName: String,
    val lineNumber: Int,
    val lineText: String,
    val matchStart: Int,
    val matchEnd: Int
)

data class DiagnosticIssue(
    val line: Int,
    val message: String,
    val isError: Boolean
)

data class ConsoleEntry(
    val id: Long,
    val level: ConsoleLevel,
    val message: String,
    val timestamp: String
)

data class CodeSnippet(
    val id: String,
    val prefix: String,
    val title: String,
    val language: CodeLanguage,
    val body: String,
    val isCustom: Boolean = false
)

data class CompletionItem(
    val label: String,
    val insertText: String,
    val detail: String,
    val kind: String,
    val cursorOffsetFromEnd: Int = 0
)

data class GitFileChange(
    val relativePath: String,
    val status: GitFileStatus,
    val isStaged: Boolean,
    val oldContent: String,
    val newContent: String
)

data class GitCommit(
    val hash: String,
    val message: String,
    val author: String,
    val timestamp: Long,
    val branch: String,
    val changedFilesCount: Int
)

data class DiffLine(
    val type: DiffLineType,
    val oldLineNumber: Int?,
    val newLineNumber: Int?,
    val content: String
)

data class GitRepoState(
    val isInitialized: Boolean = false,
    val currentBranch: String = "main",
    val branches: List<String> = listOf("main"),
    val remoteUrl: String = "",
    val changes: List<GitFileChange> = emptyList(),
    val commits: List<GitCommit> = emptyList(),
    val isSyncing: Boolean = false,
    val lastSyncMessage: String? = null
)

data class EditorSettings(
    val theme: EditorThemeId = EditorThemeId.SPCK_DARK,
    val fontChoice: EditorFontChoice = EditorFontChoice.JETBRAINS_MONO,
    val fontSizeSp: Int = 14,
    val tabSize: Int = 2,
    val showLineNumbers: Boolean = true,
    val wordWrap: Boolean = false,
    val autoIndent: Boolean = true,
    val autoCloseBrackets: Boolean = true,
    val highlightActiveLine: Boolean = true,
    val showExtraKeyboard: Boolean = true,
    val showAutocomplete: Boolean = true,
    val autoSaveOnPreview: Boolean = true,
    val tabletSplitMode: Boolean = false,
    val gitAuthorName: String = "Developer",
    val gitAuthorEmail: String = "dev@spckstudio.local",
    val gitToken: String = ""
)

sealed interface WorkspaceOverlay {
    data object None : WorkspaceOverlay
    data class Preview(val entryRelativePath: String) : WorkspaceOverlay
    data object JsLab : WorkspaceOverlay
    data class DiffViewer(val change: GitFileChange) : WorkspaceOverlay
    data object Settings : WorkspaceOverlay
}
