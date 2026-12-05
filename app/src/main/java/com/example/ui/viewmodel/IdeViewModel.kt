package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.git.GitEngine
import com.example.data.git.GitHubApiClient
import com.example.data.git.LocalHistoryStore
import com.example.data.model.CodeLanguage
import com.example.data.model.CodeSnippet
import com.example.data.model.CompletionItem
import com.example.data.model.ConsoleEntry
import com.example.data.model.ConsoleLevel
import com.example.data.model.DiagnosticIssue
import com.example.data.model.DrawerTab
import com.example.data.model.EditorSettings
import com.example.data.model.EditorThemeId
import com.example.data.model.FileNode
import com.example.data.model.GitCommit
import com.example.data.model.GitFileChange
import com.example.data.model.GitHubIssue
import com.example.data.model.GitHubMergeMethod
import com.example.data.model.GitHubPullRequest
import com.example.data.model.GitHubRemoteCommit
import com.example.data.model.GitHubWorkflowRun
import com.example.data.model.GitRepoState
import com.example.data.model.LocalFileRevision
import com.example.data.model.OpenTab
import com.example.data.model.OpenTabHeader
import com.example.data.model.ProjectInfo
import com.example.data.model.ProjectTemplate
import com.example.data.model.SearchMatch
import com.example.data.model.WorkspaceOverlay
import com.example.data.repository.ProjectFileRepository
import com.example.data.repository.SettingsRepository
import com.example.data.templates.WorkflowTemplateItem
import com.example.data.terminal.MultiLanguageRunner
import com.example.data.terminal.RunnerRuntimeSpec
import com.example.data.terminal.TermuxExtensionPkg
import com.example.data.terminal.TermuxRuntimeRegistry
import com.example.editor.AutoBlockCompleter
import com.example.editor.EmmetAndCompletion
import com.example.ui.components.DrawerWorkspaceSnapshot
import com.example.util.DevicePerformanceProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Immutable
data class ToolbarUiSlice(
    val projectName: String = "RonIDE",
    val branchName: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isBottomTerminalOpen: Boolean = false,
    val showX11Pill: Boolean = false,
    val activeX11DisplayNumber: Int = 0,
    val x11WindowCount: Int = 0
)

@Immutable
data class TabsBarSlice(
    val tabs: List<OpenTabHeader> = emptyList(),
    val activeTabPath: String? = null
)

@Immutable
data class EditorPaneSlice(
    val activeTab: OpenTab? = null,
    val settings: EditorSettings = EditorSettings(),
    val completions: List<CompletionItem> = emptyList(),
    val diagnostics: List<DiagnosticIssue> = emptyList(),
    val showFindReplace: Boolean = false,
    val findQuery: String = "",
    val replaceQuery: String = "",
    val findCaseSensitive: Boolean = false
)

@Immutable
data class IdeUiState(
    val projects: List<ProjectInfo> = emptyList(),
    val activeProject: ProjectInfo? = null,
    val fileTree: List<FileNode> = emptyList(),
    val expandedFolders: Set<String> = setOf("css", "js", "src"),
    val openTabs: List<OpenTab> = emptyList(),
    val activeTabPath: String? = null,
    val drawerTab: DrawerTab = DrawerTab.FILES,
    val settings: EditorSettings = EditorSettings(),
    val customSnippets: List<CodeSnippet> = emptyList(),
    val gitState: GitRepoState = GitRepoState(),
    val completions: List<CompletionItem> = emptyList(),
    val diagnostics: List<DiagnosticIssue> = emptyList(),
    val showFindReplace: Boolean = false,
    val findQuery: String = "",
    val replaceQuery: String = "",
    val findCaseSensitive: Boolean = false,
    val globalSearchQuery: String = "",
    val globalReplaceQuery: String = "",
    val globalSearchCaseSensitive: Boolean = false,
    val globalSearchRegex: Boolean = false,
    val globalSearchResults: List<SearchMatch> = emptyList(),
    val showCommandPalette: Boolean = false,
    val overlay: WorkspaceOverlay = WorkspaceOverlay.None,
    val consoleLogs: List<ConsoleEntry> = emptyList(),
    val statusMessage: String? = null,
    val isBusy: Boolean = false,
    val localRevisions: List<LocalFileRevision> = emptyList(),
    val gitHubHub: GitHubHubState = GitHubHubState(),
    val terminal: TerminalUiState = TerminalUiState()
) {
    val activeTab: OpenTab? get() = openTabs.firstOrNull { it.relativePath == activeTabPath }
    val allSnippets: List<CodeSnippet> get() = customSnippets + EmmetAndCompletion.builtInSnippets
}

@androidx.compose.runtime.Stable
class IdeViewModel(application: Application) : AndroidViewModel(application) {

    val fileRepository = ProjectFileRepository(application)
    private val settingsRepository = SettingsRepository(application)
    private val gitHubApi = GitHubApiClient()
    private val gitEngine = GitEngine(fileRepository, gitHubApi)
    private val localHistoryStore = LocalHistoryStore(fileRepository)

    private val _uiState = MutableStateFlow(IdeUiState())
    val uiState: StateFlow<IdeUiState> = _uiState.asStateFlow()

    // Isolated UI slices so each Compose subtree only recomposes when its own data changes
    val themeFlow: Flow<EditorThemeId> = _uiState.map { it.settings.theme }.distinctUntilChanged()
    val tabletSplitModeFlow: Flow<Boolean> = _uiState.map { it.settings.tabletSplitMode }.distinctUntilChanged()
    val statusMessageFlow: Flow<String?> = _uiState.map { it.statusMessage }.distinctUntilChanged()
    val overlayFlow: Flow<WorkspaceOverlay> = _uiState.map { it.overlay }.distinctUntilChanged()
    val isBusyFlow: Flow<Boolean> = _uiState.map { it.isBusy }.distinctUntilChanged()
    val showCommandPaletteFlow: Flow<Boolean> = _uiState.map { it.showCommandPalette }.distinctUntilChanged()
    val missingRuntimePromptFlow: Flow<MissingRuntimePrompt?> = _uiState.map { it.terminal.missingRuntimePrompt }.distinctUntilChanged()
    val bottomTerminalOpenFlow: Flow<Boolean> = _uiState.map { it.terminal.isBottomPanelOpen }.distinctUntilChanged()

    val toolbarSliceFlow: Flow<ToolbarUiSlice> = _uiState.map { s ->
        val active = s.activeTab
        ToolbarUiSlice(
            projectName = s.activeProject?.name ?: "RonIDE",
            branchName = if (s.gitState.isInitialized) s.gitState.currentBranch else null,
            canUndo = active?.undoStack?.isNotEmpty() == true,
            canRedo = active?.redoStack?.isNotEmpty() == true,
            isBottomTerminalOpen = s.terminal.isBottomPanelOpen,
            showX11Pill = s.terminal.shouldShowX11Indicator,
            activeX11DisplayNumber = s.terminal.activeX11DisplayNumber,
            x11WindowCount = s.terminal.x11Displays.sumOf { it.mappedWindows }
        )
    }.distinctUntilChanged()

    val tabsSliceFlow: Flow<TabsBarSlice> = _uiState.map { s ->
        TabsBarSlice(
            tabs = s.openTabs.map { it.toHeader() },
            activeTabPath = s.activeTabPath
        )
    }.distinctUntilChanged()

    val editorSliceFlow: Flow<EditorPaneSlice> = _uiState.map { s ->
        EditorPaneSlice(
            activeTab = s.activeTab,
            settings = s.settings,
            completions = s.completions,
            diagnostics = s.diagnostics,
            showFindReplace = s.showFindReplace,
            findQuery = s.findQuery,
            replaceQuery = s.replaceQuery,
            findCaseSensitive = s.findCaseSensitive
        )
    }.distinctUntilChanged()

    val drawerSnapshotFlow: Flow<DrawerWorkspaceSnapshot> = _uiState.map { s ->
        DrawerWorkspaceSnapshot(
            drawerTab = s.drawerTab,
            activeProject = s.activeProject,
            projects = s.projects,
            fileTree = s.fileTree,
            expandedFolders = s.expandedFolders,
            activeTabPath = s.activeTabPath,
            gitState = s.gitState,
            gitHubHub = s.gitHubHub,
            activeGitHubAccount = s.gitHubHub.activeAccount,
            localRevisionCount = s.localRevisions.size,
            allSnippets = s.allSnippets,
            terminal = s.terminal,
            globalSearchQuery = s.globalSearchQuery,
            globalReplaceQuery = s.globalReplaceQuery,
            globalSearchCaseSensitive = s.globalSearchCaseSensitive,
            globalSearchRegex = s.globalSearchRegex,
            globalSearchResults = s.globalSearchResults
        )
    }.distinctUntilChanged()

    fun currentExportZipFileName(): String =
        "${_uiState.value.activeProject?.name?.replace(" ", "_") ?: "project"}.zip"

    private val terminalController = TerminalController(
        appContext = application,
        fileRepo = fileRepository,
        uiState = _uiState,
        scope = viewModelScope,
        onRefreshWorkspace = {
            reloadOpenTabsFromDisk()
            refreshTreeAndGit()
        },
        onOpenFile = { path -> openFile(path) },
        onToast = { msg -> showToast(msg) }
    )

    val termuxSessionManager get() = terminalController.sessionManager

    private var diagnosticsJob: Job? = null
    private var completionsJob: Job? = null
    private var lastUndoSnapshotMs: Long = 0L
    private var consoleIdSeq = 1L

    init {
        viewModelScope.launch {
            launch {
                settingsRepository.preferencesSnapshotFlow.collect { snap ->
                    val cur = _uiState.value
                    if (cur.settings == snap.settings &&
                        cur.customSnippets == snap.customSnippets &&
                        cur.gitHubHub.accounts == snap.gitHubAccounts &&
                        cur.gitHubHub.activeAccountId == snap.activeGitHubAccountId
                    ) {
                        return@collect
                    }
                    _uiState.update { s ->
                        s.copy(
                            settings = snap.settings,
                            customSnippets = snap.customSnippets,
                            gitHubHub = s.gitHubHub.copy(
                                accounts = snap.gitHubAccounts,
                                activeAccountId = snap.activeGitHubAccountId
                            )
                        )
                    }
                }
            }
            launch(Dispatchers.IO) {
                bootstrapWorkspace()
            }
        }
    }

