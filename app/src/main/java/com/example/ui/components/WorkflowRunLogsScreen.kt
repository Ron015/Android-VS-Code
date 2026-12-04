package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pending
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.sp
import com.example.data.model.EditorSettings
import com.example.data.model.GitHubWorkflowJob
import com.example.data.model.GitHubWorkflowRun
import com.example.data.model.GitHubWorkflowStep
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.theme.toFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowRunLogsScreen(
    run: GitHubWorkflowRun,
    repoFullName: String,
    jobs: List<GitHubWorkflowJob>,
    jobLogs: Map<Long, String>,
    loadingJobLogIds: Set<Long>,
    isLoadingJobs: Boolean,
    errorMessage: String?,
    settings: EditorSettings,
    onBack: () -> Unit,
    onRefreshJobs: () -> Unit,
    onLoadJobLogs: (Long, Boolean) -> Unit,
    onRerun: () -> Unit,
    onCancel: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalSyntaxPalette.current
    val clipboard = LocalClipboardManager.current
    val codeFont = settings.fontChoice.toFontFamily()

    var selectedJobId by remember(run.id) { mutableStateOf<Long?>(null) }
    var stepsExpanded by remember(run.id) { mutableStateOf(true) }
    var searchQuery by remember(run.id) { mutableStateOf("") }
    var stripTimestamps by remember { mutableStateOf(true) }
    var copiedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(jobs) {
        if (jobs.isNotEmpty() && (selectedJobId == null || jobs.none { it.id == selectedJobId })) {
            val preferred = jobs.firstOrNull { it.conclusion == "failure" } ?: jobs.first()
            selectedJobId = preferred.id
            onLoadJobLogs(preferred.id, false)
        }
    }

    val selectedJob = jobs.firstOrNull { it.id == selectedJobId } ?: jobs.firstOrNull()
    val rawLogText = selectedJob?.let { jobLogs[it.id] }
    val isLogLoading = selectedJob != null && selectedJob.id in loadingJobLogIds

    val logLines = remember(rawLogText, stripTimestamps, searchQuery) {
        val base = rawLogText?.lines().orEmpty().map { line ->
            if (stripTimestamps && line.length > 29 && line[4] == '-' && line[7] == '-' && line[10] == 'T' && line[28] == ' ') {
                line.substring(29)
            } else {
                line
            }
        }
        if (searchQuery.isBlank()) base
        else base.filter { it.contains(searchQuery, ignoreCase = true) }
    }

    val statusColor = workflowStatusColor(run.status, run.conclusion, palette.runGreen, palette.diffRemoveText, palette.accent)
    val statusText = run.conclusion.ifBlank { run.status }.replace('_', ' ').uppercase()

    Scaffold(
        containerColor = palette.editorBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.surfaceChrome,
                    titleContentColor = palette.textPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("workflow_logs_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                },
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${run.name} #${run.runNumber}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Surface(color = statusColor.copy(alpha = 0.18f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "$repoFullName • ${run.branch} • ${run.event}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.gutterText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (run.status == "in_progress" || run.status == "queued") {
                        IconButton(onClick = onCancel, modifier = Modifier.testTag("workflow_logs_cancel_btn")) {
                            Icon(Icons.Rounded.Cancel, contentDescription = "Cancel Run", tint = palette.diffRemoveText)
                        }
                    } else {
                        IconButton(onClick = onRerun, modifier = Modifier.testTag("workflow_logs_rerun_btn")) {
                            Icon(Icons.Rounded.Replay, contentDescription = "Re-run Workflow", tint = palette.runGreen)
                        }
                    }
                    IconButton(
                        onClick = {
                            onRefreshJobs()
                            selectedJob?.let { onLoadJobLogs(it.id, true) }
                        },
                        modifier = Modifier.testTag("workflow_logs_refresh_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Jobs & Logs", tint = palette.textPrimary)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            if (isLoadingJobs || isLogLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.accent)
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    color = palette.diffRemoveText.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.diffRemoveText,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Jobs selector bar
            if (jobs.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surfaceChrome)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(jobs, key = { it.id }) { job ->
                        val isSelected = job.id == selectedJob?.id
                        val jobColor = workflowStatusColor(job.status, job.conclusion, palette.runGreen, palette.diffRemoveText, palette.accent)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) palette.accent.copy(alpha = 0.18f) else palette.surfaceElevated)
                                .border(
                                    1.dp,
                                    if (isSelected) palette.accent else palette.borderSubtle,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    selectedJobId = job.id
                                    onLoadJobLogs(job.id, false)
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("workflow_job_chip_${job.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WorkflowStatusDot(job.status, job.conclusion, jobColor)
                            Column {
                                Text(
                                    text = job.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = palette.textPrimary,
                                    maxLines = 1
                                )
                                if (job.runnerName.isNotBlank()) {
                                    Text(
                                        text = "${job.runnerName} • ${job.steps.size} steps",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.gutterText,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = palette.borderSubtle)
            }

            // Collapsible Job Steps Panel
            if (selectedJob != null && selectedJob.steps.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.gutterBg)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { stepsExpanded = !stepsExpanded }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Job Steps (${selectedJob.steps.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary
                            )
                        }
                        Icon(
                            imageVector = if (stepsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle steps",
                            tint = palette.gutterText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (stepsExpanded) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((selectedJob.steps.size * 30).coerceIn(72, 168).dp)
                                .padding(horizontal = 12.dp)
                        ) {
                            items(selectedJob.steps, key = { it.number }) { step ->
                                WorkflowStepRow(step = step)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
                HorizontalDivider(color = palette.borderSubtle)
            }

            // Log Search & Tools Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceChrome)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.gutterText, modifier = Modifier.size(17.dp))
                CompactIdeInput(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "Filter logs (e.g. error, warning, failed)...",
                    modifier = Modifier.weight(1f).testTag("workflow_logs_search_input")
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (!stripTimestamps) palette.accent.copy(alpha = 0.2f) else palette.surfaceElevated)
                        .border(1.dp, if (!stripTimestamps) palette.accent else palette.borderSubtle, RoundedCornerShape(6.dp))
                        .clickable { stripTimestamps = !stripTimestamps }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (stripTimestamps) "Time" else "Time ✓",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (!stripTimestamps) palette.accent else palette.gutterText
                    )
                }
                IconButton(
                    onClick = {
                        if (!rawLogText.isNullOrBlank()) {
                            clipboard.setText(AnnotatedString(rawLogText))
                            copiedFeedback = true
                        }
                    },
                    enabled = !rawLogText.isNullOrBlank(),
                    modifier = Modifier.size(34.dp).testTag("workflow_logs_copy_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy Logs",
                        tint = if (copiedFeedback) palette.runGreen else palette.textPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            HorizontalDivider(color = palette.borderSubtle)

            // Main Log Console Output
            when {
                isLoadingJobs && jobs.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(color = palette.accent, strokeWidth = 2.5.dp)
                            Text("Loading workflow jobs...", style = MaterialTheme.typography.bodySmall, color = palette.gutterText)
                        }
                    }
                }
                jobs.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Terminal, contentDescription = null, tint = palette.gutterText, modifier = Modifier.size(32.dp))
                            Text("No jobs reported for this run yet.", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                            Text("Tap Refresh if the run was just queued.", style = MaterialTheme.typography.bodySmall, color = palette.gutterText)
                        }
                    }
                }
                isLogLoading && rawLogText == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(color = palette.accent, strokeWidth = 2.5.dp)
                            Text("Downloading logs for '${selectedJob?.name}'...", style = MaterialTheme.typography.bodySmall, color = palette.gutterText)
                        }
                    }
                }
                else -> {
                    val hScroll = rememberScrollState()
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(palette.editorBg)
                            .horizontalScroll(hScroll)
                            .padding(vertical = 6.dp)
                    ) {
                        itemsIndexed(logLines) { idx, line ->
                            val lineColor = when {
                                line.contains("##[error]", ignoreCase = true) ||
                                    line.contains("error:", ignoreCase = true) ||
                                    line.contains("FAILED", ignoreCase = false) ||
                                    line.contains("Exception", ignoreCase = false) -> palette.diffRemoveText
                                line.contains("##[warning]", ignoreCase = true) ||
                                    line.contains("warning:", ignoreCase = true) -> Color(0xFFFBBF24)
                                line.startsWith("##[group]") || line.startsWith("##[section]") -> palette.accent
                                else -> palette.textPrimary
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = (idx + 1).toString().padStart(4, ' '),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = palette.gutterText.copy(alpha = 0.65f),
                                    modifier = Modifier.width(40.dp)
                                )
                                Text(
                                    text = line.removePrefix("##[group]").removePrefix("##[endgroup]"),
                                    fontFamily = codeFont,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = lineColor,
                                    fontWeight = if (line.startsWith("##[group]")) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkflowStepRow(step: GitHubWorkflowStep) {
    val palette = LocalSyntaxPalette.current
    val color = workflowStatusColor(step.status, step.conclusion, palette.runGreen, palette.diffRemoveText, palette.accent)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        WorkflowStatusIcon(step.status, step.conclusion, color, size = 15.dp)
        Text(
            text = "${step.number}. ${step.name}",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = step.conclusion.ifBlank { step.status },
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}

@Composable
private fun WorkflowStatusDot(status: String, conclusion: String, color: Color) {
    Box(
        modifier = Modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
internal fun WorkflowStatusIcon(
    status: String,
    conclusion: String,
    color: Color,
    size: androidx.compose.ui.unit.Dp = 16.dp
) {
    val icon = when {
        conclusion == "success" -> Icons.Rounded.CheckCircle
        conclusion == "failure" || conclusion == "timed_out" -> Icons.Rounded.Error
        conclusion == "cancelled" || conclusion == "skipped" -> Icons.Rounded.Cancel
        status == "in_progress" -> Icons.Rounded.PlayArrow
        status == "queued" -> Icons.Rounded.Schedule
        else -> Icons.Rounded.Pending
    }
    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(size))
}

internal fun workflowStatusColor(
    status: String,
    conclusion: String,
    green: Color,
    red: Color,
    accent: Color
): Color = when {
    conclusion == "success" -> green
    conclusion == "failure" || conclusion == "timed_out" -> red
    conclusion == "cancelled" || conclusion == "skipped" -> Color(0xFF94A3B8)
    status == "in_progress" || status == "queued" -> Color(0xFFFBBF24)
    else -> accent
}
