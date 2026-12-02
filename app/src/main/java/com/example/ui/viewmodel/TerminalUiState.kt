package com.example.ui.viewmodel

import com.example.data.model.CodeRunResult
import com.example.data.model.TerminalSession

data class TerminalUiState(
    val sessions: List<TerminalSession> = emptyList(),
    val activeSessionId: String? = null,
    val isCodeRunning: Boolean = false,
    val lastCodeRunResult: CodeRunResult? = null,
    val runnerStdin: String = "",
    val customRunnerUrl: String = ""
) {
    val activeSession: TerminalSession?
        get() = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.firstOrNull()
}
