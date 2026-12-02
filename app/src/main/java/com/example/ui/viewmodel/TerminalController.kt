package com.example.ui.viewmodel

import com.example.data.model.CodeLanguage
import com.example.data.model.TerminalLine
import com.example.data.model.TerminalLineType
import com.example.data.model.TerminalSession
import com.example.data.repository.ProjectFileRepository
import com.example.data.terminal.LinuxTerminalEngine
import com.example.data.terminal.MultiLanguageRunner
import com.example.data.terminal.RunnerRuntimeSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class TerminalController(
    private val fileRepo: ProjectFileRepository,
    private val uiState: MutableStateFlow<IdeUiState>,
    private val scope: CoroutineScope,
    private val onRefreshWorkspace: suspend () -> Unit,
    private val onOpenFile: (String) -> Unit,
    private val onToast: (String) -> Unit
) {
    private val shellEngine = LinuxTerminalEngine()
    private val codeRunner = MultiLanguageRunner()
    private var lineIdSeq = 1L
    private var sessionCounter = 1

    fun ensureDefaultSession(projectId: String) {
        if (uiState.value.terminal.sessions.isEmpty()) {
            createSession(projectId)
        }
    }

    fun createSession(projectId: String) {
        val projectDir = fileRepo.getProjectDir(projectId)
        val id = UUID.randomUUID().toString().take(8)
        val num = sessionCounter++
        val welcomeLines = listOf(
            TerminalLine(lineIdSeq++, "\u001B[36mRonIDE Linux Shell\u001B[0m — Android /system/bin/sh + 20-Language Polyglot Runner", TerminalLineType.SYSTEM),
            TerminalLine(lineIdSeq++, "Type \u001B[32mhelp\u001B[0m for commands, \u001B[33mneofetch\u001B[0m for sysinfo, or \u001B[32mrun <file>\u001B[0m / \u001B[32mpython main.py\u001B[0m / \u001B[32mg++ main.cpp\u001B[0m.", TerminalLineType.SYSTEM)
        )
        val session = TerminalSession(
            id = id,
            title = "sh-$num",
            workingDirPath = projectDir.absolutePath,
            lines = welcomeLines
        )
        uiState.update { s ->
            s.copy(
                terminal = s.terminal.copy(
                    sessions = s.terminal.sessions + session,
                    activeSessionId = id
                )
            )
        }
    }

    fun selectSession(sessionId: String) {
        uiState.update { s -> s.copy(terminal = s.terminal.copy(activeSessionId = sessionId)) }
    }

    fun closeSession(sessionId: String, activeProjectId: String?) {
        shellEngine.interruptSession(sessionId)
        val remaining = uiState.value.terminal.sessions.filterNot { it.id == sessionId }
        if (remaining.isEmpty() && activeProjectId != null) {
            uiState.update { s -> s.copy(terminal = s.terminal.copy(sessions = emptyList(), activeSessionId = null)) }
            createSession(activeProjectId)
        } else {
            val nextActive = if (uiState.value.terminal.activeSessionId == sessionId) {
                remaining.lastOrNull()?.id
            } else uiState.value.terminal.activeSessionId
            uiState.update { s -> s.copy(terminal = s.terminal.copy(sessions = remaining, activeSessionId = nextActive)) }
        }
    }

    fun clearActiveSession() {
        val activeId = uiState.value.terminal.activeSession?.id ?: return
        updateSession(activeId) { it.copy(lines = emptyList()) }
    }

    fun interruptActiveSession() {
        val active = uiState.value.terminal.activeSession ?: return
        val killed = shellEngine.interruptSession(active.id)
        appendLine(active.id, if (killed) "^C (Process terminated)" else "^C", TerminalLineType.STDERR)
        updateSession(active.id) { it.copy(isRunning = false) }
    }

    fun updateRunnerStdin(stdin: String) {
        uiState.update { s -> s.copy(terminal = s.terminal.copy(runnerStdin = stdin)) }
    }

    fun updateCustomRunnerUrl(url: String) {
        uiState.update { s -> s.copy(terminal = s.terminal.copy(customRunnerUrl = url)) }
    }

    fun executeCommand(rawCommand: String) {
        val state = uiState.value
        val projectId = state.activeProject?.id ?: return
        ensureDefaultSession(projectId)
        val session = uiState.value.terminal.activeSession ?: return
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return

        // If a process is already running, forward input as stdin
        if (session.isRunning) {
            shellEngine.sendStdin(session.id, cmd)
            appendLine(session.id, "> $cmd", TerminalLineType.PROMPT)
            return
        }

        val homeDir = fileRepo.getProjectDir(projectId)
        val cwd = File(session.workingDirPath).takeIf { it.exists() && it.isDirectory } ?: homeDir
        val relLabel = cwd.absolutePath.removePrefix(homeDir.absolutePath).ifEmpty { "~" }.let {
            if (it == "~") "~" else "~$it"
        }

        appendLine(session.id, "ron@ronide:$relLabel \$ $cmd", TerminalLineType.PROMPT)
        updateSession(session.id) {
            it.copy(commandHistory = (it.commandHistory + cmd).takeLast(120))
        }

        // Fast local UI built-ins
        if (cmd == "clear" || cmd == "cls") {
            clearActiveSession()
            return
        }
        if (cmd == "help") {
            appendLine(session.id, HELP_TEXT, TerminalLineType.SYSTEM)
            return
        }
        if (cmd == "history") {
            val hist = session.commandHistory.mapIndexed { idx, c -> "${(idx + 1).toString().padStart(3)}  $c" }.joinToString("\n")
            appendLine(session.id, hist.ifEmpty { "(no history yet)" }, TerminalLineType.STDOUT)
            return
        }
        if (cmd == "exit") {
            closeSession(session.id, projectId)
            return
        }
        if (cmd.startsWith("edit ") || cmd.startsWith("open ") || cmd.startsWith("code ")) {
            val arg = cmd.substringAfter(' ').trim()
            val target = File(cwd, arg).canonicalFile
            val rel = runCatching { target.relativeTo(homeDir).path.replace(File.separatorChar, '/') }.getOrNull()
            if (rel != null && target.exists() && target.isFile) {
                onOpenFile(rel)
            } else {
                appendLine(session.id, "open: '$arg' not found in project", TerminalLineType.STDERR)
            }
            return
        }

        // Check polyglot code runner commands: `run <file>`, `python <file>`, `node <file>`, `g++ <file>`, `java <file>`, etc.
        val tokens = cmd.split(Regex("\\s+"))
        val head = tokens.first().lowercase()
        val langOverride = COMMAND_TO_LANGUAGE[head]

        if (head == "run" || langOverride != null) {
            scope.launch {
                handlePolyglotShellCommand(session.id, head, tokens.drop(1), langOverride, cwd, homeDir)
            }
            return
        }

        // Otherwise execute natively in Android Linux `/system/bin/sh`
        scope.launch {
            updateSession(session.id) { it.copy(isRunning = true) }
            val result = shellEngine.executeShellCommand(
                sessionId = session.id,
                command = cmd,
                workingDir = cwd,
                homeDir = homeDir,
                envVars = session.envVars
            )
            if (result.stdout.isNotEmpty()) {
                appendLine(session.id, result.stdout, TerminalLineType.STDOUT)
            }
            if (result.stderr.isNotEmpty()) {
                appendLine(session.id, result.stderr, TerminalLineType.STDERR)
            }
            if (result.exitCode != 0 && result.stderr.isEmpty()) {
                appendLine(session.id, "[exit code ${result.exitCode}]", TerminalLineType.STDERR)
            }
            updateSession(session.id) {
                it.copy(
                    workingDirPath = result.newWorkingDir,
                    envVars = result.updatedEnv,
                    isRunning = false
                )
            }
            onRefreshWorkspace()
        }
    }

    private suspend fun handlePolyglotShellCommand(
        sessionId: String,
        cmdName: String,
        args: List<String>,
        langOverride: CodeLanguage?,
        cwd: File,
        homeDir: File
    ) {
        updateSession(sessionId) { it.copy(isRunning = true) }

        // Inline eval mode: `python -c "print(2+2)"` or `node -e "console.log(1+1)"`
        if (langOverride != null && args.size >= 2 && (args[0] == "-c" || args[0] == "-e")) {
            val inlineCode = args.drop(1).joinToString(" ").trim('"', '\'')
            val spec = MultiLanguageRunner.specFor(langOverride)
            val result = codeRunner.runCode(
                language = langOverride,
                fileName = spec?.defaultFileName ?: "inline",
                code = inlineCode,
                stdin = uiState.value.terminal.runnerStdin,
                workingDir = cwd,
                customPistonUrl = uiState.value.terminal.customRunnerUrl
            )
            emitRunResultToSession(sessionId, result)
            updateSession(sessionId) { it.copy(isRunning = false) }
            return
        }

        // Resolve file from argument or currently active editor tab
        val fileArg = args.firstOrNull { !it.startsWith("-") }
        val resolvedFile: File?
        val fileName: String
        val codeText: String
        val detectedLang: CodeLanguage

        if (fileArg != null) {
            resolvedFile = File(cwd, fileArg).takeIf { it.exists() && it.isFile }
                ?: File(homeDir, fileArg).takeIf { it.exists() && it.isFile }
            if (resolvedFile == null) {
                appendLine(sessionId, "$cmdName: cannot open '$fileArg': No such file", TerminalLineType.STDERR)
                updateSession(sessionId) { it.copy(isRunning = false) }
                return
            }
            fileName = resolvedFile.name
            codeText = resolvedFile.readText()
            detectedLang = langOverride ?: CodeLanguage.fromFileName(fileName)
        } else {
            val activeTab = uiState.value.activeTab
            if (activeTab == null) {
                appendLine(sessionId, "Usage: $cmdName <filename>  (or open a file in the editor first)", TerminalLineType.STDERR)
                updateSession(sessionId) { it.copy(isRunning = false) }
                return
            }
            fileName = activeTab.name
            codeText = activeTab.content.text
            detectedLang = langOverride ?: activeTab.language
        }

        appendLine(sessionId, "\u001B[36m▶ Running $fileName (${detectedLang.displayName})...\u001B[0m", TerminalLineType.SYSTEM)
        val result = codeRunner.runCode(
            language = detectedLang,
            fileName = fileName,
            code = codeText,
            stdin = uiState.value.terminal.runnerStdin,
            workingDir = cwd,
            customPistonUrl = uiState.value.terminal.customRunnerUrl
        )
        emitRunResultToSession(sessionId, result)
        uiState.update { s -> s.copy(terminal = s.terminal.copy(lastCodeRunResult = result)) }
        updateSession(sessionId) { it.copy(isRunning = false) }
        onRefreshWorkspace()
    }

    fun runCodeFile(
        language: CodeLanguage,
        fileName: String,
        code: String,
        projectId: String
    ) {
        scope.launch {
            uiState.update { s -> s.copy(terminal = s.terminal.copy(isCodeRunning = true)) }
            val dir = fileRepo.getProjectDir(projectId)
            val result = codeRunner.runCode(
                language = language,
                fileName = fileName,
                code = code,
                stdin = uiState.value.terminal.runnerStdin,
                workingDir = dir,
                customPistonUrl = uiState.value.terminal.customRunnerUrl
            )
            uiState.update { s ->
                s.copy(
                    terminal = s.terminal.copy(
                        isCodeRunning = false,
                        lastCodeRunResult = result
                    )
                )
            }
            // Mirror execution summary into active shell session if open
            uiState.value.terminal.activeSession?.id?.let { sid ->
                appendLine(sid, "\u001B[36m▶ Run $fileName (${result.runtimeLabel})\u001B[0m", TerminalLineType.SYSTEM)
                emitRunResultToSession(sid, result)
            }
            onRefreshWorkspace()
        }
    }

    fun createStarterScript(projectId: String, spec: RunnerRuntimeSpec) {
        scope.launch {
            val baseName = spec.defaultFileName
            val existing = fileRepo.listAllRelativeFiles(projectId)
            val finalPath = if (baseName !in existing) baseName else {
                val stem = baseName.substringBeforeLast('.')
                val ext = baseName.substringAfterLast('.', "")
                var idx = 2
                var candidate = "${stem}_$idx.$ext"
                while (candidate in existing) {
                    idx++
                    candidate = "${stem}_$idx.$ext"
                }
                candidate
            }
            fileRepo.writeFile(projectId, finalPath, spec.starterCode)
            onRefreshWorkspace()
            onOpenFile(finalPath)
            onToast("Created $finalPath (${spec.label})")
        }
    }

    private fun emitRunResultToSession(sessionId: String, result: com.example.data.model.CodeRunResult) {
        if (result.stdout.isNotEmpty()) {
            appendLine(sessionId, result.stdout.trimEnd('\n'), TerminalLineType.STDOUT)
        }
        if (result.stderr.isNotEmpty()) {
            appendLine(sessionId, result.stderr.trimEnd('\n'), TerminalLineType.STDERR)
        }
        val statusType = if (result.exitCode == 0) TerminalLineType.SUCCESS else TerminalLineType.STDERR
        appendLine(
            sessionId,
            "✓ ${result.runtimeLabel} • exit ${result.exitCode} • ${result.durationMs}ms",
            statusType
        )
    }

    private fun appendLine(sessionId: String, text: String, type: TerminalLineType) {
        val line = TerminalLine(lineIdSeq++, text, type)
        updateSession(sessionId) { s ->
            s.copy(lines = (s.lines + line).takeLast(450))
        }
    }

    private fun updateSession(sessionId: String, transform: (TerminalSession) -> TerminalSession) {
        uiState.update { state ->
            state.copy(
                terminal = state.terminal.copy(
                    sessions = state.terminal.sessions.map { if (it.id == sessionId) transform(it) else it }
                )
            )
        }
    }

    companion object {
        private val COMMAND_TO_LANGUAGE = mapOf(
            "python" to CodeLanguage.PYTHON,
            "python3" to CodeLanguage.PYTHON,
            "py" to CodeLanguage.PYTHON,
            "node" to CodeLanguage.JAVASCRIPT,
            "js" to CodeLanguage.JAVASCRIPT,
            "ts" to CodeLanguage.TYPESCRIPT,
            "ts-node" to CodeLanguage.TYPESCRIPT,
            "gcc" to CodeLanguage.C,
            "clang" to CodeLanguage.C,
            "g++" to CodeLanguage.CPP,
            "cpp" to CodeLanguage.CPP,
            "java" to CodeLanguage.JAVA,
            "javac" to CodeLanguage.JAVA,
            "kotlin" to CodeLanguage.KOTLIN,
            "kotlinc" to CodeLanguage.KOTLIN,
            "go" to CodeLanguage.GO,
            "rust" to CodeLanguage.RUST,
            "rustc" to CodeLanguage.RUST,
            "php" to CodeLanguage.PHP,
            "ruby" to CodeLanguage.RUBY,
            "lua" to CodeLanguage.LUA,
            "swift" to CodeLanguage.SWIFT,
            "dart" to CodeLanguage.DART,
            "csharp" to CodeLanguage.CSHARP,
            "dotnet" to CodeLanguage.CSHARP,
            "rscript" to CodeLanguage.R,
            "scala" to CodeLanguage.SCALA,
            "elixir" to CodeLanguage.ELIXIR,
            "sqlite" to CodeLanguage.SQL,
            "sql" to CodeLanguage.SQL
        )

        private val HELP_TEXT = """
\u001B[36mRonIDE Linux Shell & Polyglot Runner Commands:\u001B[0m
  \u001B[32mLinux OS (/system/bin/sh):\u001B[0m
    ls, cd, pwd, mkdir, touch, cp, mv, rm, cat, grep, find,
    head, tail, wc, sed, awk, stat, chmod, env, export, ps,
    df, uname -a, id, sh script.sh, pipes (|), &&, >
  \u001B[32mBuilt-in Tools:\u001B[0m
    neofetch         Show Android Linux kernel & device specs
    tree             Print workspace folder tree
    curl <url>       HTTP GET fetch right in terminal
    open <file>      Open file in RonIDE code editor
    history / clear  Command history / clear viewport
  \u001B[32mMulti-Language Run (20 Languages):\u001B[0m
    run [file]       Auto-detect language & compile/execute
    python main.py   Also: python -c "print(2**10)"
    node app.js      Also: node -e "console.log('hi')"
    ts, gcc, g++, java, kotlin, go, rust, php, ruby, lua,
    swift, dart, csharp, rscript, scala, elixir, sql
        """.trimIndent()
    }
}
