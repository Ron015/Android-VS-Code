package com.example.data.terminal

import com.example.data.model.CodeLanguage
import com.example.data.model.CodeRunResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class RunnerRuntimeSpec(
    val language: CodeLanguage,
    val label: String,
    val pistonLang: String,
    val wandboxCompiler: String?,
    val defaultFileName: String,
    val starterCode: String
)

/**
 * Real polyglot code execution engine:
 * - Shell / Bash scripts run natively on-device via /system/bin/sh inside the project directory.
 * - Compiled & interpreted languages (Python, Node.js, TypeScript, C, C++, Java, Kotlin, Go, Rust,
 *   C#, PHP, Ruby, Swift, Dart, Lua, R, Scala, Elixir, SQL) execute via real sandboxed compiler APIs
 *   (Wandbox / Piston / user-configured Linux runner endpoint) with zero Play-prohibited binary downloads.
 */
class MultiLanguageRunner {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun runCode(
        language: CodeLanguage,
        fileName: String,
        code: String,
        stdin: String = "",
        workingDir: File,
        customPistonUrl: String = ""
    ): CodeRunResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()

        // 1. Native on-device Linux shell execution for Shell/Bash scripts
        if (language == CodeLanguage.SHELL) {
            return@withContext runLocalShellScript(code, stdin, workingDir, startMs)
        }

        val spec = specFor(language)
            ?: return@withContext CodeRunResult(
                languageName = language.displayName,
                runtimeLabel = "Not directly executable",
                stdout = "",
                stderr = "${language.displayName} is a markup/config format. Use Live Preview for HTML/CSS/SVG/Markdown or open a code file (Python, JS, TS, C, C++, Java, Kotlin, Go, Rust, Shell, etc.).",
                exitCode = 1,
                durationMs = System.currentTimeMillis() - startMs,
                executedLocally = true
            )

        // 2. If user configured a custom self-hosted Piston/Linux Runner URL, try it first
        val customBase = customPistonUrl.trim().trimEnd('/')
        if (customBase.isNotEmpty()) {
            val customRes = runViaPiston("$customBase/api/v2/piston/execute", spec, fileName, code, stdin, startMs)
            if (customRes != null) return@withContext customRes
        }

        // 3. Try Wandbox public compiler API (reliable open-source Linux container runner for C/C++/Python/JS/TS/Go/Rust/Java/PHP/Ruby/Lua/C#/Elixir/Scala/etc.)
        if (spec.wandboxCompiler != null) {
            val wandboxRes = runViaWandbox(spec, code, stdin, startMs)
            if (wandboxRes != null) return@withContext wandboxRes
        }

        // 4. Fallback to Piston public runtime API
        val pistonRes = runViaPiston("https://emkc.org/api/v2/piston/execute", spec, fileName, code, stdin, startMs)
        if (pistonRes != null) return@withContext pistonRes

