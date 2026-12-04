package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.DrawerTab
import com.example.data.model.OpenTabHeader
import com.example.data.model.WorkspaceOverlay
import com.example.ui.components.BottomTermuxPanel
import com.example.ui.components.CodeEditorPane
import com.example.ui.components.CommandPaletteDialog
import com.example.ui.components.CommitDiffViewerScreen
import com.example.ui.components.DiffViewerScreen
import com.example.ui.components.DrawerWorkspace
import com.example.ui.components.DrawerWorkspaceSnapshot
import com.example.ui.components.FullScreenTermuxScreen
import com.example.ui.components.GitHubHubScreen
import com.example.ui.components.LivePreviewScreen
import com.example.ui.components.LocalHistoryScreen
import com.example.ui.components.MissingRuntimeInstallDialog
import com.example.ui.components.OpenTabsBar
import com.example.ui.components.PatchDiffViewerScreen
import com.example.ui.components.RevisionDiffViewerScreen
import com.example.ui.components.SettingsScreen
import com.example.ui.components.SimplePathDialog
import com.example.ui.components.TermuxX11DisplayScreen
import com.example.ui.components.WorkflowRunLogsScreen
import com.example.data.git.GitHubApiClient
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.theme.SpckStudioTheme
import com.example.ui.viewmodel.IdeViewModel
import com.termux.app.RonTermuxBridge
import kotlinx.coroutines.launch

