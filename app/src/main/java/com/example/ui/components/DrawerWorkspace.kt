package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CodeLanguage
import com.example.data.model.CodeSnippet
import com.example.data.model.DrawerTab
import com.example.data.model.FileNode
import com.example.data.model.GitCommit
import com.example.data.model.GitFileChange
import com.example.data.model.GitFileStatus
import com.example.data.model.ProjectInfo
import com.example.data.model.ProjectTemplate
import com.example.data.model.GitHubAccount
import com.example.data.model.GitHubRemoteCommit
import com.example.data.model.GitHubWorkflowRun
import com.example.data.model.GitRepoState
import com.example.data.model.SearchMatch
import com.example.data.templates.WorkflowTemplateItem
import com.example.data.terminal.RunnerRuntimeSpec
import com.example.data.terminal.TermuxExtensionPkg
import com.example.ui.theme.IdeThemes
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.viewmodel.GitHubHubState
import com.example.ui.viewmodel.TerminalUiState

@Immutable
data class DrawerWorkspaceSnapshot(
    val drawerTab: DrawerTab,
    val activeProject: ProjectInfo?,
    val projects: List<ProjectInfo>,
    val fileTree: List<FileNode>,
    val expandedFolders: Set<String>,
    val activeTabPath: String?,
    val gitState: GitRepoState,
    val gitHubHub: GitHubHubState,
    val activeGitHubAccount: GitHubAccount?,
    val localRevisionCount: Int,
    val allSnippets: List<CodeSnippet>,
    val terminal: TerminalUiState,
    val globalSearchQuery: String,
    val globalReplaceQuery: String,
    val globalSearchCaseSensitive: Boolean,
    val globalSearchRegex: Boolean,
    val globalSearchResults: List<SearchMatch>
)

