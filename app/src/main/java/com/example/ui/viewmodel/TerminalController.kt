package com.example.ui.viewmodel

import android.content.Context
import com.example.data.model.CodeLanguage
import com.example.data.model.WorkspaceOverlay
import com.example.data.repository.ProjectFileRepository
import com.example.data.terminal.MultiLanguageRunner
import com.example.data.terminal.RunnerRuntimeSpec
import com.example.data.terminal.TermuxExtensionPkg
import com.example.data.terminal.TermuxRepoCatalogService
import com.example.data.terminal.TermuxRuntimeRegistry
import com.example.data.terminal.TermuxSessionManager
import com.example.util.DevicePerformanceProfile
import com.termux.x11.TermuxX11Manager
import com.termux.x11.X11ProtocolTypes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Coordinates RonIDE's unmodified upstream Termux multi-session manager ([TermuxSessionManager]),
 * Termux `pkg`/`apt` package detection & installation ([TermuxRuntimeRegistry]),
 * and secondary optional cloud runner ([MultiLanguageRunner]).
 */
class TerminalController(
    private val appContext: Context,
    private val fileRepo: ProjectFileRepository,
    private val uiState: MutableStateFlow<IdeUiState>,
    private val scope: CoroutineScope,
    private val onRefreshWorkspace: suspend () -> Unit,
    private val onOpenFile: (String) -> Unit,
    private val onToast: (String) -> Unit
) {
    val sessionManager = TermuxSessionManager(
        appContext = appContext,
        onSessionOutputSettled = {
            scope.launch {
                refreshInstalledRuntimes()
                onRefreshWorkspace()
            }
        },
        onToast = onToast
    )

    private val codeRunner = MultiLanguageRunner()

    private data class SessionStateSlice(
        val sessions: List<com.example.data.model.TermuxSessionMeta>,
        val activeSessionId: String?,
        val ctrlSticky: Boolean,
        val altSticky: Boolean,
        val fontSizeSp: Int
    )

    private val x11HostListener = object : TermuxX11Manager.HostListener {
        override fun onDisplaysUpdated(
            displays: List<X11ProtocolTypes.DisplaySnapshot>,
            activeDisplayNumber: Int
        ) {
            val hasGui = displays.any { it.mappedWindows > 0 }
            val current = uiState.value.terminal
            if (current.x11Displays == displays &&
                current.activeX11DisplayNumber == activeDisplayNumber &&
                current.hasActiveX11Gui == hasGui
            ) {
                return
            }
            uiState.update { s ->
                val updatedOverlay = when (val cur = s.overlay) {
                    is WorkspaceOverlay.X11Display ->
                        if (displays.any { it.displayNumber == cur.displayNumber }) cur
                        else WorkspaceOverlay.X11Display(activeDisplayNumber)
                    else -> cur
                }
                s.copy(
                    overlay = updatedOverlay,
                    terminal = s.terminal.copy(
                        x11Displays = displays,
                        activeX11DisplayNumber = activeDisplayNumber,
                        hasActiveX11Gui = hasGui
                    )
                )
            }
        }

        override fun onGuiDisplayNeeded(displayNumber: Int) {
            uiState.update { s ->
                s.copy(
                    overlay = WorkspaceOverlay.X11Display(displayNumber),
                    terminal = s.terminal.copy(
                        activeX11DisplayNumber = displayNumber,
                        hasActiveX11Gui = true
                    )
                )
            }
        }
    }

    init {
        scope.launch {
            launch {
                combine(
                    sessionManager.sessionList,
                    sessionManager.activeSessionId,
                    sessionManager.ctrlSticky,
                    sessionManager.altSticky,
                    sessionManager.terminalFontSizeSp
                ) { sessions, activeId, ctrlSticky, altSticky, fontSizeSp ->
                    SessionStateSlice(sessions, activeId, ctrlSticky, altSticky, fontSizeSp)
                }
                    .distinctUntilChanged()
                    .flowOn(Dispatchers.Default)
                    .collect { slice ->
                        val cur = uiState.value.terminal
                        if (cur.sessions == slice.sessions &&
                            cur.activeSessionId == slice.activeSessionId &&
                            cur.ctrlSticky == slice.ctrlSticky &&
                            cur.altSticky == slice.altSticky &&
                            cur.fontSizeSp == slice.fontSizeSp
                        ) {
                            return@collect
                        }
                        uiState.update { s ->
                            s.copy(
                                terminal = s.terminal.copy(
                                    sessions = slice.sessions,
                                    activeSessionId = slice.activeSessionId,
                                    ctrlSticky = slice.ctrlSticky,
                                    altSticky = slice.altSticky,
                                    fontSizeSp = slice.fontSizeSp
                                )
                            )
                        }
                    }
            }
            launch(Dispatchers.IO) {
                // Defer shell/X11/catalog background startup until first-time setup completes
                if (com.example.data.terminal.IdeFirstTimeSetupRunner.needsInitialSetup(appContext)) {
                    return@launch
                }
                // Keep startup frames completely uncontended before background shell/X11/package setup
                delay(700)
                initializePostSetupServices()
            }
        }
    }

    @Volatile
    private var hasLoadedCatalogIntoState = false

    fun onFirstTimeSetupFinished() {
        scope.launch(Dispatchers.IO) {
            initializePostSetupServices()
        }
    }

    private suspend fun initializePostSetupServices() {
        sessionManager.prewarmShellProbe()
        val x11 = TermuxX11Manager.getInstance()
        x11.addHostListener(x11HostListener)
        x11.ensurePreSetupReady()

        // 1. Instantly hydrate Packages UI from previously saved internal storage (0 network)
        val savedCatalog = TermuxRepoCatalogService.loadSavedInternalCatalog(appContext)
        if (savedCatalog != null) {
            applyCatalogResult(savedCatalog)
        } else {
            refreshInstalledRuntimes()
        }

        // 2. Search/sync package repositories ONCE per app start in background & save internally
        syncOnceOnAppStartInternal()
    }

    private suspend fun syncOnceOnAppStartInternal() {
        val synced = TermuxRepoCatalogService.syncOnceOnAppStart(appContext)
        applyCatalogResult(synced)
    }

    private suspend fun applyCatalogResult(result: com.example.data.terminal.TermuxRepoSyncResult) {
        val detected = TermuxRuntimeRegistry.detectInstalledIds(
            appFilesDir = appContext.filesDir,
            packages = result.packages,
            installedDpkgNames = result.installedDpkgNames
        )
        hasLoadedCatalogIntoState = true
        uiState.update { s ->
            s.copy(
                terminal = s.terminal.copy(
                    repoPackages = result.packages,
                    isLoadingRepoCatalog = false,
                    repoSourceLabel = result.sourceLabel,
                    repoErrorMessage = result.errorMessage,
                    installedPackageIds = detected,
                    installingPackageIds = s.terminal.installingPackageIds - detected
                )
            )
        }
    }

    /**
     * Never re-searches or re-downloads when opening the Packages panel;
     * uses the internally saved data synced once on app start.
     */
    fun ensureRepoCatalogLoaded() {
        if (hasLoadedCatalogIntoState || uiState.value.terminal.isLoadingRepoCatalog) return
        scope.launch(Dispatchers.IO) {
            val saved = TermuxRepoCatalogService.loadSavedInternalCatalog(appContext)
            if (saved != null) {
                applyCatalogResult(saved)
            }
        }
    }

    fun syncTermuxRepoCatalog(forceRefresh: Boolean = false) {
        if (uiState.value.terminal.isLoadingRepoCatalog) return
        scope.launch {
            uiState.update { s ->
                s.copy(
                    terminal = s.terminal.copy(
                        isLoadingRepoCatalog = true,
                        repoErrorMessage = null
                    )
                )
            }
            val result = TermuxRepoCatalogService.loadCatalog(appContext, forceRefresh = forceRefresh)
            withContext(Dispatchers.IO) {
                applyCatalogResult(result)
            }
            if (forceRefresh) {
                if (result.fromNetwork) {
                    onToast("Synced ${result.totalRepoCount} Linux packages (${result.arch})")
                } else if (result.errorMessage != null) {
                    onToast("Offline: using ${result.sourceLabel}")
                }
            }
        }
    }

    fun refreshInstalledRuntimes() {
        scope.launch(Dispatchers.IO) {
            val currentPackages = uiState.value.terminal.repoPackages
            val dpkgInstalled = TermuxRepoCatalogService.readInstalledDpkgPackages()
            val detected = TermuxRuntimeRegistry.detectInstalledIds(
                appFilesDir = appContext.filesDir,
                packages = currentPackages,
                installedDpkgNames = dpkgInstalled
            )
            val cur = uiState.value.terminal
            val nextInstalling = cur.installingPackageIds - detected
            if (cur.installedPackageIds == detected && cur.installingPackageIds == nextInstalling) {
                return@launch
            }
            uiState.update { s ->
                s.copy(
                    terminal = s.terminal.copy(
                        installedPackageIds = detected,
                        installingPackageIds = s.terminal.installingPackageIds - detected
                    )
                )
            }
        }
    }

    fun ensureDefaultSession(projectId: String) {
        sessionManager.ensureDefaultSession(fileRepo.getProjectDir(projectId))
    }

    fun createSession(projectId: String) {
        sessionManager.createSession(fileRepo.getProjectDir(projectId))
    }

    fun selectSession(sessionId: String) {
        sessionManager.selectSession(sessionId)
    }

    fun restartActiveSession(projectId: String) {
        sessionManager.restartActiveSession(fileRepo.getProjectDir(projectId))
    }

    fun closeSession(sessionId: String, activeProjectId: String?) {
        val dir = activeProjectId?.let { fileRepo.getProjectDir(it) }
        sessionManager.closeSession(sessionId, dir)
    }

    fun runFirstOpenAptUpgradeIfNeeded(projectId: String) {
        sessionManager.runFirstOpenAptUpgradeIfNeeded(fileRepo.getProjectDir(projectId))
    }

    fun toggleBottomPanel(projectId: String, forceOpen: Boolean? = null, paneTab: Int? = null) {
        val currentOpen = uiState.value.terminal.isBottomPanelOpen
        val nextOpen = forceOpen ?: !currentOpen
        if (nextOpen) {
            ensureDefaultSession(projectId)
            runFirstOpenAptUpgradeIfNeeded(projectId)
        }
        uiState.update { s ->
            s.copy(
                terminal = s.terminal.copy(
                    isBottomPanelOpen = nextOpen,
                    activePaneTab = paneTab ?: s.terminal.activePaneTab
                )
            )
        }
    }

    fun setBottomPanelHeight(heightDp: Float) {
        uiState.update { s ->
            s.copy(terminal = s.terminal.copy(bottomPanelHeightDp = heightDp.coerceIn(170f, 520f)))
        }
    }

    fun setActivePaneTab(tab: Int) {
        uiState.update { s -> s.copy(terminal = s.terminal.copy(activePaneTab = tab.coerceIn(0, 1))) }
    }

    fun updateRunnerStdin(stdin: String) {
        uiState.update { s -> s.copy(terminal = s.terminal.copy(runnerStdin = stdin)) }
    }

    fun dismissMissingRuntimePrompt() {
        uiState.update { s -> s.copy(terminal = s.terminal.copy(missingRuntimePrompt = null)) }
    }

    /**
     * Primary Termux-first execution flow:
     * Checks if the language runtime is installed in Termux; if installed, executes directly inside
     * the live Termux PTY session. If not installed, prompts the user to install it via pkg/apt.
     */
    fun runFileInTermuxOrPrompt(
        language: CodeLanguage,
        fileName: String,
        relativePath: String,
        projectId: String
    ) {
        scope.launch {
            val pkg = TermuxRuntimeRegistry.packageForLanguage(language)
            if (pkg == null) {
                onToast("${language.displayName} is not directly runnable in Terminal")
                return@launch
            }

            val isInstalled = withContext(Dispatchers.IO) {
                val dpkgInstalled = TermuxRepoCatalogService.readInstalledDpkgPackages()
                TermuxRuntimeRegistry.isPackageInstalled(pkg, appContext.filesDir, dpkgInstalled)
            }

            if (isInstalled) {
                executeFileInTermuxSession(pkg, relativePath, projectId)
            } else {
                uiState.update { s ->
                    s.copy(
                        terminal = s.terminal.copy(
                            missingRuntimePrompt = MissingRuntimePrompt(
                                pkg = pkg,
                                fileName = fileName,
                                relativePath = relativePath,
                                language = language
                            )
                        )
                    )
                }
            }
        }
    }

    fun executeFileInTermuxSession(
        pkg: TermuxExtensionPkg,
        relativePath: String,
        projectId: String
    ) {
        val projectDir = fileRepo.getProjectDir(projectId)
        val targetFile = fileRepo.resolveProjectFile(projectId, relativePath) ?: File(projectDir, relativePath)
        val runCmd = TermuxRuntimeRegistry.buildRunCommand(pkg, targetFile) ?: return

        ensureDefaultSession(projectId)
        val isFullScreen = uiState.value.overlay is com.example.data.model.WorkspaceOverlay.Terminal
        if (!isFullScreen) {
            toggleBottomPanel(projectId, forceOpen = true, paneTab = 0)
        } else {
            setActivePaneTab(0)
        }
        sessionManager.runCommandInActiveSession(runCmd, projectDir)
    }

    /**
     * Installs a language runtime or developer tool inside the live Termux PTY session using `pkg`/`apt`.
     * Optionally chains executing [runAfterRelativePath] automatically once installation finishes.
     */
    fun installPackageInTermux(
        pkg: TermuxExtensionPkg,
        projectId: String,
        openPanel: Boolean = true,
        runAfterRelativePath: String? = null
    ) {
        val projectDir = fileRepo.getProjectDir(projectId)
        ensureDefaultSession(projectId)
        dismissMissingRuntimePrompt()

        uiState.update { s ->
            s.copy(
                terminal = s.terminal.copy(
                    installingPackageIds = s.terminal.installingPackageIds + pkg.id
                )
            )
        }

        val isFullScreen = uiState.value.overlay is com.example.data.model.WorkspaceOverlay.Terminal
        if (openPanel && !isFullScreen) {
            toggleBottomPanel(projectId, forceOpen = true, paneTab = 0)
        } else if (isFullScreen) {
            setActivePaneTab(0)
        }

        val fullCmd = if (runAfterRelativePath != null) {
            val targetFile = fileRepo.resolveProjectFile(projectId, runAfterRelativePath) ?: File(projectDir, runAfterRelativePath)
            val runCmd = TermuxRuntimeRegistry.buildRunCommand(pkg, targetFile)
            if (runCmd != null) "(${pkg.installCommand}) && ($runCmd)" else pkg.installCommand
        } else {
            pkg.installCommand
        }

        sessionManager.runCommandInActiveSession(fullCmd, projectDir)
        onToast("Running in Terminal: ${pkg.pkgName}")

        // Poll periodically in background to detect when the binary lands in $PREFIX/bin
        scope.launch {
            repeat(8) {
                delay(3500)
                refreshInstalledRuntimes()
            }
            uiState.update { s ->
                s.copy(terminal = s.terminal.copy(installingPackageIds = s.terminal.installingPackageIds - pkg.id))
            }
        }
    }

    fun uninstallPackageInTermux(pkg: TermuxExtensionPkg, projectId: String) {
        val projectDir = fileRepo.getProjectDir(projectId)
        ensureDefaultSession(projectId)
        val isFullScreen = uiState.value.overlay is com.example.data.model.WorkspaceOverlay.Terminal
        if (!isFullScreen) {
            toggleBottomPanel(projectId, forceOpen = true, paneTab = 0)
        }
        sessionManager.runCommandInActiveSession(pkg.uninstallCommand, projectDir)
        onToast("Uninstalling ${pkg.pkgName} in Terminal")
        scope.launch {
            delay(3000)
            refreshInstalledRuntimes()
        }
    }

    fun installCustomPackageInTermux(rawPackageNames: String, projectId: String) {
        val cleaned = rawPackageNames.trim()
        if (!Regex("^[a-zA-Z0-9._+-]+(\\s+[a-zA-Z0-9._+-]+)*$").matches(cleaned)) {
            onToast("Enter valid package names (e.g. python nodejs clang)")
            return
        }
        val projectDir = fileRepo.getProjectDir(projectId)
        ensureDefaultSession(projectId)
        val isFullScreen = uiState.value.overlay is com.example.data.model.WorkspaceOverlay.Terminal
        if (!isFullScreen) {
            toggleBottomPanel(projectId, forceOpen = true, paneTab = 0)
        }
        sessionManager.runCommandInActiveSession("apt install -y $cleaned || pkg install -y $cleaned", projectDir)
        onToast("Installing '$cleaned' in Terminal")
        scope.launch {
            repeat(6) {
                delay(4000)
                refreshInstalledRuntimes()
            }
        }
    }

    fun runPkgUpdateInTermux(projectId: String) {
        val projectDir = fileRepo.getProjectDir(projectId)
        ensureDefaultSession(projectId)
        val isFullScreen = uiState.value.overlay is com.example.data.model.WorkspaceOverlay.Terminal
        if (!isFullScreen) {
            toggleBottomPanel(projectId, forceOpen = true, paneTab = 0)
        }
        sessionManager.runCommandInActiveSession("apt update && apt upgrade -y", projectDir)
        onToast("Updating Linux package repositories")
    }

    /**
     * Secondary optional Wandbox / Cloud Fallback Runner (disabled by default in Settings).
     */
    fun runCodeFileInCloudFallback(
        language: CodeLanguage,
        fileName: String,
        code: String,
        projectId: String
    ) {
        if (!uiState.value.settings.enableCloudFallbackRunner) {
            onToast("Wandbox cloud runner is disabled by default. Enable it in Settings or install via Terminal.")
            return
        }
        scope.launch {
            dismissMissingRuntimePrompt()
            val isFullScreen = uiState.value.overlay is com.example.data.model.WorkspaceOverlay.Terminal
            if (!isFullScreen) {
                toggleBottomPanel(projectId, forceOpen = true, paneTab = 1)
            } else {
                setActivePaneTab(1)
            }
            uiState.update { s ->
                s.copy(
                    terminal = s.terminal.copy(
                        isCodeRunning = true,
                        activePaneTab = 1
                    )
                )
            }
            val dir = fileRepo.getProjectDir(projectId)
            val customUrl = uiState.value.settings.customRunnerUrl
            val result = codeRunner.runCode(
                language = language,
                fileName = fileName,
                code = code,
                stdin = uiState.value.terminal.runnerStdin,
                workingDir = dir,
                customPistonUrl = customUrl
            )
            uiState.update { s ->
                s.copy(
                    terminal = s.terminal.copy(
                        isCodeRunning = false,
                        lastCodeRunResult = result
                    )
                )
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

    fun openX11Display(displayNumber: Int? = null) {
        scope.launch(Dispatchers.IO) {
            val mgr = TermuxX11Manager.getInstance()
            mgr.ensurePreSetupReady()
            val target = displayNumber ?: mgr.activeDisplayNumber
            mgr.createOrGetDisplay(
                target,
                DevicePerformanceProfile.x11DefaultWidth,
                DevicePerformanceProfile.x11DefaultHeight
            )
            mgr.selectDisplay(target)
            uiState.update { s ->
                s.copy(
                    overlay = WorkspaceOverlay.X11Display(target),
                    terminal = s.terminal.copy(activeX11DisplayNumber = target)
                )
            }
        }
    }

    fun createNewX11Display() {
        scope.launch(Dispatchers.IO) {
            val mgr = TermuxX11Manager.getInstance()
            mgr.ensurePreSetupReady()
            val created = mgr.createNextDisplay()
            uiState.update { s ->
                s.copy(
                    overlay = WorkspaceOverlay.X11Display(created.displayNumber),
                    terminal = s.terminal.copy(activeX11DisplayNumber = created.displayNumber)
                )
            }
            onToast("Started X11 Display :${created.displayNumber} (DISPLAY=127.0.0.1:${created.displayNumber})")
        }
    }

    fun selectX11Display(displayNumber: Int) {
        scope.launch(Dispatchers.IO) {
            TermuxX11Manager.getInstance().selectDisplay(displayNumber)
            uiState.update { s ->
                s.copy(
                    overlay = if (s.overlay is WorkspaceOverlay.X11Display) {
                        WorkspaceOverlay.X11Display(displayNumber)
                    } else s.overlay,
                    terminal = s.terminal.copy(activeX11DisplayNumber = displayNumber)
                )
            }
        }
    }

    fun closeX11Display(displayNumber: Int) {
        scope.launch(Dispatchers.IO) {
            TermuxX11Manager.getInstance().stopDisplay(displayNumber)
            onToast("Closed X11 Display :$displayNumber")
        }
    }

    fun resizeX11Display(displayNumber: Int, width: Int, height: Int) {
        scope.launch(Dispatchers.IO) {
            TermuxX11Manager.getInstance().resizeDisplay(displayNumber, width, height)
        }
    }

    fun runCommandOnX11Display(displayNumber: Int, command: String, projectId: String) {
        val projectDir = fileRepo.getProjectDir(projectId)
        ensureDefaultSession(projectId)
        val wrapped = "export DISPLAY=127.0.0.1:$displayNumber && ($command) &"
        sessionManager.runCommandInActiveSession(wrapped, projectDir)
        onToast("Launched on DISPLAY=127.0.0.1:$displayNumber")
    }

    fun onCleared() {
        val x11 = TermuxX11Manager.getInstance()
        x11.removeHostListener(x11HostListener)
        x11.shutdownAll()
        sessionManager.destroyAll()
    }
}