    private fun effectiveGitHubToken(override: String = ""): String {
        if (override.isNotBlank()) return override.trim()
        return _uiState.value.gitHubHub.activeAccount?.token?.ifBlank { null }
            ?: _uiState.value.settings.gitToken
    }

    private fun effectiveAuthorName(): String {
        val acc = _uiState.value.gitHubHub.activeAccount
        return acc?.displayName?.ifBlank { acc.username } ?: _uiState.value.settings.gitAuthorName
    }

    private suspend fun bootstrapWorkspace() = withContext(Dispatchers.IO) {
        val defaultProject = fileRepository.ensureDefaultProject()
        val lastId = settingsRepository.lastProjectIdFlow.first()
        val projects = fileRepository.listProjects()
        val chosen = projects.firstOrNull { it.id == lastId } ?: defaultProject
        openProjectInternal(chosen)
    }

    fun onFirstTimeSetupFinished() {
        terminalController.onFirstTimeSetupFinished()
    }

    fun selectDrawerTab(tab: DrawerTab) {
        _uiState.update { it.copy(drawerTab = tab) }
        if (tab == DrawerTab.GIT) refreshGit()
        if (tab == DrawerTab.EXTENSIONS) {
            terminalController.ensureRepoCatalogLoaded()
        }
    }

    fun toggleFolderExpanded(relativePath: String) {
        _uiState.update { state ->
            val next = state.expandedFolders.toMutableSet()
            if (relativePath in next) next.remove(relativePath) else next.add(relativePath)
            state.copy(expandedFolders = next)
        }
    }

    fun switchProject(project: ProjectInfo) {
        viewModelScope.launch {
            saveAllOpenTabs()
            openProjectInternal(project)
        }
    }

    private suspend fun openProjectInternal(project: ProjectInfo) = withContext(Dispatchers.IO) {
        settingsRepository.saveLastProjectId(project.id)
        val projects = fileRepository.listProjects()
        val gitState = gitEngine.loadRepoState(project.id)
        val statusMap = gitState.changes.associate { it.relativePath to it.status }
        val tree = fileRepository.buildFileTree(project.id, statusMap)
        val allFiles = fileRepository.listAllRelativeFiles(project.id)
        val entryFile = allFiles.firstOrNull { it.equals("index.html", ignoreCase = true) }
            ?: allFiles.firstOrNull { it.endsWith(".md", ignoreCase = true) || it.endsWith(".svg", ignoreCase = true) }
            ?: allFiles.firstOrNull()

        val revisions = localHistoryStore.listRevisions(project.id)
        val initialTab = if (entryFile != null) {
            val content = fileRepository.readFile(project.id, entryFile)
            val fileName = entryFile.substringAfterLast('/')
            OpenTab(
                relativePath = entryFile,
                name = fileName,
                language = CodeLanguage.fromFileName(fileName),
                content = TextFieldValue(content, TextRange(0)),
                savedContent = content
            )
        } else null

        _uiState.update {
            it.copy(
                projects = projects,
                activeProject = project,
                fileTree = tree,
                gitState = gitState,
                localRevisions = revisions,
                openTabs = if (initialTab != null) listOf(initialTab) else emptyList(),
                activeTabPath = initialTab?.relativePath,
                completions = emptyList(),
                globalSearchResults = emptyList(),
                overlay = WorkspaceOverlay.None,
                gitHubHub = it.gitHubHub.copy(
                    remoteBranches = emptyList(),
                    selectedCommitBranch = gitState.currentBranch,
                    remoteCommits = emptyList(),
                    remoteCommitsPage = 1,
                    hasMoreRemoteCommits = false,
                    workflows = emptyList(),
                    workflowRuns = emptyList(),
                    activeRunJobs = emptyList(),
                    activeJobLogs = emptyMap(),
                    loadingJobLogIds = emptySet(),
                    runLogsError = null
                )
            )
        }

        if (initialTab != null) {
            scheduleDiagnostics(initialTab.content.text, initialTab.language)
        }
    }

