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
import androidx.compose.material.icons.rounded.FindReplace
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.WorkspaceOverlay
import com.example.ui.components.CodeEditorPane
import com.example.ui.components.CommandPaletteDialog
import com.example.ui.components.DiffViewerScreen
import com.example.ui.components.DrawerWorkspace
import com.example.ui.components.JsLabScreen
import com.example.ui.components.LivePreviewScreen
import com.example.ui.components.OpenTabsBar
import com.example.ui.components.SettingsScreen
import com.example.ui.components.SimplePathDialog
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.theme.SpckStudioTheme
import com.example.ui.viewmodel.IdeViewModel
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

            is WorkspaceOverlay.JsLab -> {
                JsLabScreen(
                    code = state.jsLabCode,
                    settings = state.settings,
                    onCodeChange = viewModel::updateJsLabCode,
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

            is WorkspaceOverlay.Settings -> {
                SettingsScreen(
                    settings = state.settings,
                    onUpdateSettings = viewModel::updateSettings,
                    onBack = viewModel::closeOverlay
                )
            }

            WorkspaceOverlay.None -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val usePermanentSidebar = maxWidth >= 840.dp || (state.settings.tabletSplitMode && maxWidth >= 600.dp)

                    val drawerBody: @Composable (Modifier) -> Unit = { mod ->
                        DrawerWorkspace(
                            state = state,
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
                            onGitDiscardChange = viewModel::gitDiscardChange,
                            onGitCreateBranch = viewModel::gitCreateBranch,
                            onGitCheckoutBranch = viewModel::gitCheckoutBranch,
                            onGitMergeBranch = viewModel::gitMergeBranch,
                            onGitSetRemote = viewModel::gitSetRemote,
                            onGitPull = viewModel::gitPullRemote,
                            onGitPush = viewModel::gitPushRemote,
                            onInsertSnippet = { snippet ->
                                viewModel.insertSnippet(snippet)
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                            },
                            onAddSnippet = viewModel::addCustomSnippet,
                            onDeleteSnippet = viewModel::deleteCustomSnippet,
                            onOpenJsLab = {
                                if (!usePermanentSidebar) scope.launch { drawerState.close() }
                                viewModel.openJsLab()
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
                                    projectName = state.activeProject?.name ?: "Spck Studio",
                                    branchName = if (state.gitState.isInitialized) state.gitState.currentBranch else null,
                                    canUndo = state.activeTab?.undoStack?.isNotEmpty() == true,
                                    canRedo = state.activeTab?.redoStack?.isNotEmpty() == true,
                                    showMenuIcon = !usePermanentSidebar,
                                    onMenuClick = { scope.launch { drawerState.open() } },
                                    onRunPreview = { viewModel.launchPreview() },
                                    onUndo = viewModel::undo,
                                    onRedo = viewModel::redo,
                                    onToggleFind = { viewModel.toggleFindReplace() },
                                    onOpenCommandPalette = { viewModel.setCommandPaletteVisible(true) },
                                    onSave = viewModel::saveActiveFile,
                                    onFormat = viewModel::formatActiveFile,
                                    onOpenJsLab = viewModel::openJsLab,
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

                                OpenTabsBar(
                                    tabs = state.openTabs,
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
                                    onOpenJsLab = viewModel::openJsLab,
                                    modifier = Modifier.weight(1f)
                                )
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
                        ModalNavigationDrawer(
                            drawerState = drawerState,
                            drawerContent = {
                                ModalDrawerSheet(
                                    drawerContainerColor = palette.surfaceChrome,
                                    modifier = Modifier.width(326.dp)
                                ) {
                                    drawerBody(Modifier.fillMaxSize())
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
                onFormatCode = viewModel::formatActiveFile,
                onSaveFile = viewModel::saveActiveFile,
                onToggleFind = { viewModel.toggleFindReplace(true) },
                onToggleWordWrap = { viewModel.updateSettings { it.copy(wordWrap = !it.wordWrap) } },
                onExpandEmmet = viewModel::triggerEmmetExpand,
                onOpenJsLab = viewModel::openJsLab,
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
    }
}

@Composable
private fun IdeTopToolbar(
    projectName: String,
    branchName: String?,
    canUndo: Boolean,
    canRedo: Boolean,
    showMenuIcon: Boolean,
    onMenuClick: () -> Unit,
    onRunPreview: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleFind: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onSave: () -> Unit,
    onFormat: () -> Unit,
    onOpenJsLab: () -> Unit,
    onExportZip: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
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
                modifier = Modifier.size(40.dp).testTag("toolbar_undo_btn")
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) palette.textPrimary else palette.gutterText.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onRedo,
                enabled = canRedo,
                modifier = Modifier.size(40.dp).testTag("toolbar_redo_btn")
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) palette.textPrimary else palette.gutterText.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(
                onClick = onOpenCommandPalette,
                modifier = Modifier.size(40.dp).testTag("toolbar_command_palette_btn")
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Command Palette", tint = palette.textPrimary, modifier = Modifier.size(20.dp))
            }

            // Signature Green Run Preview Pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = palette.runGreen,
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onRunPreview)
                    .testTag("toolbar_run_preview_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Run Live Preview",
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
                    modifier = Modifier.size(40.dp).testTag("toolbar_more_btn")
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More actions", tint = palette.textPrimary)
                }
                DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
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
                        leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                        text = { Text("JavaScript Lab") },
                        onClick = { showOverflow = false; onOpenJsLab() }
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