@Composable
fun DrawerWorkspace(
    state: DrawerWorkspaceSnapshot,
    onSelectDrawerTab: (DrawerTab) -> Unit,
    onToggleFolder: (String) -> Unit,
    onOpenFile: (String, Int?) -> Unit,
    onCreateFile: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameNode: (String, String) -> Unit,
    onDuplicateFile: (String) -> Unit,
    onDeleteNode: (String) -> Unit,
    onPreviewFile: (String) -> Unit,
    onImportFileClick: () -> Unit,
    onImportZipClick: () -> Unit,
    onExportZipClick: () -> Unit,
    onSwitchProject: (ProjectInfo) -> Unit,
    onCreateProject: (String, ProjectTemplate) -> Unit,
    onDeleteProject: (String) -> Unit,
    onCloneRepo: (String, String, String) -> Unit,
    onGlobalSearchUpdate: (String, String?, Boolean?, Boolean?) -> Unit,
    onGlobalReplaceAll: () -> Unit,
    onGitInit: (String) -> Unit,
    onGitRefresh: () -> Unit,
    onGitToggleStage: (String) -> Unit,
    onGitStageAll: (Boolean) -> Unit,
    onGitCommit: (String) -> Unit,
    onGitOpenDiff: (GitFileChange) -> Unit,
    onGitOpenCommitDiff: (GitCommit) -> Unit,
    onGitOpenRemoteCommitDiff: (GitHubRemoteCommit) -> Unit,
    onGitSelectRemoteCommitBranch: (String) -> Unit,
    onGitLoadMoreRemoteCommits: () -> Unit,
    onGitDiscardChange: (GitFileChange) -> Unit,
    onGitCreateBranch: (String) -> Unit,
    onGitCheckoutBranch: (String) -> Unit,
    onGitMergeBranch: (String) -> Unit,
    onGitDeleteBranch: (String) -> Unit,
    onGitCheckoutRemoteBranch: (String) -> Unit,
    onGitSetRemote: (String) -> Unit,
    onGitCreateGitHubRepo: (String, String, Boolean, Boolean) -> Unit,
    onGitAddGitHubAccount: (String, String) -> Unit,
    onGitRefreshMyRepos: () -> Unit,
    onGitPull: (Boolean) -> Unit,
    onGitPush: (String, Boolean) -> Unit,
    onGitStashSave: (String) -> Unit,
    onGitStashPop: (String) -> Unit,
    onGitStashDrop: (String) -> Unit,
    onGitDispatchWorkflow: (Long) -> Unit,
    onGitOpenWorkflowRunLogs: (GitHubWorkflowRun) -> Unit,
    onGitRerunWorkflow: (Long) -> Unit,
    onGitCancelWorkflow: (Long) -> Unit,
    onGitCreateWorkflowTemplate: (WorkflowTemplateItem) -> Unit,
    onInsertSnippet: (CodeSnippet) -> Unit,
    onAddSnippet: (String, String, CodeLanguage, String) -> Unit,
    onDeleteSnippet: (String) -> Unit,
    onInstallExtension: (TermuxExtensionPkg) -> Unit,
    onUninstallExtension: (TermuxExtensionPkg) -> Unit,
    onInstallCustomPackage: (String) -> Unit,
    onRunPkgUpdate: () -> Unit,
    onRefreshInstalledExtensions: () -> Unit,
    onCreateStarterFromExtension: (RunnerRuntimeSpec) -> Unit,
    onOpenGitHubHub: () -> Unit,
    onOpenLocalHistory: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSyntaxPalette.current
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showCloneDialog by remember { mutableStateOf(false) }
    var showNewSnippetDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileNode?>(null) }

    Row(
        modifier = modifier
            .fillMaxHeight()
            .background(palette.surfaceChrome)
            .statusBarsPadding()
    ) {
        // Left Icon Rail (Spck / VS Code style)
        Column(
            modifier = Modifier
                .width(54.dp)
                .fillMaxHeight()
                .background(palette.gutterBg)
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RailButton(
                    icon = Icons.Rounded.FolderOpen,
                    label = "Files",
                    selected = state.drawerTab == DrawerTab.FILES,
                    tag = "rail_files",
                    onClick = { onSelectDrawerTab(DrawerTab.FILES) }
                )
                RailButton(
                    icon = Icons.Rounded.Workspaces,
                    label = "Projects",
                    selected = state.drawerTab == DrawerTab.PROJECTS,
                    tag = "rail_projects",
                    onClick = { onSelectDrawerTab(DrawerTab.PROJECTS) }
                )
                RailButton(
                    icon = Icons.Rounded.Search,
                    label = "Search",
                    selected = state.drawerTab == DrawerTab.SEARCH,
                    tag = "rail_search",
                    onClick = { onSelectDrawerTab(DrawerTab.SEARCH) }
                )
                RailButton(
                    icon = Icons.Rounded.AccountTree,
                    label = "Git",
                    badgeCount = state.gitState.changes.size,
                    selected = state.drawerTab == DrawerTab.GIT,
                    tag = "rail_git",
                    onClick = { onSelectDrawerTab(DrawerTab.GIT) }
                )
                RailButton(
                    icon = Icons.Rounded.Code,
                    label = "Snippets",
                    selected = state.drawerTab == DrawerTab.SNIPPETS,
                    tag = "rail_snippets",
                    onClick = { onSelectDrawerTab(DrawerTab.SNIPPETS) }
                )
                RailButton(
                    icon = Icons.Rounded.Extension,
                    label = "Extensions & Languages",
                    badgeCount = state.terminal.installedPackageIds.size,
                    selected = state.drawerTab == DrawerTab.EXTENSIONS,
                    tag = "rail_extensions",
                    onClick = { onSelectDrawerTab(DrawerTab.EXTENSIONS) }
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RailButton(
                    icon = Icons.Rounded.Hub,
                    label = "GitHub Studio",
                    selected = false,
                    tag = "rail_github_hub",
                    onClick = onOpenGitHubHub
                )
                RailButton(
                    icon = Icons.Rounded.History,
                    label = "Local History",
                    selected = false,
                    tag = "rail_local_history",
                    onClick = onOpenLocalHistory
                )
                RailButton(
                    icon = Icons.Rounded.Terminal,
                    label = "Terminal",
                    selected = false,
                    tag = "rail_termux",
                    onClick = onOpenTerminal
                )
                RailButton(
                    icon = Icons.Rounded.Settings,
                    label = "Settings",
                    selected = false,
                    tag = "rail_settings",
                    onClick = onOpenSettings
                )
            }
        }

        VerticalDivider(color = palette.borderSubtle, thickness = 1.dp)

        // Active Panel Body
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            when (state.drawerTab) {
                DrawerTab.FILES -> FilesExplorerPanel(
                    project = state.activeProject,
                    fileTree = state.fileTree,
                    expandedFolders = state.expandedFolders,
                    activeTabPath = state.activeTabPath,
                    onToggleFolder = onToggleFolder,
                    onOpenFile = { onOpenFile(it, null) },
                    onNewFile = { showNewFileDialog = true },
                    onNewFolder = { showNewFolderDialog = true },
                    onImportFile = onImportFileClick,
                    onExportZip = onExportZipClick,
                    onRename = { renameTarget = it },
                    onDuplicate = { onDuplicateFile(it.relativePath) },
                    onDelete = { onDeleteNode(it.relativePath) },
                    onPreview = { onPreviewFile(it.relativePath) }
                )

                DrawerTab.PROJECTS -> ProjectsPanel(
                    projects = state.projects,
                    activeProjectId = state.activeProject?.id,
                    onSwitchProject = onSwitchProject,
                    onNewProject = { showNewProjectDialog = true },
                    onCloneRepo = { showCloneDialog = true },
                    onImportZip = onImportZipClick,
                    onExportZip = onExportZipClick,
                    onDeleteProject = onDeleteProject
                )

                DrawerTab.SEARCH -> GlobalSearchPanel(
                    state = state,
                    onSearchUpdate = onGlobalSearchUpdate,
                    onReplaceAll = onGlobalReplaceAll,
                    onSelectMatch = { match -> onOpenFile(match.relativePath, match.lineNumber) }
                )

                DrawerTab.GIT -> GitPanelContent(
                    gitState = state.gitState,
                    hubState = state.gitHubHub,
                    activeProjectName = state.activeProject?.name ?: "ronide-project",
                    activeAccount = state.activeGitHubAccount,
                    localHistoryCount = state.localRevisionCount,
                    onInitRepo = onGitInit,
                    onRefresh = onGitRefresh,
                    onToggleStage = onGitToggleStage,
                    onStageAll = onGitStageAll,
                    onCommit = onGitCommit,
                    onOpenDiff = onGitOpenDiff,
                    onOpenCommitDiff = onGitOpenCommitDiff,
                    onOpenRemoteCommitDiff = onGitOpenRemoteCommitDiff,
                    onSelectRemoteCommitBranch = onGitSelectRemoteCommitBranch,
                    onLoadMoreRemoteCommits = onGitLoadMoreRemoteCommits,
                    onDiscardChange = onGitDiscardChange,
                    onCreateBranch = onGitCreateBranch,
                    onCheckoutBranch = onGitCheckoutBranch,
                    onMergeBranch = onGitMergeBranch,
                    onDeleteBranch = onGitDeleteBranch,
                    onCheckoutRemoteBranch = onGitCheckoutRemoteBranch,
                    onSetRemote = onGitSetRemote,
                    onCreateGitHubRepo = onGitCreateGitHubRepo,
                    onAddGitHubAccount = onGitAddGitHubAccount,
                    onRefreshMyRepos = onGitRefreshMyRepos,
                    onPullRemote = onGitPull,
                    onPushRemote = onGitPush,
                    onStashSave = onGitStashSave,
                    onStashPop = onGitStashPop,
                    onStashDrop = onGitStashDrop,
                    onDispatchWorkflow = onGitDispatchWorkflow,
                    onOpenWorkflowRunLogs = onGitOpenWorkflowRunLogs,
                    onRerunWorkflow = onGitRerunWorkflow,
                    onCancelWorkflow = onGitCancelWorkflow,
                    onCreateWorkflowTemplate = onGitCreateWorkflowTemplate,
                    onOpenCloneDialog = { showCloneDialog = true },
                    onOpenGitHubHub = onOpenGitHubHub,
                    onOpenLocalHistory = onOpenLocalHistory
                )

                DrawerTab.SNIPPETS -> SnippetsPanel(
                    snippets = state.allSnippets,
                    onInsert = onInsertSnippet,
                    onAddClick = { showNewSnippetDialog = true },
                    onDelete = onDeleteSnippet
                )

                DrawerTab.EXTENSIONS -> ExtensionsPanel(
                    packages = state.terminal.repoPackages,
                    installedIds = state.terminal.installedPackageIds,
                    installingIds = state.terminal.installingPackageIds,
                    isLoadingRepo = state.terminal.isLoadingRepoCatalog,
                    repoSourceLabel = state.terminal.repoSourceLabel,
                    repoErrorMessage = state.terminal.repoErrorMessage,
                    onInstallPackage = onInstallExtension,
                    onUninstallPackage = onUninstallExtension,
                    onInstallCustomPackage = onInstallCustomPackage,
                    onRunPkgUpdate = onRunPkgUpdate,
                    onRefreshInstalled = onRefreshInstalledExtensions,
                    onCreateStarter = onCreateStarterFromExtension,
                    onOpenTerminal = onOpenTerminal
                )
            }
        }
    }

    if (showNewFileDialog) {
        SimplePathDialog(
            title = "New File",
            placeholder = "e.g. components/app.js or style.css",
            confirmLabel = "Create File",
            onDismiss = { showNewFileDialog = false },
            onConfirm = {
                onCreateFile(it)
                showNewFileDialog = false
            }
        )
    }

    if (showNewFolderDialog) {
        SimplePathDialog(
            title = "New Folder",
            placeholder = "e.g. assets/icons",
            confirmLabel = "Create Folder",
            onDismiss = { showNewFolderDialog = false },
            onConfirm = {
                onCreateFolder(it)
                showNewFolderDialog = false
            }
        )
    }

    renameTarget?.let { target ->
        SimplePathDialog(
            title = "Rename ${target.name}",
            initialValue = target.name,
            placeholder = "New name",
            confirmLabel = "Rename",
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                onRenameNode(target.relativePath, newName)
                renameTarget = null
            }
        )
    }

    if (showNewProjectDialog) {
        CreateProjectDialog(
            onDismiss = { showNewProjectDialog = false },
            onCreate = { name, template ->
                onCreateProject(name, template)
                showNewProjectDialog = false
            }
        )
    }

    if (showCloneDialog) {
        CloneRepoDialog(
            onDismiss = { showCloneDialog = false },
            onClone = { url, branch, token ->
                onCloneRepo(url, branch, token)
                showCloneDialog = false
            }
        )
    }

    if (showNewSnippetDialog) {
        CreateSnippetDialog(
            onDismiss = { showNewSnippetDialog = false },
            onCreate = { prefix, title, lang, body ->
                onAddSnippet(prefix, title, lang, body)
                showNewSnippetDialog = false
            }
        )
    }
}

