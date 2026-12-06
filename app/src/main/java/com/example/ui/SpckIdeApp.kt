package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.git.GitHubApiClient
import com.example.data.model.DrawerTab
import com.example.data.model.EditorThemeId
import com.example.data.model.WorkspaceOverlay
import com.example.data.terminal.IdeFirstTimeSetupRunner
import com.example.ui.components.BottomTermuxPanel
import com.example.ui.components.CodeEditorPane
import com.example.ui.components.CommandPaletteDialog
import com.example.ui.components.CommitDiffViewerScreen
import com.example.ui.components.DiffViewerScreen
import com.example.ui.components.DrawerWorkspace
import com.example.ui.components.FirstTimeSetupScreen
import com.example.ui.components.FlatLoadingBar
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
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.theme.SpckStudioTheme
import com.example.ui.viewmodel.EditorPaneSlice
import com.example.ui.viewmodel.IdeViewModel
import com.example.ui.viewmodel.TabsBarSlice
import com.example.ui.viewmodel.ToolbarUiSlice
import com.termux.app.RonTermuxBridge

@Stable
private class IdeChromeOverlayState {
    var isDrawerOpen by mutableStateOf(false)
    var isOverflowMenuOpen by mutableStateOf(false)
}

@Composable
fun SpckIdeApp(viewModel: IdeViewModel = viewModel()) {
    val context = LocalContext.current
    var needsFirstTimeSetup by remember {
        mutableStateOf(IdeFirstTimeSetupRunner.needsInitialSetup(context))
    }
    val themeId by viewModel.themeFlow.collectAsStateWithLifecycle(initialValue = EditorThemeId.SPCK_DARK)
    val snackbarHostState = remember { SnackbarHostState() }
    val chromeState = remember { IdeChromeOverlayState() }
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

    val onOpenExtensionsDrawer = remember(viewModel, chromeState) {
        {
            chromeState.isOverflowMenuOpen = false
            viewModel.closeOverlay()
            viewModel.selectDrawerTab(DrawerTab.EXTENSIONS)
            chromeState.isDrawerOpen = true
        }
    }
    val onOpenDrawer = remember(chromeState) {
        {
            chromeState.isOverflowMenuOpen = false
            chromeState.isDrawerOpen = true
        }
    }
    val onCloseDrawer = remember(chromeState) { { chromeState.isDrawerOpen = false } }
    val onOpenOverflowMenu = remember(chromeState) { { chromeState.isOverflowMenuOpen = true } }
    val onShowQuickNewFile = remember { { showQuickNewFileDialog = true } }
    val onDismissQuickNewFile = remember { { showQuickNewFileDialog = false } }
    val onImportFileClick = remember(importFileLauncher) { { importFileLauncher.launch(arrayOf("*/*")) } }
    val onImportZipClick = remember(importZipLauncher) {
        { importZipLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }
    }
    val onExportZipClick = remember(viewModel, exportZipLauncher) {
        { exportZipLauncher.launch(viewModel.currentExportZipFileName()) }
    }

    SpckStudioTheme(themeId = themeId) {
        if (needsFirstTimeSetup) {
            FirstTimeSetupScreen(
                onSetupComplete = {
                    needsFirstTimeSetup = false
                    viewModel.onFirstTimeSetupFinished()
                }
            )
            return@SpckStudioTheme
        }

        StatusSnackbarBridge(viewModel = viewModel, snackbarHostState = snackbarHostState)

        WorkspaceOverlayRouter(
            viewModel = viewModel,
            snackbarHostState = snackbarHostState,
            chromeState = chromeState,
            onOpenDrawer = onOpenDrawer,
            onCloseDrawer = onCloseDrawer,
            onOpenOverflowMenu = onOpenOverflowMenu,
            onOpenExtensionsDrawer = onOpenExtensionsDrawer,
            onShowQuickNewFile = onShowQuickNewFile,
            onImportFileClick = onImportFileClick,
            onImportZipClick = onImportZipClick,
            onExportZipClick = onExportZipClick
        )

        GlobalDialogsHost(
            viewModel = viewModel,
            showQuickNewFileDialog = showQuickNewFileDialog,
            onShowQuickNewFile = onShowQuickNewFile,
            onDismissQuickNewFile = onDismissQuickNewFile,
            onOpenExtensionsDrawer = onOpenExtensionsDrawer
        )
    }
}

