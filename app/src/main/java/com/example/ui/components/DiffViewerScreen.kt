package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.git.GitEngine
import com.example.data.model.DiffLine
import com.example.data.model.DiffLineType
import com.example.data.model.EditorSettings
import com.example.data.model.GitCommit
import com.example.data.model.GitFileChange
import com.example.data.model.GitHubPatchFile
import com.example.data.model.LocalCommitFileDiff
import com.example.data.model.LocalFileRevision
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.theme.toFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiffViewerScreen(
    change: GitFileChange,
    settings: EditorSettings,
    onBack: () -> Unit,
    onToggleStage: () -> Unit,
    onDiscard: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalSyntaxPalette.current
    val diffLines = remember(change.oldContent, change.newContent) {
        GitEngine.computeLineDiff(change.oldContent, change.newContent)
    }
    val addedCount = remember(diffLines) { diffLines.count { it.type == DiffLineType.ADDED } }
    val removedCount = remember(diffLines) { diffLines.count { it.type == DiffLineType.REMOVED } }

    Scaffold(
        containerColor = palette.editorBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.surfaceChrome,
                    titleContentColor = palette.textPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                },
                title = {
                    Column {
                        Text(change.relativePath, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("+$addedCount", style = MaterialTheme.typography.labelSmall, color = palette.diffAddText, fontWeight = FontWeight.Bold)
                            Text("-$removedCount", style = MaterialTheme.typography.labelSmall, color = palette.diffRemoveText, fontWeight = FontWeight.Bold)
                            Text(if (change.isStaged) "Staged" else "Unstaged", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onToggleStage) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = if (change.isStaged) "Unstage file" else "Stage file",
                            tint = if (change.isStaged) palette.runGreen else palette.gutterText
                        )
                    }
                    IconButton(onClick = onDiscard) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Discard changes", tint = palette.diffRemoveText)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            HorizontalDivider(color = palette.borderSubtle)
            UnifiedLineDiffList(diffLines = diffLines, settings = settings)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommitDiffViewerScreen(
    commit: GitCommit,
    diffs: List<LocalCommitFileDiff>,
    settings: EditorSettings,
    onBack: () -> Unit,
    onRevert: () -> Unit,
    onResetSoft: () -> Unit,
    onResetHard: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalSyntaxPalette.current
    var selectedIdx by remember { mutableIntStateOf(0) }
    var confirmAction by remember { mutableStateOf<String?>(null) }

    val selectedDiff = diffs.getOrNull(selectedIdx)
    val diffLines = remember(selectedDiff) {
        if (selectedDiff == null) emptyList()
        else GitEngine.computeLineDiff(selectedDiff.oldContent, selectedDiff.newContent)
    }

    Scaffold(
        containerColor = palette.editorBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.surfaceChrome,
                    titleContentColor = palette.textPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                },
                title = {
                    Column {
                        Text("${commit.hash} • ${commit.message}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${commit.author} (${commit.branch}) • ${diffs.size} file(s)", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceChrome)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { confirmAction = "revert" }, modifier = Modifier.weight(1f)) {
                    Text("Revert", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = { confirmAction = "soft" }, modifier = Modifier.weight(1f)) {
                    Text("Reset Soft", style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = { confirmAction = "hard" },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.diffRemoveText, contentColor = Color.White),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reset Hard", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (diffs.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surfaceChrome)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(diffs.indices.toList()) { idx ->
                        val item = diffs[idx]
                        val active = idx == selectedIdx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) palette.accent else palette.surfaceElevated)
                                .clickable { selectedIdx = idx }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${item.status.badge} ${item.relativePath}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color(0xFF062033) else palette.textPrimary
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = palette.borderSubtle)

            if (diffLines.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("No text file differences recorded for this commit.", style = MaterialTheme.typography.bodySmall, color = palette.gutterText)
                }
            } else {
                UnifiedLineDiffList(diffLines = diffLines, settings = settings)
            }
        }
    }

    confirmAction?.let { action ->
        val (title, desc) = when (action) {
            "revert" -> "Revert Commit ${commit.hash}?" to "Creates a new commit that undoes the file changes introduced by ${commit.hash}."
            "soft" -> "Soft Reset to ${commit.hash}?" to "Moves branch HEAD to ${commit.hash} while preserving your current working files."
            else -> "Hard Reset to ${commit.hash}?" to "Moves branch HEAD and overwrites all working tree files to match ${commit.hash}. Uncommitted edits will be lost."
        }
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text(title) },
            text = { Text(desc) },
            confirmButton = {
                Button(onClick = {
                    when (action) {
                        "revert" -> onRevert()
                        "soft" -> onResetSoft()
                        else -> onResetHard()
                    }
                    confirmAction = null
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { confirmAction = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatchDiffViewerScreen(
    title: String,
    subtitle: String,
    files: List<GitHubPatchFile>,
    settings: EditorSettings,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalSyntaxPalette.current
    val codeFont = settings.fontChoice.toFontFamily()
    var selectedIdx by remember { mutableIntStateOf(0) }
    val selectedFile = files.getOrNull(selectedIdx)
    val patchLines = remember(selectedFile) {
        selectedFile?.patch?.lines().orEmpty()
    }
    val hScroll = rememberScrollState()

    Scaffold(
        containerColor = palette.editorBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.surfaceChrome,
                    titleContentColor = palette.textPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                },
                title = {
                    Column {
                        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = palette.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (files.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surfaceChrome)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(files.indices.toList()) { idx ->
                        val f = files[idx]
                        val active = idx == selectedIdx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) palette.accent else palette.surfaceElevated)
                                .clickable { selectedIdx = idx }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${f.filename} (+${f.additions}/-${f.deletions})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color(0xFF062033) else palette.textPrimary
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = palette.borderSubtle)

            if (patchLines.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("No textual patch preview available for this file (binary or empty change).", style = MaterialTheme.typography.bodySmall, color = palette.gutterText)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(hScroll)
                ) {
                    items(patchLines) { line ->
                        val (bg, fg) = when {
                            line.startsWith("@@") -> palette.accent.copy(alpha = 0.14f) to palette.accent
                            line.startsWith("+") -> palette.diffAddBg to palette.diffAddText
                            line.startsWith("-") -> palette.diffRemoveBg to palette.diffRemoveText
                            else -> Color.Transparent to palette.textPrimary
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg)
                                .padding(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = line,
                                style = TextStyle(fontFamily = codeFont, fontSize = 13.sp, color = fg)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RevisionDiffViewerScreen(
    revision: LocalFileRevision,
    currentContent: String,
    settings: EditorSettings,
    onRestore: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalSyntaxPalette.current
    val diffLines = remember(revision.content, currentContent) {
        GitEngine.computeLineDiff(currentContent, revision.content)
    }

    Scaffold(
        containerColor = palette.editorBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.surfaceChrome,
                    titleContentColor = palette.textPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                },
                title = {
                    Column {
                        Text(revision.relativePath, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text("Current -> Snapshot (${revision.label})", style = MaterialTheme.typography.labelSmall, color = palette.accent)
                    }
                },
                actions = {
                    Button(
                        onClick = onRestore,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E)),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Restore")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            HorizontalDivider(color = palette.borderSubtle)
            UnifiedLineDiffList(diffLines = diffLines, settings = settings)
        }
    }
}

@Composable
private fun UnifiedLineDiffList(
    diffLines: List<DiffLine>,
    settings: EditorSettings
) {
    val palette = LocalSyntaxPalette.current
    val codeFont = settings.fontChoice.toFontFamily()
    val hScroll = rememberScrollState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .horizontalScroll(hScroll)
    ) {
        items(diffLines) { line ->
            val bg = when (line.type) {
                DiffLineType.ADDED -> palette.diffAddBg
                DiffLineType.REMOVED -> palette.diffRemoveBg
                else -> Color.Transparent
            }
            val prefix = when (line.type) {
                DiffLineType.ADDED -> "+"
                DiffLineType.REMOVED -> "-"
                else -> " "
            }
            val fg = when (line.type) {
                DiffLineType.ADDED -> palette.diffAddText
                DiffLineType.REMOVED -> palette.diffRemoveText
                else -> palette.textPrimary
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bg)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = (line.oldLineNumber?.toString() ?: "").padStart(4),
                    style = TextStyle(fontFamily = codeFont, fontSize = 12.sp, color = palette.gutterText),
                    modifier = Modifier.width(34.dp)
                )
                Text(
                    text = (line.newLineNumber?.toString() ?: "").padStart(4),
                    style = TextStyle(fontFamily = codeFont, fontSize = 12.sp, color = palette.gutterText),
                    modifier = Modifier.width(34.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "$prefix ${line.content}",
                    style = TextStyle(fontFamily = codeFont, fontSize = 13.sp, color = fg)
                )
            }
        }
    }
}