@Composable
fun SpckIdeApp(viewModel: IdeViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    var showQuickNewFileDialog by remember { mutableStateOf(false) }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importSingleFile(it) } }

    val importZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importProjectZip(it) } }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> uri?.let { viewModel.exportProjectZip(it) } }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeStatusMessage()
    }

    val openExtensionsDrawer: () -> Unit = {
        viewModel.closeOverlay()
        viewModel.selectDrawerTab(DrawerTab.EXTENSIONS)
        scope.launch { drawerState.open() }
    }

    SpckStudioTheme(themeId = state.settings.theme) {
        val palette = LocalSyntaxPalette.current

        when (val overlay = state.overlay) {
            is WorkspaceOverlay.Preview -> {
                val projectId = state.activeProject?.id
                if (projectId != null) {
                    LivePreviewScreen(
                        projectDir = viewModel.fileRepository.getProjectDir(projectId),
                        entryRelativePath = overlay.entryRelativePath,
                        consoleLogs = state.consoleLogs,
                        onAppendLog = viewModel::appendConsoleLog,
                        onClearLogs = viewModel::clearConsoleLogs,
                        onBack = viewModel::closeOverlay
                    )
                }
            }

            is WorkspaceOverlay.Terminal -> {
                FullScreenTermuxScreen(
                    terminalState = state.terminal,
                    sessionManager = viewModel.termuxSessionManager,
                    activeTab = state.activeTab,
                    projectName = state.activeProject?.name ?: "RonIDE",
                    settings = state.settings,
                    onSelectPaneTab = viewModel::setTerminalPaneTab,
                    onSelectSession = viewModel::selectTerminalSession,
                    onNewSession = viewModel::createTerminalSession,
                    onCloseSession = viewModel::closeTerminalSession,
                    onRestartSession = viewModel::restartActiveTerminalSession,
                    onClearScreen = viewModel::clearTerminalSession,
                    onRunActiveFile = { viewModel.runActiveCodeFile() },
                    onRunCloudFallback = { viewModel.runActiveFileInCloudFallback(enableSettingFirst = false) },
                    onOpenExtensions = openExtensionsDrawer,
                    onStdinChange = viewModel::updateRunnerStdin,
                    onCreateStarter = viewModel::createStarterCodeFile,
                    onSwitchToBottomSplit = viewModel::switchTerminalToBottomSplit,
                    onBack = viewModel::closeOverlay
                )
            }

            is WorkspaceOverlay.DiffViewer -> {
                DiffViewerScreen(
                    change = overlay.change,
                    settings = state.settings,
                    onBack = viewModel::closeOverlay,
                    onToggleStage = { viewModel.gitToggleStage(overlay.change.relativePath) },
                    onDiscard = { viewModel.gitDiscardChange(overlay.change) }
                )
            }

            is WorkspaceOverlay.CommitDiff -> {
                CommitDiffViewerScreen(
                    commit = overlay.commit,
                    diffs = overlay.diffs,
                    settings = state.settings,
                    onBack = viewModel::closeOverlay,
                    onRevert = { viewModel.gitRevertCommit(overlay.commit) },
                    onResetSoft = { viewModel.gitResetToCommit(overlay.commit.hash, hard = false) },
                    onResetHard = { viewModel.gitResetToCommit(overlay.commit.hash, hard = true) }
                )
            }

            is WorkspaceOverlay.PatchDiff -> {
                PatchDiffViewerScreen(
                    title = overlay.title,
                    subtitle = overlay.subtitle,
                    files = overlay.files,
                    settings = state.settings,
                    onBack = {
                        if (overlay.returnToHub) viewModel.openGitHubHub() else viewModel.closeOverlay()
                    }
                )
            }

            is WorkspaceOverlay.WorkflowRunLogs -> {
                val parsed = GitHubApiClient.parseOwnerRepo(state.gitState.remoteUrl)
                val repoLabel = parsed?.let { "${it.first}/${it.second}" } ?: state.activeProject?.name ?: "Repository"
                WorkflowRunLogsScreen(
                    run = overlay.run,
                    repoFullName = repoLabel,
                    jobs = state.gitHubHub.activeRunJobs,
                    jobLogs = state.gitHubHub.activeJobLogs,
                    loadingJobLogIds = state.gitHubHub.loadingJobLogIds,
                    isLoadingJobs = state.gitHubHub.isLoadingRunJobs,
                    errorMessage = state.gitHubHub.runLogsError,
                    settings = state.settings,
                    onBack = {
                        if (overlay.returnToHub) viewModel.openGitHubHub() else viewModel.closeOverlay()
                    },
                    onRefreshJobs = { viewModel.refreshWorkflowRunJobs(overlay.run.id) },
                    onLoadJobLogs = viewModel::loadWorkflowJobLogs,
                    onRerun = { viewModel.rerunWorkflow(overlay.run.id) },
                    onCancel = { viewModel.cancelWorkflow(overlay.run.id) }
                )
            }

            is WorkspaceOverlay.RevisionDiff -> {
                RevisionDiffViewerScreen(
                    revision = overlay.revision,
                    currentContent = overlay.currentContent,
                    settings = state.settings,
                    onRestore = { viewModel.restoreLocalRevision(overlay.revision) },
                    onBack = viewModel::openLocalHistory
                )
            }

            is WorkspaceOverlay.LocalHistory -> {
                LocalHistoryScreen(
                    revisions = state.localRevisions,
                    activeFilePath = state.activeTabPath,
                    onBack = viewModel::closeOverlay,
                    onCreateManualSnapshot = viewModel::createManualSnapshot,
                    onInspectDiff = viewModel::inspectLocalRevisionDiff,
                    onRestoreRevision = viewModel::restoreLocalRevision,
                    onDeleteRevision = viewModel::deleteLocalRevision,
                    onClearHistory = viewModel::clearLocalHistory
                )
            }

            is WorkspaceOverlay.GitHubHub -> {
                GitHubHubScreen(
                    hubState = state.gitHubHub,
                    gitState = state.gitState,
                    activeProjectName = state.activeProject?.name ?: "ronide-project",
                    activeFileName = state.activeTab?.name,
                    onBack = viewModel::closeOverlay,
                    onRefreshAll = viewModel::refreshGitHubHubAll,
                    onAddAccount = viewModel::addGitHubAccount,
                    onSelectAccount = viewModel::selectGitHubAccount,
                    onRemoveAccount = viewModel::removeGitHubAccount,
                    onCreateRepo = viewModel::createGitHubRepo,
                    onCloneRepo = { url, branch -> viewModel.gitCloneRepository(url, branch) },
                    onLinkRemote = { url ->
                        viewModel.gitSetRemote(url)
                        viewModel.refreshGitHubHubAll()
                    },
                    onForkCurrentRemote = viewModel::forkCurrentRemoteRepo,
                    onLoadPrs = viewModel::loadPullRequests,
                    onCreatePr = viewModel::createPullRequest,
                    onOpenPrDiff = viewModel::openPullRequestDiff,
                    onMergePr = viewModel::mergePullRequest,
                    onTogglePrState = viewModel::togglePullRequestState,
                    onLoadRemoteCommits = viewModel::loadRemoteCommits,
                    onOpenRemoteCommitDiff = { commit -> viewModel.openRemoteCommitDiff(commit, returnToHub = true) },
                    onDispatchWorkflow = viewModel::dispatchWorkflow,
                    onOpenWorkflowRunLogs = { run -> viewModel.openWorkflowRunLogs(run, returnToHub = true) },
                    onRerunWorkflow = viewModel::rerunWorkflow,
                    onCancelWorkflow = viewModel::cancelWorkflow,
                    onCreateWorkflowTemplate = viewModel::createWorkflowTemplateFile,
                    onLoadIssues = viewModel::loadIssues,
                    onCreateIssue = viewModel::createIssue,
                    onToggleIssueState = viewModel::toggleIssueState,
                    onCommentIssue = viewModel::commentOnIssue,
                    onCreateRelease = viewModel::createRelease,
                    onPublishActiveFileAsGist = viewModel::publishActiveFileAsGist
                )
            }

            is WorkspaceOverlay.Settings -> {
                SettingsScreen(
                    settings = state.settings,
                    gitHubAccountCount = state.gitHubHub.accounts.size,
                    activeGitHubUsername = state.gitHubHub.activeAccount?.username,
                    onOpenGitHubHub = viewModel::openGitHubHub,
                    onUpdateSettings = viewModel::updateSettings,
                    onBack = viewModel::closeOverlay
                )
            }

            is WorkspaceOverlay.X11Display -> {
                TermuxX11DisplayScreen(
                    displays = state.terminal.x11Displays,
                    activeDisplayNumber = overlay.displayNumber,
                    onSelectDisplay = viewModel::selectX11Display,
                    onCreateNewDisplay = viewModel::createNewX11Display,
                    onCloseDisplay = viewModel::closeX11Display,
                    onResizeDisplay = viewModel::resizeX11Display,
                    onLaunchGuiCommand = viewModel::runCommandOnX11Display,
                    onOpenTerminal = { viewModel.openTerminal(initialTab = 0) },
                    onOpenExtensions = openExtensionsDrawer,
                    onBack = viewModel::closeOverlay
                )
            }

            WorkspaceOverlay.None -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val usePermanentSidebar = maxWidth >= 840.dp || (state.settings.tabletSplitMode && maxWidth >= 600.dp)

                    val drawerSnapshot = remember(
                        state.drawerTab,
                        state.activeProject,
                        state.projects,
                        state.fileTree,
                        state.expandedFolders,
                        state.activeTabPath,
                        state.gitState,
                        state.gitHubHub,
                        state.localRevisions.size,
                        state.customSnippets,
                        state.terminal,
                        state.globalSearchQuery,
                        state.globalReplaceQuery,
                        state.globalSearchCaseSensitive,
                        state.globalSearchRegex,
                        state.globalSearchResults
                    ) {
                        DrawerWorkspaceSnapshot(
                            drawerTab = state.drawerTab,
                            activeProject = state.activeProject,
                            projects = state.projects,
                            fileTree = state.fileTree,
                            expandedFolders = state.expandedFolders,
                            activeTabPath = state.activeTabPath,
                            gitState = state.gitState,
                            gitHubHub = state.gitHubHub,
                            activeGitHubAccount = state.gitHubHub.activeAccount,
                            localRevisionCount = state.localRevisions.size,
                            allSnippets = state.allSnippets,
                            terminal = state.terminal,
                            globalSearchQuery = state.globalSearchQuery,
                            globalReplaceQuery = state.globalReplaceQuery,
                            globalSearchCaseSensitive = state.globalSearchCaseSensitive,
                            globalSearchRegex = state.globalSearchRegex,
                            globalSearchResults = state.globalSearchResults
                        )
                    }

                    val drawerBody: @Composable (Modifier) -> Unit = { mod ->
                        DrawerWorkspace(
                            state = drawerSnapshot,
                            onSelectDrawerTab = viewModel::selectDrawerTab,
                            onToggleFolder = viewModel::toggleFolderExpanded,
                            onOpenFile = { path, line ->
                                viewModel.openFile(path, line)
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                            },
                            onCreateFile = {
                                viewModel.createNewFile(it)
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                            },
                            onCreateFolder = viewModel::createNewFolder,
                            onRenameNode = viewModel::renameFileOrFolder,
                            onDuplicateFile = viewModel::duplicateFile,
                            onDeleteNode = viewModel::deleteFileOrFolder,
                            onPreviewFile = {
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.launchPreview(it)
                            },
                            onImportFileClick = { importFileLauncher.launch(arrayOf("*/*")) },
                            onImportZipClick = { importZipLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                            onExportZipClick = {
                                val fileName = "${state.activeProject?.name?.replace(" ", "_") ?: "project"}.zip"
                                exportZipLauncher.launch(fileName)
                            },
                            onSwitchProject = {
                                viewModel.switchProject(it)
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                            },
                            onCreateProject = { name, tpl ->
                                viewModel.createProject(name, tpl)
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                            },
                            onDeleteProject = viewModel::deleteProject,
                            onCloneRepo = { url, branch, token ->
                                viewModel.gitCloneRepository(url, branch, token)
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                            },
                            onGlobalSearchUpdate = viewModel::updateGlobalSearch,
                            onGlobalReplaceAll = viewModel::runGlobalReplace,
                            onGitInit = viewModel::gitInitRepo,
                            onGitRefresh = viewModel::refreshGit,
                            onGitToggleStage = viewModel::gitToggleStage,
                            onGitStageAll = viewModel::gitStageAll,
                            onGitCommit = viewModel::gitCommit,
                            onGitOpenDiff = { change ->
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.openDiffViewer(change)
                            },
                            onGitOpenCommitDiff = { commit ->
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.openLocalCommitDiff(commit)
                            },
                            onGitOpenRemoteCommitDiff = { commit ->
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.openRemoteCommitDiff(commit, returnToHub = false)
                            },
                            onGitSelectRemoteCommitBranch = { br -> viewModel.loadRemoteCommits(br) },
                            onGitLoadMoreRemoteCommits = viewModel::loadMoreRemoteCommits,
                            onGitDiscardChange = viewModel::gitDiscardChange,
                            onGitCreateBranch = viewModel::gitCreateBranch,
                            onGitCheckoutBranch = viewModel::gitCheckoutBranch,
                            onGitMergeBranch = viewModel::gitMergeBranch,
                            onGitDeleteBranch = viewModel::gitDeleteBranch,
                            onGitCheckoutRemoteBranch = viewModel::gitCheckoutRemoteBranch,
                            onGitSetRemote = viewModel::gitSetRemote,
                            onGitCreateGitHubRepo = viewModel::createGitHubRepo,
                            onGitAddGitHubAccount = viewModel::addGitHubAccount,
                            onGitRefreshMyRepos = viewModel::loadMyGitHubRepos,
                            onGitPull = { ff -> viewModel.gitPullRemote(ff) },
                            onGitPush = { msg, force -> viewModel.gitPushRemote(msg, force) },
                            onGitStashSave = viewModel::gitStashSave,
                            onGitStashPop = viewModel::gitStashPop,
                            onGitStashDrop = viewModel::gitStashDrop,
                            onGitDispatchWorkflow = viewModel::dispatchWorkflow,
                            onGitOpenWorkflowRunLogs = { run ->
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.openWorkflowRunLogs(run, returnToHub = false)
                            },
                            onGitRerunWorkflow = viewModel::rerunWorkflow,
                            onGitCancelWorkflow = viewModel::cancelWorkflow,
                            onGitCreateWorkflowTemplate = { tpl ->
                                viewModel.createWorkflowTemplateFile(tpl)
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                            },
                            onInsertSnippet = { snippet ->
                                viewModel.insertSnippet(snippet)
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                            },
                            onAddSnippet = viewModel::addCustomSnippet,
                            onDeleteSnippet = viewModel::deleteCustomSnippet,
                            onInstallExtension = { pkg ->
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.installTermuxPackage(pkg, openPanel = true, runAfterRelativePath = null)
                            },
                            onUninstallExtension = { pkg ->
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.uninstallTermuxPackage(pkg)
                            },
                            onInstallCustomPackage = { raw ->
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.installCustomTermuxPackage(raw)
                            },
                            onRunPkgUpdate = {
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.runTermuxPkgUpdate()
                            },
                            onRefreshInstalledExtensions = viewModel::refreshInstalledTermuxPackages,
                            onCreateStarterFromExtension = { spec ->
                                viewModel.createStarterCodeFile(spec)
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                            },
                            onOpenGitHubHub = {
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.openGitHubHub()
                            },
                            onOpenLocalHistory = {
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.openLocalHistory()
                            },
                            onOpenTerminal = {
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.openTerminal(initialTab = 0)
                            },
                            onOpenSettings = {
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.openSettings()
                            },
                            modifier = mod
                        )
                    }

                    val mainWorkspace: @Composable () -> Unit = {
                        Scaffold(
                            containerColor = palette.editorBg,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            topBar = {
                                IdeTopToolbar(
                                    projectName = state.activeProject?.name ?: "RonIDE",
                                    branchName = if (state.gitState.isInitialized) state.gitState.currentBranch else null,
                                    canUndo = state.activeTab?.undoStack?.isNotEmpty() == true,
                                    canRedo = state.activeTab?.redoStack?.isNotEmpty() == true,
                                    isBottomTerminalOpen = state.terminal.isBottomPanelOpen,
                                    showX11Pill = state.terminal.shouldShowX11Indicator,
                                    activeX11DisplayNumber = state.terminal.activeX11DisplayNumber,
                                    x11WindowCount = state.terminal.x11Displays.sumOf { it.mappedWindows },
                                    showMenuIcon = !usePermanentSidebar,
                                    onMenuClick = { scope.launch { drawerState.open() } },
                                    onSmartRun = { viewModel.smartRunActiveFile() },
                                    onRunPreview = { viewModel.launchPreview() },
                                    onToggleBottomTerminal = { viewModel.toggleBottomTerminal() },
                                    onOpenFullTerminal = { viewModel.openTerminal(initialTab = 0) },
                                    onOpenX11Display = { viewModel.openX11Display() },
                                    onOpenExtensions = {
                                        viewModel.selectDrawerTab(DrawerTab.EXTENSIONS)
                                        if (!usePermanentSidebar) scope.launch { drawerState.open() }
                                    },
                                    onUndo = viewModel::undo,
                                    onRedo = viewModel::redo,
                                    onToggleFind = { viewModel.toggleFindReplace() },
                                    onOpenCommandPalette = { viewModel.setCommandPaletteVisible(true) },
                                    onSave = viewModel::saveActiveFile,
                                    onFormat = viewModel::formatActiveFile,
                                    onOpenGitHubHub = viewModel::openGitHubHub,
                                    onOpenLocalHistory = viewModel::openLocalHistory,
                                    onExportZip = {
                                        val fileName = "${state.activeProject?.name?.replace(" ", "_") ?: "project"}.zip"
                                        exportZipLauncher.launch(fileName)
                                    },
                                    onOpenSettings = viewModel::openSettings
                                )
                            }
                        ) { innerPadding ->
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (state.isBusy) {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = palette.accent
                                    )
                                }

                                val cachedTabHeaders = remember { mutableStateOf<List<OpenTabHeader>>(emptyList()) }
                                val tabHeaders = remember(state.openTabs) {
                                    val next = state.openTabs.map { it.toHeader() }
                                    if (cachedTabHeaders.value == next) {
                                        cachedTabHeaders.value
                                    } else {
                                        cachedTabHeaders.value = next
                                        next
                                    }
                                }

                                OpenTabsBar(
                                    tabs = tabHeaders,
                                    activeTabPath = state.activeTabPath,
                                    onSelectTab = viewModel::selectTab,
                                    onCloseTab = viewModel::closeTab,
                                    onNewFileClick = { showQuickNewFileDialog = true }
                                )

                                CodeEditorPane(
                                    activeTab = state.activeTab,
                                    settings = state.settings,
                                    completions = state.completions,
                                    diagnostics = state.diagnostics,
                                    showFindReplace = state.showFindReplace,
                                    findQuery = state.findQuery,
                                    replaceQuery = state.replaceQuery,
                                    findCaseSensitive = state.findCaseSensitive,
                                    onValueChange = viewModel::onEditorValueChange,
                                    onApplyCompletion = viewModel::applyCompletion,
                                    onEmmetExpand = viewModel::triggerEmmetExpand,
                                    onInsertSymbol = viewModel::insertSymbol,
                                    onMoveCursor = viewModel::moveCursorBy,
                                    onToggleComment = viewModel::toggleLineComment,
                                    onDuplicateLine = viewModel::duplicateCurrentLine,
                                    onFormatCode = viewModel::formatActiveFile,
                                    onSave = viewModel::saveActiveFile,
                                    onChangeLanguage = viewModel::changeActiveLanguage,
                                    onJumpToLine = viewModel::moveCursorToLine,
                                    onUpdateFindQuery = viewModel::updateFindQuery,
                                    onUpdateReplaceQuery = viewModel::updateReplaceQuery,
                                    onToggleFindCase = viewModel::toggleFindCaseSensitive,
                                    onFindNext = viewModel::findNextMatch,
                                    onReplaceOne = viewModel::replaceCurrentMatch,
                                    onReplaceAll = viewModel::replaceAllInActiveFile,
                                    onCloseFindReplace = { viewModel.toggleFindReplace(false) },
                                    onOpenDrawer = { scope.launch { drawerState.open() } },
                                    onNewFile = { showQuickNewFileDialog = true },
                                    modifier = Modifier.weight(1f)
                                )

                                if (state.terminal.isBottomPanelOpen) {
                                    HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)
                                    BottomTermuxPanel(
                                        terminalState = state.terminal,
                                        sessionManager = viewModel.termuxSessionManager,
                                        activeTab = state.activeTab,
                                        settings = state.settings,
                                        onResizeByDp = viewModel::resizeBottomTerminalBy,
                                        onSelectPaneTab = viewModel::setTerminalPaneTab,
                                        onSelectSession = viewModel::selectTerminalSession,
                                        onNewSession = viewModel::createTerminalSession,
                                        onCloseSession = viewModel::closeTerminalSession,
                                        onRestartSession = viewModel::restartActiveTerminalSession,
                                        onClearScreen = viewModel::clearTerminalSession,
                                        onRunActiveFile = { viewModel.runActiveCodeFile() },
                                        onRunCloudFallback = { viewModel.runActiveFileInCloudFallback(enableSettingFirst = false) },
                                        onOpenExtensions = {
                                            viewModel.selectDrawerTab(DrawerTab.EXTENSIONS)
                                            if (!usePermanentSidebar) scope.launch { drawerState.open() }
                                        },
                                        onStdinChange = viewModel::updateRunnerStdin,
                                        onCreateStarter = viewModel::createStarterCodeFile,
                                        onExpandFullScreen = { viewModel.openTerminal(state.terminal.activePaneTab) },
                                        onClosePanel = { viewModel.toggleBottomTerminal(forceOpen = false) }
                                    )
                                }
                            }
                        }
                    }

                    if (usePermanentSidebar) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            drawerBody(Modifier.width(310.dp))
                            VerticalDivider(color = palette.borderSubtle, thickness = 1.dp)
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                mainWorkspace()
                            }
                        }
                    } else {
                        val isDrawerVisible = drawerState.currentValue != DrawerValue.Closed ||
                            drawerState.targetValue != DrawerValue.Closed ||
                            drawerState.isAnimationRunning
                        ModalNavigationDrawer(
                            drawerState = drawerState,
                            drawerContent = {
                                ModalDrawerSheet(
                                    drawerContainerColor = palette.surfaceChrome,
                                    modifier = Modifier.width(326.dp)
                                ) {
                                    if (isDrawerVisible) {
                                        drawerBody(Modifier.fillMaxSize())
                                    } else {
                                        Box(modifier = Modifier.fillMaxSize())
                                    }
                                }
                            },
                            content = mainWorkspace
                        )
                    }
                }
            }
        }

        if (state.showCommandPalette) {
            CommandPaletteDialog(
                fileTree = state.fileTree,
                onDismiss = { viewModel.setCommandPaletteVisible(false) },
                onOpenFile = { viewModel.openFile(it) },
                onRunPreview = { viewModel.launchPreview() },
                onSmartRun = { viewModel.smartRunActiveFile() },
                onToggleBottomTerminal = { viewModel.toggleBottomTerminal() },
                onOpenFullTerminal = { viewModel.openTerminal(initialTab = 0) },
                onOpenExtensions = openExtensionsDrawer,
                onFormatCode = viewModel::formatActiveFile,
                onSaveFile = viewModel::saveActiveFile,
                onToggleFind = { viewModel.toggleFindReplace(true) },
                onToggleWordWrap = { viewModel.updateSettings { it.copy(wordWrap = !it.wordWrap) } },
                onExpandEmmet = viewModel::triggerEmmetExpand,
                onOpenGitHubHub = viewModel::openGitHubHub,
                onOpenLocalHistory = viewModel::openLocalHistory,
                onSaveSnapshot = { viewModel.createManualSnapshot() },
                onGitFastForwardPull = { viewModel.gitPullRemote(fastForwardOnly = true) },
                onGitStashChanges = { viewModel.gitStashSave() },
                onOpenSettings = viewModel::openSettings,
                onSelectTheme = { theme -> viewModel.updateSettings { it.copy(theme = theme) } },
                onNewFile = { showQuickNewFileDialog = true }
            )
        }

        if (showQuickNewFileDialog) {
            SimplePathDialog(
                title = "New File",
                placeholder = "e.g. app.js, styles/main.css",
                confirmLabel = "Create",
                onDismiss = { showQuickNewFileDialog = false },
                onConfirm = {
                    viewModel.createNewFile(it)
                    showQuickNewFileDialog = false
                }
            )
        }

        state.terminal.missingRuntimePrompt?.let { prompt ->
            MissingRuntimeInstallDialog(
                prompt = prompt,
                cloudFallbackEnabled = state.settings.enableCloudFallbackRunner,
                onInstallAndRun = {
                    viewModel.installTermuxPackage(
                        pkg = prompt.pkg,
                        openPanel = true,
                        runAfterRelativePath = prompt.relativePath
                    )
                },
                onInstallOnly = {
                    viewModel.installTermuxPackage(
                        pkg = prompt.pkg,
                        openPanel = true,
                        runAfterRelativePath = null
                    )
                },
                onOpenExtensions = {
                    viewModel.dismissMissingRuntimePrompt()
                    openExtensionsDrawer()
                },
                onRunCloudFallback = { enableFirst ->
                    viewModel.runActiveFileInCloudFallback(enableSettingFirst = enableFirst)
                },
                onDismiss = viewModel::dismissMissingRuntimePrompt
            )
        }
    }
}

