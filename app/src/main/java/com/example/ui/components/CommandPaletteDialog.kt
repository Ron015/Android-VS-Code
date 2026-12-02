package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WrapText
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.EditorThemeId
import com.example.data.model.FileNode
import com.example.ui.theme.LocalSyntaxPalette

private data class PaletteCommand(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onRun: () -> Unit
)

@Composable
fun CommandPaletteDialog(
    fileTree: List<FileNode>,
    onDismiss: () -> Unit,
    onOpenFile: (String) -> Unit,
    onRunPreview: () -> Unit,
    onSmartRun: () -> Unit,
    onToggleBottomTerminal: () -> Unit,
    onOpenFullTerminal: () -> Unit,
    onOpenExtensions: () -> Unit,
    onFormatCode: () -> Unit,
    onSaveFile: () -> Unit,
    onToggleFind: () -> Unit,
    onToggleWordWrap: () -> Unit,
    onExpandEmmet: () -> Unit,
    onOpenJsLab: () -> Unit,
    onOpenGitHubHub: () -> Unit,
    onOpenLocalHistory: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onGitFastForwardPull: () -> Unit,
    onGitStashChanges: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectTheme: (EditorThemeId) -> Unit,
    onNewFile: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    var query by remember { mutableStateOf("") }

    val allFiles = remember(fileTree) {
        buildList {
            fun walk(nodes: List<FileNode>) {
                nodes.forEach { n ->
                    if (n.isDirectory) walk(n.children) else add(n)
                }
            }
            walk(fileTree)
        }
    }

    val commands = remember(allFiles) {
        buildList {
            add(PaletteCommand("smartrun", "Run Active File", "Auto-run Web Preview, Termux Shell, or Code Runner", Icons.Rounded.PlayArrow, onSmartRun))
            add(PaletteCommand("termux_split", "Toggle Bottom Termux Panel", "Show/hide split Termux terminal under editor", Icons.Rounded.Terminal, onToggleBottomTerminal))
            add(PaletteCommand("termux_full", "Open Full-Screen Termux Terminal", "Multi-session native Termux PTY", Icons.Rounded.Terminal, onOpenFullTerminal))
            add(PaletteCommand("extensions", "Open Extensions & Languages", "Install Python, Node, Clang, Go, Rust via pkg/apt", Icons.Rounded.Extension, onOpenExtensions))
            add(PaletteCommand("run", "Run Live Web Preview", "Launch WebView preview & DevTools", Icons.Rounded.PlayArrow, onRunPreview))
            add(PaletteCommand("format", "Format / Beautify Code", "Auto-indent current file", Icons.Rounded.AutoFixHigh, onFormatCode))
            add(PaletteCommand("emmet", "Expand Emmet Abbreviation", "Expand shorthand at cursor", Icons.Rounded.Bolt, onExpandEmmet))
            add(PaletteCommand("find", "Find & Replace in File", "Search current editor tab", Icons.Rounded.FindReplace, onToggleFind))
            add(PaletteCommand("save", "Save Active File", "Write changes to disk", Icons.Rounded.Save, onSaveFile))
            add(PaletteCommand("jslab", "Open JavaScript Lab", "Instant JS sandbox + console", Icons.Rounded.Terminal, onOpenJsLab))
            add(PaletteCommand("ghhub", "Open GitHub Studio Hub", "Multi-accounts, Repos, PRs, Workflows, Issues", Icons.Rounded.Hub, onOpenGitHubHub))
            add(PaletteCommand("localhist", "Open Local File History", "Browse, diff & restore file snapshots", Icons.Rounded.History, onOpenLocalHistory))
            add(PaletteCommand("snapshot", "Save Manual Snapshot", "Capture active file in local history", Icons.Rounded.Save, onSaveSnapshot))
            add(PaletteCommand("gitff", "Git Fast-Forward Pull", "Fast-forward current branch from GitHub", Icons.Rounded.FastForward, onGitFastForwardPull))
            add(PaletteCommand("gitstash", "Git Stash Changes", "Save working tree changes to local stash", Icons.Rounded.Archive, onGitStashChanges))
            add(PaletteCommand("wrap", "Toggle Word Wrap", "Switch horizontal scroll / wrap", Icons.Rounded.WrapText, onToggleWordWrap))
            add(PaletteCommand("newfile", "Create New File", "Add file to active project", Icons.Rounded.NoteAdd, onNewFile))
            add(PaletteCommand("settings", "Open Editor Settings", "Themes, fonts, Git credentials", Icons.Rounded.Settings, onOpenSettings))
            EditorThemeId.entries.forEach { theme ->
                add(PaletteCommand("theme_${theme.name}", "Theme: ${theme.displayName}", "Switch editor color theme", Icons.Rounded.Palette) {
                    onSelectTheme(theme)
                })
            }
            allFiles.forEach { file ->
                add(PaletteCommand("file_${file.relativePath}", file.name, file.relativePath, Icons.Rounded.Description) {
                    onOpenFile(file.relativePath)
                })
            }
        }
    }

    val filtered = remember(query, commands) {
        if (query.isBlank()) commands.take(14)
        else commands.filter {
            it.title.contains(query, ignoreCase = true) || it.subtitle.contains(query, ignoreCase = true)
        }.take(20)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.surfaceChrome,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
                .testTag("command_palette_dialog")
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                    CompactIdeInput(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "Type a command, theme, or file name...",
                        modifier = Modifier.weight(1f).testTag("command_palette_input")
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = palette.borderSubtle)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    items(filtered, key = { it.id }) { cmd ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onDismiss()
                                    cmd.onRun()
                                }
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(cmd.icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cmd.title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, fontWeight = FontWeight.Medium)
                                Text(cmd.subtitle, style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
                            }
                        }
                    }
                }
            }
        }
    }
}