@Composable
private fun RailButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    tag: String,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) palette.accent else palette.gutterText,
            modifier = Modifier.size(22.dp)
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeCount.coerceAtMost(9).toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF062033),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun FilesExplorerPanel(
    project: ProjectInfo?,
    fileTree: List<FileNode>,
    expandedFolders: Set<String>,
    activeTabPath: String?,
    onToggleFolder: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onNewFile: () -> Unit,
    onNewFolder: () -> Unit,
    onImportFile: () -> Unit,
    onExportZip: () -> Unit,
    onRename: (FileNode) -> Unit,
    onDuplicate: (FileNode) -> Unit,
    onDelete: (FileNode) -> Unit,
    onPreview: (FileNode) -> Unit
) {
    val palette = LocalSyntaxPalette.current
    val flattened = remember(fileTree, expandedFolders) {
        buildList {
            fun walk(nodes: List<FileNode>) {
                nodes.forEach { node ->
                    add(node)
                    if (node.isDirectory && node.relativePath in expandedFolders) {
                        walk(node.children)
                    }
                }
            }
            walk(fileTree)
        }
    }

    var actionMenuNode by remember { mutableStateOf<FileNode?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project?.name ?: "Workspace",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${project?.fileCount ?: 0} files",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.gutterText
                    )
                }
                Row {
                    IconButton(onClick = onNewFile, modifier = Modifier.size(34.dp).testTag("explorer_new_file")) {
                        Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = "New File", tint = palette.accent, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onNewFolder, modifier = Modifier.size(34.dp).testTag("explorer_new_folder")) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Folder", tint = palette.accent, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onImportFile, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = "Import File", tint = palette.gutterText, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onExportZip, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Archive, contentDescription = "Export ZIP", tint = palette.gutterText, modifier = Modifier.size(18.dp))
                    }
                }
            }

            HorizontalDivider(color = palette.borderSubtle)

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(flattened, key = { it.relativePath }) { node ->
                    val isSelected = !node.isDirectory && node.relativePath == activeTabPath

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSelected) palette.accent.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable {
                                if (node.isDirectory) onToggleFolder(node.relativePath)
                                else onOpenFile(node.relativePath)
                            }
                            .padding(start = (10 + node.depth * 14).dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (node.isDirectory) {
                            val expanded = node.relativePath in expandedFolders
                            Icon(
                                imageVector = if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = palette.gutterText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(17.dp)
                            )
                        } else {
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(IdeThemes.languageBadgeColor(node.language).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = IdeThemes.languageBadgeColor(node.language),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }

                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isSelected) palette.accent else palette.textPrimary,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        node.gitStatus?.let { st ->
                            Text(
                                text = st.badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when (st) {
                                    GitFileStatus.ADDED -> palette.runGreen
                                    GitFileStatus.MODIFIED -> Color(0xFFFBBF24)
                                    GitFileStatus.DELETED -> palette.diffRemoveText
                                },
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }

                        IconButton(onClick = { actionMenuNode = node }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "File options", tint = palette.gutterText, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Single instant in-tree file action overlay (zero Popup window lag, zero per-row menu allocation)
        actionMenuNode?.let { node ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x66000000))
                    .clickable { actionMenuNode = null },
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                        .clickable(enabled = false) {},
                    shape = RoundedCornerShape(10.dp),
                    color = palette.surfaceElevated,
                    border = androidx.compose.foundation.BorderStroke(1.dp, palette.borderSubtle)
                ) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.gutterText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                        HorizontalDivider(color = palette.borderSubtle)
                        if (!node.isDirectory) {
                            FileActionRow(label = "Preview File", color = palette.textPrimary) {
                                actionMenuNode = null
                                onPreview(node)
                            }
                            FileActionRow(label = "Duplicate", color = palette.textPrimary) {
                                actionMenuNode = null
                                onDuplicate(node)
                            }
                        }
                        FileActionRow(label = "Rename", color = palette.textPrimary) {
                            actionMenuNode = null
                            onRename(node)
                        }
                        FileActionRow(label = "Delete", color = MaterialTheme.colorScheme.error) {
                            actionMenuNode = null
                            onDelete(node)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileActionRow(
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = color
        )
    }
}

