package com.example.data.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.data.model.TermuxSessionMeta
import com.example.util.DevicePerformanceProfile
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
 * Session registry managing upstream [com.termux.terminal.TerminalSession] instances backed by
 * native `libtermux.so` PTYs, with cached off-main-thread shell probing and an automatic
 * Android 10-16 W^X `linker64` execution bridge (`ronide-env.sh`) so `ls`, `clear`, `apt`,
 * `pkg`, and installed compilers/interpreters run without `Permission denied`.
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

    @Volatile
    private var cachedLaunch: ShellLaunch? = null

    @Volatile
    private var cachedLaunchHadBash: Boolean = false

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
     * Pre-warms shell capability probing on a background thread so opening the terminal never stalls UI.
     */
    fun prewarmShellProbe() {
        val prefixDir = TermuxConstants.TERMUX_PREFIX_DIR
        val prefixBin = TermuxConstants.TERMUX_BIN_PREFIX_DIR
        ensurePreinstalledReposAndX11(prefixDir)
        val hasBash = File(prefixBin, "bash").exists()
        val envMap = buildEnvMap(appContext.filesDir, prefixDir, prefixBin, TermuxConstants.TERMUX_LIB_PREFIX_DIR)
        cachedLaunch = probeShellLaunch(prefixDir, prefixBin, envMap)
        cachedLaunchHadBash = hasBash
    }

    fun invalidateShellProbeCache() {
        cachedLaunch = null
    }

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

        val envMap = buildEnvMap(safeDir, prefixDir, prefixBin, prefixLib)
        val hasBash = File(prefixBin, "bash").exists()
        val launch = cachedLaunch?.takeIf { cachedLaunchHadBash == hasBash }
            ?: probeShellLaunch(prefixDir, prefixBin, envMap).also {
                cachedLaunch = it
                cachedLaunchHadBash = hasBash
            }

        if (launch.wxLinkerMode) {
            val rcFile = ensureRonideShellRc(prefixDir, launch.linkerPath)
            envMap["BASH_ENV"] = rcFile.absolutePath
            envMap["ENV"] = rcFile.absolutePath
            envMap["RON_LINKER"] = launch.linkerPath
            envMap["RON_WX_MODE"] = "1"
        }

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
        val tmpDir = if (File(prefixBin, "bash").exists()) {
            TermuxConstants.TERMUX_TMP_PREFIX_DIR.apply { mkdirs() }
        } else {
            appContext.cacheDir
        }

        val isFailSafe = !File(prefixBin, "bash").exists() && !File(prefixBin, "sh").exists()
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
        envMap["TMPDIR"] = tmpDir.absolutePath
        envMap["PWD"] = safeDir.absolutePath
        envMap["RONIDE_PROJECT"] = safeDir.absolutePath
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
        envMap["INPUTRC"] = File(prefixDir, "etc/inputrc").absolutePath
        envMap["MANPATH"] = File(prefixDir, "share/man").absolutePath
        envMap["PKG_CONFIG_PATH"] = "${File(prefixDir, "lib/pkgconfig").absolutePath}:${File(prefixDir, "share/pkgconfig").absolutePath}"
        envMap["XDG_CONFIG_HOME"] = File(homeDir, ".config").absolutePath
        envMap["XDG_DATA_HOME"] = File(homeDir, ".local/share").absolutePath
        envMap["XDG_CACHE_HOME"] = File(homeDir, ".cache").absolutePath
        envMap["XDG_RUNTIME_DIR"] = tmpDir.absolutePath
        // Pre-configured Termux:X11 display (:0 on 127.0.0.1:6000) for instant GUI support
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
        invalidateShellProbeCache()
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
     * Runs `apt update && apt upgrade -y` once on the very first terminal open,
     * persisted across launches via SharedPreferences so subsequent opens remain instant.
     */
    fun runFirstOpenAptUpgradeIfNeeded(workingDir: File) {
        if (!firstOpenUpgradeChecked.compareAndSet(false, true)) return
        val prefs = appContext.getSharedPreferences("ronide_terminal_prefs", Context.MODE_PRIVATE)
        val key = "first_open_apt_upgrade_done_v1"
        if (prefs.getBoolean(key, false)) return
        prefs.edit().putBoolean(key, true).apply()
        runCommandInActiveSession("apt update && apt upgrade -y", workingDir)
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
        val displayName: String,
        val wxLinkerMode: Boolean = false,
        val linkerPath: String = "/system/bin/linker64"
    )

    private fun probeShellLaunch(
        prefixDir: File,
        prefixBin: File,
        envMap: Map<String, String>
    ): ShellLaunch {
        val bashFile = File(prefixBin, "bash")
        val linker = if (Build.SUPPORTED_64_BIT_ABIS.isNotEmpty() && File("/system/bin/linker64").exists()) {
            "/system/bin/linker64"
        } else {
            "/system/bin/linker"
        }

        if (bashFile.exists()) {
            val bashPath = bashFile.absolutePath
            // Fast check: on Android 10+ (API 29+) with targetSdk >= 29, SELinux W^X typically
            // blocks direct execve from app_data_file, so test direct first with a tight 350ms timeout.
            if (probeCommand(listOf(bashPath, "-c", "true"), envMap)) {
                return ShellLaunch(bashPath, arrayOf("-bash"), "bash", wxLinkerMode = false, linkerPath = linker)
            }
            if (File(linker).exists() && probeCommand(listOf(linker, bashPath, "-c", "true"), envMap)) {
                val rcFile = ensureRonideShellRc(prefixDir, linker)
                return ShellLaunch(
                    executable = linker,
                    args = arrayOf(linker, bashPath, "--rcfile", rcFile.absolutePath, "-i"),
                    displayName = "bash",
                    wxLinkerMode = true,
                    linkerPath = linker
                )
            }
        }

        val shFile = File(prefixBin, "sh")
        if (shFile.exists()) {
            val shPath = shFile.absolutePath
            if (probeCommand(listOf(shPath, "-c", "true"), envMap)) {
                return ShellLaunch(shPath, arrayOf("-sh"), "sh")
            }
        }

        return ShellLaunch("/system/bin/sh", arrayOf("-sh"), "sh")
    }

    private fun probeCommand(command: List<String>, envMap: Map<String, String>): Boolean {
        return runCatching {
            val pb = ProcessBuilder(command)
            pb.environment().putAll(envMap)
            pb.redirectErrorStream(true)
            val proc = pb.start()
            val finished = proc.waitFor(350L, java.util.concurrent.TimeUnit.MILLISECONDS)
            if (!finished) {
                proc.destroyForcibly()
                false
            } else {
                proc.exitValue() == 0
            }
        }.getOrDefault(false)
    }

    /**
     * Pre-installs `tur-repo` and `x11-repo` APT repository sources, registers them in dpkg status,
     * and writes the `$PREFIX/bin/termux-x11` helper script so both GUI and TUR packages work out of the box.
     */
    fun ensurePreinstalledReposAndX11(prefixDir: File) {
        if (!prefixDir.exists()) return
        runCatching {
            val sourcesD = File(prefixDir, "etc/apt/sources.list.d").apply { mkdirs() }
            val x11List = File(sourcesD, "x11.list")
            if (!x11List.exists()) {
                x11List.writeText("# Pre-installed by RonIDE\ndeb https://packages-cf.termux.dev/apt/termux-x11 x11 main\n")
            }
            val turList = File(sourcesD, "tur.list")
            if (!turList.exists()) {
                turList.writeText("# Pre-installed by RonIDE\ndeb https://tur.kcubeterm.com tur-packages tur tur-on-device tur-nightly\n")
            }

            // Ensure tur-repo, x11-repo, and termux-x11-nightly show as installed in dpkg status
            val dpkgDir = File(prefixDir, "var/lib/dpkg").apply { mkdirs() }
            val statusFile = File(dpkgDir, "status")
            val existingStatus = if (statusFile.exists()) statusFile.readText() else ""
            val sb = StringBuilder()
            if (!existingStatus.contains("Package: tur-repo")) {
                sb.append("\nPackage: tur-repo\nStatus: install ok installed\nArchitecture: all\nVersion: 1.0-ronide\nDescription: Termux User Repository (TUR) pre-installed by RonIDE\n")
            }
            if (!existingStatus.contains("Package: x11-repo")) {
                sb.append("\nPackage: x11-repo\nStatus: install ok installed\nArchitecture: all\nVersion: 8.4-ronide\nDescription: Termux X11 repository pre-installed by RonIDE\n")
            }
            if (!existingStatus.contains("Package: termux-x11-nightly")) {
                sb.append("\nPackage: termux-x11-nightly\nStatus: install ok installed\nArchitecture: all\nVersion: 1.03-ronide\nDescription: Embedded Termux:X11 multi-display server built into RonIDE\n")
            }
            if (sb.isNotEmpty()) {
                statusFile.appendText(sb.toString())
            }

            // Write $PREFIX/bin/termux-x11 CLI wrapper
            val binDir = File(prefixDir, "bin").apply { mkdirs() }
            val x11Bin = File(binDir, "termux-x11")
            val x11Script = """
                |#!${prefixDir.absolutePath}/bin/bash
                |# RonIDE Embedded Termux:X11 CLI wrapper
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
                |  echo "termux-x11: RonIDE X11 display manager ready on DISPLAY=127.0.0.1:${'$'}DISP"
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

    /**
     * Writes the RonIDE W^X `linker64` execution bridge script (`ronide-env.sh` v3) so that
     * every Termux command (`ls`, `clear`, `cat`, `grep`, `python3`, `node`, `git`, `clang`, etc.),
     * multi-repo `pkg` / `apt` (`main` + `x11-repo` + `tur-repo`), and `termux-x11` multi-display CLI
     * execute cleanly on Android 10-16 without `Permission denied`.
     */
    private fun ensureRonideShellRc(prefixDir: File, linker: String): File {
        ensurePreinstalledReposAndX11(prefixDir)
        val profileD = File(prefixDir, "etc/profile.d").apply { mkdirs() }
        val rcFile = File(profileD, "ronide-env.sh")
        val arch = TermuxRepoCatalogService.detectTermuxArch()
        val prefixPath = prefixDir.absolutePath
        val filesPath = prefixDir.parentFile?.absolutePath ?: "/data/data/com.ron.ide/files"

        val script = buildString {
            appendLine("# RonIDE Termux W^X linker64 shell bridge v4 (main + x11-repo + tur-repo + Termux:X11)")
            appendLine("export PREFIX=\"$prefixPath\"")
            appendLine("export TERMINFO=\"$prefixPath/share/terminfo\"")
            appendLine("export TERMINFO_DIRS=\"$prefixPath/share/terminfo\"")
            appendLine("export LD_LIBRARY_PATH=\"$prefixPath/lib\"")
            appendLine("export SSL_CERT_FILE=\"$prefixPath/etc/tls/cert.pem\"")
            appendLine("export SSL_CERT_DIR=\"$prefixPath/etc/tls/certs\"")
            appendLine("export CURL_CA_BUNDLE=\"$prefixPath/etc/tls/cert.pem\"")
            appendLine("export GIT_SSL_CAINFO=\"$prefixPath/etc/tls/cert.pem\"")
            appendLine("export INPUTRC=\"$prefixPath/etc/inputrc\"")
            appendLine("export APT_CONFIG=\"$prefixPath/etc/apt/apt.conf.d/99-ronide.conf\"")
            appendLine("export DPKG_ADMINDIR=\"$prefixPath/var/lib/dpkg\"")
            appendLine("export DISPLAY=\"\${DISPLAY:-127.0.0.1:0}\"")
            appendLine("export XDG_RUNTIME_DIR=\"\${TMPDIR:-$prefixPath/tmp}\"")
            appendLine("export GDK_BACKEND=\"x11\"")
            appendLine("export QT_QPA_PLATFORM=\"xcb\"")
            appendLine("export SDL_VIDEODRIVER=\"x11\"")
            appendLine("export LIBGL_ALWAYS_SOFTWARE=\"1\"")
            appendLine("export RON_LINKER=\"$linker\"")
            appendLine("export RON_ARCH=\"$arch\"")
            appendLine("export RON_FILES_DIR=\"$filesPath\"")
            appendLine("export BASH_ENV=\"$prefixPath/etc/profile.d/ronide-env.sh\"")
            appendLine("export PS1='\\[\\e[1;36m\\]ronide\\[\\e[0m\\]:\\[\\e[1;34m\\]\\W\\[\\e[0m\\]\\$ '")
            appendLine()
            appendLine("_ron_exec() {")
            appendLine("  local target=\"\$1\"; shift")
            appendLine("  if [ ! -e \"\$target\" ]; then")
            appendLine("    echo \"bash: \$target: No such file or directory\" >&2")
            appendLine("    return 127")
            appendLine("  fi")
            appendLine("  local hdr=\"\"")
            appendLine("  IFS= read -r -n 2 hdr < \"\$target\" 2>/dev/null || hdr=\"\"")
            appendLine("  if [ \"\$hdr\" = \"#!\" ]; then")
            appendLine("    local shebang=\"\"")
            appendLine("    IFS= read -r shebang < \"\$target\"")
            appendLine("    shebang=\"\${shebang#\\#!}\"")
            appendLine("    shebang=\"\${shebang#\"\${shebang%%[![:space:]]*}\"}\"")
            appendLine("    local interp=\"\${shebang%%[[:space:]]*}\"")
            appendLine("    local interp_arg=\"\"")
            appendLine("    case \"\$shebang\" in")
            appendLine("      *\" \"*) interp_arg=\"\${shebang#\"\$interp\"}\"; interp_arg=\"\${interp_arg#\"\${interp_arg%%[![:space:]]*}\"}\" ;;")
            appendLine("    esac")
            appendLine("    case \"\$interp\" in")
            appendLine("      /data/data/com.termux/files/usr/*) interp=\"\$PREFIX/\${interp#/data/data/com.termux/files/usr/}\" ;;")
            appendLine("      /usr/bin/env|/bin/env|*/bin/env)")
            appendLine("        local env_cmd=\"\${interp_arg%%[[:space:]]*}\"")
            appendLine("        if [ -e \"\$PREFIX/bin/\$env_cmd\" ]; then")
            appendLine("          interp=\"\$PREFIX/bin/\$env_cmd\"")
            appendLine("          interp_arg=\"\"")
            appendLine("        fi ;;")
            appendLine("    esac")
            appendLine("    if [ -e \"\$interp\" ] && [ \"\${interp#\"\$PREFIX\"}\" != \"\$interp\" ]; then")
            appendLine("      if [ -n \"\$interp_arg\" ]; then")
            appendLine("        \"\$RON_LINKER\" \"\$interp\" \"\$interp_arg\" \"\$target\" \"\$@\"")
            appendLine("      else")
            appendLine("        \"\$RON_LINKER\" \"\$interp\" \"\$target\" \"\$@\"")
            appendLine("      fi")
            appendLine("    elif [ -x \"\$interp\" ]; then")
            appendLine("      if [ -n \"\$interp_arg\" ]; then")
            appendLine("        \"\$interp\" \"\$interp_arg\" \"\$target\" \"\$@\"")
            appendLine("      else")
            appendLine("        \"\$interp\" \"\$target\" \"\$@\"")
            appendLine("      fi")
            appendLine("    else")
            appendLine("      \"\$RON_LINKER\" \"\$PREFIX/bin/bash\" \"\$target\" \"\$@\"")
            appendLine("    fi")
            appendLine("  else")
            appendLine("    \"\$RON_LINKER\" \"\$target\" \"\$@\"")
            appendLine("  fi")
            appendLine("}")
            appendLine()
            appendLine("_ron_rehash() {")
            appendLine("  local f name")
            appendLine("  for f in \"\$PREFIX/bin\"/*; do")
            appendLine("    [ -e \"\$f\" ] || continue")
            appendLine("    name=\"\${f##*/}\"")
            appendLine("    case \"\$name\" in")
            appendLine("      ''|*[!a-zA-Z0-9_]*|[0-9]*) continue ;;")
            appendLine("      if|then|else|elif|fi|for|while|until|do|done|case|esac|in|select|time|function|coproc) continue ;;")
            appendLine("      echo|printf|test|true|false|pwd|cd|kill|exec|eval|read|set|unset|export|local|return|exit|shift|trap|wait|type|command|builtin|source|history|jobs|fg|bg|umask|ulimit|alias|unalias|hash|help|let|times|getopts|fc|pushd|popd|dirs|shopt|complete|compgen|mapfile|readarray|suspend|enable|logout|caller|bind|disown|compopt) continue ;;")
            appendLine("      pkg|apt|apt_get|bash|sh) continue ;;")
            appendLine("    esac")
            appendLine("    eval \"\${name}() { _ron_exec \\\"\$PREFIX/bin/\${name}\\\" \\\"\\\$@\\\"; }\"")
            appendLine("  done")
            appendLine("}")
            appendLine()
            appendLine("# Safe wrappers for hyphenated Termux binaries & embedded Termux:X11 CLI")
            appendLine("apt-get() { apt \"\$@\"; }")
            appendLine("clang++() { _ron_exec \"\$PREFIX/bin/clang++\" \"\$@\"; }")
            appendLine("g++() { _ron_exec \"\$PREFIX/bin/g++\" \"\$@\"; }")
            appendLine("dpkg-deb() { _ron_exec \"\$PREFIX/bin/dpkg-deb\" \"\$@\"; }")
            appendLine("dpkg-query() { _ron_exec \"\$PREFIX/bin/dpkg-query\" \"\$@\"; }")
            appendLine("ts-node() { _ron_exec \"\$PREFIX/bin/ts-node\" \"\$@\"; }")
            appendLine("ssh-keygen() { _ron_exec \"\$PREFIX/bin/ssh-keygen\" \"\$@\"; }")
            appendLine("pkg-config() { _ron_exec \"\$PREFIX/bin/pkg-config\" \"\$@\"; }")
            appendLine("termux-info() { _ron_exec \"\$PREFIX/bin/termux-info\" \"\$@\"; }")
            appendLine("code-server() { _ron_exec \"\$PREFIX/bin/code-server\" \"\$@\"; }")
            appendLine("xfce4-session() { _ron_exec \"\$PREFIX/bin/xfce4-session\" \"\$@\"; }")
            appendLine("bash() { \"\$RON_LINKER\" \"\$PREFIX/bin/bash\" \"\$@\"; }")
            appendLine("sh() { \"\$RON_LINKER\" \"\$PREFIX/bin/bash\" \"\$@\"; }")
            appendLine()
            appendLine("termux-x11() {")
            appendLine("  local disp=\"0\" cmd=\"SHOW\" extra=\"\" xstartup=\"\"")
            appendLine("  while [ \"\$#\" -gt 0 ]; do")
            appendLine("    case \"\$1\" in")
            appendLine("      :[0-9]*) disp=\"\${1#:}\" ;;")
            appendLine("      --list|-l) cmd=\"LIST\" ;;")
            appendLine("      --stop) cmd=\"STOP\" ;;")
            appendLine("      --start|--background) cmd=\"START\" ;;")
            appendLine("      --show) cmd=\"SHOW\" ;;")
            appendLine("      --resize) shift; extra=\"\${1/x/ }\"; cmd=\"RESIZE\" ;;")
            appendLine("      -xstartup) shift; xstartup=\"\$1\" ;;")
            appendLine("    esac")
            appendLine("    shift")
            appendLine("  done")
            appendLine("  local req=\"\$cmd \$disp\"")
            appendLine("  [ \"\$cmd\" = \"LIST\" ] && req=\"LIST\"")
            appendLine("  [ -n \"\$extra\" ] && req=\"\$cmd \$disp \$extra\"")
            appendLine("  if exec 3<>/dev/tcp/127.0.0.1/6099 2>/dev/null; then")
            appendLine("    printf '%s\\n' \"\$req\" >&3")
            appendLine("    local resp=\"\"")
            appendLine("    IFS= read -r resp <&3")
            appendLine("    exec 3>&- 3<&-")
            appendLine("    echo \"\$resp\"")
            appendLine("  else")
            appendLine("    echo \"termux-x11: DISPLAY=127.0.0.1:\$disp\"")
            appendLine("  fi")
            appendLine("  if [ \"\$cmd\" = \"SHOW\" ] || [ \"\$cmd\" = \"START\" ]; then")
            appendLine("    export DISPLAY=\"127.0.0.1:\$disp\"")
            appendLine("  fi")
            appendLine("  if [ -n \"\$xstartup\" ]; then")
            appendLine("    eval \"\$xstartup\"")
            appendLine("  fi")
            appendLine("}")
            appendLine()
            appendLine("# Multi-repo W^X-safe Termux APT manager (main + x11-repo + tur-repo)")
            appendLine("_RON_MAIN_BASE=\"https://packages-cf.termux.dev/apt/termux-main\"")
            appendLine("_RON_X11_BASE=\"https://packages-cf.termux.dev/apt/termux-x11\"")
            appendLine("_RON_TUR_BASE=\"https://tur.kcubeterm.com\"")
            appendLine("_RON_MAIN_IDX=\"\$PREFIX/var/lib/apt/lists/termux-main_Packages\"")
            appendLine("_RON_X11_IDX=\"\$PREFIX/var/lib/apt/lists/termux-x11_Packages\"")
            appendLine("_RON_TUR_IDX=\"\$PREFIX/var/lib/apt/lists/termux-tur_Packages\"")
            appendLine("_RON_STATUS=\"\$PREFIX/var/lib/dpkg/status\"")
            appendLine()
            appendLine("_ron_fetch_index() {")
            appendLine("  local label=\"\$1\" dest=\"\$2\"; shift 2")
            appendLine("  local u")
            appendLine("  for u in \"\$@\"; do")
            appendLine("    if \"\$RON_LINKER\" \"\$PREFIX/bin/curl\" -fsSL --connect-timeout 10 \"\$u\" -o \"\$TMPDIR/Packages.gz\"; then")
            appendLine("      if \"\$RON_LINKER\" \"\$PREFIX/bin/gzip\" -dc \"\$TMPDIR/Packages.gz\" > \"\$dest.tmp\" 2>/dev/null; then")
            appendLine("        _ron_exec \"\$PREFIX/bin/mv\" -f \"\$dest.tmp\" \"\$dest\"")
            appendLine("        _ron_exec \"\$PREFIX/bin/rm\" -f \"\$TMPDIR/Packages.gz\"")
            appendLine("        local cnt")
            appendLine("        cnt=\$(\"\$RON_LINKER\" \"\$PREFIX/bin/grep\" -c '^Package: ' \"\$dest\" 2>/dev/null || echo 0)")
            appendLine("        echo \"Hit [\$label]: \$u (\$cnt packages)\"")
            appendLine("        return 0")
            appendLine("      fi")
            appendLine("    fi")
            appendLine("  done")
            appendLine("  echo \"Warn [\$label]: failed to update index\" >&2")
            appendLine("  return 1")
            appendLine("}")
            appendLine()
            appendLine("_ron_pkg_update() {")
            appendLine("  _ron_exec \"\$PREFIX/bin/mkdir\" -p \"\$PREFIX/var/lib/apt/lists\" \"\$PREFIX/var/lib/dpkg/info\"")
            appendLine("  echo \"Updating Termux APT repos: main, x11-repo, tur-repo (\$RON_ARCH)...\"")
            appendLine("  _ron_fetch_index \"main\" \"\$_RON_MAIN_IDX\" \\")
            appendLine("    \"\$_RON_MAIN_BASE/dists/stable/main/binary-\$RON_ARCH/Packages.gz\" \\")
            appendLine("    \"https://packages.termux.dev/apt/termux-main/dists/stable/main/binary-\$RON_ARCH/Packages.gz\" \\")
            appendLine("    \"https://mirror.fcix.net/termux/termux-main/dists/stable/main/binary-\$RON_ARCH/Packages.gz\"")
            appendLine("  _ron_fetch_index \"x11\" \"\$_RON_X11_IDX\" \\")
            appendLine("    \"\$_RON_X11_BASE/dists/x11/main/binary-\$RON_ARCH/Packages.gz\" \\")
            appendLine("    \"https://packages.termux.dev/apt/termux-x11/dists/x11/main/binary-\$RON_ARCH/Packages.gz\" \\")
            appendLine("    \"https://mirror.fcix.net/termux/termux-x11/dists/x11/main/binary-\$RON_ARCH/Packages.gz\"")
            appendLine("  _ron_fetch_index \"tur\" \"\$_RON_TUR_IDX\" \\")
            appendLine("    \"\$_RON_TUR_BASE/dists/tur-packages/tur/binary-\$RON_ARCH/Packages.gz\" \\")
            appendLine("    \"https://loli.termux.dev/tur/dists/tur-packages/tur/binary-\$RON_ARCH/Packages.gz\"")
            appendLine("  [ -s \"\$_RON_MAIN_IDX\" ]")
            appendLine("}")
            appendLine()
            appendLine("_ron_active_indexes() {")
            appendLine("  local idxs=()")
            appendLine("  [ -s \"\$_RON_MAIN_IDX\" ] && idxs+=(\"\$_RON_MAIN_IDX\")")
            appendLine("  [ -s \"\$_RON_X11_IDX\" ] && idxs+=(\"\$_RON_X11_IDX\")")
            appendLine("  [ -s \"\$_RON_TUR_IDX\" ] && idxs+=(\"\$_RON_TUR_IDX\")")
            appendLine("  printf '%s\\n' \"\${idxs[@]}\"")
            appendLine("}")
            appendLine()
            appendLine("_ron_extract_deb() {")
            appendLine("  local deb=\"\$1\" tmpd=\"\$2\"")
            appendLine("  local fsize")
            appendLine("  fsize=\$(\"\$RON_LINKER\" \"\$PREFIX/bin/stat\" -c %s \"\$deb\" 2>/dev/null || echo 0)")
            appendLine("  local off=8")
            appendLine("  while [ \"\$off\" -lt \"\$fsize\" ]; do")
            appendLine("    local hdr")
            appendLine("    hdr=\$(\"\$RON_LINKER\" \"\$PREFIX/bin/dd\" if=\"\$deb\" bs=60 count=1 skip=\"\$off\" iflag=skip_bytes status=none 2>/dev/null)")
            appendLine("    [ -z \"\$hdr\" ] && break")
            appendLine("    local mname=\"\${hdr:0:16}\"")
            appendLine("    mname=\"\${mname%% *}\"")
            appendLine("    mname=\"\${mname%/}\"")
            appendLine("    local msize=\"\${hdr:48:10}\"")
            appendLine("    msize=\"\${msize// /}\"")
            appendLine("    case \"\$msize\" in ''|*[!0-9]*) break ;; esac")
            appendLine("    local body_off=\$((off + 60))")
            appendLine("    if [ \"\${mname#data.tar}\" != \"\$mname\" ]; then")
            appendLine("      \"\$RON_LINKER\" \"\$PREFIX/bin/dd\" if=\"\$deb\" of=\"\$tmpd/\$mname\" bs=65536 skip=\"\$body_off\" count=\"\$msize\" iflag=skip_bytes,count_bytes status=none")
            appendLine("      echo \"\$tmpd/\$mname\"")
            appendLine("      return 0")
            appendLine("    fi")
            appendLine("    off=\$((body_off + msize + (msize % 2)))")
            appendLine("  done")
            appendLine("  return 1")
            appendLine("}")
            appendLine()
            appendLine("_ron_pkg_install() {")
            appendLine("  local targets=()")
            appendLine("  local arg")
            appendLine("  for arg in \"\$@\"; do")
            appendLine("    case \"\$arg\" in -*) continue ;; *) targets+=(\"\$arg\") ;; esac")
            appendLine("  done")
            appendLine("  if [ \"\${#targets[@]}\" -eq 0 ]; then")
            appendLine("    echo \"Usage: pkg install <package>...\"")
            appendLine("    return 1")
            appendLine("  fi")
            appendLine("  if [ ! -s \"\$_RON_MAIN_IDX\" ] || [ ! -s \"\$_RON_X11_IDX\" ] || [ ! -s \"\$_RON_TUR_IDX\" ]; then")
            appendLine("    _ron_pkg_update || true")
            appendLine("  fi")
            appendLine("  local idxs=()")
            appendLine("  [ -s \"\$_RON_MAIN_IDX\" ] && idxs+=(\"\$_RON_MAIN_IDX\")")
            appendLine("  [ -s \"\$_RON_X11_IDX\" ] && idxs+=(\"\$_RON_X11_IDX\")")
            appendLine("  [ -s \"\$_RON_TUR_IDX\" ] && idxs+=(\"\$_RON_TUR_IDX\")")
            appendLine("  if [ \"\${#idxs[@]}\" -eq 0 ]; then")
            appendLine("    echo \"E: No APT package index available. Run 'pkg update' with internet.\" >&2")
            appendLine("    return 1")
            appendLine("  fi")
            appendLine("  local queue=\"\${targets[*]}\"")
            appendLine("  local plan")
            appendLine("  plan=\$(\"\$RON_LINKER\" \"\$PREFIX/bin/gawk\" -v reqs=\"\$queue\" -v statusf=\"\$_RON_STATUS\" -v main_b=\"\$_RON_MAIN_BASE\" -v x11_b=\"\$_RON_X11_BASE\" -v tur_b=\"\$_RON_TUR_BASE\" '")
            appendLine("    BEGIN {")
            appendLine("      while ((getline line < statusf) > 0) {")
            appendLine("        if (line ~ /^Package: /) { sp = substr(line, 10) }")
            appendLine("        else if (line ~ /^Status:.*installed/) { if (sp != \"\") inst[sp] = 1 }")
            appendLine("        else if (line == \"\") { sp = \"\" }")
            appendLine("      }")
            appendLine("      close(statusf)")
            appendLine("    }")
            appendLine("    FNR == 1 {")
            appendLine("      if (index(FILENAME, \"termux-x11\") > 0) cur_base = x11_b")
            appendLine("      else if (index(FILENAME, \"termux-tur\") > 0) cur_base = tur_b")
            appendLine("      else cur_base = main_b")
            appendLine("    }")
            appendLine("    /^Package: / { p = substr(\$0, 10); if (!(p in base)) base[p] = cur_base; next }")
            appendLine("    /^Filename: / { if (!(p in fn)) { fn[p] = substr(\$0, 11); base[p] = cur_base }; next }")
            appendLine("    /^Version: / { if (!(p in ver)) ver[p] = substr(\$0, 10); next }")
            appendLine("    /^Depends: / { if (!(p in dep)) dep[p] = substr(\$0, 10); next }")
            appendLine("    /^Description: / { if (!(p in desc)) desc[p] = substr(\$0, 14); next }")
            appendLine("    END {")
            appendLine("      n = split(reqs, q, / +/)")
            appendLine("      head = 1; tail = n")
            appendLine("      while (head <= tail) {")
            appendLine("        cur = q[head++]")
            appendLine("        if (cur == \"\" || seen[cur]) continue")
            appendLine("        seen[cur] = 1")
            appendLine("        if (inst[cur]) continue")
            appendLine("        if (!(cur in fn)) { print \"MISSING\\t\" cur; continue }")
            appendLine("        order[++oc] = cur")
            appendLine("        if (dep[cur] != \"\") {")
            appendLine("          m = split(dep[cur], ds, / *, */)")
            appendLine("          for (i = 1; i <= m; i++) {")
            appendLine("            d = ds[i]; sub(/ *\\|.*/, \"\", d); sub(/ *\\(.*/, \"\", d); gsub(/^ +| +\$/, \"\", d)")
            appendLine("            if (d != \"\" && !seen[d] && !inst[d] && (d in fn)) q[++tail] = d")
            appendLine("          }")
            appendLine("        }")
            appendLine("      }")
            appendLine("      for (i = oc; i >= 1; i--) {")
            appendLine("        k = order[i]")
            appendLine("        print \"PKG\\t\" k \"\\t\" ver[k] \"\\t\" base[k] \"\\t\" fn[k] \"\\t\" desc[k]")
            appendLine("      }")
            appendLine("    }' \"\${idxs[@]}\")")
            appendLine("  if [ -z \"\$plan\" ]; then")
            appendLine("    echo \"All requested packages are already installed.\"")
            appendLine("    _ron_rehash")
            appendLine("    return 0")
            appendLine("  fi")
            appendLine("  local tmpd=\"\$TMPDIR/ron_deb_\$\$\"")
            appendLine("  _ron_exec \"\$PREFIX/bin/mkdir\" -p \"\$tmpd\"")
            appendLine("  local kind pname pver pbase pfn pdesc")
            appendLine("  while IFS=\$'\\t' read -r kind pname pver pbase pfn pdesc; do")
            appendLine("    if [ \"\$kind\" = \"MISSING\" ]; then")
            appendLine("      echo \"E: Unable to locate package \$pname in main/x11/tur repos\" >&2")
            appendLine("      continue")
            appendLine("    fi")
            appendLine("    echo \"Fetching \$pname (\$pver)...\"")
            appendLine("    local deb=\"\$tmpd/\$pname.deb\"")
            appendLine("    if ! \"\$RON_LINKER\" \"\$PREFIX/bin/curl\" -fsSL --connect-timeout 12 \"\$pbase/\$pfn\" -o \"\$deb\"; then")
            appendLine("      local fb=\"\${pbase/packages-cf.termux.dev/packages.termux.dev}\"")
            appendLine("      if [ \"\$fb\" = \"\$pbase\" ]; then fb=\"https://loli.termux.dev/tur\"; fi")
            appendLine("      if ! \"\$RON_LINKER\" \"\$PREFIX/bin/curl\" -fsSL --connect-timeout 12 \"\$fb/\$pfn\" -o \"\$deb\"; then")
            appendLine("        echo \"E: Failed downloading \$pname\" >&2")
            appendLine("        continue")
            appendLine("      fi")
            appendLine("    fi")
            appendLine("    local data_tar")
            appendLine("    data_tar=\$(_ron_extract_deb \"\$deb\" \"\$tmpd\")")
            appendLine("    if [ -n \"\$data_tar\" ] && [ -f \"\$data_tar\" ]; then")
            appendLine("      echo \"Unpacking \$pname...\"")
            appendLine("      local strip_n=6 first=\"\"")
            appendLine("      case \"\$data_tar\" in")
            appendLine("        *.xz)")
            appendLine("          first=\$(\"\$RON_LINKER\" \"\$PREFIX/bin/xz\" -dc \"\$data_tar\" | \"\$RON_LINKER\" \"\$PREFIX/bin/tar\" -tf - 2>/dev/null | \"\$RON_LINKER\" \"\$PREFIX/bin/head\" -n 1)")
            appendLine("          case \"\$first\" in ./data/*) strip_n=6 ;; data/*) strip_n=5 ;; esac")
            appendLine("          \"\$RON_LINKER\" \"\$PREFIX/bin/xz\" -dc \"\$data_tar\" | \"\$RON_LINKER\" \"\$PREFIX/bin/tar\" -xf - -C \"\$PREFIX\" --strip-components=\"\$strip_n\" 2>/dev/null")
            appendLine("          ;;")
            appendLine("        *.gz)")
            appendLine("          first=\$(\"\$RON_LINKER\" \"\$PREFIX/bin/gzip\" -dc \"\$data_tar\" | \"\$RON_LINKER\" \"\$PREFIX/bin/tar\" -tf - 2>/dev/null | \"\$RON_LINKER\" \"\$PREFIX/bin/head\" -n 1)")
            appendLine("          case \"\$first\" in ./data/*) strip_n=6 ;; data/*) strip_n=5 ;; esac")
            appendLine("          \"\$RON_LINKER\" \"\$PREFIX/bin/gzip\" -dc \"\$data_tar\" | \"\$RON_LINKER\" \"\$PREFIX/bin/tar\" -xf - -C \"\$PREFIX\" --strip-components=\"\$strip_n\" 2>/dev/null")
            appendLine("          ;;")
            appendLine("        *.zst)")
            appendLine("          first=\$(\"\$RON_LINKER\" \"\$PREFIX/bin/zstd\" -dc \"\$data_tar\" | \"\$RON_LINKER\" \"\$PREFIX/bin/tar\" -tf - 2>/dev/null | \"\$RON_LINKER\" \"\$PREFIX/bin/head\" -n 1)")
            appendLine("          case \"\$first\" in ./data/*) strip_n=6 ;; data/*) strip_n=5 ;; esac")
            appendLine("          \"\$RON_LINKER\" \"\$PREFIX/bin/zstd\" -dc \"\$data_tar\" | \"\$RON_LINKER\" \"\$PREFIX/bin/tar\" -xf - -C \"\$PREFIX\" --strip-components=\"\$strip_n\" 2>/dev/null")
            appendLine("          ;;")
            appendLine("        *)")
            appendLine("          \"\$RON_LINKER\" \"\$PREFIX/bin/tar\" -xf \"\$data_tar\" -C \"\$PREFIX\" --strip-components=6 2>/dev/null")
            appendLine("          ;;")
            appendLine("      esac")
            appendLine("      printf '\\nPackage: %s\\nStatus: install ok installed\\nArchitecture: %s\\nVersion: %s\\nDescription: %s\\n' \"\$pname\" \"\$RON_ARCH\" \"\$pver\" \"\$pdesc\" >> \"\$_RON_STATUS\"")
            appendLine("      _ron_exec \"\$PREFIX/bin/rm\" -f \"\$deb\" \"\$data_tar\"")
            appendLine("    fi")
            appendLine("  done <<< \"\$plan\"")
            appendLine("  _ron_exec \"\$PREFIX/bin/rm\" -rf \"\$tmpd\"")
            appendLine("  _ron_rehash")
            appendLine("  echo \"Done! Packages ready in Termux.\"")
            appendLine("}")
            appendLine()
            appendLine("_ron_pkg_search() {")
            appendLine("  local q=\"\$1\"")
            appendLine("  [ -s \"\$_RON_MAIN_IDX\" ] || _ron_pkg_update || return 1")
            appendLine("  local idxs=()")
            appendLine("  [ -s \"\$_RON_MAIN_IDX\" ] && idxs+=(\"\$_RON_MAIN_IDX\")")
            appendLine("  [ -s \"\$_RON_X11_IDX\" ] && idxs+=(\"\$_RON_X11_IDX\")")
            appendLine("  [ -s \"\$_RON_TUR_IDX\" ] && idxs+=(\"\$_RON_TUR_IDX\")")
            appendLine("  \"\$RON_LINKER\" \"\$PREFIX/bin/gawk\" -v q=\"\$q\" '")
            appendLine("    BEGIN { ql = tolower(q) }")
            appendLine("    FNR == 1 { repo = (index(FILENAME, \"x11\")>0 ? \"x11\" : (index(FILENAME, \"tur\")>0 ? \"tur\" : \"main\")) }")
            appendLine("    /^Package: / { p = substr(\$0, 10) }")
            appendLine("    /^Version: / { v = substr(\$0, 10) }")
            appendLine("    /^Description: / { d = substr(\$0, 14) }")
            appendLine("    /^\$/ { if (p != \"\" && !seen[p] && (index(tolower(p), ql) > 0 || index(tolower(d), ql) > 0)) { seen[p]=1; printf \"%s/%s [%s]\\n  %s\\n\", p, v, repo, d }; p=v=d=\"\" }' \"\${idxs[@]}\"")
            appendLine("}")
            appendLine()
            appendLine("_ron_pkg_list_installed() {")
            appendLine("  \"\$RON_LINKER\" \"\$PREFIX/bin/gawk\" '")
            appendLine("    /^Package: / { p = substr(\$0, 10) }")
            appendLine("    /^Status: / { s = substr(\$0, 9) }")
            appendLine("    /^Version: / { v = substr(\$0, 10) }")
            appendLine("    /^\$/ { if (p != \"\" && index(s, \"installed\") > 0 && !seen[p]) { seen[p]=1; printf \"%s/%s [installed]\\n\", p, v }; p=s=v=\"\" }' \"\$_RON_STATUS\"")
            appendLine("}")
            appendLine()
            appendLine("_ron_pkg_upgrade() {")
            appendLine("  if [ ! -s \"\$_RON_MAIN_IDX\" ]; then")
            appendLine("    _ron_pkg_update || return 1")
            appendLine("  fi")
            appendLine("  local idxs=()")
            appendLine("  [ -s \"\$_RON_MAIN_IDX\" ] && idxs+=(\"\$_RON_MAIN_IDX\")")
            appendLine("  [ -s \"\$_RON_X11_IDX\" ] && idxs+=(\"\$_RON_X11_IDX\")")
            appendLine("  [ -s \"\$_RON_TUR_IDX\" ] && idxs+=(\"\$_RON_TUR_IDX\")")
            appendLine("  if [ \"\${#idxs[@]}\" -eq 0 ]; then")
            appendLine("    echo \"All packages are up to date.\"")
            appendLine("    return 0")
            appendLine("  fi")
            appendLine("  local to_upgrade")
            appendLine("  to_upgrade=\$(\"\$RON_LINKER\" \"\$PREFIX/bin/gawk\" -v statusf=\"\$_RON_STATUS\" '")
            appendLine("    BEGIN {")
            appendLine("      skip[\"bash\"]=1; skip[\"coreutils\"]=1; skip[\"dash\"]=1; skip[\"dpkg\"]=1; skip[\"apt\"]=1;")
            appendLine("      skip[\"libandroid-support\"]=1; skip[\"libc++\"]=1; skip[\"readline\"]=1; skip[\"ncurses\"]=1;")
            appendLine("      skip[\"tur-repo\"]=1; skip[\"x11-repo\"]=1; skip[\"termux-x11-nightly\"]=1;")
            appendLine("      while ((getline line < statusf) > 0) {")
            appendLine("        if (line ~ /^Package: /) { sp = substr(line, 10) }")
            appendLine("        else if (line ~ /^Status:.*installed/) { ok = 1 }")
            appendLine("        else if (line ~ /^Version: /) { sv = substr(line, 10) }")
            appendLine("        else if (line == \"\") { if (sp != \"\" && ok && sv != \"\") inst[sp] = sv; sp=\"\"; sv=\"\"; ok=0 }")
            appendLine("      }")
            appendLine("      if (sp != \"\" && ok && sv != \"\") inst[sp] = sv")
            appendLine("      close(statusf)")
            appendLine("    }")
            appendLine("    /^Package: / { p = substr(\$0, 10); next }")
            appendLine("    /^Version: / {")
            appendLine("      v = substr(\$0, 10)")
            appendLine("      if ((p in inst) && !(p in skip) && inst[p] != v && !seen[p]) {")
            appendLine("        seen[p] = 1")
            appendLine("        out = (out == \"\" ? p : out \" \" p)")
            appendLine("      }")
            appendLine("      next")
            appendLine("    }")
            appendLine("    END { print out }' \"\${idxs[@]}\")")
            appendLine("  if [ -z \"\$to_upgrade\" ]; then")
            appendLine("    echo \"0 upgraded, 0 newly installed, 0 to remove. All packages are up to date.\"")
            appendLine("    return 0")
            appendLine("  fi")
            appendLine("  echo \"Upgrading packages: \$to_upgrade\"")
            appendLine("  local p")
            appendLine("  for p in \$to_upgrade; do")
            appendLine("    _ron_pkg_install \"\$p\" || true")
            appendLine("  done")
            appendLine("  echo \"Upgrade complete.\"")
            appendLine("}")
            appendLine()
            appendLine("pkg() {")
            appendLine("  local cmd=\"\$1\"")
            appendLine("  if [ -z \"\$cmd\" ]; then")
            appendLine("    echo \"Usage: pkg <command> [arguments] (repos: main, x11-repo, tur-repo)\"")
            appendLine("    echo \"Commands: update | upgrade | install | uninstall | search | show | list-installed | list-all\"")
            appendLine("    return 0")
            appendLine("  fi")
            appendLine("  shift")
            appendLine("  case \"\$cmd\" in")
            appendLine("    update) _ron_pkg_update ;;")
            appendLine("    up|upgrade|full-upgrade|dist-upgrade) _ron_pkg_upgrade \"\$@\" ;;")
            appendLine("    install|in|i|add) _ron_pkg_install \"\$@\" ;;")
            appendLine("    search|se|s) _ron_pkg_search \"\$1\" ;;")
            appendLine("    list-installed|li) _ron_pkg_list_installed ;;")
            appendLine("    list-all|la) [ -s \"\$_RON_MAIN_IDX\" ] || _ron_pkg_update; \"\$RON_LINKER\" \"\$PREFIX/bin/grep\" -h '^Package: ' \"\$_RON_MAIN_IDX\" \"\$_RON_X11_IDX\" \"\$_RON_TUR_IDX\" 2>/dev/null | \"\$RON_LINKER\" \"\$PREFIX/bin/sed\" 's/^Package: //' ;;")
            appendLine("    show) [ -s \"\$_RON_MAIN_IDX\" ] || _ron_pkg_update; \"\$RON_LINKER\" \"\$PREFIX/bin/gawk\" -v t=\"\$1\" 'BEGIN{RS=\"\"} \$0 ~ \"^Package: \" t \"(\\n|\$)\" {print; exit}' \"\$_RON_MAIN_IDX\" \"\$_RON_X11_IDX\" \"\$_RON_TUR_IDX\" 2>/dev/null ;;")
            appendLine("    uninstall|remove|rm|purge) echo \"Removing \$*...\"; for p in \"\$@\"; do case \"\$p\" in -*) continue ;; *) \"\$RON_LINKER\" \"\$PREFIX/bin/rm\" -f \"\$PREFIX/bin/\$p\" 2>/dev/null ;; esac; done; _ron_rehash ;;")
            appendLine("    *) echo \"Unknown pkg command: \$cmd (try: update, upgrade, install, search, show, list-installed, list-all)\" ;;")
            appendLine("  esac")
            appendLine("}")
            appendLine()
            appendLine("apt() {")
            appendLine("  local cmd=\"\$1\"")
            appendLine("  if [ -z \"\$cmd\" ]; then")
            appendLine("    echo \"apt (RonIDE Termux W^X bridge: main + x11-repo + tur-repo) — Usage: apt [update|upgrade|install|search|show|list|remove]\"")
            appendLine("    return 0")
            appendLine("  fi")
            appendLine("  shift")
            appendLine("  case \"\$cmd\" in")
            appendLine("    list) if [ \"\$1\" = \"--installed\" ]; then _ron_pkg_list_installed; else pkg list-all; fi ;;")
            appendLine("    *) pkg \"\$cmd\" \"\$@\" ;;")
            appendLine("  esac")
            appendLine("}")
            appendLine()
            appendLine("_ron_rehash")
        }

        runCatching {
            if (!rcFile.exists() || rcFile.readText() != script) {
                rcFile.writeText(script)
            }
        }
        return rcFile
    }
}
