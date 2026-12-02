package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.git.GitEngine
import com.example.data.model.CodeLanguage
import com.example.data.model.CodeSnippet
import com.example.data.model.CompletionItem
import com.example.data.model.ConsoleEntry
import com.example.data.model.ConsoleLevel
import com.example.data.model.DiagnosticIssue
import com.example.data.model.DrawerTab
import com.example.data.model.EditorSettings
import com.example.data.model.FileNode
import com.example.data.model.GitFileChange
import com.example.data.model.GitRepoState
import com.example.data.model.OpenTab
import com.example.data.model.ProjectInfo
import com.example.data.model.ProjectTemplate
import com.example.data.model.SearchMatch
import com.example.data.model.WorkspaceOverlay
import com.example.data.repository.ProjectFileRepository
import com.example.data.repository.SettingsRepository
import com.example.editor.EmmetAndCompletion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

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
    val jsLabCode: String = """// Spck JavaScript Lab — Instant Sandbox
const greet = (name) => `Hello from ${'$'}{name}!`;
console.log(greet('Spck Studio'));

const scores = [88, 94, 100, 79];
const avg = scores.reduce((a, b) => a + b, 0) / scores.length;
console.info('Average score:', avg.toFixed(1));
""",
    val statusMessage: String? = null,
    val isBusy: Boolean = false
) {
    val activeTab: OpenTab? get() = openTabs.firstOrNull { it.relativePath == activeTabPath }
    val allSnippets: List<CodeSnippet> get() = customSnippets + EmmetAndCompletion.builtInSnippets
}

class IdeViewModel(application: Application) : AndroidViewModel(application) {

    val fileRepository = ProjectFileRepository(application)
    private val settingsRepository = SettingsRepository(application)
    private val gitEngine = GitEngine(fileRepository)

    private val _uiState = MutableStateFlow(IdeUiState())
    val uiState: StateFlow<IdeUiState> = _uiState.asStateFlow()

    private var diagnosticsJob: Job? = null
    private var consoleIdSeq = 1L

    init {
        viewModelScope.launch {
            launch {
                settingsRepository.settingsFlow.collect { settings ->
                    _uiState.update { it.copy(settings = settings) }
                }
            }
            launch {
                settingsRepository.customSnippetsFlow.collect { snippets ->
                    _uiState.update { it.copy(customSnippets = snippets) }
                }
            }
            bootstrapWorkspace()
        }
    }

    private suspend fun bootstrapWorkspace() {
        val defaultProject = fileRepository.ensureDefaultProject()
        val lastId = settingsRepository.lastProjectIdFlow.first()
        val projects = fileRepository.listProjects()
        val chosen = projects.firstOrNull { it.id == lastId } ?: defaultProject
        openProjectInternal(chosen)
    }

