package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Commit
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.git.GitHubApiClient
import com.example.data.model.GitCommit
import com.example.data.model.GitFileChange
import com.example.data.model.GitFileStatus
import com.example.data.model.GitHubAccount
import com.example.data.model.GitHubRemoteCommit
import com.example.data.model.GitHubWorkflowRun
import com.example.data.model.GitRepoState
import com.example.data.templates.WorkflowTemplateItem
import com.example.data.templates.WorkflowTemplates
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.viewmodel.GitHubHubState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun GitChangesSection(
    gitState: GitRepoState,
    commitMsg: String,
    onCommitMsgChange: (String) -> Unit,
    onCommit: (String) -> Unit,
    onStageAll: (Boolean) -> Unit,
    onToggleStage: (String) -> Unit,
    onStashSave: (String) -> Unit,
    onOpenDiff: (GitFileChange) -> Unit,
    onDiscardChange: (GitFileChange) -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactIdeInput(
                value = commitMsg,
                onValueChange = onCommitMsgChange,
                placeholder = "Commit or stash message...",
                modifier = Modifier.fillMaxWidth().testTag("git_commit_input")
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = {
                        if (commitMsg.isNotBlank()) {
                            onCommit(commitMsg)
                            onCommitMsgChange("")
                        }
                    },
                    enabled = commitMsg.isNotBlank() && gitState.changes.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E)),
                    modifier = Modifier.weight(1f).height(38.dp).testTag("git_commit_btn")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Commit", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                val allStaged = gitState.changes.isNotEmpty() && gitState.changes.all { it.isStaged }
                OutlinedButton(
                    onClick = { onStageAll(!allStaged) },
                    enabled = gitState.changes.isNotEmpty(),
                    modifier = Modifier.height(38.dp)
                ) {
                    Text(if (allStaged) "Unstage" else "Stage All", style = MaterialTheme.typography.labelSmall)
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.surfaceElevated,
                    modifier = Modifier
                        .size(38.dp)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                        .clickable(enabled = gitState.changes.isNotEmpty()) {
                            onStashSave(commitMsg)
                            onCommitMsgChange("")
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Archive,
                            contentDescription = "Stash changes",
                            tint = if (gitState.changes.isNotEmpty()) palette.accent else palette.gutterText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = palette.borderSubtle)

        if (gitState.changes.isEmpty()) {
            GitEmptyStateCard(
                icon = Icons.Rounded.Check,
                title = "Working tree clean",
                subtitle = "No modified, added, or deleted files since your last commit."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(gitState.changes, key = { it.relativePath }) { change ->
                    val statusColor = when (change.status) {
                        GitFileStatus.ADDED -> palette.runGreen
                        GitFileStatus.MODIFIED -> Color(0xFFFBBF24)
                        GitFileStatus.DELETED -> palette.diffRemoveText
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                            .clickable { onOpenDiff(change) }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = change.isStaged,
                            onCheckedChange = { onToggleStage(change.relativePath) },
                            modifier = Modifier.size(34.dp)
                        )
                        Surface(
                            color = statusColor.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = change.status.badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val fileName = change.relativePath.substringAfterLast('/')
                            val dirPath = change.relativePath.substringBeforeLast('/', "")
                            Text(
                                text = fileName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (dirPath.isNotEmpty()) {
                                Text(
                                    text = dirPath,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.gutterText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = { onOpenDiff(change) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Difference, contentDescription = "View diff", tint = palette.accent, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onDiscardChange(change) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Undo, contentDescription = "Discard change", tint = palette.diffRemoveText, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GitBranchesSection(
    gitState: GitRepoState,
    remoteBranches: List<String>,
    hasRemote: Boolean,
    isLoadingRemote: Boolean,
    onNewBranchClick: () -> Unit,
    onRefreshRemote: () -> Unit,
    onCheckoutLocal: (String) -> Unit,
    onMergeLocal: (String) -> Unit,
    onDeleteLocal: (String) -> Unit,
    onCheckoutRemote: (String) -> Unit,
    onOpenRemotesTab: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onNewBranchClick,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033)),
                modifier = Modifier.weight(1f).height(36.dp).testTag("git_new_branch_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("New Branch", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
            if (hasRemote) {
                OutlinedButton(
                    onClick = onRefreshRemote,
                    enabled = !isLoadingRemote,
                    modifier = Modifier.height(36.dp).testTag("git_fetch_branches_btn")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fetch", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        HorizontalDivider(color = palette.borderSubtle)

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                GitSectionHeader("LOCAL BRANCHES", gitState.branches.size)
            }
            items(gitState.branches, key = { "local_$it" }) { branch ->
                val isCurrent = branch == gitState.currentBranch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isCurrent) palette.accent.copy(alpha = 0.14f) else palette.surfaceElevated)
                        .border(1.dp, if (isCurrent) palette.accent else palette.borderSubtle, RoundedCornerShape(10.dp))
                        .clickable { if (!isCurrent) onCheckoutLocal(branch) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.AccountTree,
                        contentDescription = null,
                        tint = if (isCurrent) palette.accent else palette.gutterText,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = branch,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isCurrent) {
                        Surface(color = palette.accent.copy(alpha = 0.22f), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "HEAD",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.accent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else {
                        IconButton(onClick = { onCheckoutLocal(branch) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.CompareArrows, contentDescription = "Checkout $branch", tint = palette.accent, modifier = Modifier.size(17.dp))
                        }
                        IconButton(onClick = { onMergeLocal(branch) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Merge, contentDescription = "Merge $branch", tint = palette.runGreen, modifier = Modifier.size(17.dp))
                        }
                        IconButton(onClick = { onDeleteLocal(branch) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete $branch", tint = palette.diffRemoveText, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                GitSectionHeader("REMOTE BRANCHES (ORIGIN)", remoteBranches.size)
            }

            if (!hasRemote) {
                item {
                    GitInlineCallout(
                        title = "No remote linked",
                        subtitle = "Connect or create a GitHub repository to view and checkout remote branches.",
                        actionLabel = "Configure Remote",
                        onAction = onOpenRemotesTab
                    )
                }
            } else if (remoteBranches.isEmpty()) {
                item {
                    Text(
                        text = if (isLoadingRemote) "Fetching branches from GitHub..." else "No remote branches found yet. Tap Fetch to sync.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.gutterText,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            } else {
                items(remoteBranches, key = { "remote_$it" }) { remoteBr ->
                    val isActiveLocal = remoteBr == gitState.currentBranch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                            .clickable(enabled = !gitState.isSyncing) { onCheckoutRemote(remoteBr) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Cloud, contentDescription = null, tint = palette.runGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "origin/$remoteBr",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isActiveLocal) "Tracked by active branch" else "Tap to checkout & pull",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.gutterText
                            )
                        }
                        OutlinedButton(
                            onClick = { onCheckoutRemote(remoteBr) },
                            enabled = !gitState.isSyncing,
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(if (isActiveLocal) "Pull" else "Checkout", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GitCommitsSection(
    gitState: GitRepoState,
    hubState: GitHubHubState,
    hasRemote: Boolean,
    onSelectCommitBranch: (String) -> Unit,
    onRefreshCommits: () -> Unit,
    onLoadMoreRemoteCommits: () -> Unit,
    onOpenRemoteCommitDiff: (GitHubRemoteCommit) -> Unit,
    onOpenLocalCommitDiff: (GitCommit) -> Unit
) {
    val palette = LocalSyntaxPalette.current
    var mode by remember(hasRemote) { mutableIntStateOf(if (hasRemote) 0 else 1) } // 0 = GitHub History, 1 = Local History
    val dateFmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.US) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Segmented toggle: GitHub History vs Local History
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GitSegmentPill(
                label = "GitHub (${hubState.remoteCommits.size}${if (hubState.hasMoreRemoteCommits) "+" else ""})",
                selected = mode == 0,
                modifier = Modifier.weight(1f).testTag("git_commits_remote_tab"),
                onClick = { mode = 0 }
            )
            GitSegmentPill(
                label = "Local (${gitState.commits.size})",
                selected = mode == 1,
                modifier = Modifier.weight(1f).testTag("git_commits_local_tab"),
                onClick = { mode = 1 }
            )
            if (mode == 0 && hasRemote) {
                IconButton(onClick = onRefreshCommits, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh remote commits", tint = palette.accent, modifier = Modifier.size(17.dp))
                }
            }
        }

        if (mode == 0 && hasRemote && hubState.remoteBranches.isNotEmpty()) {
            val activeBranch = hubState.selectedCommitBranch.ifBlank { gitState.currentBranch }
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(hubState.remoteBranches, key = { it }) { br ->
                    val selected = br == activeBranch
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) palette.accent else palette.surfaceElevated)
                            .border(1.dp, if (selected) palette.accent else palette.borderSubtle, RoundedCornerShape(8.dp))
                            .clickable { onSelectCommitBranch(br) }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = br,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color(0xFF062033) else palette.textPrimary
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = palette.borderSubtle)

        if (mode == 0) {
            when {
                !hasRemote -> {
                    GitEmptyStateCard(
                        icon = Icons.Rounded.Cloud,
                        title = "No GitHub repository linked",
                        subtitle = "Link a remote repository or create one in the Remotes tab to browse full GitHub commit history."
                    )
                }
                hubState.remoteCommits.isEmpty() -> {
                    GitEmptyStateCard(
                        icon = Icons.Rounded.Commit,
                        title = if (hubState.isLoading) "Loading commits..." else "No commits found",
                        subtitle = if (hubState.isLoading) "Fetching commit history from GitHub." else "Push your first commit or tap Refresh to load commit history."
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(hubState.remoteCommits, key = { it.sha }) { commit ->
                            CommitCardItem(
                                sha = commit.shortSha,
                                message = commit.message.ifBlank { "(no commit message)" },
                                author = commit.author,
                                timestampLabel = commit.date,
                                branchLabel = hubState.selectedCommitBranch.ifBlank { gitState.currentBranch },
                                onClick = { onOpenRemoteCommitDiff(commit) }
                            )
                        }
                        if (hubState.hasMoreRemoteCommits) {
                            item {
                                OutlinedButton(
                                    onClick = onLoadMoreRemoteCommits,
                                    enabled = !hubState.isLoadingMoreCommits,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("git_load_more_commits_btn")
                                ) {
                                    if (hubState.isLoadingMoreCommits) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.accent)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Loading older commits...", style = MaterialTheme.typography.labelMedium)
                                    } else {
                                        Text("Load More Commits", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (gitState.commits.isEmpty()) {
                GitEmptyStateCard(
                    icon = Icons.Rounded.Commit,
                    title = "No local commits yet",
                    subtitle = "Stage your edits in Changes and create your first local commit."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(gitState.commits, key = { it.hash }) { commit ->
                        CommitCardItem(
                            sha = commit.hash,
                            message = commit.message,
                            author = commit.author,
                            timestampLabel = dateFmt.format(Date(commit.timestamp)),
                            branchLabel = "${commit.branch} • ${commit.changedFilesCount}f",
                            onClick = { onOpenLocalCommitDiff(commit) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun GitRemotesSection(
    gitState: GitRepoState,
    hubState: GitHubHubState,
    activeAccount: GitHubAccount?,
    onEditRemoteClick: () -> Unit,
    onRemoveRemote: () -> Unit,
    onCreateRepoClick: () -> Unit,
    onCloneRepoClick: () -> Unit,
    onConnectAccountClick: () -> Unit,
    onSelectExistingRepo: (String) -> Unit,
    onRefreshMyRepos: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    val clipboard = LocalClipboardManager.current
    val parsed = remember(gitState.remoteUrl) { GitHubApiClient.parseOwnerRepo(gitState.remoteUrl) }
    var copiedUrl by remember(gitState.remoteUrl) { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            GitSectionHeader("ORIGIN REMOTE", if (gitState.remoteUrl.isNotBlank()) 1 else 0)
        }

        if (gitState.remoteUrl.isNotBlank()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surfaceElevated)
                        .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(color = palette.runGreen.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "origin",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.runGreen,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = parsed?.let { "${it.first}/${it.second}" } ?: "Custom Git URL",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Full visible repository URL box
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.editorBg)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = gitState.remoteUrl,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.accent,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(gitState.remoteUrl))
                                copiedUrl = true
                            },
                            modifier = Modifier.size(30.dp).testTag("git_copy_remote_url_btn")
                        ) {
                            Icon(
                                imageVector = if (copiedUrl) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = "Copy remote URL",
                                tint = if (copiedUrl) palette.runGreen else palette.gutterText,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onEditRemoteClick,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033)),
                            modifier = Modifier.weight(1f).height(36.dp).testTag("git_change_remote_url_btn")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Change URL", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onRemoveRemote,
                            modifier = Modifier.height(36.dp).testTag("git_remove_remote_btn")
                        ) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = palette.diffRemoveText, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Unlink", style = MaterialTheme.typography.labelSmall, color = palette.diffRemoveText)
                        }
                    }
                }
            }
        } else {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surfaceElevated)
                        .border(1.dp, Color(0xFFFBBF24).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(20.dp))
                        Text("No Remote Repository Linked", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    }
                    Text(
                        text = "Create a brand new GitHub repository for this project and push immediately, or connect an existing GitHub URL.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.gutterText
                    )
                    Button(
                        onClick = {
                            if (activeAccount == null) onConnectAccountClick() else onCreateRepoClick()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E)),
                        modifier = Modifier.fillMaxWidth().height(40.dp).testTag("git_remotes_create_repo_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (activeAccount == null) "Sign In & Create GitHub Repo" else "Create GitHub Repository",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onEditRemoteClick,
                            modifier = Modifier.weight(1f).height(36.dp).testTag("git_remotes_add_url_btn")
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Set URL", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = onCloneRepoClick,
                            modifier = Modifier.weight(1f).height(36.dp).testTag("git_remotes_clone_btn")
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clone URL", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // Create new repo shortcut even when one is linked, plus pick from existing account repos
        item {
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GitSectionHeader("YOUR GITHUB REPOS", hubState.myRepos.size)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (activeAccount != null) {
                        IconButton(onClick = onCreateRepoClick, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Add, contentDescription = "Create new GitHub repo", tint = palette.runGreen, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onRefreshMyRepos, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh repositories", tint = palette.gutterText, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        if (activeAccount == null) {
            item {
                GitInlineCallout(
                    title = "Connect GitHub Account",
                    subtitle = "Add a Personal Access Token to create repositories, switch remotes with one tap, push, and view private workflow logs.",
                    actionLabel = "Add GitHub Account",
                    onAction = onConnectAccountClick
                )
            }
        } else if (hubState.myRepos.isEmpty()) {
            item {
                OutlinedButton(onClick = onRefreshMyRepos, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Load @${activeAccount.username} Repositories", style = MaterialTheme.typography.labelSmall)
                }
            }
        } else {
            items(hubState.myRepos.take(25), key = { it.id }) { repo ->
                val isLinked = repo.htmlUrl.equals(gitState.remoteUrl.removeSuffix(".git").removeSuffix("/"), ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isLinked) palette.accent.copy(alpha = 0.14f) else palette.surfaceElevated)
                        .border(1.dp, if (isLinked) palette.accent else palette.borderSubtle, RoundedCornerShape(10.dp))
                        .clickable { onSelectExistingRepo(repo.htmlUrl) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (repo.isPrivate) Icons.Rounded.Lock else Icons.Rounded.Public,
                        contentDescription = null,
                        tint = if (repo.isPrivate) Color(0xFFFBBF24) else palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = repo.fullName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${repo.defaultBranch}${if (repo.language.isNotBlank()) " • ${repo.language}" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.gutterText
                        )
                    }
                    Surface(
                        color = if (isLinked) palette.runGreen.copy(alpha = 0.18f) else palette.accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (isLinked) "Linked" else "Use",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isLinked) palette.runGreen else palette.accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun GitWorkflowsSection(
    gitState: GitRepoState,
    hubState: GitHubHubState,
    hasRemote: Boolean,
    onRefreshWorkflows: () -> Unit,
    onDispatchWorkflow: (Long) -> Unit,
    onOpenRunLogs: (GitHubWorkflowRun) -> Unit,
    onRerunWorkflow: (Long) -> Unit,
    onCancelWorkflow: (Long) -> Unit,
    onCreateWorkflowTemplate: (WorkflowTemplateItem) -> Unit,
    onCreateRepoClick: () -> Unit,
    onOpenRemotesTab: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    val parsed = remember(gitState.remoteUrl) { GitHubApiClient.parseOwnerRepo(gitState.remoteUrl) }
    var showTemplates by remember { mutableStateOf(false) }

    if (!hasRemote || parsed == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = palette.accent, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(10.dp))
            Text("GitHub Actions Workflows", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Link or create a GitHub repository for this project to trigger workflows and inspect live job logs.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.gutterText
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onCreateRepoClick,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E))
                ) {
                    Text("Create Repo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(onClick = onOpenRemotesTab) {
                    Text("Set Remote", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${parsed.first}/${parsed.second}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${hubState.workflows.size} workflows • ${hubState.workflowRuns.size} runs",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.gutterText
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        onClick = { showTemplates = !showTemplates },
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("YAML", style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = onRefreshWorkflows, modifier = Modifier.size(32.dp).testTag("git_workflows_refresh_btn")) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Workflows", tint = palette.accent, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }

        if (showTemplates) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.gutterBg)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Add Starter Workflow to .github/workflows", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    WorkflowTemplates.all.forEach { tpl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.surfaceElevated)
                                .clickable {
                                    onCreateWorkflowTemplate(tpl)
                                    showTemplates = false
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tpl.title, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                                Text(tpl.filePath, style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
                            }
                            Icon(Icons.Rounded.Add, contentDescription = "Create ${tpl.title}", tint = palette.accent, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        if (hubState.workflows.isNotEmpty()) {
            item { GitSectionHeader("WORKFLOWS", hubState.workflows.size) }
            items(hubState.workflows, key = { "wf_${it.id}" }) { wf ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceElevated)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = palette.accent, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = wf.name,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = wf.path,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.gutterText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = { onDispatchWorkflow(wf.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E)),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Run", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(2.dp))
            GitSectionHeader("WORKFLOW RUNS & LOGS", hubState.workflowRuns.size)
        }

        if (hubState.workflowRuns.isEmpty()) {
            item {
                Text(
                    text = if (hubState.isLoading) "Loading workflow runs..." else "No workflow runs found for ${parsed.first}/${parsed.second}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.gutterText,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            items(hubState.workflowRuns, key = { "run_${it.id}" }) { run ->
                val color = workflowStatusColor(run.status, run.conclusion, palette.runGreen, palette.diffRemoveText, palette.accent)
                val statusLabel = run.conclusion.ifBlank { run.status }.replace('_', ' ').uppercase()
                val isRunning = run.status == "in_progress" || run.status == "queued"

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceElevated)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                        .clickable { onOpenRunLogs(run) }
                        .padding(10.dp)
                        .testTag("git_workflow_run_card_${run.id}"),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        WorkflowStatusIcon(run.status, run.conclusion, color, size = 18.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${run.name} #${run.runNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${run.branch} • ${run.event} • ${run.createdAt}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.gutterText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = color,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onOpenRunLogs(run) },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033)),
                            modifier = Modifier.weight(1f).height(32.dp).testTag("git_workflow_logs_btn_${run.id}")
                        ) {
                            Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Jobs & Logs", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                        if (isRunning) {
                            OutlinedButton(
                                onClick = { onCancelWorkflow(run.id) },
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(Icons.Rounded.Cancel, contentDescription = null, tint = palette.diffRemoveText, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cancel", style = MaterialTheme.typography.labelSmall, color = palette.diffRemoveText)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onRerunWorkflow(run.id) },
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Re-run", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GitStashSection(
    gitState: GitRepoState,
    onStashPop: (String) -> Unit,
    onStashDrop: (String) -> Unit
) {
    val palette = LocalSyntaxPalette.current
    if (gitState.stashes.isEmpty()) {
        GitEmptyStateCard(
            icon = Icons.Rounded.Archive,
            title = "No stashed changes",
            subtitle = "Use the archive button in Changes to save work-in-progress snapshots."
        )
    } else {
        val fmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.US) }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(gitState.stashes, key = { it.id }) { st ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surfaceElevated)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = st.message,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${st.branch} • ${st.fileCount} file(s) • ${fmt.format(Date(st.timestamp))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.gutterText
                        )
                    }
                    IconButton(onClick = { onStashPop(st.id) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Restore, contentDescription = "Pop stash", tint = palette.runGreen, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onStashDrop(st.id) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Drop stash", tint = palette.diffRemoveText, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CommitCardItem(
    sha: String,
    message: String,
    author: String,
    timestampLabel: String,
    branchLabel: String,
    onClick: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(palette.accent)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(color = palette.accent.copy(alpha = 0.16f), shape = RoundedCornerShape(5.dp)) {
                    Text(
                        text = sha,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                Text(
                    text = "$author • $branchLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.gutterText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = timestampLabel,
                style = MaterialTheme.typography.labelSmall,
                color = palette.gutterText.copy(alpha = 0.85f)
            )
        }
        Icon(
            Icons.Rounded.Difference,
            contentDescription = "Inspect commit diff",
            tint = palette.accent,
            modifier = Modifier.padding(top = 2.dp).size(16.dp)
        )
    }
}

@Composable
private fun GitSectionHeader(title: String, count: Int) {
    val palette = LocalSyntaxPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = palette.gutterText
        )
        Surface(color = palette.surfaceElevated, shape = RoundedCornerShape(6.dp)) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun GitSegmentPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceElevated)
            .border(1.dp, if (selected) palette.accent else palette.borderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) palette.accent else palette.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun GitEmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    val palette = LocalSyntaxPalette.current
    Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = palette.gutterText, modifier = Modifier.size(28.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.gutterText)
        }
    }
}

@Composable
private fun GitInlineCallout(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = palette.textPrimary)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.gutterText)
        OutlinedButton(onClick = onAction, modifier = Modifier.height(34.dp)) {
            Text(actionLabel, style = MaterialTheme.typography.labelSmall)
        }
    }
}