@Composable
private fun StatusSnackbarBridge(
    viewModel: IdeViewModel,
    snackbarHostState: SnackbarHostState
) {
    val statusMessage by viewModel.statusMessageFlow.collectAsStateWithLifecycle(initialValue = null)
    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeStatusMessage()
    }
}

@Composable
private fun WorkspaceOverlayRouter(
    viewModel: IdeViewModel,
    snackbarHostState: SnackbarHostState,
    chromeState: IdeChromeOverlayState,
    onOpenDrawer: () -> Unit,
    onCloseDrawer: () -> Unit,
    onOpenOverflowMenu: () -> Unit,
    onOpenExtensionsDrawer: () -> Unit,
    onShowQuickNewFile: () -> Unit,
    onImportFileClick: () -> Unit,
    onImportZipClick: () -> Unit,
    onExportZipClick: () -> Unit
) {
    val overlay by viewModel.overlayFlow.collectAsStateWithLifecycle(initialValue = WorkspaceOverlay.None)

    when (val current = overlay) {
        WorkspaceOverlay.None -> {
            // Isolate BoxWithConstraints so it only reads maxWidth and never subcomposes on UI state changes
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 840.dp
                val isMedium = maxWidth >= 600.dp
                AdaptiveWorkspaceShell(
                    isWide = isWide,
                    isMedium = isMedium,
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    chromeState = chromeState,
                    onOpenDrawer = onOpenDrawer,
                    onCloseDrawer = onCloseDrawer,
                    onOpenOverflowMenu = onOpenOverflowMenu,
                    onShowQuickNewFile = onShowQuickNewFile,
                    onImportFileClick = onImportFileClick,
                    onImportZipClick = onImportZipClick,
                    onExportZipClick = onExportZipClick
                )
            }
        }

        else -> {
            ActiveOverlayScreen(
                overlay = current,
                viewModel = viewModel,
                onOpenExtensionsDrawer = onOpenExtensionsDrawer
            )
        }
    }
}

@Composable
private fun AdaptiveWorkspaceShell(
    isWide: Boolean,
    isMedium: Boolean,
    viewModel: IdeViewModel,
    snackbarHostState: SnackbarHostState,
    chromeState: IdeChromeOverlayState,
    onOpenDrawer: () -> Unit,
    onCloseDrawer: () -> Unit,
    onOpenOverflowMenu: () -> Unit,
    onShowQuickNewFile: () -> Unit,
    onImportFileClick: () -> Unit,
    onImportZipClick: () -> Unit,
    onExportZipClick: () -> Unit
) {
    val tabletSplitMode by viewModel.tabletSplitModeFlow.collectAsStateWithLifecycle(initialValue = false)
    val usePermanentSidebar = isWide || (tabletSplitMode && isMedium)
    val palette = LocalSyntaxPalette.current

    Box(modifier = Modifier.fillMaxSize()) {
        if (usePermanentSidebar) {
            Row(modifier = Modifier.fillMaxSize()) {
                DrawerSection(
                    viewModel = viewModel,
                    usePermanentSidebar = true,
                    onCloseDrawer = onCloseDrawer,
                    onImportFileClick = onImportFileClick,
                    onImportZipClick = onImportZipClick,
                    onExportZipClick = onExportZipClick,
                    modifier = Modifier.width(310.dp).fillMaxHeight()
                )
                VerticalDivider(color = palette.borderSubtle, thickness = 1.dp)
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    MainIdeWorkspace(
                        viewModel = viewModel,
                        snackbarHostState = snackbarHostState,
                        showMenuIcon = false,
                        onMenuClick = onOpenDrawer,
                        onOpenOverflowMenu = onOpenOverflowMenu,
                        onShowQuickNewFile = onShowQuickNewFile
                    )
                }
            }
        } else {
            MainIdeWorkspace(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                showMenuIcon = true,
                onMenuClick = onOpenDrawer,
                onOpenOverflowMenu = onOpenOverflowMenu,
                onShowQuickNewFile = onShowQuickNewFile
            )
            // Isolated overlay host: toggling sidebar never recomposes MainIdeWorkspace or Editor
            DrawerOverlayHost(
                viewModel = viewModel,
                chromeState = chromeState,
                onCloseDrawer = onCloseDrawer,
                onImportFileClick = onImportFileClick,
                onImportZipClick = onImportZipClick,
                onExportZipClick = onExportZipClick
            )
        }

        // Zero-Popup-Window instant overflow menu overlay (<5ms open, no WindowManager.addView stall)
        OverflowMenuOverlayHost(
            viewModel = viewModel,
            chromeState = chromeState,
            showMenuIcon = !usePermanentSidebar,
            onOpenDrawer = onOpenDrawer,
            onExportZipClick = onExportZipClick
        )
    }
}

