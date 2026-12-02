package com.example.data.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import com.example.data.model.TermuxSessionMeta
import com.termux.terminal.TerminalColors
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.terminal.TextStyle
import com.termux.view.TerminalView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

/**
 * Thin session registry that manages real unmodified upstream [com.termux.terminal.TerminalSession]
 * instances backed by native `libtermux.so` PTYs and connects them to whichever Compose-hosted
 * [com.termux.view.TerminalView] (bottom split panel or full-screen terminal) is currently visible.
 */
class TermuxSessionManager(
    private val appContext: Context,
    private val onSessionOutputSettled: () -> Unit,
    private val onToast: (String) -> Unit
) {
    private val sessionsMap = ConcurrentHashMap<String, TerminalSession>()
    private val _sessionList = MutableStateFlow<List<TermuxSessionMeta>>(emptyList())
    val sessionList: StateFlow<List<TermuxSessionMeta>> = _sessionList.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _ctrlSticky = MutableStateFlow(false)
    val ctrlSticky: StateFlow<Boolean> = _ctrlSticky.asStateFlow()

    private val _altSticky = MutableStateFlow(false)
    val altSticky: StateFlow<Boolean> = _altSticky.asStateFlow()

    private val _terminalFontSizeSp = MutableStateFlow(13)
    val terminalFontSizeSp: StateFlow<Int> = _terminalFontSizeSp.asStateFlow()

    private var activeTerminalViewRef: WeakReference<TerminalView>? = null
    private var sessionCounter = 1

    private val sessionClient = object : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) {
            val view = activeTerminalViewRef?.get()
            if (view != null && view.mTermSession === changedSession) {
                view.onScreenUpdated()
            }
        }

        override fun onTitleChanged(changedSession: TerminalSession) {
            val title = changedSession.title?.takeIf { it.isNotBlank() } ?: return
            _sessionList.update { list ->
                list.map { meta ->
                    if (meta.id == changedSession.mHandle) meta.copy(title = title) else meta
                }
            }
        }

        override fun onSessionFinished(finishedSession: TerminalSession) {
            val exitCode = finishedSession.exitStatus
            _sessionList.update { list ->
                list.map { meta ->
                    if (meta.id == finishedSession.mHandle) {
                        meta.copy(isRunning = false, exitStatus = exitCode)
                    } else meta
                }
            }
            activeTerminalViewRef?.get()?.onScreenUpdated()
            onSessionOutputSettled()
        }

        override fun onCopyTextToClipboard(session: TerminalSession, text: String?) {
            if (text.isNullOrEmpty()) return
            val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("RonIDE Terminal", text))
            onToast("Copied to clipboard")
        }

        override fun onPasteTextFromClipboard(session: TerminalSession?) {
            val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(appContext)?.toString()
            if (!clipText.isNullOrEmpty()) {
                (session ?: getActiveSession())?.emulator?.paste(clipText)
            }
        }

        override fun onBell(session: TerminalSession) {
            // Silent bell by default
        }

        override fun onColorsChanged(session: TerminalSession) {
            activeTerminalViewRef?.get()?.onScreenUpdated()
        }

        override fun onTerminalCursorStateChange(state: Boolean) {
            activeTerminalViewRef?.get()?.setTerminalCursorBlinkerState(state, true)
        }

        override fun getTerminalCursorStyle(): Int = TerminalEmulator.DEFAULT_TERMINAL_CURSOR_STYLE

        override fun logError(tag: String?, message: String?) {
            Log.e(tag ?: "Termux", message.orEmpty())
        }

        override fun logWarn(tag: String?, message: String?) {
            Log.w(tag ?: "Termux", message.orEmpty())
        }

        override fun logInfo(tag: String?, message: String?) {
            Log.i(tag ?: "Termux", message.orEmpty())
        }

        override fun logDebug(tag: String?, message: String?) {
            Log.d(tag ?: "Termux", message.orEmpty())
        }

        override fun logVerbose(tag: String?, message: String?) {
            Log.v(tag ?: "Termux", message.orEmpty())
        }

        override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) {
            Log.e(tag ?: "Termux", message.orEmpty(), e)
        }

        override fun logStackTrace(tag: String?, e: Exception?) {
            Log.e(tag ?: "Termux", "Exception", e)
        }
    }

    fun bindTerminalView(view: TerminalView?) {
        activeTerminalViewRef = if (view != null) WeakReference(view) else null
    }

    fun ensureDefaultSession(workingDir: File): TerminalSession {
        val current = getActiveSession()
        if (current != null) return current
        return createSession(workingDir)
    }

    fun getActiveSession(): TerminalSession? {
        val id = _activeSessionId.value
        return (if (id != null) sessionsMap[id] else null)
            ?: _sessionList.value.firstOrNull()?.id?.let { sessionsMap[it] }
    }

    fun getSession(sessionId: String): TerminalSession? = sessionsMap[sessionId]

    fun createSession(workingDir: File, customName: String? = null): TerminalSession {
        val safeDir = if (workingDir.exists() && workingDir.isDirectory) workingDir else appContext.filesDir
        val prefixDir = File(appContext.filesDir, "usr").apply { mkdirs() }
        val prefixBin = File(prefixDir, "bin").apply { mkdirs() }
        val prefixLib = File(prefixDir, "lib").apply { mkdirs() }
        val homeDir = File(appContext.filesDir, "termux_home").apply { mkdirs() }
        val tmpDir = File(prefixDir, "tmp").apply { mkdirs() }

        val shellPath = resolveShellExecutable(prefixBin)
        val pathEnv = "${prefixBin.absolutePath}:${homeDir.absolutePath}/.local/bin:/system/bin:/system/xbin:/sbin:/vendor/bin"
        val env = arrayOf(
            "TERM=xterm-256color",
            "COLORTERM=truecolor",
            "PREFIX=${prefixDir.absolutePath}",
            "HOME=${homeDir.absolutePath}",
            "PWD=${safeDir.absolutePath}",
            "TMPDIR=${tmpDir.absolutePath}",
            "LANG=en_US.UTF-8",
            "PATH=$pathEnv",
            "LD_LIBRARY_PATH=${prefixLib.absolutePath}",
            "USER=ron",
            "RONIDE_PROJECT=${safeDir.absolutePath}"
        )
        val shellName = File(shellPath).name
        val args = arrayOf("-$shellName")

        val session = TerminalSession(
            shellPath,
            safeDir.absolutePath,
            args,
            env,
            TerminalEmulator.DEFAULT_TERMINAL_TRANSCRIPT_ROWS,
            sessionClient
        )
        val label = customName ?: "sh ${sessionCounter++}"
        session.mSessionName = label

        sessionsMap[session.mHandle] = session
        val meta = TermuxSessionMeta(
            id = session.mHandle,
            title = label,
            workingDirPath = safeDir.absolutePath,
            isRunning = true
        )
        _sessionList.update { it + meta }
        _activeSessionId.value = session.mHandle
        return session
    }

    fun selectSession(sessionId: String) {
        if (sessionsMap.containsKey(sessionId)) {
            _activeSessionId.value = sessionId
        }
    }

    fun restartActiveSession(workingDir: File) {
        val active = getActiveSession()
        if (active != null) {
            val oldId = active.mHandle
            val oldTitle = active.mSessionName
            runCatching { active.finishIfRunning() }
            sessionsMap.remove(oldId)
            _sessionList.update { it.filterNot { m -> m.id == oldId } }
            createSession(workingDir, oldTitle)
        } else {
            createSession(workingDir)
        }
    }

    fun closeSession(sessionId: String, fallbackWorkingDir: File?) {
        val removed = sessionsMap.remove(sessionId)
        runCatching { removed?.finishIfRunning() }
        val remaining = _sessionList.value.filterNot { it.id == sessionId }
        _sessionList.value = remaining
        if (remaining.isEmpty()) {
            _activeSessionId.value = null
            if (fallbackWorkingDir != null) {
                createSession(fallbackWorkingDir)
            }
        } else if (_activeSessionId.value == sessionId) {
            _activeSessionId.value = remaining.last().id
        }
    }

    fun writeToActiveSession(text: String) {
        val session = getActiveSession() ?: return
        if (session.isRunning) {
            session.write(text)
        }
    }

    fun runCommandInActiveSession(command: String, fallbackWorkingDir: File) {
        val session = ensureDefaultSession(fallbackWorkingDir)
        if (session.isRunning) {
            session.write(if (command.endsWith("\n")) command else "$command\n")
        }
    }

    fun sendCtrlC() {
        val session = getActiveSession() ?: return
        if (session.isRunning) {
            session.write(byteArrayOf(0x03), 0, 1)
        }
    }

    fun clearActiveScreen() {
        val session = getActiveSession() ?: return
        if (session.isRunning) {
            // Ctrl+L clears screen in interactive shells without killing state
            session.write(byteArrayOf(0x0C), 0, 1)
        }
    }

    fun toggleCtrlSticky() {
        _ctrlSticky.value = !_ctrlSticky.value
    }

    fun toggleAltSticky() {
        _altSticky.value = !_altSticky.value
    }

    fun consumeCtrlSticky(): Boolean {
        val was = _ctrlSticky.value
        if (was) _ctrlSticky.value = false
        return was
    }

    fun consumeAltSticky(): Boolean {
        val was = _altSticky.value
        if (was) _altSticky.value = false
        return was
    }

    fun adjustFontSize(deltaSp: Int) {
        _terminalFontSizeSp.value = (_terminalFontSizeSp.value + deltaSp).coerceIn(9, 24)
    }

    fun setFontSize(sizeSp: Int) {
        _terminalFontSizeSp.value = sizeSp.coerceIn(9, 24)
    }

    fun copyActiveTranscript() {
        val session = getActiveSession() ?: return
        val text = session.emulator?.screen?.transcriptText?.trim().orEmpty()
        if (text.isBlank()) {
            onToast("Terminal buffer is empty")
            return
        }
        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("RonIDE Terminal Output", text))
        onToast("Copied terminal output")
    }

    fun pasteIntoActiveSession() {
        val session = getActiveSession() ?: return
        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = cm?.primaryClip?.getItemAt(0)?.coerceToText(appContext)?.toString()
        if (!text.isNullOrEmpty()) {
            session.emulator?.paste(text)
        }
    }

    /**
     * Synchronize Termux's default foreground, background, and cursor colors with RonIDE's active editor theme.
     */
    fun applyThemeColors(bgArgb: Int, fgArgb: Int, cursorArgb: Int) {
        TerminalColors.COLOR_SCHEME.mDefaultColors[TextStyle.COLOR_INDEX_BACKGROUND] = bgArgb
        TerminalColors.COLOR_SCHEME.mDefaultColors[TextStyle.COLOR_INDEX_FOREGROUND] = fgArgb
        TerminalColors.COLOR_SCHEME.mDefaultColors[TextStyle.COLOR_INDEX_CURSOR] = cursorArgb
        sessionsMap.values.forEach { session ->
            session.emulator?.mColors?.let { colors ->
                colors.reset(TextStyle.COLOR_INDEX_BACKGROUND)
                colors.reset(TextStyle.COLOR_INDEX_FOREGROUND)
                colors.reset(TextStyle.COLOR_INDEX_CURSOR)
            }
        }
        activeTerminalViewRef?.get()?.let { view ->
            view.setBackgroundColor(bgArgb)
            view.onScreenUpdated()
        }
    }

    fun destroyAll() {
        sessionsMap.values.forEach { runCatching { it.finishIfRunning() } }
        sessionsMap.clear()
        _sessionList.value = emptyList()
        _activeSessionId.value = null
    }

    private fun resolveShellExecutable(prefixBin: File): String {
        val candidates = listOf(
            File(prefixBin, "bash").absolutePath,
            File(prefixBin, "sh").absolutePath,
            "/system/bin/sh",
            "/bin/sh"
        )
        return candidates.firstOrNull { File(it).let { f -> f.exists() && f.canExecute() } } ?: "/system/bin/sh"
    }
}
