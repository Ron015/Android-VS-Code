package com.example.ui.viewmodel

import androidx.compose.runtime.Immutable
import com.example.data.model.CodeLanguage
import com.example.data.model.CodeRunResult
import com.example.data.model.TermuxSessionMeta
import com.example.data.terminal.TermuxExtensionPkg
import com.example.data.terminal.TermuxRuntimeRegistry
import com.termux.x11.X11ProtocolTypes

@Immutable
data class MissingRuntimePrompt(
    val pkg: TermuxExtensionPkg,
    val fileName: String,
    val relativePath: String,
    val language: CodeLanguage
)

@Immutable
data class TerminalUiState(
    val isBottomPanelOpen: Boolean = false,
    val bottomPanelHeightDp: Float = 260f,
    val activePaneTab: Int = 0, // 0 = Termux Shell, 1 = Secondary Cloud Runner (optional)
    val sessions: List<TermuxSessionMeta> = emptyList(),
    val activeSessionId: String? = null,
    val ctrlSticky: Boolean = false,
    val altSticky: Boolean = false,
    val fontSizeSp: Int = 13,
    val repoPackages: List<TermuxExtensionPkg> = TermuxRuntimeRegistry.catalog,
    val isLoadingRepoCatalog: Boolean = false,
    val repoSourceLabel: String = "",
    val repoErrorMessage: String? = null,
    val installedPackageIds: Set<String> = emptySet(),
    val installingPackageIds: Set<String> = emptySet(),
    val missingRuntimePrompt: MissingRuntimePrompt? = null,
    val isCodeRunning: Boolean = false,
    val lastCodeRunResult: CodeRunResult? = null,
    val runnerStdin: String = "",
    val x11Displays: List<X11ProtocolTypes.DisplaySnapshot> = emptyList(),
    val activeX11DisplayNumber: Int = 0,
    val hasActiveX11Gui: Boolean = false
) {
    val activeSession: TermuxSessionMeta?
        get() = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.firstOrNull()

    val shouldShowX11Indicator: Boolean
        get() = hasActiveX11Gui || x11Displays.size > 1
}