        CodeRunResult(
            languageName = language.displayName,
            runtimeLabel = spec.label,
            stdout = "",
            stderr = "Unable to reach remote Linux compiler runtime. Check internet connection or configure a custom Piston runner URL in Terminal settings.",
            exitCode = -1,
            durationMs = System.currentTimeMillis() - startMs,
            executedLocally = false
        )
    }

    private fun runLocalShellScript(
        code: String,
        stdin: String,
        workingDir: File,
        startMs: Long
    ): CodeRunResult {
        return try {
            val tempScript = File(workingDir, ".ronide_tmp_run.sh")
            tempScript.writeText(code)
            val process = ProcessBuilder("/system/bin/sh", tempScript.absolutePath)
                .directory(workingDir)
                .apply {
                    environment()["HOME"] = workingDir.parentFile?.absolutePath ?: workingDir.absolutePath
                    environment()["PWD"] = workingDir.absolutePath
                    environment()["TERM"] = "xterm-256color"
                }
                .start()

            if (stdin.isNotEmpty()) {
                process.outputStream.bufferedWriter().use {
                    it.write(stdin)
                    if (!stdin.endsWith("\n")) it.newLine()
                    it.flush()
                }
            } else {
                process.outputStream.close()
            }

            val finished = process.waitFor(25, TimeUnit.SECONDS)
            val stdout = process.inputStream.bufferedReader().readText()
            val stderr = process.errorStream.bufferedReader().readText()
            val exitCode = if (finished) process.exitValue() else {
                process.destroyForcibly()
                124
            }
            tempScript.delete()

            CodeRunResult(
                languageName = "Shell / Bash",
                runtimeLabel = "Local Android /system/bin/sh",
                stdout = stdout,
                stderr = if (!finished) "$stderr\nProcess timed out after 25s." else stderr,
                exitCode = exitCode,
                durationMs = System.currentTimeMillis() - startMs,
                executedLocally = true
            )
        } catch (e: Exception) {
            CodeRunResult(
                languageName = "Shell / Bash",
                runtimeLabel = "Local Android /system/bin/sh",
                stdout = "",
                stderr = e.message ?: "Shell execution error",
                exitCode = 1,
                durationMs = System.currentTimeMillis() - startMs,
                executedLocally = true
            )
        }
    }

    @Volatile
    private var cachedWandboxCompilers: List<String>? = null

    private fun resolveWandboxCompiler(fallbackCompiler: String): String {
        val list = cachedWandboxCompilers ?: fetchWandboxCatalog().also {
            if (it.isNotEmpty()) cachedWandboxCompilers = it
        }
        if (list.isEmpty()) return fallbackCompiler
        if (fallbackCompiler in list) return fallbackCompiler
        val prefix = fallbackCompiler.substringBefore('-') + "-"
        val exactSuffix = if (fallbackCompiler.endsWith("-c")) "-c" else null
        return list.firstOrNull { name ->
            name.startsWith(prefix) && (exactSuffix == null || name.endsWith(exactSuffix)) && !name.endsWith("-head")
        } ?: list.firstOrNull { name ->
            name.startsWith(prefix) && (exactSuffix == null || name.endsWith(exactSuffix))
        } ?: fallbackCompiler
    }

    private fun fetchWandboxCatalog(): List<String> {
        return runCatching {
            val req = Request.Builder()
                .url("https://wandbox.org/api/list.json")
                .header("User-Agent", "RonIDE-Android")
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val raw = resp.body?.string() ?: return emptyList()
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val name = arr.optJSONObject(i)?.optString("name", "").orEmpty()
                        if (name.isNotBlank()) add(name)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun runViaWandbox(
        spec: RunnerRuntimeSpec,
        code: String,
        stdin: String,
        startMs: Long
    ): CodeRunResult? {
        val fallback = spec.wandboxCompiler ?: return null
        val compiler = resolveWandboxCompiler(fallback)
        return runCatching {
            val payload = JSONObject().apply {
                put("compiler", compiler)
                put("code", code)
                if (stdin.isNotEmpty()) put("stdin", stdin)
                put("save", false)
            }
            val req = Request.Builder()
                .url("https://wandbox.org/api/compile.json")
                .header("User-Agent", "RonIDE-Android")
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val json = JSONObject(body)
                val compilerErr = json.optString("compiler_error", "")
                val compilerMsg = json.optString("compiler_message", "")
                val progOut = json.optString("program_output", "")
                val progErr = json.optString("program_error", "")
                val statusStr = json.optString("status", "0")
                val exitCode = statusStr.toIntOrNull() ?: if (compilerErr.isNotBlank() || progErr.isNotBlank()) 1 else 0

                val combinedErr = buildString {
                    if (compilerErr.isNotBlank()) appendLine(compilerErr.trimEnd())
                    else if (compilerMsg.isNotBlank() && exitCode != 0) appendLine(compilerMsg.trimEnd())
                    if (progErr.isNotBlank()) append(progErr.trimEnd())
                }

                CodeRunResult(
                    languageName = spec.language.displayName,
                    runtimeLabel = "Linux Sandbox ($compiler)",
                    stdout = progOut,
                    stderr = combinedErr,
                    exitCode = exitCode,
                    durationMs = System.currentTimeMillis() - startMs,
                    executedLocally = false
                )
            }
        }.getOrNull()
    }

    private fun runViaPiston(
        endpointUrl: String,
        spec: RunnerRuntimeSpec,
        fileName: String,
        code: String,
        stdin: String,
        startMs: Long
    ): CodeRunResult? {
        return runCatching {
            val filesArr = JSONArray().put(
                JSONObject().apply {
                    put("name", fileName.ifBlank { spec.defaultFileName })
                    put("content", code)
                }
            )
            val payload = JSONObject().apply {
                put("language", spec.pistonLang)
                put("version", "*")
                put("files", filesArr)
                if (stdin.isNotEmpty()) put("stdin", stdin)
            }
            val req = Request.Builder()
                .url(endpointUrl)
                .header("User-Agent", "RonIDE-Android")
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val json = JSONObject(body)
                val compile = json.optJSONObject("compile")
                val run = json.optJSONObject("run")
                val compileStderr = compile?.optString("stderr", "").orEmpty()
                val compileCode = compile?.optInt("code", 0) ?: 0
                val stdout = run?.optString("stdout", "").orEmpty()
                val runStderr = run?.optString("stderr", "").orEmpty()
                val exitCode = if (compileCode != 0) compileCode else (run?.optInt("code", 0) ?: 0)
                val version = json.optString("version", "")

                val mergedErr = buildString {
                    if (compileStderr.isNotBlank()) appendLine(compileStderr.trimEnd())
                    if (runStderr.isNotBlank()) append(runStderr.trimEnd())
                }

                CodeRunResult(
                    languageName = spec.language.displayName,
                    runtimeLabel = "Linux Sandbox (${spec.pistonLang} $version)".trim(),
                    stdout = stdout,
                    stderr = mergedErr,
                    exitCode = exitCode,
                    durationMs = System.currentTimeMillis() - startMs,
                    executedLocally = false
                )
            }
        }.getOrNull()
    }

    companion object {
        val supportedSpecs: List<RunnerRuntimeSpec> = listOf(
            RunnerRuntimeSpec(
                language = CodeLanguage.PYTHON,
                label = "Python 3",
                pistonLang = "python",
                wandboxCompiler = "cpython-3.12.7",
                defaultFileName = "main.py",
                starterCode = """# Python 3 in RonIDE
import sys, platform

def fib(n):
    a, b = 0, 1
    out = []
    for _ in range(n):
        out.append(a)
        a, b = b, a + b
    return out

print("Hello from Python", platform.python_version())
print("Fibonacci(10):", fib(10))
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.JAVASCRIPT,
                label = "Node.js",
                pistonLang = "javascript",
                wandboxCompiler = "nodejs-20.17.0",
                defaultFileName = "main.js",
                starterCode = """// Node.js in RonIDE
console.log("Hello from Node.js", process.version);
const nums = [1, 2, 3, 4, 5];
console.log("Squares:", nums.map(n => n * n));
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.TYPESCRIPT,
                label = "TypeScript",
                pistonLang = "typescript",
                wandboxCompiler = "typescript-5.6.2",
                defaultFileName = "main.ts",
                starterCode = """// TypeScript in RonIDE
interface User { name: string; role: string; }
const dev: User = { name: "Ron", role: "Full-Stack Dev" };
console.log(`Welcome ${'$'}{dev.name} (${'$'}{dev.role})!`);
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.C,
                label = "C (GCC)",
                pistonLang = "c",
                wandboxCompiler = "gcc-13.2.0-c",
                defaultFileName = "main.c",
                starterCode = """#include <stdio.h>

int main(void) {
    printf("Hello from C (GCC) inside RonIDE!\n");
    for (int i = 1; i <= 5; i++) {
        printf("  %d^2 = %d\n", i, i * i);
    }
    return 0;
}
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.CPP,
                label = "C++ 20 (G++)",
                pistonLang = "c++",
                wandboxCompiler = "gcc-13.2.0",
                defaultFileName = "main.cpp",
                starterCode = """#include <iostream>
#include <vector>

int main() {
    std::cout << "Hello from C++ inside RonIDE!" << std::endl;
    std::vector<int> v = {10, 20, 30, 40};
    int sum = 0;
    for (int x : v) sum += x;
    std::cout << "Sum = " << sum << std::endl;
    return 0;
}
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.JAVA,
                label = "Java (OpenJDK)",
                pistonLang = "java",
                wandboxCompiler = "openjdk-jdk-22+36",
                defaultFileName = "Main.java",
                starterCode = """public class Main {
    public static void main(String[] args) {
        System.out.println("Hello from Java inside RonIDE!");
        for (int i = 1; i <= 3; i++) {
            System.out.println("Step #" + i);
        }
    }
}
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.KOTLIN,
                label = "Kotlin",
                pistonLang = "kotlin",
                wandboxCompiler = null,
                defaultFileName = "Main.kt",
                starterCode = """fun main() {
    val langs = listOf("Kotlin", "Python", "Rust", "C++", "Go")
    println("Hello from Kotlin in RonIDE!")
    println("Supported: ${'$'}{langs.joinToString(", ")}")
}
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.GO,
                label = "Go",
                pistonLang = "go",
                wandboxCompiler = "go-1.23.2",
                defaultFileName = "main.go",
                starterCode = """package main

import "fmt"

func main() {
    fmt.Println("Hello from Go inside RonIDE!")
    for i := 1; i <= 4; i++ {
        fmt.Printf("Go routine step %d\n", i)
    }
}
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.RUST,
                label = "Rust (rustc)",
                pistonLang = "rust",
                wandboxCompiler = "rust-1.82.0",
                defaultFileName = "main.rs",
                starterCode = """fn main() {
    let items = vec!["Rust", "Linux", "RonIDE"];
    println!("Hello from {:?}!", items);
}
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.CSHARP,
                label = "C# (.NET)",
                pistonLang = "csharp",
                wandboxCompiler = "dotnetcore-8.0.402",
                defaultFileName = "Program.cs",
                starterCode = """using System;

class Program {
    static void Main() {
        Console.WriteLine("Hello from C# inside RonIDE!");
    }
}
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.PHP,
                label = "PHP 8",
                pistonLang = "php",
                wandboxCompiler = "php-8.3.12",
                defaultFileName = "main.php",
                starterCode = """<?php
echo "Hello from PHP " . phpversion() . " in RonIDE!\n";
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.RUBY,
                label = "Ruby 3",
                pistonLang = "ruby",
                wandboxCompiler = "ruby-3.4.0-preview2",
                defaultFileName = "main.rb",
                starterCode = """puts "Hello from Ruby #{RUBY_VERSION} in RonIDE!"
(1..5).each { |n| puts "  #{n} * 2 = #{n * 2}" }
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.SHELL,
                label = "Linux Shell (sh)",
                pistonLang = "bash",
                wandboxCompiler = "bash",
                defaultFileName = "script.sh",
                starterCode = """#!/system/bin/sh
echo "Hello from local Android Linux shell!"
echo "Kernel: $(uname -a)"
echo "Directory: $(pwd)"
ls -la
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.LUA,
                label = "Lua",
                pistonLang = "lua",
                wandboxCompiler = "lua-5.4.7",
                defaultFileName = "main.lua",
                starterCode = """print("Hello from Lua in RonIDE!")
for i = 1, 5 do
    print("  i =", i)
end
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.SWIFT,
                label = "Swift",
                pistonLang = "swift",
                wandboxCompiler = "swift-6.0.1",
                defaultFileName = "main.swift",
                starterCode = """print("Hello from Swift in RonIDE!")
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.DART,
                label = "Dart",
                pistonLang = "dart",
                wandboxCompiler = null,
                defaultFileName = "main.dart",
                starterCode = """void main() {
  print('Hello from Dart in RonIDE!');
}
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.R,
                label = "R",
                pistonLang = "rscript",
                wandboxCompiler = "r-4.4.1",
                defaultFileName = "main.r",
                starterCode = """x <- c(10, 20, 30, 40, 50)
cat("Mean:", mean(x), "Sum:", sum(x), "\n")
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.SCALA,
                label = "Scala",
                pistonLang = "scala",
                wandboxCompiler = "scala-3.5.1",
                defaultFileName = "Main.scala",
                starterCode = """@main def hello(): Unit =
  println("Hello from Scala in RonIDE!")
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.ELIXIR,
                label = "Elixir",
                pistonLang = "elixir",
                wandboxCompiler = "elixir-1.17.3",
                defaultFileName = "main.exs",
                starterCode = """IO.puts("Hello from Elixir in RonIDE!")
"""
            ),
            RunnerRuntimeSpec(
                language = CodeLanguage.SQL,
                label = "SQLite",
                pistonLang = "sqlite3",
                wandboxCompiler = "sqlite-3.46.1",
                defaultFileName = "query.sql",
                starterCode = """CREATE TABLE devs (id INTEGER PRIMARY KEY, name TEXT, lang TEXT);
INSERT INTO devs VALUES (1, 'Ron', 'Kotlin'), (2, 'Ada', 'Python');
SELECT * FROM devs;
"""
            )
        )

        fun specFor(language: CodeLanguage): RunnerRuntimeSpec? =
            supportedSpecs.firstOrNull { it.language == language }

        fun isDirectCodeRunnable(language: CodeLanguage): Boolean =
            specFor(language) != null && language !in setOf(CodeLanguage.HTML, CodeLanguage.CSS, CodeLanguage.SVG, CodeLanguage.MARKDOWN)
    }
}
