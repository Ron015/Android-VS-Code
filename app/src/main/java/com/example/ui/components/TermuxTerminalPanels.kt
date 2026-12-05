package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.EditorSettings
import com.example.data.model.OpenTab
import com.example.data.model.TermuxSessionMeta
import com.example.data.terminal.RunnerRuntimeSpec
import com.example.data.terminal.TermuxSessionManager
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.viewmodel.TerminalUiState

/**
 * Resizable bottom split Termux terminal + Multi-Language Runner docked beneath the code editor.
 */
@Composable
fun BottomTermuxPanel(
    terminalState: TerminalUiState,
    sessionManager: TermuxSessionManager,
    activeTab: OpenTab?,
    settings: EditorSettings,
    onResizeByDp: (Float) -> Unit,
    onSelectPaneTab: (Int) -> Unit,
    onSelectSession: (String) -> Unit,
    onNewSession: () -> Unit,
    onCloseSession: (String) -> Unit,
    onRestartSession: () -> Unit,
    onClearScreen: () -> Unit,
    onRunActiveFile: () -> Unit,
    onRunCloudFallback: () -> Unit,
    onOpenExtensions: () -> Unit,
    onStdinChange: (String) -> Unit,
    onCreateStarter: (RunnerRuntimeSpec) -> Unit,
    onExpandFullScreen: () -> Unit,
    onClosePanel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSyntaxPalette.current
    val density = LocalDensity.current
    val effectiveTab = if (settings.enableCloudFallbackRunner) terminalState.activePaneTab else 0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(terminalState.bottomPanelHeightDp.dp)
            .background(palette.surfaceChrome)
            .imePadding()
            .testTag("bottom_termux_panel")
    ) {
        // Draggable Resize Handle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .background(palette.surfaceChrome)
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaDp = with(density) { (-dragAmount).toDp().value }
                        onResizeByDp(deltaDp)
                    }
                }
                .testTag("bottom_termux_resize_handle"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.borderSubtle)
            )
        }

        // Split Header Bar: Mode Toggle + Session Tabs + Actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PaneModeChip(
                label = "Terminal",
                selected = effectiveTab == 0,
                tag = "split_tab_termux",
                onClick = { onSelectPaneTab(0) }
            )
            if (settings.enableCloudFallbackRunner) {
                PaneModeChip(
                    label = "Wandbox",
                    selected = effectiveTab == 1,
                    tag = "split_tab_runner",
                    onClick = { onSelectPaneTab(1) }
                )
            }

            if (effectiveTab == 0) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    terminalState.sessions.forEach { session ->
                        SessionChip(
                            session = session,
                            selected = session.id == terminalState.activeSession?.id,
                            onClick = { onSelectSession(session.id) },
                            onClose = if (terminalState.sessions.size > 1) ({ onCloseSession(session.id) }) else null
                        )
                    }
                    IconButton(
                        onClick = onNewSession,
                        modifier = Modifier.size(30.dp).testTag("split_new_session_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "New Terminal Session", tint = palette.accent, modifier = Modifier.size(16.dp))
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }

            IconButton(
                onClick = onRunActiveFile,
                modifier = Modifier.size(34.dp).testTag("split_run_active_btn")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Run Active File in Terminal", tint = palette.runGreen, modifier = Modifier.size(19.dp))
            }
            IconButton(
                onClick = onOpenExtensions,
                modifier = Modifier.size(34.dp).testTag("split_extensions_btn")
            ) {
                Icon(Icons.Rounded.Extension, contentDescription = "Install Languages & Extensions", tint = palette.accent, modifier = Modifier.size(17.dp))
            }
            if (effectiveTab == 0) {
                IconButton(
                    onClick = onClearScreen,
                    modifier = Modifier.size(34.dp).testTag("split_clear_btn")
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = "Clear Terminal", tint = palette.gutterText, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = onRestartSession,
                    modifier = Modifier.size(34.dp).testTag("split_restart_btn")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Restart Session", tint = palette.gutterText, modifier = Modifier.size(16.dp))
                }
            }
            IconButton(
                onClick = onExpandFullScreen,
                modifier = Modifier.size(34.dp).testTag("split_expand_fullscreen_btn")
            ) {
                Icon(Icons.Rounded.OpenInFull, contentDescription = "Expand Full-Screen Terminal", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
            }
            IconButton(
                onClick = onClosePanel,
                modifier = Modifier.size(34.dp).testTag("split_close_panel_btn")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Bottom Terminal", tint = palette.gutterText, modifier = Modifier.size(17.dp))
            }
        }

        HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)

        if (effectiveTab == 0) {
            TermuxTerminalViewHost(
                sessionManager = sessionManager,
                activeSessionId = terminalState.activeSession?.id,
                fontSizeSp = terminalState.fontSizeSp,
                fontChoice = settings.fontChoice,
                onBootstrapReady = onRestartSession,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            TermuxExtraKeysBar(
                ctrlActive = terminalState.ctrlSticky,
                altActive = terminalState.altSticky,
                onToggleCtrl = sessionManager::toggleCtrlSticky,
                onToggleAlt = sessionManager::toggleAltSticky,
                onSendSequence = sessionManager::writeToActiveSession,
                onSendCtrlC = sessionManager::sendCtrlC
            )
        } else {
            CodeRunnerPane(
                activeTab = activeTab,
                isRunning = terminalState.isCodeRunning,
                lastResult = terminalState.lastCodeRunResult,
                stdin = terminalState.runnerStdin,
                onStdinChange = onStdinChange,
                onRunActiveFile = onRunCloudFallback,
                onCreateStarter = onCreateStarter,
                compact = true,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }
}

/**
 * Full-screen multi-session Termux terminal + Multi-Language Code Runner overlay.
 */
@Composable
fun FullScreenTermuxScreen(
    terminalState: TerminalUiState,
    sessionManager: TermuxSessionManager,
    activeTab: OpenTab?,
    projectName: String,
    settings: EditorSettings,
    onSelectPaneTab: (Int) -> Unit,
    onSelectSession: (String) -> Unit,
    onNewSession: () -> Unit,
    onCloseSession: (String) -> Unit,
    onRestartSession: () -> Unit,
    onClearScreen: () -> Unit,
    onRunActiveFile: () -> Unit,
    onRunCloudFallback: () -> Unit,
    onOpenExtensions: () -> Unit,
    onStdinChange: (String) -> Unit,
    onCreateStarter: (RunnerRuntimeSpec) -> Unit,
    onSwitchToBottomSplit: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalSyntaxPalette.current
    val effectiveTab = if (settings.enableCloudFallbackRunner) terminalState.activePaneTab else 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.editorBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("fullscreen_termux_screen")
    ) {
        // Top Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceChrome)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("fullscreen_termux_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Editor", tint = palette.textPrimary)
            }

            Icon(Icons.Rounded.Terminal, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "RonIDE Terminal",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = projectName,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.gutterText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (effectiveTab == 0) {
                IconButton(
                    onClick = { sessionManager.adjustFontSize(-1) },
                    modifier = Modifier.size(36.dp).testTag("termux_font_dec_btn")
                ) {
                    Icon(Icons.Rounded.TextDecrease, contentDescription = "Decrease Font Size", tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                }
                IconButton(
                    onClick = { sessionManager.adjustFontSize(1) },
                    modifier = Modifier.size(36.dp).testTag("termux_font_inc_btn")
                ) {
                    Icon(Icons.Rounded.TextIncrease, contentDescription = "Increase Font Size", tint = palette.textPrimary, modifier = Modifier.size(17.dp))
                }
                IconButton(
                    onClick = sessionManager::copyActiveTranscript,
                    modifier = Modifier.size(36.dp).testTag("termux_copy_btn")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Terminal Output", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = sessionManager::pasteIntoActiveSession,
                    modifier = Modifier.size(36.dp).testTag("termux_paste_btn")
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste to Terminal", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                }
            }

            IconButton(
                onClick = onOpenExtensions,
                modifier = Modifier.size(36.dp).testTag("termux_full_extensions_btn")
            ) {
                Icon(Icons.Rounded.Extension, contentDescription = "Extensions & Languages", tint = palette.accent, modifier = Modifier.size(18.dp))
            }

            IconButton(
                onClick = onSwitchToBottomSplit,
                modifier = Modifier.size(36.dp).testTag("termux_switch_split_btn")
            ) {
                Icon(Icons.Rounded.Splitscreen, contentDescription = "Dock as Bottom Split Panel", tint = palette.accent, modifier = Modifier.size(18.dp))
            }
        }

        // Mode & Session Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.gutterBg)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PaneModeChip(
                label = "Linux Shell",
                selected = effectiveTab == 0,
                tag = "full_tab_termux",
                onClick = { onSelectPaneTab(0) }
            )
            if (settings.enableCloudFallbackRunner) {
                PaneModeChip(
                    label = "Wandbox",
                    selected = effectiveTab == 1,
                    tag = "full_tab_runner",
                    onClick = { onSelectPaneTab(1) }
                )
            }

            if (effectiveTab == 0) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    terminalState.sessions.forEach { session ->
                        SessionChip(
                            session = session,
                            selected = session.id == terminalState.activeSession?.id,
                            onClick = { onSelectSession(session.id) },
                            onClose = if (terminalState.sessions.size > 1) ({ onCloseSession(session.id) }) else null
                        )
                    }
                    IconButton(
                        onClick = onNewSession,
                        modifier = Modifier.size(32.dp).testTag("full_new_session_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "New Session", tint = palette.accent, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(
                    onClick = onRunActiveFile,
                    modifier = Modifier.size(32.dp).testTag("full_run_active_btn")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Run Active File", tint = palette.runGreen, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onClearScreen,
                    modifier = Modifier.size(32.dp).testTag("full_clear_btn")
                ) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = "Clear Screen", tint = palette.gutterText, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = onRestartSession,
                    modifier = Modifier.size(32.dp).testTag("full_restart_btn")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Restart Session", tint = palette.gutterText, modifier = Modifier.size(16.dp))
                }
            } else {
                Spacer(Modifier.weight(1f))
            }
        }

        HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)

        if (effectiveTab == 0) {
            TermuxTerminalViewHost(
                sessionManager = sessionManager,
                activeSessionId = terminalState.activeSession?.id,
                fontSizeSp = terminalState.fontSizeSp,
                fontChoice = settings.fontChoice,
                onBootstrapReady = onRestartSession,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            TermuxExtraKeysBar(
                ctrlActive = terminalState.ctrlSticky,
                altActive = terminalState.altSticky,
                onToggleCtrl = sessionManager::toggleCtrlSticky,
                onToggleAlt = sessionManager::toggleAltSticky,
                onSendSequence = sessionManager::writeToActiveSession,
                onSendCtrlC = sessionManager::sendCtrlC
            )
        } else {
            CodeRunnerPane(
                activeTab = activeTab,
                isRunning = terminalState.isCodeRunning,
                lastResult = terminalState.lastCodeRunResult,
                stdin = terminalState.runnerStdin,
                onStdinChange = onStdinChange,
                onRunActiveFile = onRunCloudFallback,
                onCreateStarter = onCreateStarter,
                compact = false,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PaneModeChip(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.22f) else palette.surfaceElevated)
            .border(1.dp, if (selected) palette.accent else palette.borderSubtle, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
            .testTag(tag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) palette.accent else palette.textPrimary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun SessionChip(
    session: TermuxSessionMeta,
    selected: Boolean,
    onClick: () -> Unit,
    onClose: (() -> Unit)?
) {
    val palette = LocalSyntaxPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) palette.editorBg else palette.surfaceElevated.copy(alpha = 0.6f))
            .border(1.dp, if (selected) palette.accent.copy(alpha = 0.7f) else palette.borderSubtle, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (session.isRunning) palette.runGreen else Color(0xFFF87171))
        )
        Text(
            text = session.title,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) palette.textPrimary else palette.gutterText,
            maxLines = 1
        )
        if (onClose != null) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Close ${session.title}",
                tint = palette.gutterText,
                modifier = Modifier
                    .size(13.dp)
                    .clickable(onClick = onClose)
            )
        }
    }
}
