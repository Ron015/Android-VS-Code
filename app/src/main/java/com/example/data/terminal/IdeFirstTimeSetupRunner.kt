package com.example.data.terminal

import android.content.Context
import androidx.compose.runtime.Immutable
import com.termux.app.RonTermuxBridge
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import kotlin.coroutines.coroutineContext

@Immutable
data class AptDownloadSnapshot(
    val phaseIndex: Int = 1,
    val phaseTotal: Int = 4,
    val phaseLabel: String = "Updating package index...",
    val progressFraction: Float = 0.05f,
    val downloadedCount: Int = 0,
    val totalPackagesToProcess: Int = 0,
    val processedPackages: Int = 0,
    val totalDownloadSizeText: String = "",
    val fetchedSummaryText: String = "",
    val currentActionText: String = "Connecting to repositories...",
    val recentLogLines: List<String> = emptyList()
)

data class AptStepResult(
    val success: Boolean,
    val errorMessage: String? = null,
    val lastSnapshot: AptDownloadSnapshot
)

/**
 * Coordinates the one-time first-launch setup pipeline off the main thread:
 * 1. Extract and configure the native Linux bootstrap environment
 * 2. Run `apt update && apt upgrade -y && apt install -y tur-repo && apt update` with live download telemetry
 * 3. Configure workspace storage symlinks (`~/storage`)
 */
object IdeFirstTimeSetupRunner {

    private const val SETUP_PREFS = "ronide_setup_prefs"
    private const val KEY_INITIAL_SETUP_DONE = "initial_setup_done_v1"

    private const val TERMINAL_PREFS = "ronide_terminal_prefs"
    private const val KEY_FIRST_OPEN_APT_DONE = "first_open_apt_upgrade_done_v3"

