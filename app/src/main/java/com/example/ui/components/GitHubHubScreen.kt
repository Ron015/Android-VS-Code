package com.example.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Comment
import androidx.compose.material.icons.rounded.Commit
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.example.data.git.GitHubApiClient
import com.example.data.model.GitHubIssue
import com.example.data.model.GitHubMergeMethod
import com.example.data.model.GitHubPullRequest
import com.example.data.model.GitHubRemoteCommit
import com.example.data.model.GitHubRepoItem
import com.example.data.model.GitHubWorkflowRun
import com.example.data.model.GitRepoState
import com.example.data.templates.WorkflowTemplateItem
import com.example.data.templates.WorkflowTemplates
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.viewmodel.GitHubHubState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHubHubScreen(
    hubState: GitHubHubState,
    gitState: GitRepoState,
    activeProjectName: String,
    activeFileName: String?,
    onBack: () -> Unit,
    onRefreshAll: () -> Unit,
    onAddAccount: (token: String, label: String) -> Unit,
    onSelectAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onCreateRepo: (name: String, description: String, isPrivate: Boolean, linkAndPush: Boolean) -> Unit,
    onCloneRepo: (url: String, branch: String) -> Unit,
    onLinkRemote: (url: String) -> Unit,
    onForkCurrentRemote: () -> Unit,
    onLoadPrs: (String) -> Unit,
    onCreatePr: (title: String, body: String, head: String, base: String, draft: Boolean) -> Unit,
    onOpenPrDiff: (GitHubPullRequest) -> Unit,
    onMergePr: (GitHubPullRequest, GitHubMergeMethod) -> Unit,
    onTogglePrState: (GitHubPullRequest) -> Unit,
    onLoadRemoteCommits: (String?) -> Unit,
    onOpenRemoteCommitDiff: (GitHubRemoteCommit) -> Unit,
    onDispatchWorkflow: (Long) -> Unit,
    onOpenWorkflowRunLogs: (GitHubWorkflowRun) -> Unit,
    onRerunWorkflow: (Long) -> Unit,
    onCancelWorkflow: (Long) -> Unit,
    onCreateWorkflowTemplate: (WorkflowTemplateItem) -> Unit,
    onLoadIssues: (String) -> Unit,
    onCreateIssue: (title: String, body: String) -> Unit,
    onToggleIssueState: (GitHubIssue) -> Unit,
    onCommentIssue: (Int, String) -> Unit,
    onCreateRelease: (tag: String, title: String, notes: String, prerelease: Boolean) -> Unit,
    onPublishActiveFileAsGist: (description: String, isPublic: Boolean) -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalSyntaxPalette.current
    val tabs = listOf("Accounts", "Repos", "PRs", "Workflows", "Commits", "Issues", "Releases & Gists")
    var selectedTab by remember { mutableIntStateOf(if (hubState.accounts.isEmpty()) 0 else 1) }

    var showAddAccountDialog by remember { mutableStateOf(false) }
    var showCreateRepoDialog by remember { mutableStateOf(false) }
    var showCreatePrDialog by remember { mutableStateOf(false) }
    var mergeTargetPr by remember { mutableStateOf<GitHubPullRequest?>(null) }
    var showCreateIssueDialog by remember { mutableStateOf(false) }
    var commentTargetIssue by remember { mutableStateOf<GitHubIssue?>(null) }
    var showCreateReleaseDialog by remember { mutableStateOf(false) }
    var showCreateGistDialog by remember { mutableStateOf(false) }
    var repoSearch by remember { mutableStateOf("") }

    val parsedRemote = remember(gitState.remoteUrl) { GitHubApiClient.parseOwnerRepo(gitState.remoteUrl) }

    Scaffold(
        containerColor = palette.editorBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.surfaceChrome,
                    titleContentColor = palette.textPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("gh_hub_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                },
                title = {
                    Column {
                        Text("GitHub Studio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = parsedRemote?.let { "${it.first}/${it.second} (${gitState.currentBranch})" }
                                ?: "No linked remote repository",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    hubState.activeAccount?.let { acc ->
                        Surface(
                            color = palette.accent.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedTab = 0 }
                                .padding(end = 4.dp)
                        ) {
                            Text(
                                text = "@${acc.username}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                    IconButton(onClick = onRefreshAll, modifier = Modifier.testTag("gh_hub_refresh_btn")) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh GitHub Hub", tint = palette.textPrimary)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (hubState.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.accent)
            }

            // Scrollable 7-Tab Bar
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceChrome)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(tabs.indices.toList()) { idx ->
                    val active = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) palette.accent else palette.surfaceElevated)
                            .clickable { selectedTab = idx }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("gh_tab_$idx")
                    ) {
                        Text(
                            text = tabs[idx],
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Color(0xFF062033) else palette.textPrimary
                        )
                    }
                }
            }
            HorizontalDivider(color = palette.borderSubtle)

            when (selectedTab) {
                // 0: Multiple GitHub Accounts
                0 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("GitHub Accounts (${hubState.accounts.size})", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                    Text("Switch accounts anytime for push, PRs, Actions, & private repos", style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
                                }
                                Button(
                                    onClick = { showAddAccountDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033)),
                                    modifier = Modifier.testTag("gh_add_account_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add")
                                }
                            }
                        }

                        if (hubState.accounts.isEmpty()) {
                            item {
                                EmptyHubCard("No GitHub accounts added yet. Tap Add to connect a personal, work, or organization token.")
                            }
                        } else {
                            items(hubState.accounts, key = { it.id }) { acc ->
                                val isActive = acc.id == hubState.activeAccount?.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isActive) palette.accent.copy(alpha = 0.14f) else palette.surfaceElevated)
                                        .border(1.dp, if (isActive) palette.accent else palette.borderSubtle, RoundedCornerShape(12.dp))
                                        .clickable { onSelectAccount(acc.id) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = palette.accent, modifier = Modifier.size(26.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text("@${acc.username}", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, fontWeight = FontWeight.Bold)
                                            if (acc.label.isNotBlank() && acc.label != acc.username) {
                                                HubTagPill(acc.label, palette.accent)
                                            }
                                            if (isActive) HubTagPill("ACTIVE", palette.runGreen)
                                        }
                                        Text("${acc.displayName} • ${acc.email}", style = MaterialTheme.typography.labelSmall, color = palette.gutterText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { onRemoveAccount(acc.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove account", tint = palette.diffRemoveText, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // 1: Repositories
                1 -> {
                    val filteredRepos = remember(repoSearch, hubState.myRepos) {
                        if (repoSearch.isBlank()) hubState.myRepos
                        else hubState.myRepos.filter {
                            it.fullName.contains(repoSearch, ignoreCase = true) ||
                                it.description.contains(repoSearch, ignoreCase = true)
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { showCreateRepoDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E)),
                                    modifier = Modifier.weight(1f).testTag("gh_create_repo_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("New Repo")
                                }
                                OutlinedButton(
                                    onClick = onForkCurrentRemote,
                                    enabled = parsedRemote != null,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.CallSplit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Fork Remote")
                                }
                            }
                        }
                        item {
                            CompactIdeInput(
                                value = repoSearch,
                                onValueChange = { repoSearch = it },
                                placeholder = "Filter your GitHub repositories...",
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (filteredRepos.isEmpty()) {
                            item {
                                EmptyHubCard("No repositories loaded. Add a GitHub account and tap Refresh.")
                            }
                        } else {
                            items(filteredRepos, key = { it.id }) { repo ->
                                RepoCard(
                                    repo = repo,
                                    isLinked = gitState.remoteUrl.contains(repo.fullName, ignoreCase = true),
                                    onClone = { onCloneRepo(repo.htmlUrl, repo.defaultBranch) },
                                    onLink = { onLinkRemote(repo.htmlUrl) }
                                )
                            }
                        }
                    }
                }

                // 2: Pull Requests
                2 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("open", "closed", "all").forEach { st ->
                                        HubFilterChip(st.uppercase(), hubState.prFilter == st) { onLoadPrs(st) }
                                    }
                                }
                                Button(
                                    onClick = { showCreatePrDialog = true },
                                    enabled = parsedRemote != null,
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033)),
                                    modifier = Modifier.testTag("gh_new_pr_btn")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("New PR")
                                }
                            }
                        }
                        if (parsedRemote == null) {
                            item { EmptyHubCard("Link a GitHub repository in Repos or Git panel to browse and merge Pull Requests.") }
                        } else if (hubState.pullRequests.isEmpty()) {
                            item { EmptyHubCard("No ${hubState.prFilter} Pull Requests found for ${parsedRemote.first}/${parsedRemote.second}.") }
                        } else {
                            items(hubState.pullRequests, key = { it.number }) { pr ->
                                PullRequestCard(
                                    pr = pr,
                                    onDiff = { onOpenPrDiff(pr) },
                                    onMerge = { mergeTargetPr = pr },
                                    onToggleState = { onTogglePrState(pr) }
                                )
                            }
                        }
                    }
                }

                // 3: GitHub Actions Workflows & CI/CD Generator
                3 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text("1-Tap Workflow YAML Generator", style = MaterialTheme.typography.titleSmall, color = palette.accent, fontWeight = FontWeight.Bold)
                            Text("Creates .github/workflows/*.yml in your project and opens it in the editor", style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
                        }
                        items(WorkflowTemplates.all, key = { it.id }) { tpl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.surfaceElevated)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                    .clickable { onCreateWorkflowTemplate(tpl) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HubTagPill(tpl.badge, palette.accent)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tpl.title, style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                    Text(tpl.subtitle, style = MaterialTheme.typography.labelSmall, color = palette.gutterText, maxLines = 2)
                                }
                                Icon(Icons.Rounded.Add, contentDescription = "Create workflow", tint = palette.runGreen)
                            }
                        }

                        item {
                            Spacer(Modifier.height(6.dp))
                            HorizontalDivider(color = palette.borderSubtle)
                            Spacer(Modifier.height(6.dp))
                            Text("Remote Actions Workflows (${hubState.workflows.size})", style = MaterialTheme.typography.titleSmall, color = palette.accent, fontWeight = FontWeight.Bold)
                        }
                        if (hubState.workflows.isEmpty()) {
                            item { EmptyHubCard("No remote GitHub Actions workflows found. Generate a workflow YAML above and push it!") }
                        } else {
                            items(hubState.workflows, key = { it.id }) { wf ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.surfaceElevated)
                                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(wf.name, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                                        Text(wf.path, style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
                                    }
                                    Button(
                                        onClick = { onDispatchWorkflow(wf.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E)),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("Run", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(Modifier.height(6.dp))
                            Text("Recent Workflow Runs (${hubState.workflowRuns.size})", style = MaterialTheme.typography.titleSmall, color = palette.accent, fontWeight = FontWeight.Bold)
                        }
                        items(hubState.workflowRuns, key = { it.id }) { run ->
                            val statusColor = when {
                                run.conclusion == "success" -> palette.runGreen
                                run.conclusion == "failure" || run.conclusion == "cancelled" -> palette.diffRemoveText
                                else -> Color(0xFFFBBF24)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.surfaceElevated)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                    .clickable { onOpenWorkflowRunLogs(run) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("#${run.runNumber} ${run.name}", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        HubTagPill(run.conclusion.ifBlank { run.status }.uppercase(), statusColor)
                                    }
                                    Text("${run.branch} • ${run.event} • ${run.createdAt} • Tap for logs", style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
                                }
                                if (run.status == "in_progress" || run.status == "queued") {
                                    IconButton(onClick = { onCancelWorkflow(run.id) }) {
                                        Icon(Icons.Rounded.Cancel, contentDescription = "Cancel run", tint = palette.diffRemoveText)
                                    }
                                } else {
                                    IconButton(onClick = { onRerunWorkflow(run.id) }) {
                                        Icon(Icons.Rounded.Replay, contentDescription = "Re-run workflow", tint = palette.accent)
                                    }
                                }
                            }
                        }
                    }
                }

                // 4: Remote Commits & File Diffs
                4 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (hubState.remoteBranches.isNotEmpty()) {
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(hubState.remoteBranches) { br ->
                                        HubFilterChip(br, br == hubState.selectedCommitBranch) { onLoadRemoteCommits(br) }
                                    }
                                }
                            }
                        }
                        if (hubState.remoteCommits.isEmpty()) {
                            item { EmptyHubCard("No remote commits loaded. Link a GitHub repository and tap Refresh.") }
                        } else {
                            items(hubState.remoteCommits, key = { it.sha }) { commit ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.surfaceElevated)
                                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                        .clickable { onOpenRemoteCommitDiff(commit) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Commit, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(commit.message, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                        Text("${commit.shortSha} • ${commit.author} • ${commit.date}", style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
                                    }
                                    Icon(Icons.Rounded.Difference, contentDescription = "Inspect commit diff", tint = palette.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // 5: GitHub Issues
                5 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("open", "closed").forEach { st ->
                                        HubFilterChip(st.uppercase(), hubState.issueFilter == st) { onLoadIssues(st) }
                                    }
                                }
                                Button(
                                    onClick = { showCreateIssueDialog = true },
                                    enabled = parsedRemote != null,
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033))
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("New Issue")
                                }
                            }
                        }
                        if (hubState.issues.isEmpty()) {
                            item { EmptyHubCard("No ${hubState.issueFilter} issues found.") }
                        } else {
                            items(hubState.issues, key = { it.number }) { issue ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.surfaceElevated)
                                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(
                                            Icons.Rounded.BugReport,
                                            contentDescription = null,
                                            tint = if (issue.state == "open") palette.runGreen else palette.diffRemoveText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text("#${issue.number} ${issue.title}", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    }
                                    if (issue.labels.isNotEmpty()) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            items(issue.labels) { lbl -> HubTagPill(lbl, palette.accent) }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("@${issue.author} • ${issue.commentsCount} comments", style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(onClick = { commentTargetIssue = issue }, modifier = Modifier.height(32.dp)) {
                                                Icon(Icons.Rounded.Comment, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Comment", style = MaterialTheme.typography.labelSmall)
                                            }
                                            OutlinedButton(onClick = { onToggleIssueState(issue) }, modifier = Modifier.height(32.dp)) {
                                                Text(if (issue.state == "open") "Close" else "Reopen", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 6: Releases & Gists
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Releases (${hubState.releases.size})", style = MaterialTheme.typography.titleSmall, color = palette.accent, fontWeight = FontWeight.Bold)
                                Button(
                                    onClick = { showCreateReleaseDialog = true },
                                    enabled = parsedRemote != null,
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033)),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(Icons.Rounded.NewReleases, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("New Release", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        if (hubState.releases.isEmpty()) {
                            item { EmptyHubCard("No releases published yet for this repository.") }
                        } else {
                            items(hubState.releases, key = { it.id }) { rel ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.surfaceElevated)
                                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        HubTagPill(rel.tagName, palette.runGreen)
                                        Text(rel.name, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                                        if (rel.isPrerelease) HubTagPill("PRE", Color(0xFFFBBF24))
                                    }
                                    if (rel.body.isNotBlank()) {
                                        Text(rel.body, style = MaterialTheme.typography.bodySmall, color = palette.gutterText, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text("By @${rel.author} • ${rel.publishedAt}", style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
                                }
                            }
                        }

                        item {
                            Spacer(Modifier.height(6.dp))
                            HorizontalDivider(color = palette.borderSubtle)
                            Spacer(Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("GitHub Gists (${hubState.gists.size})", style = MaterialTheme.typography.titleSmall, color = palette.accent, fontWeight = FontWeight.Bold)
                                Button(
                                    onClick = { showCreateGistDialog = true },
                                    enabled = activeFileName != null,
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E)),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share Active File", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        items(hubState.gists, key = { it.id }) { gist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.surfaceElevated)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (gist.isPublic) Icons.Rounded.Public else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(gist.files.joinToString(", ").ifBlank { gist.id }, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, fontWeight = FontWeight.SemiBold)
                                    if (gist.description.isNotBlank()) {
                                        Text(gist.description, style = MaterialTheme.typography.labelSmall, color = palette.gutterText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddAccountDialog) {
        AddGitHubAccountDialog(
            onDismiss = { showAddAccountDialog = false },
            onAdd = { token, label ->
                onAddAccount(token, label)
                showAddAccountDialog = false
            }
        )
    }

    if (showCreateRepoDialog) {
        CreateGitHubRepoDialog(
            defaultName = activeProjectName,
            onDismiss = { showCreateRepoDialog = false },
            onCreate = { name, desc, priv, push ->
                onCreateRepo(name, desc, priv, push)
                showCreateRepoDialog = false
            }
        )
    }

    if (showCreatePrDialog) {
        CreatePullRequestDialog(
            defaultHead = gitState.currentBranch,
            defaultBase = hubState.remoteBranches.firstOrNull { it == "main" || it == "master" } ?: "main",
            onDismiss = { showCreatePrDialog = false },
            onCreate = { title, body, head, base, draft ->
                onCreatePr(title, body, head, base, draft)
                showCreatePrDialog = false
            }
        )
    }

    mergeTargetPr?.let { pr ->
        MergePullRequestDialog(
            pr = pr,
            onDismiss = { mergeTargetPr = null },
            onConfirm = { method ->
                onMergePr(pr, method)
                mergeTargetPr = null
            }
        )
    }

    if (showCreateIssueDialog) {
        CreateIssueDialog(
            onDismiss = { showCreateIssueDialog = false },
            onCreate = { title, body ->
                onCreateIssue(title, body)
                showCreateIssueDialog = false
            }
        )
    }

    commentTargetIssue?.let { issue ->
        CommentIssueDialog(
            issueNumber = issue.number,
            onDismiss = { commentTargetIssue = null },
            onSubmit = { txt ->
                onCommentIssue(issue.number, txt)
                commentTargetIssue = null
            }
        )
    }

    if (showCreateReleaseDialog) {
        CreateReleaseDialog(
            onDismiss = { showCreateReleaseDialog = false },
            onCreate = { tag, title, notes, pre ->
                onCreateRelease(tag, title, notes, pre)
                showCreateReleaseDialog = false
            }
        )
    }

    if (showCreateGistDialog && activeFileName != null) {
        CreateGistDialog(
            activeFileName = activeFileName,
            onDismiss = { showCreateGistDialog = false },
            onCreate = { desc, pub ->
                onPublishActiveFileAsGist(desc, pub)
                showCreateGistDialog = false
            }
        )
    }
}

@Composable
private fun RepoCard(
    repo: GitHubRepoItem,
    isLinked: Boolean,
    onClone: () -> Unit,
    onLink: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, if (isLinked) palette.accent else palette.borderSubtle, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                imageVector = if (repo.isPrivate) Icons.Rounded.Lock else Icons.Rounded.Public,
                contentDescription = null,
                tint = if (repo.isPrivate) Color(0xFFFBBF24) else palette.accent,
                modifier = Modifier.size(16.dp)
            )
            Text(repo.fullName, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (isLinked) HubTagPill("LINKED", palette.runGreen)
        }
        if (repo.description.isNotBlank()) {
            Text(repo.description, style = MaterialTheme.typography.bodySmall, color = palette.gutterText, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (repo.language.isNotBlank()) Text(repo.language, style = MaterialTheme.typography.labelSmall, color = palette.accent)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(13.dp))
                Text("${repo.stars}", style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
            }
            Text(repo.defaultBranch, style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onClone,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033)),
                modifier = Modifier.weight(1f).height(34.dp)
            ) {
                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Clone", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(onClick = onLink, modifier = Modifier.weight(1f).height(34.dp)) {
                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Link Remote", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun PullRequestCard(
    pr: GitHubPullRequest,
    onDiff: () -> Unit,
    onMerge: () -> Unit,
    onToggleState: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    val badgeColor = when {
        pr.isMerged -> Color(0xFFA78BFA)
        pr.state == "open" -> palette.runGreen
        else -> palette.diffRemoveText
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HubTagPill(if (pr.isMerged) "MERGED" else pr.state.uppercase(), badgeColor)
            if (pr.isDraft) HubTagPill("DRAFT", palette.gutterText)
            Text("#${pr.number} ${pr.title}", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 2)
        }
        Text("${pr.headBranch} -> ${pr.baseBranch} • @${pr.author} • ${pr.updatedAt}", style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onDiff, modifier = Modifier.height(34.dp)) {
                Icon(Icons.Rounded.Difference, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Files Diff", style = MaterialTheme.typography.labelSmall)
            }
            if (pr.state == "open" && !pr.isMerged) {
                Button(
                    onClick = onMerge,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E)),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Rounded.Merge, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Merge", style = MaterialTheme.typography.labelSmall)
                }
            }
            if (!pr.isMerged) {
                OutlinedButton(onClick = onToggleState, modifier = Modifier.height(34.dp)) {
                    Text(if (pr.state == "open") "Close" else "Reopen", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun HubFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalSyntaxPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) palette.accent else palette.surfaceElevated)
            .border(1.dp, if (selected) palette.accent else palette.borderSubtle, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color(0xFF062033) else palette.textPrimary
        )
    }
}

@Composable
private fun HubTagPill(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.18f), shape = RoundedCornerShape(6.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun EmptyHubCard(message: String) {
    val palette = LocalSyntaxPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(message, style = MaterialTheme.typography.bodySmall, color = palette.gutterText)
    }
}
