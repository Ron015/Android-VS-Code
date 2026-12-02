package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.git.GitEngine
import com.example.data.model.DiffLineType
import com.example.data.model.EditorSettings
import com.example.data.model.GitFileChange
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
    val codeFont = settings.fontChoice.toFontFamily()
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
                        Icon(Icons.Rounded.Undo, contentDescription = "Discard changes", tint = palette.diffRemoveText)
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
            HorizontalDivider(color = palette.borderSubtle)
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
    }
}