    private val GET_LINE_REGEX = Regex("""^Get:\d+\s+\S+\s+(.+?)(?:\s+\[([^\]]+)\])?\s*$""")
    private val NEED_TO_GET_REGEX = Regex("""Need to get\s+([\d.,]+\s*[kMGTP]?B)""", RegexOption.IGNORE_CASE)
    private val FETCHED_REGEX = Regex("""Fetched\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val SUMMARY_COUNTS_REGEX = Regex("""(\d+)\s+upgraded,\s+(\d+)\s+newly installed""")
    private val PERCENT_REGEX = Regex("""(\d{1,3})%""")

    fun needsInitialSetup(context: Context): Boolean {
        val prefs = context.getSharedPreferences(SETUP_PREFS, Context.MODE_PRIVATE)
        val completed = prefs.getBoolean(KEY_INITIAL_SETUP_DONE, false)
        return !completed || !RonTermuxBridge.isBootstrapReady()
    }

    fun markSetupCompleted(context: Context, aptUpgraded: Boolean) {
        context.getSharedPreferences(SETUP_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_INITIAL_SETUP_DONE, true)
            .apply()
        if (aptUpgraded) {
            context.getSharedPreferences(TERMINAL_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_FIRST_OPEN_APT_DONE, true)
                .apply()
        }
    }

    suspend fun runBootstrapStep(
        context: Context,
        onProgress: (percent: Int, detail: String) -> Unit
    ): String? = withContext(Dispatchers.IO) {
        val error = RonTermuxBridge.setupBootstrapSync(context.applicationContext, onProgress)
        if (error == null) {
            runCatching {
                RonTermuxBridge.ensureOfficialAptConfig(TermuxConstants.TERMUX_PREFIX_DIR)
            }
        }
        error
    }

    suspend fun runStorageSetupStep(context: Context): String? = withContext(Dispatchers.IO) {
        RonTermuxBridge.setupStorageSymlinksSync(context.applicationContext)
    }

    suspend fun runAptUpgradeStep(
        context: Context,
        onUpdate: (AptDownloadSnapshot) -> Unit
    ): AptStepResult = withContext(Dispatchers.IO) {
        val prefixDir = TermuxConstants.TERMUX_PREFIX_DIR
        val prefixBin = TermuxConstants.TERMUX_BIN_PREFIX_DIR
        val prefixLib = TermuxConstants.TERMUX_LIB_PREFIX_DIR
        val homeDir = TermuxConstants.TERMUX_HOME_DIR.apply { mkdirs() }
        val tmpDir = TermuxConstants.TERMUX_TMP_PREFIX_DIR.apply { mkdirs() }

        RonTermuxBridge.relocatePrefixScripts(prefixDir)

        val bashBin = File(prefixBin, "bash").takeIf { it.exists() }
            ?: File(prefixBin, "sh").takeIf { it.exists() }

        var snapshot = AptDownloadSnapshot()
        if (bashBin == null) {
            return@withContext AptStepResult(
                success = false,
                errorMessage = "Shell binary was not found after environment extraction.",
                lastSnapshot = snapshot
            )
        }
        if (!bashBin.canExecute()) {
            runCatching { android.system.Os.chmod(bashBin.absolutePath, 448) }
        }

        val script = """
            set -euo pipefail
            mkdir -p "${'$'}PREFIX/var/cache/apt/archives/partial" "${'$'}PREFIX/var/lib/apt/lists/partial" "${'$'}PREFIX/var/lib/apt/lists/auxfiles" "${'$'}PREFIX/var/lib/apt/mirrors/partial" "${'$'}PREFIX/var/log/apt" "${'$'}PREFIX/var/lib/dpkg/updates" "${'$'}PREFIX/var/lib/dpkg/triggers" "${'$'}PREFIX/tmp"
            echo "__RONIDE_PHASE__:1:Updating package index..."
            apt-get update -o Acquire::Retries=2 -o Dpkg::Progress-Fancy=0
            echo "__RONIDE_PHASE__:2:Upgrading installed packages..."
            apt-get upgrade -y -o Acquire::Retries=2 -o Dpkg::Progress-Fancy=0 -o Dpkg::Options::="--force-confdef" -o Dpkg::Options::="--force-confold"
            echo "__RONIDE_PHASE__:3:Installing tur-repo repository..."
            apt-get install -y -o Acquire::Retries=2 -o Dpkg::Progress-Fancy=0 -o Dpkg::Options::="--force-confdef" -o Dpkg::Options::="--force-confold" tur-repo
            echo "__RONIDE_PHASE__:4:Refreshing repository index..."
            apt-get update -o Acquire::Retries=2 -o Dpkg::Progress-Fancy=0
        """.trimIndent()

        val pb = ProcessBuilder(bashBin.absolutePath, "-c", script)
        pb.directory(homeDir)
        pb.redirectErrorStream(true)

        val env = pb.environment()
        env["PREFIX"] = prefixDir.absolutePath
        env["HOME"] = homeDir.absolutePath
        env["TMPDIR"] = tmpDir.absolutePath
        env["PATH"] = "${prefixBin.absolutePath}:${homeDir.absolutePath}/.local/bin:/system/bin:/system/xbin:/sbin"
        if (prefixLib.isDirectory) {
            env["LD_LIBRARY_PATH"] = prefixLib.absolutePath
        }
        val certFile = File(prefixDir, "etc/tls/cert.pem").absolutePath
        env["SSL_CERT_FILE"] = certFile
        env["SSL_CERT_DIR"] = File(prefixDir, "etc/tls/certs").absolutePath
        env["CURL_CA_BUNDLE"] = certFile
        env["GIT_SSL_CAINFO"] = certFile
        val aptConf = File(prefixDir, "etc/apt/apt.conf.d/99-ronide.conf")
        if (aptConf.exists()) {
            env["APT_CONFIG"] = aptConf.absolutePath
        }
        env["DPKG_ADMINDIR"] = File(prefixDir, "var/lib/dpkg").absolutePath
        env["DEBIAN_FRONTEND"] = "noninteractive"
        env["APT_LISTCHANGES_FRONTEND"] = "none"
        env["TERM"] = "dumb"
        env["LANG"] = "en_US.UTF-8"
        env.remove("LD_PRELOAD")

        val logs = ArrayDeque<String>(64)
        var process: Process? = null
        var lastEmitTimeMs = 0L

        fun emit(force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (force || now - lastEmitTimeMs >= 75L) {
                lastEmitTimeMs = now
                onUpdate(snapshot.copy(recentLogLines = logs.toList()))
            }
        }

        fun appendLog(raw: String) {
            val clean = raw.trim()
            if (clean.isEmpty()) return
            if (logs.size >= 55) logs.removeFirst()
            logs.addLast(clean)
        }

        try {
            process = pb.start()
            emit(force = true)

            InputStreamReader(process.inputStream, StandardCharsets.UTF_8).use { reader ->
                val lineBuffer = StringBuilder(256)
                val chars = CharArray(1024)
                while (coroutineContext.isActive) {
                    val read = reader.read(chars)
                    if (read == -1) break
                    for (i in 0 until read) {
                        val ch = chars[i]
                        if (ch == '\n' || ch == '\r') {
                            if (lineBuffer.isNotEmpty()) {
                                val line = lineBuffer.toString()
                                lineBuffer.setLength(0)
                                snapshot = processAptLine(line, snapshot, ::appendLog)
                                emit(force = line.startsWith("__RONIDE_PHASE__:"))
                            }
                        } else {
                            if (lineBuffer.length < 512) lineBuffer.append(ch)
                        }
                    }
                }
                if (lineBuffer.isNotEmpty()) {
                    snapshot = processAptLine(lineBuffer.toString(), snapshot, ::appendLog)
                }
            }

            val exitCode = process.waitFor()
            if (exitCode == 0) {
                snapshot = snapshot.copy(
                    phaseIndex = 4,
                    phaseLabel = "Packages and repositories up to date",
                    progressFraction = 1f,
                    currentActionText = "All packages updated"
                )
                emit(force = true)
                AptStepResult(success = true, lastSnapshot = snapshot.copy(recentLogLines = logs.toList()))
            } else {
                val tailError = logs.lastOrNull { it.startsWith("E:") || it.startsWith("Err:") }
                    ?: "Package update exited with code $exitCode. Check your internet connection and retry."
                emit(force = true)
                AptStepResult(
                    success = false,
                    errorMessage = tailError,
                    lastSnapshot = snapshot.copy(recentLogLines = logs.toList())
                )
            }
        } catch (e: Exception) {
            val msg = e.message ?: "Unable to complete package update."
            appendLog("Error: $msg")
            emit(force = true)
            AptStepResult(
                success = false,
                errorMessage = msg,
                lastSnapshot = snapshot.copy(recentLogLines = logs.toList())
            )
        } finally {
            runCatching { process?.destroyForcibly() }
        }
    }

    private fun processAptLine(
        rawLine: String,
        current: AptDownloadSnapshot,
        appendLog: (String) -> Unit
    ): AptDownloadSnapshot {
        val line = rawLine.trim()
        if (line.isEmpty()) return current

        if (line.startsWith("__RONIDE_PHASE__:")) {
            val parts = line.split(":", limit = 3)
            val idx = parts.getOrNull(1)?.toIntOrNull() ?: current.phaseIndex
            val label = parts.getOrNull(2)?.takeIf { it.isNotBlank() } ?: current.phaseLabel
            val baseProgress = when (idx) {
                1 -> 0.06f
                2 -> 0.24f
                3 -> 0.78f
                4 -> 0.90f
                else -> current.progressFraction
            }
            appendLog("==> $label")
            return current.copy(
                phaseIndex = idx,
                phaseLabel = label,
                progressFraction = maxOf(current.progressFraction, baseProgress),
                currentActionText = label
            )
        }

        appendLog(line)

        // Parse "Get:N ..." download lines
        val getMatch = GET_LINE_REGEX.find(line)
        if (getMatch != null) {
            val target = getMatch.groupValues[1].trim()
            val sizeTag = getMatch.groupValues.getOrNull(2)?.trim().orEmpty()
            val shortName = target.split(" ").takeLast(2).joinToString(" ").take(42)
            val nextDownloaded = current.downloadedCount + 1
            val action = if (sizeTag.isNotEmpty()) {
                "Downloading $shortName ($sizeTag)"
            } else {
                "Downloading $shortName"
            }
            val nextFrac = computeProgress(current.phaseIndex, current.progressFraction, nextDownloaded, current.processedPackages, current.totalPackagesToProcess)
            return current.copy(
                downloadedCount = nextDownloaded,
                progressFraction = nextFrac,
                currentActionText = action
            )
        }

        // Parse "Need to get 18.4 MB of archives."
        val needMatch = NEED_TO_GET_REGEX.find(line)
        if (needMatch != null) {
            val sizeText = needMatch.groupValues[1].trim()
            return current.copy(
                totalDownloadSizeText = sizeText,
                currentActionText = "Downloading $sizeText of packages..."
            )
        }

        // Parse "14 upgraded, 2 newly installed..."
        val countMatch = SUMMARY_COUNTS_REGEX.find(line)
        if (countMatch != null) {
            val upgraded = countMatch.groupValues[1].toIntOrNull() ?: 0
            val newlyInstalled = countMatch.groupValues[2].toIntOrNull() ?: 0
            val total = (upgraded + newlyInstalled).coerceAtLeast(0)
            return current.copy(
                totalPackagesToProcess = current.totalPackagesToProcess + total,
                currentActionText = if (total > 0) {
                    "Preparing $total package${if (total == 1) "" else "s"}..."
                } else {
                    "Packages are already up to date"
                }
            )
        }

        // Parse "Fetched 14.2 MB in 3s (4,733 kB/s)"
        val fetchedMatch = FETCHED_REGEX.find(line)
        if (fetchedMatch != null) {
            val summary = fetchedMatch.groupValues[1].trim()
            val bump = when (current.phaseIndex) {
                1 -> 0.22f
                2 -> 0.56f
                3 -> 0.85f
                4 -> 0.96f
                else -> current.progressFraction
            }
            return current.copy(
                fetchedSummaryText = "Downloaded $summary",
                progressFraction = maxOf(current.progressFraction, bump),
                currentActionText = "Downloaded $summary"
            )
        }

        // Parse "Unpacking ..." / "Setting up ..."
        if (line.startsWith("Unpacking ") || line.startsWith("Setting up ")) {
            val isUnpack = line.startsWith("Unpacking ")
            val pkg = line.removePrefix("Unpacking ").removePrefix("Setting up ")
                .substringBefore(" ").take(36)
            val nextProcessed = current.processedPackages + 1
            val nextFrac = computeProgress(current.phaseIndex, current.progressFraction, current.downloadedCount, nextProcessed, current.totalPackagesToProcess)
            return current.copy(
                processedPackages = nextProcessed,
                progressFraction = nextFrac,
                currentActionText = if (isUnpack) "Unpacking $pkg..." else "Configuring $pkg..."
            )
        }

        if (line.startsWith("Hit:")) {
            val nextFrac = maxOf(current.progressFraction, if (current.phaseIndex == 1) 0.14f else 0.93f)
            return current.copy(
                progressFraction = nextFrac,
                currentActionText = "Checking repository mirrors..."
            )
        }

        if (line.startsWith("Reading package lists") || line.startsWith("Building dependency tree")) {
            return current.copy(currentActionText = line.substringBefore("...").trim() + "...")
        }

        val pctMatch = PERCENT_REGEX.find(line)
        if (pctMatch != null && (line.contains("Working") || line.contains("[") || line.contains("Reading"))) {
            val pct = (pctMatch.groupValues[1].toIntOrNull() ?: 0).coerceIn(0, 100) / 100f
            val mapped = when (current.phaseIndex) {
                1 -> 0.06f + pct * 0.16f
                2 -> 0.24f + pct * 0.52f
                3 -> 0.78f + pct * 0.11f
                else -> 0.90f + pct * 0.08f
            }
            return current.copy(progressFraction = maxOf(current.progressFraction, mapped))
        }

        return current
    }

    private fun computeProgress(
        phaseIndex: Int,
        currentFraction: Float,
        downloadedCount: Int,
        processedCount: Int,
        totalPackages: Int
    ): Float {
        val candidate = when (phaseIndex) {
            1 -> (0.08f + downloadedCount * 0.025f).coerceAtMost(0.22f)
            2 -> {
                val denom = (totalPackages.coerceAtLeast(6) * 2).toFloat()
                val ratio = ((downloadedCount + processedCount) / denom).coerceIn(0f, 1f)
                0.26f + ratio * 0.50f
            }
            3 -> (0.80f + (downloadedCount + processedCount) * 0.02f).coerceAtMost(0.89f)
            else -> (0.91f + downloadedCount * 0.02f).coerceAtMost(0.98f)
        }
        return maxOf(currentFraction, candidate).coerceIn(0.02f, 0.99f)
    }
}