@Composable
private fun DrawerOverlayHost(
    viewModel: IdeViewModel,
    chromeState: IdeChromeOverlayState,
    onCloseDrawer: () -> Unit,
    onImportFileClick: () -> Unit,
    onImportZipClick: () -> Unit,
    onExportZipClick: () -> Unit
) {
    val isOpen = chromeState.isDrawerOpen
    val palette = LocalSyntaxPalette.current
    var keepWarm by remember { mutableStateOf(false) }

    // Pre-warm DrawerSection quietly after the first workspace frame settles so even the 1st tap is <8ms
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(350L)
        keepWarm = true
    }
    if (isOpen && !keepWarm) {
        keepWarm = true
    }

    if (!keepWarm && !isOpen) return

    if (isOpen) {
        BackHandler(onBack = onCloseDrawer)
        val scrimInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x99000000))
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClick = onCloseDrawer
                )
        )
    }

    val sheetInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .then(
                if (isOpen) {
                    Modifier.fillMaxHeight().width(326.dp)
                } else {
                    // Keep composition warm offscreen with zero layout/draw/touch cost when closed
                    Modifier.layout { _, _ -> layout(0, 0) {} }
                }
            )
            .background(palette.surfaceChrome)
            .clickable(
                interactionSource = sheetInteraction,
                indication = null,
                onClick = {}
            )
    ) {
        DrawerSection(
            viewModel = viewModel,
            usePermanentSidebar = false,
            onCloseDrawer = onCloseDrawer,
            onImportFileClick = onImportFileClick,
            onImportZipClick = onImportZipClick,
            onExportZipClick = onExportZipClick,
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
        VerticalDivider(color = palette.borderSubtle, thickness = 1.dp)
    }
}

