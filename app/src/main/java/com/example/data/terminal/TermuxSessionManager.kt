package com.example.data.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.data.model.TermuxSessionMeta
import com.example.util.DevicePerformanceProfile
import com.termux.app.RonTermuxBridge
import com.termux.shared.shell.TermuxShellEnvironmentClient
import com.termux.shared.termux.TermuxConstants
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
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Session registry managing official upstream [com.termux.terminal.TerminalSession] instances
 * backed by native `libtermux.so` PTYs and the official unmodified Termux shell/APT/dpkg binaries.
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
    private val pendingCommands = ConcurrentHashMap<String, MutableList<String>>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val screenUpdateScheduled = AtomicBoolean(false)
    private val firstOpenUpgradeChecked = AtomicBoolean(false)
    private val screenUpdateRunnable = Runnable {
        screenUpdateScheduled.set(false)
        activeTerminalViewRef?.get()?.onScreenUpdated()
    }
    private var sessionCounter = 1

    private fun scheduleTerminalScreenUpdate() {
        if (screenUpdateScheduled.compareAndSet(false, true)) {
            mainHandler.postDelayed(
                screenUpdateRunnable,
                DevicePerformanceProfile.terminalRedrawIntervalMs
            )
        }
    }

    private val sessionClient = object : TerminalSessionClient {
        override fun onTextChanged(changedSession: TerminalSession) {
            val view = activeTerminalViewRef?.get()
            if (view != null && view.mTermSession === changedSession) {
                scheduleTerminalScreenUpdate()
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

        override fun onBell(session: TerminalSession) = Unit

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

    /**
     * Ensures official Termux APT config, pre-installed x11-repo/tur-repo sources,
     * and the `termux-x11` helper CLI are ready off the main thread.
     */
    fun prewarmShellProbe() {
        ensurePreinstalledReposAndX11(TermuxConstants.TERMUX_PREFIX_DIR)
    }

    fun invalidateShellProbeCache() = Unit

    fun bindTerminalView(view: TerminalView?) {
        activeTerminalViewRef = if (view != null) WeakReference(view) else null
    }

    fun unbindTerminalView(view: TerminalView) {
        if (activeTerminalViewRef?.get() === view) {
            activeTerminalViewRef = null
        }
    }

    fun onSessionEmulatorReady(session: TerminalSession?) {
        if (session == null) return
        val queued = pendingCommands.remove(session.mHandle) ?: return
        if (queued.isEmpty()) return
        mainHandler.postDelayed({
            if (session.pid > 0 && session.isRunning) {
                queued.forEach { cmd -> session.write(cmd) }
            }
        }, 250L)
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
        val prefixDir = TermuxConstants.TERMUX_PREFIX_DIR
        val prefixBin = TermuxConstants.TERMUX_BIN_PREFIX_DIR
        val prefixLib = TermuxConstants.TERMUX_LIB_PREFIX_DIR

        ensurePreinstalledReposAndX11(prefixDir)

        val envMap = buildEnvMap(safeDir, prefixDir, prefixBin, prefixLib)
        val launch = resolveOfficialShellLaunch(prefixBin)
        val env = envMap.entries.map { "${it.key}=${it.value}" }.toTypedArray()

        val session = TerminalSession(
            launch.executable,
            safeDir.absolutePath,
            launch.args,
            env,
            DevicePerformanceProfile.terminalTranscriptRows,
            sessionClient
        )
        val label = customName ?: "${launch.displayName} ${sessionCounter++}"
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

    private fun buildEnvMap(
        safeDir: File,
        prefixDir: File,
        prefixBin: File,
        prefixLib: File
    ): LinkedHashMap<String, String> {
        val homeDir = TermuxConstants.TERMUX_HOME_DIR.apply { mkdirs() }
        val hasBash = File(prefixBin, "bash").exists()
        val tmpDir = if (hasBash) {
            TermuxConstants.TERMUX_TMP_PREFIX_DIR.apply { mkdirs() }
        } else {
            appContext.cacheDir
        }

        val isFailSafe = !hasBash && !File(prefixBin, "sh").exists()
        val envClient = TermuxShellEnvironmentClient()
        val baseEnv = runCatching {
            envClient.buildEnvironment(appContext, isFailSafe, safeDir.absolutePath)
        }.getOrElse { emptyArray() }

        val envMap = linkedMapOf<String, String>()
        baseEnv.forEach { entry ->
            val idx = entry.indexOf('=')
            if (idx > 0) {
                envMap[entry.substring(0, idx)] = entry.substring(idx + 1)
            }
        }
        envMap["TERM"] = "xterm-256color"
        envMap["COLORTERM"] = "truecolor"
        envMap["LANG"] = "en_US.UTF-8"
        envMap["HOME"] = homeDir.absolutePath
        envMap["PREFIX"] = prefixDir.absolutePath
        if (hasBash) {
            envMap["SHELL"] = File(prefixBin, "bash").absolutePath
        }
        envMap["TMPDIR"] = tmpDir.absolutePath
        envMap["PWD"] = safeDir.absolutePath
        envMap["PATH"] = "${prefixBin.absolutePath}:${homeDir.absolutePath}/.local/bin:/system/bin:/system/xbin:/sbin:/vendor/bin"
        if (prefixLib.isDirectory) {
            envMap["LD_LIBRARY_PATH"] = prefixLib.absolutePath
        }
        val terminfoDir = File(prefixDir, "share/terminfo")
        envMap["TERMINFO"] = terminfoDir.absolutePath
        envMap["TERMINFO_DIRS"] = terminfoDir.absolutePath
        val certFile = File(prefixDir, "etc/tls/cert.pem").absolutePath
        envMap["SSL_CERT_FILE"] = certFile
        envMap["SSL_CERT_DIR"] = File(prefixDir, "etc/tls/certs").absolutePath
        envMap["CURL_CA_BUNDLE"] = certFile
        envMap["GIT_SSL_CAINFO"] = certFile
        envMap["REQUESTS_CA_BUNDLE"] = certFile
        envMap["NODE_EXTRA_CA_CERTS"] = certFile
        envMap["PS1"] = "RonIDE$ "
        envMap["INPUTRC"] = File(prefixDir, "etc/inputrc").absolutePath
        envMap["MANPATH"] = File(prefixDir, "share/man").absolutePath
        envMap["PKG_CONFIG_PATH"] = "${File(prefixDir, "lib/pkgconfig").absolutePath}:${File(prefixDir, "share/pkgconfig").absolutePath}"
        envMap["XDG_CONFIG_HOME"] = File(homeDir, ".config").absolutePath
        envMap["XDG_DATA_HOME"] = File(homeDir, ".local/share").absolutePath
        envMap["XDG_CACHE_HOME"] = File(homeDir, ".cache").absolutePath
        envMap["XDG_RUNTIME_DIR"] = tmpDir.absolutePath
        val activeDisplayNum = com.termux.x11.TermuxX11Manager.getInstance().activeDisplayNumber
        envMap["DISPLAY"] = "127.0.0.1:$activeDisplayNum"
        envMap["GDK_BACKEND"] = "x11"
        envMap["QT_QPA_PLATFORM"] = "xcb"
        envMap["SDL_VIDEODRIVER"] = "x11"
        envMap["LIBGL_ALWAYS_SOFTWARE"] = "1"
        val aptConf = File(prefixDir, "etc/apt/apt.conf.d/99-ronide.conf")
        if (aptConf.exists()) {
            envMap["APT_CONFIG"] = aptConf.absolutePath
        }
        envMap["DPKG_ADMINDIR"] = File(prefixDir, "var/lib/dpkg").absolutePath
        envMap.remove("LD_PRELOAD")
        return envMap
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
            val carriedCommands = pendingCommands.remove(oldId)
            runCatching { active.finishIfRunning() }
            sessionsMap.remove(oldId)
            _sessionList.update { it.filterNot { m -> m.id == oldId } }
            val created = createSession(workingDir, oldTitle)
            if (!carriedCommands.isNullOrEmpty()) {
                pendingCommands.getOrPut(created.mHandle) { mutableListOf() }.addAll(carriedCommands)
            }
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
        if (session.pid > 0 && session.isRunning) {
            session.write(text)
        } else if (session.pid == 0) {
            pendingCommands.getOrPut(session.mHandle) { mutableListOf() }.add(text)
        }
    }

    fun runCommandInActiveSession(command: String, fallbackWorkingDir: File) {
        val session = ensureDefaultSession(fallbackWorkingDir)
        val line = if (command.endsWith("\n")) command else "$command\n"
        if (session.pid > 0 && session.isRunning) {
            session.write(line)
        } else if (session.pid == 0) {
            pendingCommands.getOrPut(session.mHandle) { mutableListOf() }.add(line)
        }
    }

    /**
     * Runs `apt update && apt upgrade -y && apt install -y tur-repo && apt update` once on first
     * terminal open, keeping official `termux-main` as the main repository while installing `tur-repo`
     * cleanly as a secondary repository via APT.
     */
    fun runFirstOpenAptUpgradeIfNeeded(workingDir: File) {
        if (!firstOpenUpgradeChecked.compareAndSet(false, true)) return
        val prefs = appContext.getSharedPreferences("ronide_terminal_prefs", Context.MODE_PRIVATE)
        val key = "first_open_apt_upgrade_done_v3"
        if (prefs.getBoolean(key, false)) return
        prefs.edit().putBoolean(key, true).apply()
        runCommandInActiveSession("apt update && apt upgrade -y && apt install -y tur-repo && apt update", workingDir)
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
        cm?.setPrimaryClip(ClipData.newPlainText("Termux Output", text))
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

    private data class ShellLaunch(
        val executable: String,
        val args: Array<String>,
        val displayName: String
    )

    private fun resolveOfficialShellLaunch(prefixBin: File): ShellLaunch {
        val bashFile = File(prefixBin, "bash")
        if (bashFile.exists()) {
            return ShellLaunch(
                executable = bashFile.absolutePath,
                args = arrayOf("-bash"),
                displayName = "bash"
            )
        }
        val shFile = File(prefixBin, "sh")
        if (shFile.exists()) {
            return ShellLaunch(
                executable = shFile.absolutePath,
                args = arrayOf("-sh"),
                displayName = "sh"
            )
        }
        return ShellLaunch("/system/bin/sh", arrayOf("-sh"), "sh")
    }

    /**
     * Ensures official APT/dpkg configuration, pre-installed `tur-repo` & `x11-repo`,
     * and the `$PREFIX/bin/termux-x11` CLI exist without overriding any official Termux commands.
     */
    fun ensurePreinstalledReposAndX11(prefixDir: File) {
        if (!prefixDir.exists()) return
        runCatching {
            RonTermuxBridge.ensureOfficialAptConfig(prefixDir)

            val binDir = File(prefixDir, "bin").apply { mkdirs() }
            val x11Bin = File(binDir, "termux-x11")
            val x11Script = """
                |#!${prefixDir.absolutePath}/bin/bash
                |DISP="0"
                |CMD="SHOW"
                |EXTRA=""
                |XSTARTUP=""
                |while [ "${'$'}#" -gt 0 ]; do
                |  case "${'$'}1" in
                |    :[0-9]*) DISP="${'$'}{1#:}" ;;
                |    --list|-l) CMD="LIST" ;;
                |    --stop) CMD="STOP" ;;
                |    --start|--background) CMD="START" ;;
                |    --show) CMD="SHOW" ;;
                |    --resize) shift; EXTRA="${'$'}{1/x/ }"; CMD="RESIZE" ;;
                |    -xstartup) shift; XSTARTUP="${'$'}1" ;;
                |  esac
                |  shift
                |done
                |if [ "${'$'}CMD" = "LIST" ]; then
                |  REQ="LIST"
                |elif [ -n "${'$'}EXTRA" ]; then
                |  REQ="${'$'}CMD ${'$'}DISP ${'$'}EXTRA"
                |else
                |  REQ="${'$'}CMD ${'$'}DISP"
                |fi
                |if exec 3<>/dev/tcp/127.0.0.1/6099 2>/dev/null; then
                |  printf '%s\n' "${'$'}REQ" >&3
                |  IFS= read -r RESP <&3
                |  exec 3>&- 3<&-
                |  echo "${'$'}RESP"
                |else
                |  echo "termux-x11: DISPLAY=127.0.0.1:${'$'}DISP"
                |fi
                |export DISPLAY="127.0.0.1:${'$'}DISP"
                |if [ -n "${'$'}XSTARTUP" ]; then
                |  eval "${'$'}XSTARTUP"
                |fi
                |""".trimMargin()
            if (!x11Bin.exists() || x11Bin.readText() != x11Script) {
                x11Bin.writeText(x11Script)
                x11Bin.setExecutable(true, false)
            }
        }
    }
}
