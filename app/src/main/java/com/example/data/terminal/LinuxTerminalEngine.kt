package com.example.data.terminal

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ShellCommandOutput(
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val newWorkingDir: String,
    val updatedEnv: Map<String, String>
)

/**
 * Real Android Linux `/system/bin/sh` execution engine with stateful `cd`, `export`,
 * process cancellation (`Ctrl+C`), interactive stdin, real `curl` via OkHttp, `tree`,
 * and `neofetch` device/kernel telemetry.
 */
class LinuxTerminalEngine {

    private val runningProcesses = ConcurrentHashMap<String, Process>()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    fun interruptSession(sessionId: String): Boolean {
        val proc = runningProcesses.remove(sessionId) ?: return false
        proc.destroyForcibly()
        return true
    }

    fun sendStdin(sessionId: String, input: String): Boolean {
        val proc = runningProcesses[sessionId] ?: return false
        return runCatching {
            proc.outputStream.write((input + "\n").toByteArray(Charsets.UTF_8))
            proc.outputStream.flush()
            true
        }.getOrDefault(false)
    }

    suspend fun executeShellCommand(
        sessionId: String,
        command: String,
        workingDir: File,
        homeDir: File,
        envVars: Map<String, String>
    ): ShellCommandOutput = withContext(Dispatchers.IO) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) {
            return@withContext ShellCommandOutput("", "", 0, workingDir.absolutePath, envVars)
        }

        // Built-in `export KEY=VALUE`
        if (trimmed.startsWith("export ")) {
            val expr = trimmed.removePrefix("export ").trim()
            val eqIdx = expr.indexOf('=')
            if (eqIdx > 0) {
                val k = expr.substring(0, eqIdx).trim()
                val v = expr.substring(eqIdx + 1).trim().trim('"', '\'')
                val nextEnv = envVars.toMutableMap().apply { put(k, v) }
                return@withContext ShellCommandOutput("", "", 0, workingDir.absolutePath, nextEnv)
            }
        }

        // Built-in `unset KEY`
        if (trimmed.startsWith("unset ")) {
            val k = trimmed.removePrefix("unset ").trim()
            val nextEnv = envVars.toMutableMap().apply { remove(k) }
            return@withContext ShellCommandOutput("", "", 0, workingDir.absolutePath, nextEnv)
        }

        // Built-in `cd` handling to preserve working directory inside workspace
        if (trimmed == "cd" || trimmed.startsWith("cd ")) {
            val rawTarget = trimmed.removePrefix("cd").trim().ifEmpty { homeDir.absolutePath }
            val resolved = when {
                rawTarget == "~" -> homeDir
                rawTarget.startsWith("~/") -> File(homeDir, rawTarget.removePrefix("~/"))
                rawTarget.startsWith("/") -> File(rawTarget)
                else -> File(workingDir, rawTarget)
            }.canonicalFile

            return@withContext if (resolved.exists() && resolved.isDirectory) {
                ShellCommandOutput("", "", 0, resolved.absolutePath, envVars)
            } else {
                ShellCommandOutput("", "sh: cd: $rawTarget: No such directory", 1, workingDir.absolutePath, envVars)
            }
        }

        // Built-in `tree`
        if (trimmed == "tree" || trimmed.startsWith("tree ")) {
            val targetArg = trimmed.removePrefix("tree").trim()
            val dir = if (targetArg.isEmpty()) workingDir else File(workingDir, targetArg).canonicalFile
            if (!dir.exists() || !dir.isDirectory) {
                return@withContext ShellCommandOutput("", "tree: '$targetArg': No such directory", 1, workingDir.absolutePath, envVars)
            }
            val sb = StringBuilder()
            sb.appendLine("\u001B[36m${dir.name}/\u001B[0m")
            buildTreeText(dir, "", sb, 0)
            return@withContext ShellCommandOutput(sb.toString().trimEnd(), "", 0, workingDir.absolutePath, envVars)
        }

        // Built-in `neofetch` / `sysinfo` with real device & Linux kernel info
        if (trimmed == "neofetch" || trimmed == "sysinfo") {
            val kernel = runQuickSh("uname -sr", workingDir).ifBlank { System.getProperty("os.version") ?: "Linux" }
            val arch = System.getProperty("os.arch") ?: Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"
            val cores = Runtime.getRuntime().availableProcessors()
            val maxMemMb = Runtime.getRuntime().maxMemory() / (1024 * 1024)
            val art = """
\u001B[36m   ____              ___ ____  _____ \u001B[0m   \u001B[32mron@ronide\u001B[0m
\u001B[36m  |  _ \ ___  _ __  |_ _|  _ \| ____|\u001B[0m   --------------
\u001B[36m  | |_) / _ \| '_ \  | || | | |  _|  \u001B[0m   \u001B[33mOS:\u001B[0m Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
\u001B[36m  |  _ < (_) | | | | | || |_| | |___ \u001B[0m   \u001B[33mKernel:\u001B[0m $kernel
\u001B[36m  |_| \_\___/|_| |_|___|____/|_____|\u001B[0m   \u001B[33mDevice:\u001B[0m ${Build.MANUFACTURER} ${Build.MODEL}
                                        \u001B[33mShell:\u001B[0m /system/bin/sh + RonIDE Polyglot
                                        \u001B[33mArch:\u001B[0m $arch ($cores cores)
                                        \u001B[33mVM Heap:\u001B[0m ${maxMemMb} MB
                                        \u001B[33mPWD:\u001B[0m ${workingDir.absolutePath}
            """.trimIndent()
            return@withContext ShellCommandOutput(art, "", 0, workingDir.absolutePath, envVars)
        }

        // Built-in `curl <url>` via OkHttp (Android /system/bin/sh often lacks curl binary)
        if (trimmed.startsWith("curl ")) {
            val url = trimmed.split(Regex("\\s+")).firstOrNull { it.startsWith("http://") || it.startsWith("https://") }
            if (url != null) {
                return@withContext executeCurl(url, workingDir, envVars)
            }
        }

        // Real Linux `/system/bin/sh -c <command>` execution
        return@withContext try {
            val marker = "__RONIDE_PWD_MARKER__"
            val wrapped = "$trimmed\n__EC=$?\necho \"$marker${'$'}(pwd)\"\nexit ${'$'}__EC"
            val pb = ProcessBuilder("/system/bin/sh", "-c", wrapped)
                .directory(workingDir)

            val env = pb.environment()
            env["HOME"] = homeDir.absolutePath
            env["PWD"] = workingDir.absolutePath
            env["TERM"] = "xterm-256color"
            env["USER"] = "ron"
            env["LANG"] = "en_US.UTF-8"
            envVars.forEach { (k, v) -> env[k] = v }

            val process = pb.start()
            runningProcesses[sessionId] = process

            val finished = process.waitFor(30, TimeUnit.SECONDS)
            runningProcesses.remove(sessionId)

            val rawStdout = process.inputStream.bufferedReader().readText()
            val stderr = process.errorStream.bufferedReader().readText()
            val exitCode = if (finished) process.exitValue() else {
                process.destroyForcibly()
                124
            }

            var resolvedPwd = workingDir.absolutePath
            val cleanLines = mutableListOf<String>()
            rawStdout.lines().forEach { line ->
                if (line.startsWith(marker)) {
                    val candidate = line.removePrefix(marker).trim()
                    if (candidate.isNotEmpty() && File(candidate).isDirectory) {
                        resolvedPwd = candidate
                    }
                } else {
                    cleanLines.add(line)
                }
            }
            val cleanedStdout = cleanLines.joinToString("\n").trimEnd('\n')
            val finalErr = if (!finished) "$stderr\nCommand timed out after 30s (interrupted).".trim() else stderr.trimEnd('\n')

            ShellCommandOutput(cleanedStdout, finalErr, exitCode, resolvedPwd, envVars)
        } catch (e: Exception) {
            runningProcesses.remove(sessionId)
            ShellCommandOutput("", e.message ?: "Shell execution failed", 1, workingDir.absolutePath, envVars)
        }
    }

    private fun executeCurl(url: String, workingDir: File, envVars: Map<String, String>): ShellCommandOutput {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "RonIDE-curl/1.0")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty().take(12_000)
                val headerSummary = "\u001B[36mHTTP ${resp.code} ${resp.message}\u001B[0m (${body.length} bytes)"
                ShellCommandOutput("$headerSummary\n$body", "", if (resp.isSuccessful) 0 else 22, workingDir.absolutePath, envVars)
            }
        } catch (e: Exception) {
            ShellCommandOutput("", "curl: ${e.message}", 6, workingDir.absolutePath, envVars)
        }
    }

    private fun runQuickSh(cmd: String, workingDir: File): String {
        return runCatching {
            val p = ProcessBuilder("/system/bin/sh", "-c", cmd).directory(workingDir).start()
            p.waitFor(3, TimeUnit.SECONDS)
            p.inputStream.bufferedReader().readText().trim()
        }.getOrDefault("")
    }

    private fun buildTreeText(dir: File, prefix: String, sb: StringBuilder, depth: Int) {
        if (depth > 4) return
        val children = dir.listFiles()
            ?.filter { !it.name.startsWith(".spck_") && it.name != ".git" }
            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            ?: return
        children.forEachIndexed { idx, file ->
            val last = idx == children.lastIndex
            val branch = if (last) "└── " else "├── "
            if (file.isDirectory) {
                sb.appendLine("$prefix$branch\u001B[36m${file.name}/\u001B[0m")
                buildTreeText(file, prefix + if (last) "    " else "│   ", sb, depth + 1)
            } else {
                sb.appendLine("$prefix$branch${file.name}")
            }
        }
    }
}