@Composable
private fun OverflowMenuOverlayHost(
    viewModel: IdeViewModel,
    chromeState: IdeChromeOverlayState,
    showMenuIcon: Boolean,
    onOpenDrawer: () -> Unit,
    onExportZipClick: () -> Unit
) {
    if (!chromeState.isOverflowMenuOpen) return
    val context = LocalContext.current
    val palette = LocalSyntaxPalette.current
    val dismiss = remember(chromeState) { { chromeState.isOverflowMenuOpen = false } }
    val scrimInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }
    val activeX11DisplayNumber = viewModel.uiState.value.terminal.activeX11DisplayNumber

    BackHandler(onBack = dismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = dismiss
            )
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 48.dp, end = 8.dp)
                .widthIn(min = 230.dp, max = 272.dp)
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(10.dp),
            color = palette.surfaceElevated,
            border = BorderStroke(1.dp, palette.borderSubtle)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp)
            ) {
                InstantMenuRow(
                    icon = Icons.Rounded.Terminal,
                    label = "Full-Screen Terminal",
                    onClick = { dismiss(); viewModel.openTerminal(initialTab = 0) }
                )
                InstantMenuRow(
                    icon = Icons.Rounded.DesktopWindows,
                    label = "X11 GUI Display (:$activeX11DisplayNumber)",
                    onClick = { dismiss(); viewModel.openX11Display() }
                )
                InstantMenuRow(
                    icon = Icons.Rounded.Terminal,
                    label = "Launch Native Terminal Window",
                    onClick = { dismiss(); RonTermuxBridge.launchNativeTermuxActivity(context) }
                )
                InstantMenuRow(
                    icon = Icons.Rounded.Extension,
                    label = "Extensions & Languages (pkg/apt)",
                    onClick = {
                        dismiss()
                        viewModel.selectDrawerTab(DrawerTab.EXTENSIONS)
                        if (showMenuIcon) onOpenDrawer()
                    }
                )
                InstantMenuRow(
                    icon = Icons.Rounded.PlayArrow,
                    label = "Live Web Preview",
                    onClick = { dismiss(); viewModel.launchPreview() }
                )
                InstantMenuRow(
                    icon = Icons.Rounded.Save,
                    label = "Save File",
                    onClick = { dismiss(); viewModel.saveActiveFile() }
                )
                InstantMenuRow(
                    icon = Icons.Rounded.FindReplace,
                    label = "Find & Replace",
                    onClick = { dismiss(); viewModel.toggleFindReplace() }
                )
                InstantMenuRow(
                    icon = Icons.Rounded.AutoFixHigh,
                    label = "Format / Beautify Code",
                    onClick = { dismiss(); viewModel.formatActiveFile() }
                )
                InstantMenuRow(
                    icon = Icons.Rounded.Hub,
                    label = "GitHub Studio Hub",
                    onClick = { dismiss(); viewModel.openGitHubHub() }
                )
                InstantMenuRow(
                    icon = Icons.Rounded.History,
                    label = "Local File History",
                    onClick = { dismiss(); viewModel.openLocalHistory() }
                )
                InstantMenuRow(
                    icon = null,
                    label = "Export Project as ZIP",
                    onClick = { dismiss(); onExportZipClick() }
                )
                InstantMenuRow(
                    icon = Icons.Rounded.Settings,
                    label = "Settings",
                    onClick = { dismiss(); viewModel.openSettings() }
                )
            }
        }
    }
}