    fun createProject(name: String, template: ProjectTemplate) {
        viewModelScope.launch {
            saveAllOpenTabs()
            val created = fileRepository.createProject(name, template)
            openProjectInternal(created)
            showToast("Created '${created.name}' (${template.badge})")
        }
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            val updated = fileRepository.renameProject(projectId, newName) ?: return@launch
            val projects = fileRepository.listProjects()
            _uiState.update { state ->
                state.copy(
                    projects = projects,
                    activeProject = if (state.activeProject?.id == projectId) updated else state.activeProject
                )
            }
            showToast("Renamed project to '${updated.name}'")
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            fileRepository.deleteProject(projectId)
            val remaining = fileRepository.listProjects()
            if (remaining.isEmpty()) {
                val fresh = fileRepository.ensureDefaultProject()
                openProjectInternal(fresh)
            } else if (_uiState.value.activeProject?.id == projectId) {
                openProjectInternal(remaining.first())
            } else {
                _uiState.update { it.copy(projects = remaining) }
            }
            showToast("Project deleted")
        }
    }

    fun openFile(relativePath: String, jumpToLine: Int? = null) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val existing = _uiState.value.openTabs.firstOrNull { it.relativePath == relativePath }
        if (existing != null) {
            _uiState.update { it.copy(activeTabPath = relativePath, overlay = WorkspaceOverlay.None) }
            if (jumpToLine != null) moveCursorToLine(jumpToLine)
            scheduleDiagnostics(existing.content.text, existing.language)
            return
        }

        viewModelScope.launch {
            val content = fileRepository.readFile(projectId, relativePath)
            val fileName = relativePath.substringAfterLast('/')
            val lang = CodeLanguage.fromFileName(fileName)
            val initialCursor = if (jumpToLine != null) lineOffset(content, jumpToLine) else 0
            val newTab = OpenTab(
                relativePath = relativePath,
                name = fileName,
                language = lang,
                content = TextFieldValue(content, TextRange(initialCursor)),
                savedContent = content
            )
            _uiState.update { state ->
                state.copy(
                    openTabs = state.openTabs + newTab,
                    activeTabPath = relativePath,
                    overlay = WorkspaceOverlay.None,
                    completions = emptyList()
                )
            }
            scheduleDiagnostics(content, lang)
        }
    }

    fun selectTab(relativePath: String) {
        val tab = _uiState.value.openTabs.firstOrNull { it.relativePath == relativePath } ?: return
        _uiState.update { it.copy(activeTabPath = relativePath, completions = emptyList()) }
        scheduleDiagnostics(tab.content.text, tab.language)
    }

    fun closeTab(relativePath: String) {
        viewModelScope.launch {
            val state = _uiState.value
            val tab = state.openTabs.firstOrNull { it.relativePath == relativePath }
            if (tab != null && tab.isDirty) {
                val projectId = state.activeProject?.id
                if (projectId != null) fileRepository.writeFile(projectId, tab.relativePath, tab.content.text)
            }
            val remaining = state.openTabs.filterNot { it.relativePath == relativePath }
            val nextActive = when {
                state.activeTabPath != relativePath -> state.activeTabPath
                else -> remaining.lastOrNull()?.relativePath
            }
            _uiState.update { it.copy(openTabs = remaining, activeTabPath = nextActive, completions = emptyList()) }
            refreshTreeAndGit()
        }
    }

    fun onEditorValueChange(newValue: TextFieldValue) {
        val state = _uiState.value
        val active = state.activeTab ?: return
        val oldText = active.content.text
        val adjustedValue = AutoBlockCompleter.processEdit(
            oldValue = active.content,
            newValue = newValue,
            language = active.language,
            settings = state.settings
        )

        val textChanged = adjustedValue.text != oldText
        val selectionChanged = adjustedValue.selection != active.content.selection
        val now = System.currentTimeMillis()
        val maxUndo = if (adjustedValue.text.length > 40_000) {
            DevicePerformanceProfile.maxUndoHistory.coerceAtMost(10)
        } else {
            DevicePerformanceProfile.maxUndoHistory
        }
        val shouldRecordUndo = textChanged && (
            active.undoStack.isEmpty() ||
                kotlin.math.abs(adjustedValue.text.length - oldText.length) > 1 ||
                (now - lastUndoSnapshotMs) > 400L
            )
        if (shouldRecordUndo) {
            lastUndoSnapshotMs = now
        }
        val updatedUndo = if (shouldRecordUndo) {
            (active.undoStack + active.content).takeLast(maxUndo)
        } else active.undoStack

        val updatedTab = active.copy(
            content = adjustedValue,
            undoStack = updatedUndo,
            redoStack = if (textChanged) emptyList() else active.redoStack
        )

        val currentToken = if (state.settings.showAutocomplete && adjustedValue.selection.collapsed) {
            EmmetAndCompletion.extractTokenRange(adjustedValue.text, adjustedValue.selection.start).second
        } else ""

        _uiState.update { s ->
            s.copy(
                openTabs = s.openTabs.map { if (it.relativePath == active.relativePath) updatedTab else it },
                completions = if (!state.settings.showAutocomplete || currentToken.isEmpty()) emptyList() else s.completions
            )
        }

        if (textChanged) {
            scheduleDiagnostics(adjustedValue.text, active.language)
        }

        if (state.settings.showAutocomplete && adjustedValue.selection.collapsed && currentToken.isNotEmpty()) {
            if (textChanged || selectionChanged) {
                scheduleCompletions(
                    text = adjustedValue.text,
                    cursorPos = adjustedValue.selection.start,
                    language = active.language,
                    customSnippets = state.customSnippets
                )
            }
        } else {
            completionsJob?.cancel()
        }
    }

    fun applyCompletion(item: CompletionItem) {
        val active = _uiState.value.activeTab ?: return
        val text = active.content.text
        val cursor = active.content.selection.start.coerceIn(0, text.length)
        val (tokenStart, rawToken) = EmmetAndCompletion.extractTokenRange(text, cursor)

        // Preserve current line indentation for multi-line block/snippet insertions
        val lineStart = text.lastIndexOf('\n', (tokenStart - 1).coerceAtLeast(0)) + 1
        val lineIndent = if (lineStart <= tokenStart) {
            text.substring(lineStart, tokenStart).takeWhile { it == ' ' || it == '\t' }
        } else ""
        val indentedInsert = if ('\n' in item.insertText && lineIndent.isNotEmpty()) {
            item.insertText.replace("\n", "\n$lineIndent")
        } else {
            item.insertText
        }

        // If user typed `arr.forE` and selected a method `forEach(...)`, replace only `forE` after the dot
        val replaceStart = if ('.' in rawToken && !indentedInsert.contains('.') && !item.label.contains('.')) {
            val dotPos = text.lastIndexOf('.', (cursor - 1).coerceAtLeast(0))
            if (dotPos >= tokenStart) dotPos + 1 else tokenStart
        } else {
            tokenStart
        }

        val updatedText = text.substring(0, replaceStart) + indentedInsert + text.substring(cursor)
        val adjustedOffset = if ('\n' in item.insertText && lineIndent.isNotEmpty() && item.cursorOffsetFromEnd > 0) {
            val trailingLinesAfterCursor = item.insertText.takeLast(item.cursorOffsetFromEnd).count { it == '\n' }
            item.cursorOffsetFromEnd + trailingLinesAfterCursor * lineIndent.length
        } else {
            item.cursorOffsetFromEnd
        }
        val targetCursor = (replaceStart + indentedInsert.length - adjustedOffset).coerceIn(0, updatedText.length)
        replaceActiveTabValue(TextFieldValue(updatedText, TextRange(targetCursor), composition = null))
    }

    fun triggerEmmetExpand() {
        val active = _uiState.value.activeTab ?: return
        val text = active.content.text
        val cursor = active.content.selection.start.coerceIn(0, text.length)
        val before = text.substring(0, cursor)
        val token = before.takeLastWhile { !it.isWhitespace() && it != '<' && it != ';' }
        val expanded = EmmetAndCompletion.expandEmmet(token, active.language)
        if (expanded != null) {
            val start = cursor - token.length
            val updatedText = text.substring(0, start) + expanded + text.substring(cursor)
            val newPos = (start + expanded.length).coerceIn(0, updatedText.length)
            replaceActiveTabValue(TextFieldValue(updatedText, TextRange(newPos), composition = null))
            showToast("Emmet expanded '$token'")
        } else {
            // Fall back to inserting a tab indent
            insertSymbol(" ".repeat(_uiState.value.settings.tabSize))
        }
    }

    fun insertSymbol(symbol: String, cursorBackOffset: Int = 0) {
        val state = _uiState.value
        val active = state.activeTab ?: return
        val sel = active.content.selection
        val text = active.content.text
        val start = sel.min.coerceIn(0, text.length)
        val end = sel.max.coerceIn(0, text.length)
        val nextText = text.substring(0, start) + symbol + text.substring(end)
        val nextCursor = (start + symbol.length - cursorBackOffset).coerceIn(0, nextText.length)
        replaceActiveTabValue(TextFieldValue(nextText, TextRange(nextCursor), composition = null))
        if (state.settings.showAutocomplete) {
            scheduleCompletions(nextText, nextCursor, active.language, state.customSnippets)
        }
    }

    fun moveCursorBy(delta: Int) {
        val active = _uiState.value.activeTab ?: return
        val next = (active.content.selection.start + delta).coerceIn(0, active.content.text.length)
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map {
                    if (it.relativePath == active.relativePath) {
                        it.copy(content = it.content.copy(selection = TextRange(next)))
                    } else it
                }
            )
        }
    }

    fun toggleLineComment() {
        val active = _uiState.value.activeTab ?: return
        val text = active.content.text
        val cursor = active.content.selection.start.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)) + 1
        val lineEnd = text.indexOf('\n', cursor).let { if (it == -1) text.length else it }
        val line = text.substring(lineStart, lineEnd)

        val prefix = "${active.language.lineComment} "
        val suffix = if (active.language.commentSuffix.isNotEmpty()) " ${active.language.commentSuffix}" else ""
        val trimmed = line.trimStart()
        val leadingSpaces = line.takeWhile { it == ' ' || it == '\t' }

        val replacedLine = if (trimmed.startsWith(prefix.trim()) && (suffix.isEmpty() || trimmed.endsWith(suffix.trim()))) {
            val withoutPrefix = trimmed.removePrefix(prefix).removePrefix(prefix.trim())
            val withoutSuffix = if (suffix.isNotEmpty()) withoutPrefix.removeSuffix(suffix).removeSuffix(suffix.trim()) else withoutPrefix
            leadingSpaces + withoutSuffix
        } else {
            "$leadingSpaces$prefix$trimmed$suffix"
        }

        val nextText = text.substring(0, lineStart) + replacedLine + text.substring(lineEnd)
        replaceActiveTabValue(TextFieldValue(nextText, TextRange((lineStart + replacedLine.length).coerceAtMost(nextText.length))))
    }

    fun duplicateCurrentLine() {
        val active = _uiState.value.activeTab ?: return
        val text = active.content.text
        val cursor = active.content.selection.start.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)) + 1
        val lineEnd = text.indexOf('\n', cursor).let { if (it == -1) text.length else it }
        val line = text.substring(lineStart, lineEnd)
        val nextText = text.substring(0, lineEnd) + "\n" + line + text.substring(lineEnd)
        val nextCursor = (lineEnd + 1 + line.length).coerceAtMost(nextText.length)
        replaceActiveTabValue(TextFieldValue(nextText, TextRange(nextCursor)))
    }

    fun undo() {
        val active = _uiState.value.activeTab ?: return
        if (active.undoStack.isEmpty()) return
        val previous = active.undoStack.last()
        val updated = active.copy(
            content = previous,
            undoStack = active.undoStack.dropLast(1),
            redoStack = (active.redoStack + active.content).takeLast(DevicePerformanceProfile.maxUndoHistory)
        )
        _uiState.update { state ->
            state.copy(openTabs = state.openTabs.map { if (it.relativePath == active.relativePath) updated else it })
        }
        scheduleDiagnostics(previous.text, active.language)
    }

    fun redo() {
        val active = _uiState.value.activeTab ?: return
        if (active.redoStack.isEmpty()) return
        val nextVal = active.redoStack.last()
        val updated = active.copy(
            content = nextVal,
            undoStack = (active.undoStack + active.content).takeLast(DevicePerformanceProfile.maxUndoHistory),
            redoStack = active.redoStack.dropLast(1)
        )
        _uiState.update { state ->
            state.copy(openTabs = state.openTabs.map { if (it.relativePath == active.relativePath) updated else it })
        }
        scheduleDiagnostics(nextVal.text, active.language)
    }

    fun formatActiveFile() {
        val projectId = _uiState.value.activeProject?.id
        val active = _uiState.value.activeTab ?: return
        val tabSize = _uiState.value.settings.tabSize
        viewModelScope.launch {
            val formatted = withContext(Dispatchers.Default) {
                EmmetAndCompletion.formatCode(
                    code = active.content.text,
                    language = active.language,
                    tabSize = tabSize
                )
            }
            if (projectId != null) {
                launch(Dispatchers.IO) {
                    val revs = localHistoryStore.recordSnapshot(projectId, active.relativePath, active.content.text, "Pre-Format")
                    _uiState.update { it.copy(localRevisions = revs) }
                }
            }
            replaceActiveTabValue(TextFieldValue(formatted, TextRange(formatted.length.coerceAtMost(active.content.selection.start))))
            showToast("Formatted ${active.name}")
        }
    }

    fun changeActiveLanguage(language: CodeLanguage) {
        val active = _uiState.value.activeTab ?: return
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map {
                    if (it.relativePath == active.relativePath) it.copy(language = language) else it
                }
            )
        }
        scheduleDiagnostics(active.content.text, language)
    }

    fun saveActiveFile() {
        val projectId = _uiState.value.activeProject?.id ?: return
        val active = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            fileRepository.writeFile(projectId, active.relativePath, active.content.text)
            val revs = localHistoryStore.recordSnapshot(projectId, active.relativePath, active.content.text, "Manual Save")
            _uiState.update { state ->
                state.copy(
                    localRevisions = revs,
                    openTabs = state.openTabs.map {
                        if (it.relativePath == active.relativePath) it.copy(savedContent = it.content.text) else it
                    }
                )
            }
            refreshTreeAndGit()
            showToast("Saved ${active.name}")
        }
    }

    suspend fun saveAllOpenTabs() {
        val projectId = _uiState.value.activeProject?.id ?: return
        val dirtyTabs = _uiState.value.openTabs.filter { it.isDirty }
        if (dirtyTabs.isEmpty()) return
        var latestRevs = _uiState.value.localRevisions
        dirtyTabs.forEach { tab ->
            fileRepository.writeFile(projectId, tab.relativePath, tab.content.text)
            latestRevs = localHistoryStore.recordSnapshot(projectId, tab.relativePath, tab.content.text, "Auto-Save")
        }
        _uiState.update { state ->
            state.copy(
                localRevisions = latestRevs,
                openTabs = state.openTabs.map { it.copy(savedContent = it.content.text) }
            )
        }
        refreshTreeAndGit()
    }

    fun createNewFile(relativePath: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val clean = relativePath.trim().trimStart('/')
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val ok = fileRepository.createFile(projectId, clean)
            if (ok) {
                refreshTreeAndGit()
                openFile(clean)
                showToast("Created $clean")
            } else {
                showToast("File already exists or invalid path")
            }
        }
    }

    fun createNewFolder(relativePath: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val clean = relativePath.trim().trimStart('/')
        if (clean.isEmpty()) return
        viewModelScope.launch {
            fileRepository.createFolder(projectId, clean)
            _uiState.update { it.copy(expandedFolders = it.expandedFolders + clean) }
            refreshTreeAndGit()
            showToast("Created folder '$clean'")
        }
    }

    fun renameFileOrFolder(oldRelativePath: String, newName: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val newRelPath = fileRepository.renameFileOrFolder(projectId, oldRelativePath, newName)
            if (newRelPath != null) {
                _uiState.update { state ->
                    val updatedTabs = state.openTabs.map { tab ->
                        if (tab.relativePath == oldRelativePath) {
                            val name = newRelPath.substringAfterLast('/')
                            tab.copy(relativePath = newRelPath, name = name, language = CodeLanguage.fromFileName(name))
                        } else tab
                    }
                    state.copy(
                        openTabs = updatedTabs,
                        activeTabPath = if (state.activeTabPath == oldRelativePath) newRelPath else state.activeTabPath
                    )
                }
                refreshTreeAndGit()
                showToast("Renamed to $newName")
            }
        }
    }

    fun duplicateFile(relativePath: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val copyPath = fileRepository.duplicateFile(projectId, relativePath)
            if (copyPath != null) {
                refreshTreeAndGit()
                openFile(copyPath)
                showToast("Duplicated to $copyPath")
            }
        }
    }

    fun deleteFileOrFolder(relativePath: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val fileObj = fileRepository.resolveProjectFile(projectId, relativePath)
            if (fileObj != null && fileObj.isFile) {
                val backupContent = runCatching { fileObj.readText() }.getOrDefault("")
                val revs = localHistoryStore.recordSnapshot(projectId, relativePath, backupContent, "Pre-Delete")
                _uiState.update { it.copy(localRevisions = revs) }
            }
            fileRepository.deleteFileOrFolder(projectId, relativePath)
            _uiState.update { state ->
                val remaining = state.openTabs.filterNot {
                    it.relativePath == relativePath || it.relativePath.startsWith("$relativePath/")
                }
                state.copy(
                    openTabs = remaining,
                    activeTabPath = if (state.activeTabPath == relativePath) remaining.lastOrNull()?.relativePath else state.activeTabPath
                )
            }
            refreshTreeAndGit()
            showToast("Deleted $relativePath")
        }
    }

    fun importSingleFile(uri: Uri) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val relPath = fileRepository.importSingleFile(projectId, uri)
            if (relPath != null) {
                refreshTreeAndGit()
                openFile(relPath)
                showToast("Imported $relPath")
            } else {
                showToast("Could not import selected file")
            }
        }
    }

    fun importProjectZip(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val imported = fileRepository.importProjectZip(uri)
            _uiState.update { it.copy(isBusy = false) }
            if (imported != null) {
                openProjectInternal(imported)
                showToast("Imported ZIP project '${imported.name}'")
            } else {
                showToast("No valid files found in ZIP archive")
            }
        }
    }

    fun exportProjectZip(uri: Uri) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            saveAllOpenTabs()
            val ok = fileRepository.exportProjectZip(projectId, uri)
            showToast(if (ok) "Exported project ZIP successfully" else "ZIP export failed")
        }
    }

    // In-file Find & Replace
    fun toggleFindReplace(show: Boolean? = null) {
        _uiState.update { it.copy(showFindReplace = show ?: !it.showFindReplace) }
    }

    fun updateFindQuery(q: String) = _uiState.update { it.copy(findQuery = q) }
    fun updateReplaceQuery(q: String) = _uiState.update { it.copy(replaceQuery = q) }
    fun toggleFindCaseSensitive() = _uiState.update { it.copy(findCaseSensitive = !it.findCaseSensitive) }

    fun findNextMatch() {
        val state = _uiState.value
        val active = state.activeTab ?: return
        if (state.findQuery.isEmpty()) return
        val text = active.content.text
        val startFrom = (active.content.selection.max).coerceIn(0, text.length)
        var idx = text.indexOf(state.findQuery, startIndex = startFrom, ignoreCase = !state.findCaseSensitive)
        if (idx == -1) {
            idx = text.indexOf(state.findQuery, startIndex = 0, ignoreCase = !state.findCaseSensitive)
        }
        if (idx >= 0) {
            selectRangeInActiveTab(TextRange(idx, idx + state.findQuery.length))
        } else {
            showToast("No match for '${state.findQuery}'")
        }
    }

    fun replaceCurrentMatch() {
        val state = _uiState.value
        val active = state.activeTab ?: return
        if (state.findQuery.isEmpty()) return
        val text = active.content.text
        val sel = active.content.selection
        val selectedText = text.substring(sel.min.coerceIn(0, text.length), sel.max.coerceIn(0, text.length))
        if (selectedText.equals(state.findQuery, ignoreCase = !state.findCaseSensitive)) {
            val next = text.substring(0, sel.min) + state.replaceQuery + text.substring(sel.max)
            val newCursor = sel.min + state.replaceQuery.length
            replaceActiveTabValue(TextFieldValue(next, TextRange(newCursor)))
            findNextMatch()
        } else {
            findNextMatch()
        }
    }

    fun replaceAllInActiveFile() {
        val state = _uiState.value
        val active = state.activeTab ?: return
        if (state.findQuery.isEmpty()) return
        val regex = Regex(
            Regex.escape(state.findQuery),
            if (state.findCaseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
        )
        val count = regex.findAll(active.content.text).count()
        if (count == 0) {
            showToast("No occurrences found")
            return
        }
        val replaced = regex.replace(active.content.text, Regex.escapeReplacement(state.replaceQuery))
        replaceActiveTabValue(TextFieldValue(replaced, TextRange(0)))
        showToast("Replaced $count occurrences")
    }

    // Global Project Search & Replace
    fun updateGlobalSearch(query: String, replace: String? = null, caseSensitive: Boolean? = null, regex: Boolean? = null) {
        _uiState.update { state ->
            state.copy(
                globalSearchQuery = query,
                globalReplaceQuery = replace ?: state.globalReplaceQuery,
                globalSearchCaseSensitive = caseSensitive ?: state.globalSearchCaseSensitive,
                globalSearchRegex = regex ?: state.globalSearchRegex
            )
        }
        runGlobalSearch()
    }

    fun runGlobalSearch() {
        val state = _uiState.value
        val projectId = state.activeProject?.id ?: return
        viewModelScope.launch {
            saveAllOpenTabs()
            val results = fileRepository.searchInProject(
                projectId = projectId,
                query = state.globalSearchQuery,
                caseSensitive = state.globalSearchCaseSensitive,
                useRegex = state.globalSearchRegex
            )
            _uiState.update { it.copy(globalSearchResults = results) }
        }
    }

    fun runGlobalReplace() {
        val state = _uiState.value
        val projectId = state.activeProject?.id ?: return
        viewModelScope.launch {
            saveAllOpenTabs()
            val count = fileRepository.replaceInProject(
                projectId = projectId,
                query = state.globalSearchQuery,
                replacement = state.globalReplaceQuery,
                caseSensitive = state.globalSearchCaseSensitive,
                useRegex = state.globalSearchRegex
            )
            reloadOpenTabsFromDisk()
            runGlobalSearch()
            refreshTreeAndGit()
            showToast("Replaced $count matches across project")
        }
    }

    // Git Operations
    fun refreshGit() {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            saveAllOpenTabs()
            val gitState = gitEngine.loadRepoState(projectId)
            val statusMap = gitState.changes.associate { it.relativePath to it.status }
            val tree = fileRepository.buildFileTree(projectId, statusMap)
            _uiState.update { it.copy(gitState = gitState, fileTree = tree) }
            refreshGitPanelRemoteData()
        }
    }

    fun refreshGitPanelRemoteData() {
        val token = effectiveGitHubToken()
        val gitState = _uiState.value.gitState
        val parsed = GitHubApiClient.parseOwnerRepo(gitState.remoteUrl)
        val branch = _uiState.value.gitHubHub.selectedCommitBranch.ifBlank { gitState.currentBranch }
        viewModelScope.launch {
            if (token.isNotBlank() && _uiState.value.gitHubHub.myRepos.isEmpty()) {
                launch { loadMyGitHubReposInternal(token) }
            }
            if (parsed == null) return@launch
            val (owner, repo) = parsed
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true, errorMessage = null)) }
            val branchesJob = launch {
                gitHubApi.listRemoteBranches(owner, repo, token).onSuccess { branches ->
                    _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(remoteBranches = branches)) }
                }
            }
            val commitsJob = launch { loadRemoteCommitsInternal(owner, repo, branch, token, page = 1, append = false) }
            val workflowsJob = launch { loadWorkflowsAndRunsInternal(owner, repo, token) }
            branchesJob.join()
            commitsJob.join()
            workflowsJob.join()
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun gitInitRepo(remoteUrl: String = "") {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            saveAllOpenTabs()
            val gitState = gitEngine.initRepo(projectId, remoteUrl)
            _uiState.update { it.copy(gitState = gitState) }
            refreshTreeAndGit()
            if (remoteUrl.isNotBlank()) refreshGitPanelRemoteData()
            showToast("Initialized Git repository")
        }
    }

    fun gitSetRemote(remoteUrl: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val cleaned = remoteUrl.trim()
        viewModelScope.launch {
            val gitState = gitEngine.setRemoteUrl(projectId, cleaned)
            _uiState.update {
                it.copy(
                    gitState = gitState,
                    gitHubHub = it.gitHubHub.copy(
                        remoteBranches = emptyList(),
                        selectedCommitBranch = gitState.currentBranch,
                        remoteCommits = emptyList(),
                        remoteCommitsPage = 1,
                        hasMoreRemoteCommits = false,
                        workflows = emptyList(),
                        workflowRuns = emptyList(),
                        activeRunJobs = emptyList(),
                        activeJobLogs = emptyMap(),
                        runLogsError = null
                    )
                )
            }
            refreshTreeAndGit()
            if (cleaned.isBlank()) {
                showToast("Removed remote origin URL")
            } else {
                showToast("Updated remote origin URL")
                refreshGitPanelRemoteData()
            }
        }
    }

    fun gitToggleStage(relativePath: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val gitState = gitEngine.toggleStage(projectId, relativePath)
            _uiState.update { it.copy(gitState = gitState) }
        }
    }

    fun gitStageAll(stage: Boolean) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val gitState = gitEngine.stageAll(projectId, stage)
            _uiState.update { it.copy(gitState = gitState) }
        }
    }

    fun gitDiscardChange(change: GitFileChange) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            if (change.newContent.isNotEmpty()) {
                val revs = localHistoryStore.recordSnapshot(projectId, change.relativePath, change.newContent, "Pre-Discard")
                _uiState.update { it.copy(localRevisions = revs) }
            }
            val gitState = gitEngine.discardChange(projectId, change)
            reloadOpenTabsFromDisk()
            _uiState.update { it.copy(gitState = gitState, overlay = WorkspaceOverlay.None) }
            refreshTreeAndGit()
            showToast("Discarded changes in ${change.relativePath}")
        }
    }

    fun gitCommit(message: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val author = effectiveAuthorName()
        viewModelScope.launch {
            saveAllOpenTabs()
            gitEngine.commit(projectId, message, author)
                .onSuccess { gitState ->
                    _uiState.update { it.copy(gitState = gitState) }
                    refreshTreeAndGit()
                    showToast("Committed to ${gitState.currentBranch}")
                }
                .onFailure { showToast(it.message ?: "Commit failed") }
        }
    }

    fun openLocalCommitDiff(commit: GitCommit) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val diffs = gitEngine.getCommitFileDiffs(projectId, commit)
            _uiState.update { it.copy(overlay = WorkspaceOverlay.CommitDiff(commit, diffs)) }
        }
    }

    fun gitRevertCommit(commit: GitCommit) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val author = effectiveAuthorName()
        viewModelScope.launch {
            saveAllOpenTabs()
            gitEngine.revertCommit(projectId, commit, author)
                .onSuccess { gitState ->
                    reloadOpenTabsFromDisk()
                    _uiState.update { it.copy(gitState = gitState, overlay = WorkspaceOverlay.None) }
                    refreshTreeAndGit()
                    showToast("Reverted commit ${commit.hash}")
                }
                .onFailure { showToast(it.message ?: "Revert failed") }
        }
    }

    fun gitResetToCommit(commitHash: String, hard: Boolean) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            saveAllOpenTabs()
            gitEngine.resetToCommit(projectId, commitHash, hard)
                .onSuccess { gitState ->
                    if (hard) reloadOpenTabsFromDisk()
                    _uiState.update { it.copy(gitState = gitState, overlay = WorkspaceOverlay.None) }
                    refreshTreeAndGit()
                    showToast(if (hard) "Hard reset to $commitHash" else "Soft reset to $commitHash")
                }
                .onFailure { showToast(it.message ?: "Reset failed") }
        }
    }

    fun gitStashSave(message: String = "") {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            saveAllOpenTabs()
            gitEngine.stashSave(projectId, message)
                .onSuccess { gitState ->
                    reloadOpenTabsFromDisk()
                    _uiState.update { it.copy(gitState = gitState) }
                    refreshTreeAndGit()
                    showToast("Stashed working changes")
                }
                .onFailure { showToast(it.message ?: "Stash failed") }
        }
    }

    fun gitStashPop(stashId: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            gitEngine.stashPop(projectId, stashId)
                .onSuccess { gitState ->
                    reloadOpenTabsFromDisk()
                    _uiState.update { it.copy(gitState = gitState) }
                    refreshTreeAndGit()
                    showToast("Applied & popped stash")
                }
                .onFailure { showToast(it.message ?: "Stash pop failed") }
        }
    }

    fun gitStashDrop(stashId: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val gitState = gitEngine.stashDrop(projectId, stashId)
            _uiState.update { it.copy(gitState = gitState) }
            showToast("Dropped stash")
        }
    }

    fun gitCreateBranch(branchName: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            gitEngine.createBranch(projectId, branchName)
                .onSuccess { gitState ->
                    _uiState.update { it.copy(gitState = gitState) }
                    showToast("Switched to new branch '${gitState.currentBranch}'")
                }
                .onFailure { showToast(it.message ?: "Could not create branch") }
        }
    }

    fun gitCheckoutBranch(branchName: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            saveAllOpenTabs()
            gitEngine.checkoutBranch(projectId, branchName)
                .onSuccess { gitState ->
                    reloadOpenTabsFromDisk()
                    _uiState.update { it.copy(gitState = gitState) }
                    refreshTreeAndGit()
                    showToast("Checked out '$branchName'")
                }
                .onFailure { showToast(it.message ?: "Checkout failed") }
        }
    }

    fun gitMergeBranch(sourceBranch: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val author = effectiveAuthorName()
        viewModelScope.launch {
            saveAllOpenTabs()
            gitEngine.mergeBranch(projectId, sourceBranch, author)
                .onSuccess { gitState ->
                    reloadOpenTabsFromDisk()
                    _uiState.update { it.copy(gitState = gitState) }
                    refreshTreeAndGit()
                    showToast("Merged '$sourceBranch' into ${gitState.currentBranch}")
                }
                .onFailure { showToast(it.message ?: "Merge failed") }
        }
    }

    fun gitDeleteBranch(branchName: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            gitEngine.deleteBranch(projectId, branchName)
                .onSuccess { gitState ->
                    _uiState.update { it.copy(gitState = gitState) }
                    refreshTreeAndGit()
                    showToast("Deleted branch '$branchName'")
                }
                .onFailure { showToast(it.message ?: "Delete branch failed") }
        }
    }

    fun gitCheckoutRemoteBranch(remoteBranch: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val token = effectiveGitHubToken()
        val author = effectiveAuthorName()
        viewModelScope.launch {
            saveAllOpenTabs()
            _uiState.update { it.copy(gitState = it.gitState.copy(isSyncing = true)) }
            gitEngine.checkoutRemoteBranch(projectId, remoteBranch, token, author)
                .onSuccess { gitState ->
                    reloadOpenTabsFromDisk()
                    _uiState.update {
                        it.copy(
                            gitState = gitState.copy(isSyncing = false),
                            gitHubHub = it.gitHubHub.copy(selectedCommitBranch = remoteBranch)
                        )
                    }
                    refreshTreeAndGit()
                    loadRemoteCommits(remoteBranch)
                    showToast("Checked out origin/$remoteBranch")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(gitState = it.gitState.copy(isSyncing = false)) }
                    showToast(err.message ?: "Failed to checkout origin/$remoteBranch")
                }
        }
    }

    fun gitCloneRepository(repoUrl: String, branch: String, tokenOverride: String = "") {
        val effectiveToken = effectiveGitHubToken(tokenOverride)
        val author = effectiveAuthorName()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            gitEngine.cloneRemoteRepository(repoUrl, branch, effectiveToken, author)
                .onSuccess { projectId ->
                    val projects = fileRepository.listProjects()
                    val cloned = projects.firstOrNull { it.id == projectId }
                    if (cloned != null) openProjectInternal(cloned)
                    showToast("Cloned repository successfully")
                }
                .onFailure { err -> showToast(err.message ?: "Clone failed") }
            _uiState.update { it.copy(isBusy = false) }
        }
    }

    fun gitPullRemote(fastForwardOnly: Boolean = false) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val token = effectiveGitHubToken()
        val author = effectiveAuthorName()
        viewModelScope.launch {
            saveAllOpenTabs()
            _uiState.update { it.copy(gitState = it.gitState.copy(isSyncing = true)) }
            gitEngine.pullFromRemote(projectId, token, author, fastForwardOnly)
                .onSuccess { gitState ->
                    reloadOpenTabsFromDisk()
                    _uiState.update { it.copy(gitState = gitState.copy(isSyncing = false)) }
                    refreshTreeAndGit()
                    showToast(gitState.lastSyncMessage ?: if (fastForwardOnly) "Fast-forwarded" else "Pulled latest changes")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(gitState = it.gitState.copy(isSyncing = false)) }
                    showToast(err.message ?: "Pull failed")
                }
        }
    }

    fun gitPushRemote(commitMessage: String = "Push from RonIDE", force: Boolean = false) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            saveAllOpenTabs()
            _uiState.update { it.copy(gitState = it.gitState.copy(isSyncing = true)) }
            gitEngine.pushToRemote(projectId, token, commitMessage, force)
                .onSuccess { msg ->
                    val refreshed = gitEngine.loadRepoState(projectId)
                    _uiState.update { it.copy(gitState = refreshed.copy(isSyncing = false, lastSyncMessage = msg)) }
                    showToast(msg)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(gitState = it.gitState.copy(isSyncing = false)) }
                    showToast(err.message ?: "Push failed")
                }
        }
    }

    // Multiple GitHub Accounts & GitHub Studio Hub
    fun openGitHubHub() {
        _uiState.update { it.copy(overlay = WorkspaceOverlay.GitHubHub) }
        refreshGitHubHubAll()
    }

    fun addGitHubAccount(token: String, label: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true, errorMessage = null)) }
            gitHubApi.verifyAccount(token, label)
                .onSuccess { account ->
                    val existing = _uiState.value.gitHubHub.accounts.filterNot {
                        it.username.equals(account.username, ignoreCase = true)
                    }
                    val updated = listOf(account) + existing
                    settingsRepository.saveGitHubAccounts(updated)
                    settingsRepository.setActiveGitHubAccountId(account.id)
                    settingsRepository.updateSettings {
                        it.copy(gitAuthorName = account.displayName, gitAuthorEmail = account.email)
                    }
                    _uiState.update {
                        it.copy(gitHubHub = it.gitHubHub.copy(accounts = updated, activeAccountId = account.id, isLoading = false))
                    }
                    showToast("Signed in as @${account.username}")
                    refreshGitHubHubAll()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false, errorMessage = err.message)) }
                    showToast(err.message ?: "Account verification failed")
                }
        }
    }

    fun selectGitHubAccount(accountId: String) {
        viewModelScope.launch {
            val acc = _uiState.value.gitHubHub.accounts.firstOrNull { it.id == accountId } ?: return@launch
            settingsRepository.setActiveGitHubAccountId(accountId)
            settingsRepository.updateSettings {
                it.copy(gitAuthorName = acc.displayName, gitAuthorEmail = acc.email)
            }
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(activeAccountId = accountId)) }
            showToast("Switched active GitHub account to @${acc.username}")
            refreshGitHubHubAll()
        }
    }

    fun removeGitHubAccount(accountId: String) {
        viewModelScope.launch {
            val remaining = _uiState.value.gitHubHub.accounts.filterNot { it.id == accountId }
            settingsRepository.saveGitHubAccounts(remaining)
            val nextActive = if (_uiState.value.gitHubHub.activeAccountId == accountId) remaining.firstOrNull()?.id else _uiState.value.gitHubHub.activeAccountId
            settingsRepository.setActiveGitHubAccountId(nextActive)
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(accounts = remaining, activeAccountId = nextActive)) }
            showToast("Removed GitHub account")
        }
    }

    fun refreshGitHubHubAll() {
        val token = effectiveGitHubToken()
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl)
        val branch = _uiState.value.gitHubHub.selectedCommitBranch.ifBlank { _uiState.value.gitState.currentBranch }
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true, errorMessage = null)) }
            if (token.isNotBlank()) {
                launch { loadMyGitHubReposInternal(token) }
                launch { loadGistsInternal(token) }
            }
            if (parsed != null) {
                val (owner, repo) = parsed
                launch {
                    gitHubApi.listRemoteBranches(owner, repo, token).onSuccess { branches ->
                        _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(remoteBranches = branches)) }
                    }
                }
                launch { loadRemoteCommitsInternal(owner, repo, branch, token) }
                launch { loadPullRequestsInternal(owner, repo, _uiState.value.gitHubHub.prFilter, token) }
                launch { loadWorkflowsAndRunsInternal(owner, repo, token) }
                launch { loadIssuesInternal(owner, repo, _uiState.value.gitHubHub.issueFilter, token) }
                launch { loadReleasesInternal(owner, repo, token) }
            }
            delay(350)
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    private suspend fun loadMyGitHubReposInternal(token: String) {
        gitHubApi.listMyRepos(token)
            .onSuccess { repos -> _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(myRepos = repos)) } }
            .onFailure { err -> _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(errorMessage = err.message)) } }
    }

    private suspend fun loadRemoteCommitsInternal(
        owner: String,
        repo: String,
        branch: String,
        token: String,
        page: Int = 1,
        append: Boolean = false
    ) {
        val perPage = 50
        gitHubApi.listRemoteCommits(owner, repo, branch, token, page = page, perPage = perPage)
            .onSuccess { commits ->
                _uiState.update { state ->
                    val merged = if (append) {
                        (state.gitHubHub.remoteCommits + commits).distinctBy { it.sha }
                    } else {
                        commits
                    }
                    state.copy(
                        gitHubHub = state.gitHubHub.copy(
                            remoteCommits = merged,
                            selectedCommitBranch = branch,
                            remoteCommitsPage = page,
                            hasMoreRemoteCommits = commits.size >= perPage
                        )
                    )
                }
            }
            .onFailure { err ->
                _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(errorMessage = err.message)) }
            }
    }

    private suspend fun loadPullRequestsInternal(owner: String, repo: String, state: String, token: String) {
        gitHubApi.listPullRequests(owner, repo, state, token)
            .onSuccess { prs -> _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(pullRequests = prs, prFilter = state)) } }
    }

    private suspend fun loadWorkflowsAndRunsInternal(owner: String, repo: String, token: String) {
        gitHubApi.listWorkflows(owner, repo, token).onSuccess { wfs ->
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(workflows = wfs)) }
        }
        gitHubApi.listWorkflowRuns(owner, repo, token).onSuccess { runs ->
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(workflowRuns = runs)) }
        }
    }

    private suspend fun loadIssuesInternal(owner: String, repo: String, state: String, token: String) {
        gitHubApi.listIssues(owner, repo, state, token).onSuccess { list ->
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(issues = list, issueFilter = state)) }
        }
    }

    private suspend fun loadReleasesInternal(owner: String, repo: String, token: String) {
        gitHubApi.listReleases(owner, repo, token).onSuccess { list ->
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(releases = list)) }
        }
    }

    private suspend fun loadGistsInternal(token: String) {
        gitHubApi.listGists(token).onSuccess { list ->
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(gists = list)) }
        }
    }

    fun loadMyGitHubRepos() {
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            loadMyGitHubReposInternal(token)
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun createGitHubRepo(name: String, description: String, isPrivate: Boolean, linkAndPush: Boolean) {
        val token = effectiveGitHubToken()
        val projectId = _uiState.value.activeProject?.id
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            gitHubApi.createRepository(token, name, description, isPrivate, autoInit = !linkAndPush)
                .onSuccess { created ->
                    showToast("Created GitHub repo ${created.fullName}")
                    loadMyGitHubReposInternal(token)
                    if (linkAndPush && projectId != null) {
                        saveAllOpenTabs()
                        val state = gitEngine.setRemoteUrl(projectId, created.htmlUrl, "")
                        _uiState.update { it.copy(gitState = state) }
                        gitEngine.pushToRemote(projectId, token, "Initial push from RonIDE", force = false)
                            .onSuccess { msg -> showToast(msg) }
                            .onFailure { err -> showToast(err.message ?: "Repo created, push failed") }
                        refreshTreeAndGit()
                        refreshGitPanelRemoteData()
                    }
                }
                .onFailure { err -> showToast(err.message ?: "Create repository failed") }
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun forkCurrentRemoteRepo() {
        val token = effectiveGitHubToken()
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl)
        if (parsed == null) {
            showToast("Link a GitHub remote repository first")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            gitHubApi.forkRepository(token, parsed.first, parsed.second)
                .onSuccess { forked ->
                    showToast("Forked to ${forked.fullName}")
                    loadMyGitHubReposInternal(token)
                }
                .onFailure { err -> showToast(err.message ?: "Fork failed") }
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun loadPullRequests(state: String) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true, prFilter = state)) }
            loadPullRequestsInternal(parsed.first, parsed.second, state, token)
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun createPullRequest(title: String, body: String, head: String, base: String, draft: Boolean) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl)
        if (parsed == null) {
            showToast("Link a GitHub remote repository first")
            return
        }
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            gitHubApi.createPullRequest(parsed.first, parsed.second, title, body, head, base, draft, token)
                .onSuccess { pr ->
                    showToast("Created PR #${pr.number}: ${pr.title}")
                    loadPullRequestsInternal(parsed.first, parsed.second, _uiState.value.gitHubHub.prFilter, token)
                }
                .onFailure { err -> showToast(err.message ?: "Failed to create PR") }
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun openPullRequestDiff(pr: GitHubPullRequest) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            gitHubApi.getPullRequestFiles(parsed.first, parsed.second, pr.number, token)
                .onSuccess { files ->
                    _uiState.update {
                        it.copy(
                            gitHubHub = it.gitHubHub.copy(isLoading = false),
                            overlay = WorkspaceOverlay.PatchDiff(
                                title = "PR #${pr.number}: ${pr.title}",
                                subtitle = "${pr.headBranch} -> ${pr.baseBranch} • ${files.size} file(s)",
                                files = files,
                                returnToHub = true
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
                    showToast(err.message ?: "Could not fetch PR diff")
                }
        }
    }

    fun mergePullRequest(pr: GitHubPullRequest, method: GitHubMergeMethod) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            gitHubApi.mergePullRequest(parsed.first, parsed.second, pr.number, method, pr.title, token)
                .onSuccess { msg ->
                    showToast(msg)
                    loadPullRequestsInternal(parsed.first, parsed.second, _uiState.value.gitHubHub.prFilter, token)
                }
                .onFailure { err -> showToast(err.message ?: "Merge failed") }
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun togglePullRequestState(pr: GitHubPullRequest) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        val nextState = if (pr.state == "open") "closed" else "open"
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            gitHubApi.updatePullRequestState(parsed.first, parsed.second, pr.number, nextState, token)
                .onSuccess {
                    showToast("PR #${pr.number} marked $nextState")
                    loadPullRequestsInternal(parsed.first, parsed.second, _uiState.value.gitHubHub.prFilter, token)
                }
                .onFailure { err -> showToast(err.message ?: "Failed to update PR") }
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun loadRemoteCommits(branch: String? = null) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        val targetBranch = branch ?: _uiState.value.gitHubHub.selectedCommitBranch.ifBlank { _uiState.value.gitState.currentBranch }
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            loadRemoteCommitsInternal(parsed.first, parsed.second, targetBranch, token, page = 1, append = false)
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun loadMoreRemoteCommits() {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val hub = _uiState.value.gitHubHub
        if (hub.isLoadingMoreCommits || !hub.hasMoreRemoteCommits) return
        val token = effectiveGitHubToken()
        val targetBranch = hub.selectedCommitBranch.ifBlank { _uiState.value.gitState.currentBranch }
        val nextPage = hub.remoteCommitsPage + 1
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoadingMoreCommits = true)) }
            loadRemoteCommitsInternal(parsed.first, parsed.second, targetBranch, token, page = nextPage, append = true)
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoadingMoreCommits = false)) }
        }
    }

    fun openRemoteCommitDiff(commit: GitHubRemoteCommit, returnToHub: Boolean = false) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            gitHubApi.getRemoteCommitFiles(parsed.first, parsed.second, commit.sha, token)
                .onSuccess { files ->
                    _uiState.update {
                        it.copy(
                            gitHubHub = it.gitHubHub.copy(isLoading = false),
                            overlay = WorkspaceOverlay.PatchDiff(
                                title = "${commit.shortSha}: ${commit.message}",
                                subtitle = "${commit.author} • ${commit.date} • ${files.size} file(s)",
                                files = files,
                                returnToHub = returnToHub
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
                    showToast(err.message ?: "Could not load commit diff")
                }
        }
    }

    fun loadWorkflowsAndRuns() {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            loadWorkflowsAndRunsInternal(parsed.first, parsed.second, token)
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun openWorkflowRunLogs(run: GitHubWorkflowRun, returnToHub: Boolean = false) {
        _uiState.update {
            it.copy(
                overlay = WorkspaceOverlay.WorkflowRunLogs(run = run, returnToHub = returnToHub),
                gitHubHub = it.gitHubHub.copy(
                    activeRunJobs = emptyList(),
                    activeJobLogs = emptyMap(),
                    loadingJobLogIds = emptySet(),
                    isLoadingRunJobs = true,
                    runLogsError = null
                )
            )
        }
        refreshWorkflowRunJobs(run.id)
    }

    fun refreshWorkflowRunJobs(runId: Long) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoadingRunJobs = true, runLogsError = null)) }
            gitHubApi.listWorkflowRunJobs(parsed.first, parsed.second, runId, token)
                .onSuccess { jobs ->
                    _uiState.update {
                        it.copy(
                            gitHubHub = it.gitHubHub.copy(
                                activeRunJobs = jobs,
                                isLoadingRunJobs = false,
                                runLogsError = null
                            )
                        )
                    }
                    // Prioritize failed job logs first, else first job
                    val autoJob = jobs.firstOrNull { it.conclusion == "failure" } ?: jobs.firstOrNull()
                    if (autoJob != null) {
                        loadWorkflowJobLogs(autoJob.id, force = false)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            gitHubHub = it.gitHubHub.copy(
                                isLoadingRunJobs = false,
                                runLogsError = err.message ?: "Failed to load workflow jobs"
                            )
                        )
                    }
                }
        }
    }

    fun loadWorkflowJobLogs(jobId: Long, force: Boolean = false) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val hub = _uiState.value.gitHubHub
        if (!force && (jobId in hub.activeJobLogs || jobId in hub.loadingJobLogIds)) return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    gitHubHub = it.gitHubHub.copy(
                        loadingJobLogIds = it.gitHubHub.loadingJobLogIds + jobId,
                        runLogsError = null
                    )
                )
            }
            gitHubApi.getWorkflowJobLogs(parsed.first, parsed.second, jobId, token)
                .onSuccess { logText ->
                    _uiState.update {
                        it.copy(
                            gitHubHub = it.gitHubHub.copy(
                                activeJobLogs = it.gitHubHub.activeJobLogs + (jobId to logText),
                                loadingJobLogIds = it.gitHubHub.loadingJobLogIds - jobId
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            gitHubHub = it.gitHubHub.copy(
                                activeJobLogs = it.gitHubHub.activeJobLogs + (jobId to "Error loading logs: ${err.message ?: "Unknown error"}"),
                                loadingJobLogIds = it.gitHubHub.loadingJobLogIds - jobId
                            )
                        )
                    }
                }
        }
    }

    fun dispatchWorkflow(workflowId: Long) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        val ref = _uiState.value.gitState.currentBranch
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            gitHubApi.dispatchWorkflow(parsed.first, parsed.second, workflowId, ref, token)
                .onSuccess { msg ->
                    showToast(msg)
                    delay(900)
                    loadWorkflowsAndRunsInternal(parsed.first, parsed.second, token)
                }
                .onFailure { err -> showToast(err.message ?: "Workflow dispatch failed") }
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun rerunWorkflow(runId: Long) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            gitHubApi.rerunWorkflowRun(parsed.first, parsed.second, runId, token)
                .onSuccess { msg ->
                    showToast(msg)
                    loadWorkflowsAndRunsInternal(parsed.first, parsed.second, token)
                }
                .onFailure { err -> showToast(err.message ?: "Re-run failed") }
        }
    }

    fun cancelWorkflow(runId: Long) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            gitHubApi.cancelWorkflowRun(parsed.first, parsed.second, runId, token)
                .onSuccess { msg ->
                    showToast(msg)
                    loadWorkflowsAndRunsInternal(parsed.first, parsed.second, token)
                }
                .onFailure { err -> showToast(err.message ?: "Cancel failed") }
        }
    }

    fun createWorkflowTemplateFile(template: WorkflowTemplateItem) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            fileRepository.writeFile(projectId, template.filePath, template.yamlContent)
            val revs = localHistoryStore.recordSnapshot(projectId, template.filePath, template.yamlContent, "Workflow Created")
            _uiState.update { it.copy(localRevisions = revs, expandedFolders = it.expandedFolders + ".github" + ".github/workflows") }
            refreshTreeAndGit()
            openFile(template.filePath)
            showToast("Created ${template.filePath}")
        }
    }

    fun loadIssues(state: String) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true, issueFilter = state)) }
            loadIssuesInternal(parsed.first, parsed.second, state, token)
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun createIssue(title: String, body: String) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            gitHubApi.createIssue(parsed.first, parsed.second, title, body, token)
                .onSuccess { issue ->
                    showToast("Created Issue #${issue.number}")
                    loadIssuesInternal(parsed.first, parsed.second, _uiState.value.gitHubHub.issueFilter, token)
                }
                .onFailure { err -> showToast(err.message ?: "Failed to create issue") }
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun toggleIssueState(issue: GitHubIssue) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        val next = if (issue.state == "open") "closed" else "open"
        viewModelScope.launch {
            gitHubApi.updateIssueState(parsed.first, parsed.second, issue.number, next, token)
                .onSuccess {
                    showToast("Issue #${issue.number} marked $next")
                    loadIssuesInternal(parsed.first, parsed.second, _uiState.value.gitHubHub.issueFilter, token)
                }
                .onFailure { err -> showToast(err.message ?: "Failed to update issue") }
        }
    }

    fun commentOnIssue(issueNumber: Int, comment: String) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            gitHubApi.commentOnIssue(parsed.first, parsed.second, issueNumber, comment, token)
                .onSuccess {
                    showToast("Posted comment on #$issueNumber")
                    loadIssuesInternal(parsed.first, parsed.second, _uiState.value.gitHubHub.issueFilter, token)
                }
                .onFailure { err -> showToast(err.message ?: "Comment failed") }
        }
    }

    fun loadReleases() {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            loadReleasesInternal(parsed.first, parsed.second, token)
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun createRelease(tag: String, title: String, notes: String, prerelease: Boolean) {
        val parsed = GitHubApiClient.parseOwnerRepo(_uiState.value.gitState.remoteUrl) ?: return
        val token = effectiveGitHubToken()
        val branch = _uiState.value.gitState.currentBranch
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            gitHubApi.createRelease(parsed.first, parsed.second, tag, title, notes, prerelease, branch, token)
                .onSuccess { rel ->
                    showToast("Published release ${rel.tagName}")
                    loadReleasesInternal(parsed.first, parsed.second, token)
                }
                .onFailure { err -> showToast(err.message ?: "Release failed") }
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun loadGists() {
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            loadGistsInternal(token)
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    fun publishActiveFileAsGist(description: String, isPublic: Boolean) {
        val active = _uiState.value.activeTab
        if (active == null) {
            showToast("Open a file in the editor first to publish as Gist")
            return
        }
        val token = effectiveGitHubToken()
        viewModelScope.launch {
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = true)) }
            gitHubApi.createGist(token, description, active.name, active.content.text, isPublic)
                .onSuccess { gist ->
                    showToast("Published ${if (gist.isPublic) "Public" else "Secret"} Gist for ${active.name}")
                    loadGistsInternal(token)
                }
                .onFailure { err -> showToast(err.message ?: "Gist creation failed") }
            _uiState.update { it.copy(gitHubHub = it.gitHubHub.copy(isLoading = false)) }
        }
    }

    // Local File History System
    fun openLocalHistory() {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val revs = localHistoryStore.listRevisions(projectId)
            _uiState.update { it.copy(localRevisions = revs, overlay = WorkspaceOverlay.LocalHistory) }
        }
    }

    fun createManualSnapshot(label: String = "Manual Snapshot") {
        val projectId = _uiState.value.activeProject?.id ?: return
        val active = _uiState.value.activeTab
        if (active == null) {
            showToast("Open a file to save a snapshot")
            return
        }
        viewModelScope.launch {
            val revs = localHistoryStore.recordSnapshot(projectId, active.relativePath, active.content.text, label.ifBlank { "Manual Snapshot" })
            _uiState.update { it.copy(localRevisions = revs) }
            showToast("Saved local snapshot for ${active.name}")
        }
    }

    fun inspectLocalRevisionDiff(revision: LocalFileRevision) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val currentTab = _uiState.value.openTabs.firstOrNull { it.relativePath == revision.relativePath }
            val currentContent = currentTab?.content?.text ?: fileRepository.readFile(projectId, revision.relativePath)
            _uiState.update { it.copy(overlay = WorkspaceOverlay.RevisionDiff(revision, currentContent)) }
        }
    }

    fun restoreLocalRevision(revision: LocalFileRevision) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val currentContent = fileRepository.readFile(projectId, revision.relativePath)
            if (currentContent.isNotEmpty() && currentContent != revision.content) {
                localHistoryStore.recordSnapshot(projectId, revision.relativePath, currentContent, "Pre-Restore Backup")
            }
            fileRepository.writeFile(projectId, revision.relativePath, revision.content)
            reloadOpenTabsFromDisk()
            val revs = localHistoryStore.listRevisions(projectId)
            _uiState.update { it.copy(localRevisions = revs, overlay = WorkspaceOverlay.None) }
            openFile(revision.relativePath)
            refreshTreeAndGit()
            showToast("Restored ${revision.relativePath} from '${revision.label}'")
        }
    }

    fun deleteLocalRevision(revisionId: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val revs = localHistoryStore.deleteRevision(projectId, revisionId)
            _uiState.update { it.copy(localRevisions = revs) }
            showToast("Deleted history snapshot")
        }
    }

    fun clearLocalHistory() {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val revs = localHistoryStore.clearHistory(projectId)
            _uiState.update { it.copy(localRevisions = revs) }
            showToast("Cleared local file history")
        }
    }

    // Snippets
    fun addCustomSnippet(prefix: String, title: String, language: CodeLanguage, body: String) {
        viewModelScope.launch {
            val snippet = CodeSnippet(
                id = UUID.randomUUID().toString(),
                prefix = prefix.trim(),
                title = title.trim().ifEmpty { prefix.trim() },
                language = language,
                body = body,
                isCustom = true
            )
            val updated = listOf(snippet) + _uiState.value.customSnippets
            settingsRepository.saveCustomSnippets(updated)
            showToast("Saved snippet '${snippet.prefix}'")
        }
    }

    fun deleteCustomSnippet(snippetId: String) {
        viewModelScope.launch {
            val updated = _uiState.value.customSnippets.filterNot { it.id == snippetId }
            settingsRepository.saveCustomSnippets(updated)
            showToast("Deleted snippet")
        }
    }

    fun insertSnippet(snippet: CodeSnippet) {
        insertSymbol(snippet.body)
        showToast("Inserted '${snippet.title}'")
    }

    // Preview, Console, Diff, Settings, Command Palette
    fun launchPreview(specificRelativePath: String? = null) {
        val state = _uiState.value
        val projectId = state.activeProject?.id ?: return
        viewModelScope.launch {
            if (state.settings.autoSaveOnPreview) saveAllOpenTabs()
            val allFiles = fileRepository.listAllRelativeFiles(projectId)
            val activePath = specificRelativePath ?: state.activeTabPath
            val entry = when {
                activePath != null && (activePath.endsWith(".html", true) || activePath.endsWith(".htm", true) ||
                    activePath.endsWith(".md", true) || activePath.endsWith(".svg", true)) -> activePath
                allFiles.any { it.equals("index.html", true) } -> allFiles.first { it.equals("index.html", true) }
                allFiles.any { it.endsWith(".html", true) } -> allFiles.first { it.endsWith(".html", true) }
                activePath != null -> activePath
                else -> allFiles.firstOrNull() ?: "index.html"
            }
            _uiState.update { it.copy(overlay = WorkspaceOverlay.Preview(entry), consoleLogs = emptyList()) }
        }
    }

    fun smartRunActiveFile() {
        val active = _uiState.value.activeTab
        if (active != null && TermuxRuntimeRegistry.isDirectlyRunnableInTermux(active.language)) {
            runActiveCodeFile()
        } else {
            launchPreview()
        }
    }

    fun toggleBottomTerminal(forceOpen: Boolean? = null, paneTab: Int? = null) {
        val projectId = _uiState.value.activeProject?.id ?: return
        terminalController.toggleBottomPanel(projectId, forceOpen, paneTab)
    }

    fun resizeBottomTerminalBy(deltaDp: Float) {
        val next = _uiState.value.terminal.bottomPanelHeightDp + deltaDp
        terminalController.setBottomPanelHeight(next)
    }

    fun setTerminalPaneTab(tab: Int) = terminalController.setActivePaneTab(tab)

    fun openTerminal(initialTab: Int = 0, autoRunActiveFile: Boolean = false) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            if (_uiState.value.settings.autoSaveOnPreview) saveAllOpenTabs()
            terminalController.ensureDefaultSession(projectId)
            terminalController.runFirstOpenAptUpgradeIfNeeded(projectId)
            val safeTab = if (initialTab == 1 && !_uiState.value.settings.enableCloudFallbackRunner) 0 else initialTab
            terminalController.setActivePaneTab(safeTab)
            _uiState.update {
                it.copy(
                    overlay = WorkspaceOverlay.Terminal(safeTab, autoRunActiveFile),
                    terminal = it.terminal.copy(isBottomPanelOpen = false)
                )
            }
            if (autoRunActiveFile) {
                runActiveCodeFile()
            }
        }
    }

    fun switchTerminalToBottomSplit() {
        val projectId = _uiState.value.activeProject?.id ?: return
        val tab = _uiState.value.terminal.activePaneTab
        _uiState.update { it.copy(overlay = WorkspaceOverlay.None) }
        terminalController.toggleBottomPanel(projectId, forceOpen = true, paneTab = tab)
    }

    fun createTerminalSession() {
        val projectId = _uiState.value.activeProject?.id ?: return
        terminalController.createSession(projectId)
    }

    fun selectTerminalSession(sessionId: String) = terminalController.selectSession(sessionId)

    fun restartActiveTerminalSession() {
        val projectId = _uiState.value.activeProject?.id ?: return
        terminalController.restartActiveSession(projectId)
    }

    fun closeTerminalSession(sessionId: String) =
        terminalController.closeSession(sessionId, _uiState.value.activeProject?.id)

    fun clearTerminalSession() = terminalController.sessionManager.clearActiveScreen()
    fun updateRunnerStdin(stdin: String) = terminalController.updateRunnerStdin(stdin)

    fun refreshInstalledTermuxPackages() = terminalController.syncTermuxRepoCatalog(forceRefresh = true)

    fun dismissMissingRuntimePrompt() = terminalController.dismissMissingRuntimePrompt()

    fun installTermuxPackage(
        pkg: TermuxExtensionPkg,
        openPanel: Boolean = true,
        runAfterRelativePath: String? = null
    ) {
        val projectId = _uiState.value.activeProject?.id ?: return
        terminalController.installPackageInTermux(pkg, projectId, openPanel, runAfterRelativePath)
    }

    fun uninstallTermuxPackage(pkg: TermuxExtensionPkg) {
        val projectId = _uiState.value.activeProject?.id ?: return
        terminalController.uninstallPackageInTermux(pkg, projectId)
    }

    fun installCustomTermuxPackage(rawPackageNames: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        terminalController.installCustomPackageInTermux(rawPackageNames, projectId)
    }

    fun runTermuxPkgUpdate() {
        val projectId = _uiState.value.activeProject?.id ?: return
        terminalController.runPkgUpdateInTermux(projectId)
    }

    fun runActiveCodeFile(languageOverride: CodeLanguage? = null) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val active = _uiState.value.activeTab
        if (active == null) {
            showToast("Open a code file first, or install a language in Extensions")
            return
        }
        viewModelScope.launch {
            saveAllOpenTabs()
            terminalController.runFileInTermuxOrPrompt(
                language = languageOverride ?: active.language,
                fileName = active.name,
                relativePath = active.relativePath,
                projectId = projectId
            )
        }
    }

    fun runActiveFileInCloudFallback(enableSettingFirst: Boolean = false) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val active = _uiState.value.activeTab ?: return
        viewModelScope.launch {
            saveAllOpenTabs()
            if (enableSettingFirst && !_uiState.value.settings.enableCloudFallbackRunner) {
                settingsRepository.updateSettings { it.copy(enableCloudFallbackRunner = true) }
                _uiState.update { it.copy(settings = it.settings.copy(enableCloudFallbackRunner = true)) }
            }
            terminalController.runCodeFileInCloudFallback(
                language = active.language,
                fileName = active.name,
                code = active.content.text,
                projectId = projectId
            )
        }
    }

    fun createStarterCodeFile(spec: RunnerRuntimeSpec) {
        val projectId = _uiState.value.activeProject?.id ?: return
        terminalController.createStarterScript(projectId, spec)
    }

    fun openX11Display(displayNumber: Int? = null) {
        terminalController.openX11Display(displayNumber)
    }

    fun createNewX11Display() {
        terminalController.createNewX11Display()
    }

    fun selectX11Display(displayNumber: Int) {
        terminalController.selectX11Display(displayNumber)
    }

    fun closeX11Display(displayNumber: Int) {
        terminalController.closeX11Display(displayNumber)
    }

    fun resizeX11Display(displayNumber: Int, width: Int, height: Int) {
        terminalController.resizeX11Display(displayNumber, width, height)
    }

    fun runCommandOnX11Display(displayNumber: Int, command: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        terminalController.runCommandOnX11Display(displayNumber, command, projectId)
    }

    override fun onCleared() {
        super.onCleared()
        terminalController.onCleared()
    }

    fun openDiffViewer(change: GitFileChange) {
        _uiState.update { it.copy(overlay = WorkspaceOverlay.DiffViewer(change)) }
    }

    fun openSettings() {
        _uiState.update { it.copy(overlay = WorkspaceOverlay.Settings) }
    }

    fun closeOverlay() {
        _uiState.update { it.copy(overlay = WorkspaceOverlay.None) }
    }

    fun setCommandPaletteVisible(visible: Boolean) {
        _uiState.update { it.copy(showCommandPalette = visible) }
    }

    fun appendConsoleLog(level: ConsoleLevel, message: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val entry = ConsoleEntry(consoleIdSeq++, level, message, time)
        _uiState.update { state ->
            state.copy(consoleLogs = (state.consoleLogs + entry).takeLast(200))
        }
    }

    fun clearConsoleLogs() {
        _uiState.update { it.copy(consoleLogs = emptyList()) }
    }

    fun updateSettings(transform: (EditorSettings) -> EditorSettings) {
        viewModelScope.launch { settingsRepository.updateSettings(transform) }
    }

    fun moveCursorToLine(lineNumber: Int) {
        val active = _uiState.value.activeTab ?: return
        val offset = lineOffset(active.content.text, lineNumber)
        selectRangeInActiveTab(TextRange(offset))
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun showToast(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    private fun replaceActiveTabValue(value: TextFieldValue) {
        val active = _uiState.value.activeTab ?: return
        val updatedTab = active.copy(
            content = value,
            undoStack = (active.undoStack + active.content).takeLast(DevicePerformanceProfile.maxUndoHistory),
            redoStack = emptyList()
        )
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map { if (it.relativePath == active.relativePath) updatedTab else it },
                completions = emptyList()
            )
        }
        scheduleDiagnostics(value.text, active.language)
    }

    private fun selectRangeInActiveTab(range: TextRange) {
        val active = _uiState.value.activeTab ?: return
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map {
                    if (it.relativePath == active.relativePath) it.copy(content = it.content.copy(selection = range))
                    else it
                }
            )
        }
    }

    private suspend fun reloadOpenTabsFromDisk() {
        val projectId = _uiState.value.activeProject?.id ?: return
        val currentTabs = _uiState.value.openTabs
        val updatedTabs = withContext(Dispatchers.IO) {
            currentTabs.mapNotNull { tab ->
                val file = fileRepository.resolveProjectFile(projectId, tab.relativePath)
                if (file != null && file.exists()) {
                    val diskText = runCatching { file.readText() }.getOrNull() ?: return@mapNotNull null
                    if (diskText == tab.savedContent && !tab.isDirty) {
                        tab
                    } else {
                        tab.copy(
                            content = TextFieldValue(diskText, TextRange(0)),
                            savedContent = diskText,
                            undoStack = emptyList(),
                            redoStack = emptyList()
                        )
                    }
                } else null
            }
        }
        _uiState.update { state ->
            state.copy(
                openTabs = updatedTabs,
                activeTabPath = if (updatedTabs.any { it.relativePath == state.activeTabPath }) state.activeTabPath else updatedTabs.lastOrNull()?.relativePath
            )
        }
    }

    private suspend fun refreshTreeAndGit() {
        val projectId = _uiState.value.activeProject?.id ?: return
        val gitState = gitEngine.loadRepoState(projectId)
        val statusMap = gitState.changes.associate { it.relativePath to it.status }
        val tree = fileRepository.buildFileTree(projectId, statusMap)
        val projects = fileRepository.listProjects()
        _uiState.update { state ->
            state.copy(
                projects = projects,
                activeProject = projects.firstOrNull { it.id == projectId } ?: state.activeProject,
                fileTree = tree,
                gitState = gitState
            )
        }
    }

    private fun scheduleCompletions(
        text: String,
        cursorPos: Int,
        language: CodeLanguage,
        customSnippets: List<CodeSnippet>
    ) {
        completionsJob?.cancel()
        if (text.length > DevicePerformanceProfile.maxDiagnosticsChars) {
            _uiState.update { if (it.completions.isEmpty()) it else it.copy(completions = emptyList()) }
            return
        }
        completionsJob = viewModelScope.launch {
            delay(if (DevicePerformanceProfile.isLowEndDevice) 55L else 30L)
            val items = withContext(Dispatchers.Default) {
                EmmetAndCompletion.getCompletions(
                    text = text,
                    cursorPos = cursorPos,
                    language = language,
                    customSnippets = customSnippets
                )
            }
            _uiState.update { it.copy(completions = items) }
        }
    }

    private fun scheduleDiagnostics(code: String, language: CodeLanguage) {
        diagnosticsJob?.cancel()
        if (code.length > DevicePerformanceProfile.maxDiagnosticsChars) {
            _uiState.update { if (it.diagnostics.isEmpty()) it else it.copy(diagnostics = emptyList()) }
            return
        }
        diagnosticsJob = viewModelScope.launch {
            delay(DevicePerformanceProfile.diagnosticsDebounceMs)
            val issues = withContext(Dispatchers.Default) {
                EmmetAndCompletion.analyzeDiagnostics(code, language)
            }
            _uiState.update { it.copy(diagnostics = issues) }
        }
    }

    private fun lineOffset(text: String, targetLine: Int): Int {
        if (targetLine <= 1) return 0
        var line = 1
        text.forEachIndexed { idx, c ->
            if (c == '\n') {
                line++
                if (line == targetLine) return (idx + 1).coerceAtMost(text.length)
            }
        }
        return text.length
    }
}