    fun selectDrawerTab(tab: DrawerTab) {
        _uiState.update { it.copy(drawerTab = tab) }
        if (tab == DrawerTab.GIT) refreshGit()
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

    private suspend fun openProjectInternal(project: ProjectInfo) {
        settingsRepository.saveLastProjectId(project.id)
        val projects = fileRepository.listProjects()
        val gitState = gitEngine.loadRepoState(project.id)
        val statusMap = gitState.changes.associate { it.relativePath to it.status }
        val tree = fileRepository.buildFileTree(project.id, statusMap)
        val allFiles = fileRepository.listAllRelativeFiles(project.id)
        val entryFile = allFiles.firstOrNull { it.equals("index.html", ignoreCase = true) }
            ?: allFiles.firstOrNull { it.endsWith(".md", ignoreCase = true) || it.endsWith(".svg", ignoreCase = true) }
            ?: allFiles.firstOrNull()

        _uiState.update {
            it.copy(
                projects = projects,
                activeProject = project,
                fileTree = tree,
                gitState = gitState,
                openTabs = emptyList(),
                activeTabPath = null,
                globalSearchResults = emptyList(),
                overlay = WorkspaceOverlay.None
            )
        }

        if (entryFile != null) {
            openFile(entryFile)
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
        var adjustedValue = newValue

        // Smart auto-indent on newline & auto-close brackets/quotes
        if (newValue.text.length == oldText.length + 1 && newValue.selection.collapsed) {
            val pos = newValue.selection.start
            val inserted = newValue.text.getOrNull(pos - 1)
            if (inserted == '\n' && state.settings.autoIndent) {
                val prevLineStart = newValue.text.lastIndexOf('\n', (pos - 2).coerceAtLeast(0)) + 1
                val prevLine = newValue.text.substring(prevLineStart, pos - 1)
                val baseIndent = prevLine.takeWhile { it == ' ' || it == '\t' }
                val extraIndent = if (prevLine.trimEnd().endsWith("{") || prevLine.trimEnd().endsWith("(") || prevLine.trimEnd().endsWith("[")) {
                    " ".repeat(state.settings.tabSize)
                } else ""
                val indentStr = baseIndent + extraIndent
                if (indentStr.isNotEmpty()) {
                    val merged = newValue.text.substring(0, pos) + indentStr + newValue.text.substring(pos)
                    adjustedValue = TextFieldValue(merged, TextRange(pos + indentStr.length))
                }
            } else if (state.settings.autoCloseBrackets && inserted != null) {
                val closer = when (inserted) {
                    '{' -> "}"
                    '(' -> ")"
                    '[' -> "]"
                    '"' -> "\""
                    '\'' -> "'"
                    else -> null
                }
                val nextChar = newValue.text.getOrNull(pos)
                if (closer != null && (nextChar == null || nextChar.isWhitespace() || nextChar in setOf(')', '}', ']', ';', ',', '>'))) {
                    val merged = newValue.text.substring(0, pos) + closer + newValue.text.substring(pos)
                    adjustedValue = TextFieldValue(merged, TextRange(pos))
                }
            }
        }

        val textChanged = adjustedValue.text != oldText
        val updatedUndo = if (textChanged) {
            (active.undoStack + active.content).takeLast(80)
        } else active.undoStack

        val updatedTab = active.copy(
            content = adjustedValue,
            undoStack = updatedUndo,
            redoStack = if (textChanged) emptyList() else active.redoStack
        )

        val completions = if (state.settings.showAutocomplete && adjustedValue.selection.collapsed) {
            EmmetAndCompletion.getCompletions(
                text = adjustedValue.text,
                cursorPos = adjustedValue.selection.start,
                language = active.language,
                customSnippets = state.customSnippets
            )
        } else emptyList()

        _uiState.update { s ->
            s.copy(
                openTabs = s.openTabs.map { if (it.relativePath == active.relativePath) updatedTab else it },
                completions = completions
            )
        }

        if (textChanged) {
            scheduleDiagnostics(adjustedValue.text, active.language)
        }
    }

    fun applyCompletion(item: CompletionItem) {
        val active = _uiState.value.activeTab ?: return
        val text = active.content.text
        val cursor = active.content.selection.start.coerceIn(0, text.length)
        val before = text.substring(0, cursor)
        val tokenLen = before.takeLastWhile { it.isLetterOrDigit() || it in setOf('-', '_', '.', '#', ':', '!', '>', '+', '*') }.length
        val replaceStart = (cursor - tokenLen).coerceAtLeast(0)
        val updatedText = text.substring(0, replaceStart) + item.insertText + text.substring(cursor)
        val targetCursor = (replaceStart + item.insertText.length - item.cursorOffsetFromEnd).coerceIn(0, updatedText.length)
        replaceActiveTabValue(TextFieldValue(updatedText, TextRange(targetCursor)))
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
            replaceActiveTabValue(TextFieldValue(updatedText, TextRange(newPos)))
            showToast("Emmet expanded '$token'")
        } else {
            // Fall back to inserting a tab indent
            insertSymbol(" ".repeat(_uiState.value.settings.tabSize))
        }
    }

    fun insertSymbol(symbol: String, cursorBackOffset: Int = 0) {
        val active = _uiState.value.activeTab ?: return
        val sel = active.content.selection
        val text = active.content.text
        val start = sel.min.coerceIn(0, text.length)
        val end = sel.max.coerceIn(0, text.length)
        val nextText = text.substring(0, start) + symbol + text.substring(end)
        val nextCursor = (start + symbol.length - cursorBackOffset).coerceIn(0, nextText.length)
        replaceActiveTabValue(TextFieldValue(nextText, TextRange(nextCursor)))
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

        val prefix = when (active.language) {
            CodeLanguage.PYTHON, CodeLanguage.SHELL -> "# "
            CodeLanguage.HTML, CodeLanguage.XML, CodeLanguage.SVG -> "<!-- "
            else -> "// "
        }
        val suffix = if (prefix == "<!-- ") " -->" else ""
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
            redoStack = (active.redoStack + active.content).takeLast(80)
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
            undoStack = (active.undoStack + active.content).takeLast(80),
            redoStack = active.redoStack.dropLast(1)
        )
        _uiState.update { state ->
            state.copy(openTabs = state.openTabs.map { if (it.relativePath == active.relativePath) updated else it })
        }
        scheduleDiagnostics(nextVal.text, active.language)
    }