@Composable
private fun InstantMenuRow(
    icon: ImageVector?,
    label: String,
    onClick: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.textPrimary,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Spacer(modifier = Modifier.width(18.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MainIdeWorkspace(
    viewModel: IdeViewModel,
    snackbarHostState: SnackbarHostState,
    showMenuIcon: Boolean,
    onMenuClick: () -> Unit,
    onOpenOverflowMenu: () -> Unit,
    onShowQuickNewFile: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Scaffold(
        containerColor = palette.gutterBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ToolbarSection(
                viewModel = viewModel,
                showMenuIcon = showMenuIcon,
                onMenuClick = onMenuClick,
                onOpenOverflowMenu = onOpenOverflowMenu
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(palette.gutterBg)
        ) {
            BusyBarSection(viewModel = viewModel)
            TabsBarSection(viewModel = viewModel, onNewFileClick = onShowQuickNewFile)
            EditorSection(
                viewModel = viewModel,
                onOpenDrawer = onMenuClick,
                onNewFile = onShowQuickNewFile,
                modifier = Modifier.weight(1f)
            )
            BottomTerminalSection(
                viewModel = viewModel,
                showMenuIcon = showMenuIcon,
                onOpenDrawer = onMenuClick
            )
        }
    }
}

@Composable
private fun ToolbarSection(
    viewModel: IdeViewModel,
    showMenuIcon: Boolean,
    onMenuClick: () -> Unit,
    onOpenOverflowMenu: () -> Unit
) {
    val slice by viewModel.toolbarSliceFlow.collectAsStateWithLifecycle(initialValue = ToolbarUiSlice())
    val onSmartRun = remember(viewModel) { { viewModel.smartRunActiveFile() } }
    val onToggleBottomTerminal = remember(viewModel) { { viewModel.toggleBottomTerminal() } }
    val onOpenX11Display = remember(viewModel) { { viewModel.openX11Display() } }
    val onOpenCommandPalette = remember(viewModel) { { viewModel.setCommandPaletteVisible(true) } }

    IdeTopToolbar(
        projectName = slice.projectName,
        branchName = slice.branchName,
        canUndo = slice.canUndo,
        canRedo = slice.canRedo,
        isBottomTerminalOpen = slice.isBottomTerminalOpen,
        showX11Pill = slice.showX11Pill,
        activeX11DisplayNumber = slice.activeX11DisplayNumber,
        x11WindowCount = slice.x11WindowCount,
        showMenuIcon = showMenuIcon,
        onMenuClick = onMenuClick,
        onSmartRun = onSmartRun,
        onToggleBottomTerminal = onToggleBottomTerminal,
        onOpenX11Display = onOpenX11Display,
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onOpenCommandPalette = onOpenCommandPalette,
        onOpenOverflowMenu = onOpenOverflowMenu
    )
}

@Composable
private fun BusyBarSection(viewModel: IdeViewModel) {
    val isBusy by viewModel.isBusyFlow.collectAsStateWithLifecycle(initialValue = false)
    if (isBusy) {
        FlatLoadingBar(color = LocalSyntaxPalette.current.accent)
    }
}

@Composable
private fun TabsBarSection(
    viewModel: IdeViewModel,
    onNewFileClick: () -> Unit
) {
    val slice by viewModel.tabsSliceFlow.collectAsStateWithLifecycle(initialValue = TabsBarSlice())
    OpenTabsBar(
        tabs = slice.tabs,
        activeTabPath = slice.activeTabPath,
        onSelectTab = viewModel::selectTab,
        onCloseTab = viewModel::closeTab,
        onNewFileClick = onNewFileClick
    )
}

@Composable
private fun EditorSection(
    viewModel: IdeViewModel,
    onOpenDrawer: () -> Unit,
    onNewFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val slice by viewModel.editorSliceFlow.collectAsStateWithLifecycle(initialValue = EditorPaneSlice())
    val onCloseFind = remember(viewModel) { { viewModel.toggleFindReplace(false) } }

    CodeEditorPane(
        activeTab = slice.activeTab,
        settings = slice.settings,
        completions = slice.completions,
        diagnostics = slice.diagnostics,
        showFindReplace = slice.showFindReplace,
        findQuery = slice.findQuery,
        replaceQuery = slice.replaceQuery,
        findCaseSensitive = slice.findCaseSensitive,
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
        onCloseFindReplace = onCloseFind,
        onOpenDrawer = onOpenDrawer,
        onNewFile = onNewFile,
        modifier = modifier
    )
}

@Composable
private fun BottomTerminalSection(
    viewModel: IdeViewModel,
    showMenuIcon: Boolean,
    onOpenDrawer: () -> Unit
) {
    val isOpen by viewModel.bottomTerminalOpenFlow.collectAsStateWithLifecycle(initialValue = false)
    if (!isOpen) return

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalSyntaxPalette.current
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
            if (showMenuIcon) onOpenDrawer()
        },
        onStdinChange = viewModel::updateRunnerStdin,
        onCreateStarter = viewModel::createStarterCodeFile,
        onExpandFullScreen = { viewModel.openTerminal(state.terminal.activePaneTab) },
        onClosePanel = { viewModel.toggleBottomTerminal(forceOpen = false) }
    )
}

@Composable
private fun DrawerSection(
    viewModel: IdeViewModel,
    usePermanentSidebar: Boolean,
    onCloseDrawer: () -> Unit,
    onImportFileClick: () -> Unit,
    onImportZipClick: () -> Unit,
    onExportZipClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val initialSnapshot = remember(viewModel) {
        val s = viewModel.uiState.value
        com.example.ui.components.DrawerWorkspaceSnapshot(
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
    }
    val drawerSnapshot by viewModel.drawerSnapshotFlow.collectAsStateWithLifecycle(initialValue = initialSnapshot)

    DrawerWorkspace(
        state = drawerSnapshot,
        onSelectDrawerTab = viewModel::selectDrawerTab,
        onToggleFolder = viewModel::toggleFolderExpanded,
        onOpenFile = { path, line ->
            viewModel.openFile(path, line)
            if (!usePermanentSidebar) onCloseDrawer()
        },
        onCreateFile = {
            viewModel.createNewFile(it)
            if (!usePermanentSidebar) onCloseDrawer()
        },
        onCreateFolder = viewModel::createNewFolder,
        onRenameNode = viewModel::renameFileOrFolder,
        onDuplicateFile = viewModel::duplicateFile,
        onDeleteNode = viewModel::deleteFileOrFolder,
        onPreviewFile = {
            if (!usePermanentSidebar) onCloseDrawer()
            viewModel.launchPreview(it)
        },
        onImportFileClick = onImportFileClick,
        onImportZipClick = onImportZipClick,
        onExportZipClick = onExportZipClick,
        onSwitchProject = {
            viewModel.switchProject(it)
            if (!usePermanentSidebar) onCloseDrawer()
        },
        onCreateProject = { name, tpl ->
            viewModel.createProject(name, tpl)
            if (!usePermanentSidebar) onCloseDrawer()
        },
        onDeleteProject = viewModel::deleteProject,
        onCloneRepo = { url, branch, token ->
            viewModel.gitCloneRepository(url, branch, token)
            if (!usePermanentSidebar) onCloseDrawer()
        },
        onGlobalSearchUpdate = viewModel::updateGlobalSearch,
        onGlobalReplaceAll = viewModel::runGlobalReplace,
        onGitInit = viewModel::gitInitRepo,
        onGitRefresh = viewModel::refreshGit,
        onGitToggleStage = viewModel::gitToggleStage,
        onGitStageAll = viewModel::gitStageAll,
        onGitCommit = viewModel::gitCommit,
        onGitOpenDiff = { change ->
            if (!usePermanentSidebar) onCloseDrawer()
            viewModel.openDiffViewer(change)
        },
        onGitOpenCommitDiff = { commit ->
            if (!usePermanentSidebar) onCloseDrawer()
            viewModel.openLocalCommitDiff(commit)
        },
        onGitOpenRemoteCommitDiff = { commit ->
            if (!usePermanentSidebar) onCloseDrawer()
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
            if (!usePermanentSidebar) onCloseDrawer()
            viewModel.openWorkflowRunLogs(run, returnToHub = false)
        },
        onGitRerunWorkflow = viewModel::rerunWorkflow,
        onGitCancelWorkflow = viewModel::cancelWorkflow,
        onGitCreateWorkflowTemplate = { tpl ->
            viewModel.createWorkflowTemplateFile(tpl)
            if (!usePermanentSidebar) onCloseDrawer()
        },
        onInsertSnippet = { snippet ->
            viewModel.insertSnippet(snippet)
            if (!usePermanentSidebar) onCloseDrawer()
        },
        onAddSnippet = viewModel::addCustomSnippet,
        onDeleteSnippet = viewModel::deleteCustomSnippet,
        onInstallExtension = { pkg ->
            if (!usePermanentSidebar) onCloseDrawer()
            viewModel.installTermuxPackage(pkg, openPanel = true, runAfterRelativePath = null)
        },
        onUninstallExtension = { pkg ->
            if (!usePermanentSidebar) onCloseDrawer()
            viewModel.uninstallTermuxPackage(pkg)
        },
        onInstallCustomPackage = { raw ->
            if (!usePermanentSidebar) onCloseDrawer()
            viewModel.installCustomTermuxPackage(raw)
        },
        onRunPkgUpdate = {
            if (!usePermanentSidebar) onCloseDrawer()
            viewModel.runTermuxPkgUpdate()
        },
        onRefreshInstalledExtensions = viewModel::refreshInstalledTermuxPackages,
        onCreateStarterFromExtension = { spec ->
            viewModel.createStarterCodeFile(spec)
            if (!usePermanentSidebar) onCloseDrawer()
        },
        onOpenGitHubHub = {
            if (!usePermanentSidebar) onCloseDrawer()
            viewModel.openGitHubHub()
        },
        onOpenLocalHistory = {
            if (!usePermanentSidebar) onCloseDrawer()
            viewModel.openLocalHistory()
        },
        onOpenTerminal = {
            if (!usePermanentSidebar) onCloseDrawer()
            viewModel.openTerminal(initialTab = 0)
        },
        onOpenSettings = {
            if (!usePermanentSidebar) onCloseDrawer()
            viewModel.openSettings()
        },
        modifier = modifier
    )
}

@Composable
private fun ActiveOverlayScreen(
    overlay: WorkspaceOverlay,
    viewModel: IdeViewModel,
    onOpenExtensionsDrawer: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    when (overlay) {
        WorkspaceOverlay.None -> Unit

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
                onOpenExtensions = onOpenExtensionsDrawer,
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
                onOpenExtensions = onOpenExtensionsDrawer,
                onBack = viewModel::closeOverlay
            )
        }
    }
}