@Composable
private fun ProjectsPanel(
    projects: List<ProjectInfo>,
    activeProjectId: String?,
    onSwitchProject: (ProjectInfo) -> Unit,
    onNewProject: () -> Unit,
    onCloneRepo: () -> Unit,
    onImportZip: () -> Unit,
    onExportZip: () -> Unit,
    onDeleteProject: (String) -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Projects", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onNewProject,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033)),
                    modifier = Modifier.weight(1f).height(36.dp).testTag("new_project_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onCloneRepo,
                    modifier = Modifier.weight(1f).height(36.dp).testTag("clone_repo_btn")
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clone", style = MaterialTheme.typography.labelLarge)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onImportZip, modifier = Modifier.weight(1f).height(34.dp)) {
                    Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Import ZIP", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = onExportZip, modifier = Modifier.weight(1f).height(34.dp)) {
                    Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Export ZIP", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        HorizontalDivider(color = palette.borderSubtle)

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(projects, key = { it.id }) { proj ->
                val isActive = proj.id == activeProjectId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isActive) palette.accent.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onSwitchProject(proj) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = palette.surfaceElevated,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = proj.templateBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = proj.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${proj.fileCount} files" + if (proj.hasGit) " • ${proj.currentBranch}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.gutterText
                        )
                    }
                    if (projects.size > 1) {
                        IconButton(onClick = { onDeleteProject(proj.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete project", tint = palette.gutterText, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.4f))
            }
        }
    }
}