    fun formatActiveFile() {
        val active = _uiState.value.activeTab ?: return
        val formatted = EmmetAndCompletion.formatCode(
            code = active.content.text,
            language = active.language,
            tabSize = _uiState.value.settings.tabSize
        )
        replaceActiveTabValue(TextFieldValue(formatted, TextRange(formatted.length.coerceAtMost(active.content.selection.start))))
        showToast("Formatted ${active.name}")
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
            _uiState.update { state ->
                state.copy(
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
        dirtyTabs.forEach { tab ->
            fileRepository.writeFile(projectId, tab.relativePath, tab.content.text)
        }
        _uiState.update { state ->
            state.copy(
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
        }
    }

    fun gitInitRepo(remoteUrl: String = "") {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            saveAllOpenTabs()
            val gitState = gitEngine.initRepo(projectId, remoteUrl)
            _uiState.update { it.copy(gitState = gitState) }
            refreshTreeAndGit()
            showToast("Initialized Git repository")
        }
    }

    fun gitSetRemote(remoteUrl: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        viewModelScope.launch {
            val gitState = gitEngine.setRemoteUrl(projectId, remoteUrl)
            _uiState.update { it.copy(gitState = gitState) }
            showToast("Updated remote origin URL")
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
            val gitState = gitEngine.discardChange(projectId, change)
            reloadOpenTabsFromDisk()
            _uiState.update { it.copy(gitState = gitState, overlay = WorkspaceOverlay.None) }
            refreshTreeAndGit()
            showToast("Discarded changes in ${change.relativePath}")
        }
    }

    fun gitCommit(message: String) {
        val projectId = _uiState.value.activeProject?.id ?: return
        val author = _uiState.value.settings.gitAuthorName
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
        val author = _uiState.value.settings.gitAuthorName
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

    fun gitCloneRepository(repoUrl: String, branch: String, tokenOverride: String = "") {
        val settings = _uiState.value.settings
        val effectiveToken = tokenOverride.ifBlank { settings.gitToken }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            gitEngine.cloneRemoteRepository(repoUrl, branch, effectiveToken, settings.gitAuthorName)
                .onSuccess { projectId ->
                    val projects = fileRepository.listProjects()
                    val cloned = projects.firstOrNull { it.id == projectId }
                    if (cloned != null) openProjectInternal(cloned)
                    showToast("Cloned repository successfully")
                }
                .onFailure { err ->
                    showToast(err.message ?: "Clone failed")
                }
            _uiState.update { it.copy(isBusy = false) }
        }
    }

    fun gitPullRemote() {
        val projectId = _uiState.value.activeProject?.id ?: return
        val settings = _uiState.value.settings
        viewModelScope.launch {
            _uiState.update { it.copy(gitState = it.gitState.copy(isSyncing = true)) }
            gitEngine.pullFromRemote(projectId, settings.gitToken, settings.gitAuthorName)
                .onSuccess { gitState ->
                    reloadOpenTabsFromDisk()
                    _uiState.update { it.copy(gitState = gitState.copy(isSyncing = false)) }
                    refreshTreeAndGit()
                    showToast(gitState.lastSyncMessage ?: "Pulled latest changes")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(gitState = it.gitState.copy(isSyncing = false)) }
                    showToast(err.message ?: "Pull failed")
                }
        }
    }

    fun gitPushRemote(commitMessage: String = "Push from Spck Studio") {
        val projectId = _uiState.value.activeProject?.id ?: return
        val token = _uiState.value.settings.gitToken
        viewModelScope.launch {
            saveAllOpenTabs()
            _uiState.update { it.copy(gitState = it.gitState.copy(isSyncing = true)) }
            gitEngine.pushToRemote(projectId, token, commitMessage)
                .onSuccess { msg ->
                    _uiState.update { it.copy(gitState = it.gitState.copy(isSyncing = false, lastSyncMessage = msg)) }
                    showToast(msg)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(gitState = it.gitState.copy(isSyncing = false)) }
                    showToast(err.message ?: "Push failed")
                }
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

    // Preview, Console, JS Lab, Diff, Settings, Command Palette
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

    fun openJsLab() {
        _uiState.update { it.copy(overlay = WorkspaceOverlay.JsLab) }
    }

    fun updateJsLabCode(code: String) {
        _uiState.update { it.copy(jsLabCode = code) }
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
            undoStack = (active.undoStack + active.content).takeLast(80),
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
        val updatedTabs = _uiState.value.openTabs.mapNotNull { tab ->
            val file = fileRepository.resolveProjectFile(projectId, tab.relativePath)
            if (file != null && file.exists()) {
                val diskText = file.readText()
                tab.copy(
                    content = TextFieldValue(diskText, TextRange(0)),
                    savedContent = diskText,
                    undoStack = emptyList(),
                    redoStack = emptyList()
                )
            } else null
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

    private fun scheduleDiagnostics(code: String, language: CodeLanguage) {
        diagnosticsJob?.cancel()
        diagnosticsJob = viewModelScope.launch {
            delay(280)
            val issues = EmmetAndCompletion.analyzeDiagnostics(code, language)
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