@Composable
private fun GlobalDialogsHost(
    viewModel: IdeViewModel,
    showQuickNewFileDialog: Boolean,
    onShowQuickNewFile: () -> Unit,
    onDismissQuickNewFile: () -> Unit,
    onOpenExtensionsDrawer: () -> Unit
) {
    val showCommandPalette by viewModel.showCommandPaletteFlow.collectAsStateWithLifecycle(initialValue = false)
    val missingRuntimePrompt by viewModel.missingRuntimePromptFlow.collectAsStateWithLifecycle(initialValue = null)

    if (showCommandPalette) {
        val fileTree = remember(showCommandPalette) { viewModel.uiState.value.fileTree }
        CommandPaletteDialog(
            fileTree = fileTree,
            onDismiss = { viewModel.setCommandPaletteVisible(false) },
            onOpenFile = { viewModel.openFile(it) },
            onRunPreview = { viewModel.launchPreview() },
            onSmartRun = { viewModel.smartRunActiveFile() },
            onToggleBottomTerminal = { viewModel.toggleBottomTerminal() },
            onOpenFullTerminal = { viewModel.openTerminal(initialTab = 0) },
            onOpenExtensions = onOpenExtensionsDrawer,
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
            onNewFile = onShowQuickNewFile
        )
    }

    if (showQuickNewFileDialog) {
        SimplePathDialog(
            title = "New File",
            placeholder = "e.g. app.js, styles/main.css",
            confirmLabel = "Create",
            onDismiss = onDismissQuickNewFile,
            onConfirm = {
                viewModel.createNewFile(it)
                onDismissQuickNewFile()
            }
        )
    }

    missingRuntimePrompt?.let { prompt ->
        val cloudFallback = viewModel.uiState.value.settings.enableCloudFallbackRunner
        MissingRuntimeInstallDialog(
            prompt = prompt,
            cloudFallbackEnabled = cloudFallback,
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
                onOpenExtensionsDrawer()
            },
            onRunCloudFallback = { enableFirst ->
                viewModel.runActiveFileInCloudFallback(enableSettingFirst = enableFirst)
            },
            onDismiss = viewModel::dismissMissingRuntimePrompt
        )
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
    onToggleBottomTerminal: () -> Unit,
    onOpenX11Display: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onOpenOverflowMenu: () -> Unit
) {
    val palette = LocalSyntaxPalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceChrome)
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
                    contentDescription = "Toggle Bottom Terminal",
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
                Row(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .background(palette.accent.copy(alpha = 0.2f), RoundedCornerShape(9.dp))
                        .clickable(onClick = onOpenX11Display)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("toolbar_x11_display_pill"),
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

            Row(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .background(palette.runGreen, RoundedCornerShape(10.dp))
                    .clickable(onClick = onSmartRun)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
                    .testTag("toolbar_run_preview_btn"),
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

            IconButton(
                onClick = onOpenOverflowMenu,
                modifier = Modifier.size(38.dp).testTag("toolbar_more_btn")
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "More actions", tint = palette.textPrimary)
            }
        }
        HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)
    }
}
