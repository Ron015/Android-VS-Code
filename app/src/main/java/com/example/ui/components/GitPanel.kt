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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Commit
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.GitFileChange
import com.example.data.model.GitFileStatus
import com.example.data.model.GitRepoState
import com.example.ui.theme.LocalSyntaxPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GitPanelContent(
    gitState: GitRepoState,
    onInitRepo: (String) -> Unit,
    onRefresh: () -> Unit,
    onToggleStage: (String) -> Unit,
    onStageAll: (Boolean) -> Unit,
    onCommit: (String) -> Unit,
    onOpenDiff: (GitFileChange) -> Unit,
    onDiscardChange: (GitFileChange) -> Unit,
    onCreateBranch: (String) -> Unit,
    onCheckoutBranch: (String) -> Unit,
    onMergeBranch: (String) -> Unit,
    onSetRemote: (String) -> Unit,
    onPullRemote: () -> Unit,
    onPushRemote: (String) -> Unit,
    onOpenCloneDialog: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    var subTab by remember { mutableIntStateOf(0) } // 0=Changes, 1=Branches, 2=History
    var commitMsg by remember { mutableStateOf("") }
    var showBranchDialog by remember { mutableStateOf(false) }
    var showRemoteDialog by remember { mutableStateOf(false) }

    if (!gitState.isInitialized) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Git Source Control",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )
            Text(
                text = "Track file changes, inspect line-by-line diffs, manage branches, and sync with GitHub repositories.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.gutterText
            )
            Button(
                onClick = { onInitRepo("") },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("git_init_btn")
            ) {
                Icon(Icons.Rounded.AccountTree, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Initialize Git Repository")
            }
            OutlinedButton(
                onClick = onOpenCloneDialog,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("git_clone_from_panel_btn")
            ) {
                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Clone from GitHub URL")
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header + Remote Sync bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                Text(
                    text = gitState.currentBranch,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row {
                if (gitState.isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = palette.accent)
                } else {
                    IconButton(onClick = onPullRemote, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = "Git Pull", tint = palette.accent, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onPushRemote(commitMsg) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = "Git Push", tint = palette.runGreen, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { showRemoteDialog = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Link, contentDescription = "Configure remote", tint = palette.gutterText, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Git", tint = palette.gutterText, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Sub-tabs: Changes / Branches / Log
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "Changes (${gitState.changes.size})",
                "Branches (${gitState.branches.size})",
                "Log (${gitState.commits.size})"
            ).forEachIndexed { idx, label ->
                val selected = subTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) palette.accent.copy(alpha = 0.18f) else palette.surfaceElevated)
                        .border(
                            1.dp,
                            if (selected) palette.accent else palette.borderSubtle,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { subTab = idx }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) palette.accent else palette.gutterText,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = palette.borderSubtle)

        when (subTab) {
            0 -> {
                // Commit composer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactIdeInput(
                        value = commitMsg,
                        onValueChange = { commitMsg = it },
                        placeholder = "Commit message...",
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("git_commit_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (commitMsg.isNotBlank()) {
                                    onCommit(commitMsg)
                                    commitMsg = ""
                                }
                            },
                            enabled = commitMsg.isNotBlank() && gitState.changes.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E)),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .testTag("git_commit_btn")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Commit", style = MaterialTheme.typography.labelLarge)
                        }
                        val allStaged = gitState.changes.isNotEmpty() && gitState.changes.all { it.isStaged }
                        OutlinedButton(
                            onClick = { onStageAll(!allStaged) },
                            enabled = gitState.changes.isNotEmpty(),
                            modifier = Modifier.height(38.dp)
                        ) {
                            Text(if (allStaged) "Unstage All" else "Stage All", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                HorizontalDivider(color = palette.borderSubtle)

                if (gitState.changes.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Working tree clean — no uncommitted changes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.gutterText
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(gitState.changes, key = { it.relativePath }) { change ->
                            val statusColor = when (change.status) {
                                GitFileStatus.ADDED -> palette.runGreen
                                GitFileStatus.MODIFIED -> Color(0xFFFBBF24)
                                GitFileStatus.DELETED -> palette.diffRemoveText
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenDiff(change) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = change.isStaged,
                                    onCheckedChange = { onToggleStage(change.relativePath) },
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = change.status.badge,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor,
                                    modifier = Modifier.width(18.dp)
                                )
                                Text(
                                    text = change.relativePath,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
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

            1 -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = { showBranchDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033)),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New Branch", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(gitState.branches, key = { it }) { branch ->
                            val isCurrent = branch == gitState.currentBranch
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isCurrent) palette.accent.copy(alpha = 0.12f) else Color.Transparent)
                                    .clickable { if (!isCurrent) onCheckoutBranch(branch) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountTree,
                                    contentDescription = null,
                                    tint = if (isCurrent) palette.accent else palette.gutterText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = branch,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    color = palette.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isCurrent) {
                                    Surface(
                                        color = palette.accent.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "HEAD",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.accent,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                } else {
                                    IconButton(onClick = { onCheckoutBranch(branch) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.CompareArrows, contentDescription = "Checkout $branch", tint = palette.accent, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { onMergeBranch(branch) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.Merge, contentDescription = "Merge $branch", tint = palette.runGreen, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                if (gitState.commits.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("No commits yet.", style = MaterialTheme.typography.bodySmall, color = palette.gutterText)
                    }
                } else {
                    val fmt = remember { SimpleDateFormat("MMM dd, HH:mm", Locale.US) }
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(gitState.commits, key = { it.hash }) { commit ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Commit, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
                                    Text(
                                        text = commit.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${commit.hash} • ${commit.author} (${commit.branch})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.gutterText
                                    )
                                    Text(
                                        text = fmt.format(Date(commit.timestamp)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.gutterText
                                    )
                                }
                            }
                            HorizontalDivider(color = palette.borderSubtle.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }

    if (showBranchDialog) {
        var newBranchName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBranchDialog = false },
            title = { Text("Create New Branch") },
            text = {
                OutlinedTextField(
                    value = newBranchName,
                    onValueChange = { newBranchName = it },
                    label = { Text("Branch name") },
                    placeholder = { Text("feature/ui-update") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newBranchName.isNotBlank()) {
                        onCreateBranch(newBranchName)
                        showBranchDialog = false
                    }
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showBranchDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRemoteDialog) {
        var remoteInput by remember { mutableStateOf(gitState.remoteUrl) }
        AlertDialog(
            onDismissRequest = { showRemoteDialog = false },
            title = { Text("Remote Origin (GitHub)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Connect to a GitHub repository URL to Pull or Push directly. Add a Personal Access Token in Settings for private repos or pushing.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = remoteInput,
                        onValueChange = { remoteInput = it },
                        label = { Text("Repository URL") },
                        placeholder = { Text("https://github.com/owner/repo") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSetRemote(remoteInput)
                    showRemoteDialog = false
                }) { Text("Save Remote") }
            },
            dismissButton = {
                TextButton(onClick = { showRemoteDialog = false }) { Text("Cancel") }
            }
        )
    }
}