@Composable
private fun IdeTopToolbar(
    projectName: String,
    branchName: String?,
    canUndo: Boolean,
    canRedo: Boolean,
    isBottomTerminalOpen: Boolean,
    showX11Pill: Boolean,
    activeX11DisplayNumber: Int,
    x11WindowCount: Int,
    showMenuIcon: Boolean,
    onMenuClick: () -> Unit,
    onSmartRun: () -> Unit,
    onRunPreview: () -> Unit,
    onToggleBottomTerminal: () -> Unit,
    onOpenFullTerminal: () -> Unit,
    onOpenX11Display: () -> Unit,
    onOpenExtensions: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleFind: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onSave: () -> Unit,
    onFormat: () -> Unit,
    onOpenGitHubHub: () -> Unit,
    onOpenLocalHistory: () -> Unit,
    onExportZip: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    val context = LocalContext.current
    var showOverflow by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceChrome)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showMenuIcon) {
                IconButton(
                    onClick = onMenuClick,
                    modifier = Modifier.testTag("drawer_menu_btn")
                ) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Open Workspace Drawer", tint = palette.textPrimary)
                }
            } else {
                Spacer(Modifier.width(10.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenCommandPalette)
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = projectName,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (branchName != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = palette.accent, modifier = Modifier.size(11.dp))
                        Text(
                            text = branchName,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            maxLines = 1
                        )
                    }
                }
            }

            IconButton(
                onClick = onUndo,
                enabled = canUndo,
                modifier = Modifier.size(38.dp).testTag("toolbar_undo_btn")
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) palette.textPrimary else palette.gutterText.copy(alpha = 0.4f),
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(
                onClick = onRedo,
                enabled = canRedo,
                modifier = Modifier.size(38.dp).testTag("toolbar_redo_btn")
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) palette.textPrimary else palette.gutterText.copy(alpha = 0.4f),
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(
                onClick = onToggleBottomTerminal,
                modifier = Modifier.size(38.dp).testTag("toolbar_terminal_btn")
            ) {
                Icon(
                    Icons.Rounded.Terminal,
                    contentDescription = "Toggle Bottom Termux Terminal",
                    tint = if (isBottomTerminalOpen) palette.accent else palette.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onOpenCommandPalette,
                modifier = Modifier.size(38.dp).testTag("toolbar_command_palette_btn")
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Command Palette", tint = palette.textPrimary, modifier = Modifier.size(19.dp))
            }

            if (showX11Pill) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = palette.accent.copy(alpha = 0.2f),
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(onClick = onOpenX11Display)
                        .testTag("toolbar_x11_display_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DesktopWindows,
                            contentDescription = "Open X11 GUI Display",
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (x11WindowCount > 0) "X11 :$activeX11DisplayNumber ($x11WindowCount)" else "X11 :$activeX11DisplayNumber",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Signature Green Smart Run Pill (Web Preview / Termux Shell / Multi-Language Runner)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.runGreen,
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onSmartRun)
                    .testTag("toolbar_run_preview_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Run Active File",
                        tint = Color(0xFF042F1E),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Run",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF042F1E),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { showOverflow = true },
                    modifier = Modifier.size(38.dp).testTag("toolbar_more_btn")
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More actions", tint = palette.textPrimary)
                }
                DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                        text = { Text("Full-Screen Termux Terminal") },
                        onClick = { showOverflow = false; onOpenFullTerminal() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.DesktopWindows, contentDescription = null) },
                        text = { Text("Termux:X11 GUI Display (:$activeX11DisplayNumber)") },
                        onClick = { showOverflow = false; onOpenX11Display() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                        text = { Text("Launch Native Termux App") },
                        onClick = { showOverflow = false; RonTermuxBridge.launchNativeTermuxActivity(context) }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Extension, contentDescription = null) },
                        text = { Text("Extensions & Languages (pkg/apt)") },
                        onClick = { showOverflow = false; onOpenExtensions() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                        text = { Text("Live Web Preview") },
                        onClick = { showOverflow = false; onRunPreview() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Save, contentDescription = null) },
                        text = { Text("Save File") },
                        onClick = { showOverflow = false; onSave() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.FindReplace, contentDescription = null) },
                        text = { Text("Find & Replace") },
                        onClick = { showOverflow = false; onToggleFind() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, contentDescription = null) },
                        text = { Text("Format / Beautify Code") },
                        onClick = { showOverflow = false; onFormat() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Hub, contentDescription = null) },
                        text = { Text("GitHub Studio Hub") },
                        onClick = { showOverflow = false; onOpenGitHubHub() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) },
                        text = { Text("Local File History") },
                        onClick = { showOverflow = false; onOpenLocalHistory() }
                    )
                    DropdownMenuItem(
                        text = { Text("Export Project as ZIP") },
                        onClick = { showOverflow = false; onExportZip() }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                        text = { Text("Settings") },
                        onClick = { showOverflow = false; onOpenSettings() }
                    )
                }
            }
        }
        HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)
    }
}