@Composable
private fun GlobalSearchPanel(
    state: DrawerWorkspaceSnapshot,
    onSearchUpdate: (String, String?, Boolean?, Boolean?) -> Unit,
    onReplaceAll: () -> Unit,
    onSelectMatch: (SearchMatch) -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Search Across Project", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
            CompactIdeInput(
                value = state.globalSearchQuery,
                onValueChange = { onSearchUpdate(it, null, null, null) },
                placeholder = "Search text or regex...",
                modifier = Modifier.fillMaxWidth().testTag("global_search_input")
            )
            CompactIdeInput(
                value = state.globalReplaceQuery,
                onValueChange = { onSearchUpdate(state.globalSearchQuery, it, null, null) },
                placeholder = "Replace across all files...",
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ToggleChipSmall("Aa", state.globalSearchCaseSensitive) {
                    onSearchUpdate(state.globalSearchQuery, null, !state.globalSearchCaseSensitive, null)
                }
                ToggleChipSmall(".*", state.globalSearchRegex) {
                    onSearchUpdate(state.globalSearchQuery, null, null, !state.globalSearchRegex)
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onReplaceAll,
                    enabled = state.globalSearchQuery.isNotBlank() && state.globalSearchResults.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033)),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("Replace All", style = MaterialTheme.typography.labelSmall)
                }
            }
            Text(
                text = "${state.globalSearchResults.size} results",
                style = MaterialTheme.typography.labelSmall,
                color = palette.gutterText
            )
        }
        HorizontalDivider(color = palette.borderSubtle)

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(state.globalSearchResults) { match ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectMatch(match) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = match.relativePath,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Ln ${match.lineNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.gutterText
                        )
                    }
                    Text(
                        text = match.lineText,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.4f))
            }
        }
    }
}

