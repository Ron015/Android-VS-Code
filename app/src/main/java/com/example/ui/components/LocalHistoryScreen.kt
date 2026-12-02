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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.History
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.LocalFileRevision
import com.example.ui.theme.LocalSyntaxPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalHistoryScreen(
    revisions: List<LocalFileRevision>,
    activeFilePath: String?,
    onBack: () -> Unit,
    onCreateManualSnapshot: (String) -> Unit,
    onInspectDiff: (LocalFileRevision) -> Unit,
    onRestoreRevision: (LocalFileRevision) -> Unit,
    onDeleteRevision: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalSyntaxPalette.current
    var activeFileOnly by remember { mutableStateOf(false) }
    var showSnapshotDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US) }

    val visibleRevisions = remember(revisions, activeFileOnly, activeFilePath) {
        if (activeFileOnly && activeFilePath != null) {
            revisions.filter { it.relativePath == activeFilePath }
        } else revisions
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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("local_history_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                },
                title = {
                    Column {
                        Text("Local File History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${visibleRevisions.size} automatic & manual snapshots",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSnapshotDialog = true }, modifier = Modifier.testTag("local_history_snapshot_btn")) {
                        Icon(Icons.Rounded.Add, contentDescription = "Save Manual Snapshot", tint = palette.runGreen)
                    }
                    if (revisions.isNotEmpty()) {
                        IconButton(onClick = { showClearConfirm = true }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear Local History", tint = palette.diffRemoveText)
                        }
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceChrome)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterPill(
                    label = "All Project Files (${revisions.size})",
                    selected = !activeFileOnly,
                    onClick = { activeFileOnly = false }
                )
                if (activeFilePath != null) {
                    val activeCount = revisions.count { it.relativePath == activeFilePath }
                    FilterPill(
                        label = "${activeFilePath.substringAfterLast('/')} ($activeCount)",
                        selected = activeFileOnly,
                        onClick = { activeFileOnly = true }
                    )
                }
            }
            HorizontalDivider(color = palette.borderSubtle)

            if (visibleRevisions.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = palette.gutterText, modifier = Modifier.size(44.dp))
                        Text(
                            "No local history snapshots yet. Edits are automatically snapshotted on save, format, discard, and delete — or tap + to capture now.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.gutterText
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visibleRevisions, key = { it.id }) { rev ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.surfaceElevated)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                                .clickable { onInspectDiff(rev) }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = rev.relativePath,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = palette.accent.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = rev.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.accent,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${fmt.format(Date(rev.timestamp))} • ${rev.sizeBytes} bytes",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.gutterText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(onClick = { onInspectDiff(rev) }, modifier = Modifier.height(34.dp)) {
                                    Icon(Icons.Rounded.Difference, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("View Diff", style = MaterialTheme.typography.labelSmall)
                                }
                                Button(
                                    onClick = { onRestoreRevision(rev) },
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E)),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Restore", style = MaterialTheme.typography.labelSmall)
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { onDeleteRevision(rev.id) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete snapshot", tint = palette.gutterText, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSnapshotDialog) {
        var label by remember { mutableStateOf("Manual Snapshot") }
        AlertDialog(
            onDismissRequest = { showSnapshotDialog = false },
            title = { Text("Save Local Snapshot") },
            text = {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Snapshot Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onCreateManualSnapshot(label)
                    showSnapshotDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSnapshotDialog = false }) { Text("Cancel") } }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Local History?") },
            text = { Text("This deletes all saved local file snapshots for this project. Git commits will not be affected.") },
            confirmButton = {
                Button(onClick = {
                    onClearHistory()
                    showClearConfirm = false
                }) { Text("Clear All") }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalSyntaxPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) palette.accent else palette.surfaceElevated)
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
