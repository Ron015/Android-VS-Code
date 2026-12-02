package com.example.ui.viewmodel

import com.example.data.model.CodeLanguage
import com.example.data.model.CodeRunResult
import com.example.data.model.TermuxSessionMeta
import com.example.data.terminal.TermuxExtensionPkg

data class MissingRuntimePrompt(
    val pkg: TermuxExtensionPkg,
    val fileName: String,
    val relativePath: String,
    val language: CodeLanguage
)

data class TerminalUiState(
    val isBottomPanelOpen: Boolean = false,
    val bottomPanelHeightDp: Float = 260f,
    val activePaneTab: Int = 0, // 0 = Termux Shell, 1 = Secondary Cloud Runner (optional)
    val sessions: List<TermuxSessionMeta> = emptyList(),
    val activeSessionId: String? = null,
    val ctrlSticky: Boolean = false,
    val altSticky: Boolean = false,
    val fontSizeSp: Int = 13,
    val installedPackageIds: Set<String> = emptySet(),
    val installingPackageIds: Set<String> = emptySet(),
    val missingRuntimePrompt: MissingRuntimePrompt? = null,
    val isCodeRunning: Boolean = false,
    val lastCodeRunResult: CodeRunResult? = null,
    val runnerStdin: String = ""
) {
    val activeSession: TermuxSessionMeta?
        get() = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.firstOrNull()
}