@Composable
private fun ToggleChipSmall(label: String, active: Boolean, onClick: () -> Unit) {
    val palette = LocalSyntaxPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) palette.accent else palette.surfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) Color(0xFF062033) else palette.textPrimary,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SnippetsPanel(
    snippets: List<CodeSnippet>,
    onInsert: (CodeSnippet) -> Unit,
    onAddClick: () -> Unit,
    onDelete: (String) -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Snippets & Emmet", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
            IconButton(onClick = onAddClick, modifier = Modifier.size(34.dp).testTag("add_snippet_btn")) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Snippet", tint = palette.accent)
            }
        }
        HorizontalDivider(color = palette.borderSubtle)

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(snippets, key = { it.id }) { snippet ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onInsert(snippet) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = snippet.prefix,
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.accent,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = snippet.language.shortBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = IdeThemes.languageBadgeColor(snippet.language)
                            )
                        }
                        Text(
                            text = snippet.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (snippet.isCustom) {
                        IconButton(onClick = { onDelete(snippet.id) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete snippet", tint = palette.gutterText, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.4f))
            }
        }
    }
}

@Composable
fun SimplePathDialog(
    title: String,
    initialValue: String = "",
    placeholder: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(placeholder) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("dialog_path_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { if (text.isNotBlank()) onConfirm(text.trim()) },
                modifier = Modifier.testTag("dialog_confirm_btn")
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun CreateProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (String, ProjectTemplate) -> Unit
) {
    val palette = LocalSyntaxPalette.current
    var name by remember { mutableStateOf("My Web App") }
    var selected by remember { mutableStateOf(ProjectTemplate.HTML5_STARTER) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create New Project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Project Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_project_name_input")
                )
                Text("Select Template", style = MaterialTheme.typography.labelLarge)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(ProjectTemplate.entries) { tpl ->
                        val isChosen = tpl == selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isChosen) palette.accent.copy(alpha = 0.16f) else palette.surfaceElevated)
                                .border(
                                    1.dp,
                                    if (isChosen) palette.accent else palette.borderSubtle,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { selected = tpl }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(color = palette.surfaceChrome, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = tpl.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.accent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tpl.title, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                Text(tpl.subtitle, style = MaterialTheme.typography.bodySmall, color = palette.gutterText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.ifBlank { selected.title }, selected) },
                modifier = Modifier.testTag("create_project_confirm_btn")
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun CloneRepoDialog(
    onDismiss: () -> Unit,
    onClone: (String, String, String) -> Unit
) {
    var repoUrl by remember { mutableStateOf("") }
    var branch by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clone GitHub Repository") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = repoUrl,
                    onValueChange = { repoUrl = it },
                    label = { Text("Repository URL") },
                    placeholder = { Text("https://github.com/owner/repo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("clone_url_input")
                )
                OutlinedTextField(
                    value = branch,
                    onValueChange = { branch = it },
                    label = { Text("Branch (optional)") },
                    placeholder = { Text("main") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Personal Access Token (private repos)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (repoUrl.isNotBlank()) onClone(repoUrl, branch, token) },
                modifier = Modifier.testTag("clone_confirm_btn")
            ) { Text("Clone") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CreateSnippetDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, CodeLanguage, String) -> Unit
) {
    var prefix by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(CodeLanguage.JAVASCRIPT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Custom Snippet") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = prefix,
                    onValueChange = { prefix = it },
                    label = { Text("Trigger Prefix (e.g. clog)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(CodeLanguage.entries, key = { it.name }) { lang ->
                        ToggleChipSmall(lang.shortBadge, language == lang) { language = lang }
                    }
                }
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Code Body") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (prefix.isNotBlank() && body.isNotBlank()) {
                    onCreate(prefix, title, language, body)
                }
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
