package com.example.data.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.input.TextFieldValue

enum class CodeLanguage(
    val displayName: String,
    val shortBadge: String,
    val extensions: List<String>,
    val lineComment: String = "//",
    val commentSuffix: String = ""
) {
    HTML("HTML", "HTML", listOf("html", "htm", "xhtml"), "<!--", "-->"),
    CSS("CSS", "CSS", listOf("css"), "/*", "*/"),
    SCSS("SCSS / Sass", "SCSS", listOf("scss", "sass", "less"), "//"),
    JAVASCRIPT("JavaScript", "JS", listOf("js", "mjs", "cjs"), "//"),
    TYPESCRIPT("TypeScript", "TS", listOf("ts", "mts", "cts"), "//"),
    JSX("React JSX", "JSX", listOf("jsx"), "//"),
    TSX("React TSX", "TSX", listOf("tsx"), "//"),
    VUE("Vue SFC", "VUE", listOf("vue"), "<!--", "-->"),
    SVELTE("Svelte", "SVLT", listOf("svelte"), "<!--", "-->"),
    JSON("JSON", "JSON", listOf("json", "jsonc", "geojson"), "//"),
    XML("XML", "XML", listOf("xml", "plist", "xaml", "csproj", "gradle"), "<!--", "-->"),
    SVG("SVG", "SVG", listOf("svg"), "<!--", "-->"),
    MARKDOWN("Markdown", "MD", listOf("md", "markdown", "mdx"), "<!--", "-->"),
    YAML("YAML", "YAML", listOf("yml", "yaml"), "#"),
    TOML("TOML", "TOML", listOf("toml"), "#"),
    INI("INI / Config", "INI", listOf("ini", "cfg", "conf", "properties", "env"), "#"),
    PYTHON("Python", "PY", listOf("py", "pyw", "pyi"), "#"),
    JAVA("Java", "JAVA", listOf("java"), "//"),
    KOTLIN("Kotlin", "KT", listOf("kt", "kts"), "//"),
    C("C", "C", listOf("c", "h"), "//"),
    CPP("C++", "C++", listOf("cpp", "cc", "cxx", "hpp", "hh", "hxx"), "//"),
    CSHARP("C#", "C#", listOf("cs"), "//"),
    GO("Go", "GO", listOf("go"), "//"),
    RUST("Rust", "RS", listOf("rs"), "//"),
    SWIFT("Swift", "SWFT", listOf("swift"), "//"),
    DART("Dart", "DART", listOf("dart"), "//"),
    PHP("PHP", "PHP", listOf("php", "phtml"), "//"),
    RUBY("Ruby", "RB", listOf("rb", "rake", "gemspec"), "#"),
    SQL("SQL", "SQL", listOf("sql", "psql", "sqlite"), "--"),
    GRAPHQL("GraphQL", "GQL", listOf("graphql", "gql"), "#"),
    SHELL("Shell / Bash", "SH", listOf("sh", "bash", "zsh", "fish"), "#"),
    POWERSHELL("PowerShell", "PS1", listOf("ps1", "psm1"), "#"),
    LUA("Lua", "LUA", listOf("lua"), "--"),
    R("R", "R", listOf("r", "rmd"), "#"),
    SCALA("Scala", "SCAL", listOf("scala", "sc"), "//"),
    ELIXIR("Elixir", "EX", listOf("ex", "exs"), "#"),
    DOCKERFILE("Dockerfile", "DOCK", listOf("dockerfile"), "#"),
    MAKEFILE("Makefile", "MAKE", listOf("mk", "makefile"), "#"),
    DIFF("Diff / Patch", "DIFF", listOf("diff", "patch"), "#"),
    PLAIN_TEXT("Plain Text", "TXT", listOf("txt", "log", "gitignore", "dockerignore"), "#");

    companion object {
        fun fromFileName(name: String): CodeLanguage {
            val lower = name.lowercase()
            when {
                lower == "dockerfile" || lower.startsWith("dockerfile.") -> return DOCKERFILE
                lower == "makefile" || lower == "gnumakefile" -> return MAKEFILE
                lower == ".gitignore" || lower == ".dockerignore" -> return PLAIN_TEXT
                lower == ".env" || lower.startsWith(".env.") -> return INI
                lower == ".bashrc" || lower == ".zshrc" || lower == ".profile" -> return SHELL
                lower == "gemfile" || lower == "rakefile" -> return RUBY
                lower == "cargo.toml" || lower == "pyproject.toml" -> return TOML
                lower == "package.json" || lower == "tsconfig.json" -> return JSON
            }
            val ext = lower.substringAfterLast('.', "")
            if (ext.isEmpty() || ext == lower) return PLAIN_TEXT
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
    SNIPPETS("Snippets"),
    EXTENSIONS("Extensions")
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

@Immutable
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

@Immutable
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

@Immutable
data class OpenTabHeader(
    val relativePath: String,
    val name: String,
    val language: CodeLanguage,
    val isDirty: Boolean
)

@Immutable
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

    fun toHeader(): OpenTabHeader = OpenTabHeader(
        relativePath = relativePath,
        name = name,
        language = language,
        isDirty = isDirty
    )
}

@Immutable
data class SearchMatch(
    val relativePath: String,
    val fileName: String,
    val lineNumber: Int,
    val lineText: String,
    val matchStart: Int,
    val matchEnd: Int
)

@Immutable
data class DiagnosticIssue(
    val line: Int,
    val message: String,
    val isError: Boolean
)

@Immutable
data class ConsoleEntry(
    val id: Long,
    val level: ConsoleLevel,
    val message: String,
    val timestamp: String
)

@Immutable
data class CodeSnippet(
    val id: String,
    val prefix: String,
    val title: String,
    val language: CodeLanguage,
    val body: String,
    val isCustom: Boolean = false
)

@Immutable
data class CompletionItem(
    val label: String,
    val insertText: String,
    val detail: String,
    val kind: String,
    val cursorOffsetFromEnd: Int = 0
)

@Immutable
data class GitFileChange(
    val relativePath: String,
    val status: GitFileStatus,
    val isStaged: Boolean,
    val oldContent: String,
    val newContent: String
)

@Immutable
data class GitCommit(
    val hash: String,
    val message: String,
    val author: String,
    val timestamp: Long,
    val branch: String,
    val changedFilesCount: Int,
    val parentHash: String = ""
)

@Immutable
data class GitStashEntry(
    val id: String,
    val message: String,
    val branch: String,
    val timestamp: Long,
    val fileCount: Int
)

@Immutable
data class LocalCommitFileDiff(
    val relativePath: String,
    val status: GitFileStatus,
    val oldContent: String,
    val newContent: String
)

@Immutable
data class LocalFileRevision(
    val id: String,
    val relativePath: String,
    val label: String,
    val timestamp: Long,
    val sizeBytes: Int,
    val content: String
)

@Immutable
data class GitHubAccount(
    val id: String,
    val label: String,
    val username: String,
    val displayName: String,
    val email: String,
    val avatarUrl: String,
    val token: String,
    val addedAt: Long
)

@Immutable
data class GitHubRepoItem(
    val id: Long,
    val name: String,
    val fullName: String,
    val owner: String,
    val description: String,
    val htmlUrl: String,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val isFork: Boolean,
    val stars: Int,
    val language: String,
    val updatedAt: String
)

enum class GitHubMergeMethod(val apiValue: String, val label: String) {
    MERGE("merge", "Merge Commit"),
    SQUASH("squash", "Squash & Merge"),
    REBASE("rebase", "Rebase & Merge")
}

@Immutable
data class GitHubPullRequest(
    val number: Int,
    val title: String,
    val body: String,
    val state: String,
    val isDraft: Boolean,
    val isMerged: Boolean,
    val author: String,
    val headBranch: String,
    val baseBranch: String,
    val htmlUrl: String,
    val updatedAt: String
)

@Immutable
data class GitHubRemoteCommit(
    val sha: String,
    val shortSha: String,
    val message: String,
    val author: String,
    val date: String,
    val htmlUrl: String
)

@Immutable
data class GitHubPatchFile(
    val filename: String,
    val status: String,
    val additions: Int,
    val deletions: Int,
    val patch: String
)

@Immutable
data class GitHubWorkflow(
    val id: Long,
    val name: String,
    val path: String,
    val state: String,
    val htmlUrl: String
)

@Immutable
data class GitHubWorkflowRun(
    val id: Long,
    val name: String,
    val workflowId: Long,
    val branch: String,
    val event: String,
    val status: String,
    val conclusion: String,
    val runNumber: Int,
    val createdAt: String,
    val htmlUrl: String
)

@Immutable
data class GitHubWorkflowStep(
    val number: Int,
    val name: String,
    val status: String,
    val conclusion: String,
    val startedAt: String,
    val completedAt: String
)

@Immutable
data class GitHubWorkflowJob(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String,
    val runnerName: String,
    val startedAt: String,
    val completedAt: String,
    val steps: List<GitHubWorkflowStep> = emptyList()
)

@Immutable
data class GitHubIssue(
    val number: Int,
    val title: String,
    val body: String,
    val state: String,
    val author: String,
    val labels: List<String>,
    val commentsCount: Int,
    val updatedAt: String,
    val htmlUrl: String
)

@Immutable
data class GitHubRelease(
    val id: Long,
    val tagName: String,
    val name: String,
    val body: String,
    val isPrerelease: Boolean,
    val isDraft: Boolean,
    val author: String,
    val publishedAt: String,
    val htmlUrl: String
)

@Immutable
data class GitHubGist(
    val id: String,
    val description: String,
    val isPublic: Boolean,
    val files: List<String>,
    val updatedAt: String,
    val htmlUrl: String
)

@Immutable
data class DiffLine(
    val type: DiffLineType,
    val oldLineNumber: Int?,
    val newLineNumber: Int?,
    val content: String
)

@Immutable
data class GitRepoState(
    val isInitialized: Boolean = false,
    val currentBranch: String = "main",
    val branches: List<String> = listOf("main"),
    val remoteUrl: String = "",
    val lastSyncedRemoteSha: String = "",
    val changes: List<GitFileChange> = emptyList(),
    val commits: List<GitCommit> = emptyList(),
    val stashes: List<GitStashEntry> = emptyList(),
    val isSyncing: Boolean = false,
    val lastSyncMessage: String? = null
)

@Immutable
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
    val gitToken: String = "",
    val enableCloudFallbackRunner: Boolean = false,
    val customRunnerUrl: String = ""
)

@Immutable
data class TermuxSessionMeta(
    val id: String,
    val title: String,
    val workingDirPath: String,
    val isRunning: Boolean = true,
    val exitStatus: Int? = null
)

@Immutable
data class CodeRunResult(
    val languageName: String,
    val runtimeLabel: String,
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val durationMs: Long,
    val executedLocally: Boolean
)

@Immutable
sealed interface WorkspaceOverlay {
    @Immutable data object None : WorkspaceOverlay
    @Immutable data class Preview(val entryRelativePath: String) : WorkspaceOverlay
    @Immutable data class Terminal(val initialTab: Int = 0, val autoRunActiveFile: Boolean = false) : WorkspaceOverlay
    @Immutable data class DiffViewer(val change: GitFileChange) : WorkspaceOverlay
    @Immutable data class CommitDiff(val commit: GitCommit, val diffs: List<LocalCommitFileDiff>) : WorkspaceOverlay
    @Immutable data class PatchDiff(
        val title: String,
        val subtitle: String,
        val files: List<GitHubPatchFile>,
        val returnToHub: Boolean = false
    ) : WorkspaceOverlay
    @Immutable data class WorkflowRunLogs(
        val run: GitHubWorkflowRun,
        val returnToHub: Boolean = false
    ) : WorkspaceOverlay
    @Immutable data class RevisionDiff(val revision: LocalFileRevision, val currentContent: String) : WorkspaceOverlay
    @Immutable data object LocalHistory : WorkspaceOverlay
    @Immutable data object GitHubHub : WorkspaceOverlay
    @Immutable data object Settings : WorkspaceOverlay
    @Immutable data class X11Display(val displayNumber: Int = 0) : WorkspaceOverlay
}
