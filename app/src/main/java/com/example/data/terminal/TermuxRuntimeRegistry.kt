package com.example.data.terminal

import com.example.data.model.CodeLanguage
import java.io.File

enum class TermuxPkgCategory(val label: String) {
    ALL("All"),
    LANGUAGES("Languages"),
    COMPILERS("Compilers"),
    WEB_JS("Web & JS"),
    DEV_TOOLS("Dev Tools"),
    INSTALLED("Installed")
}

data class TermuxExtensionPkg(
    val id: String,
    val displayName: String,
    val pkgName: String,
    val description: String,
    val category: TermuxPkgCategory,
    val language: CodeLanguage? = null,
    val binaries: List<String>,
    val installCommand: String,
    val uninstallCommand: String,
    val runCommandBuilder: ((quotedFilePath: String, quotedDir: String, baseNameNoExt: String) -> String)? = null
)

/**
 * Catalog of real Termux (`pkg` / `apt`) language runtimes, compilers, and Linux developer tools,
 * plus on-device runtime availability checks and Termux shell run-command generation.
 */
object TermuxRuntimeRegistry {

    val catalog: List<TermuxExtensionPkg> = listOf(
        TermuxExtensionPkg(
            id = "python",
            displayName = "Python 3",
            pkgName = "python",
            description = "Python 3 interpreter & pip package manager",
            category = TermuxPkgCategory.LANGUAGES,
            language = CodeLanguage.PYTHON,
            binaries = listOf("python3", "python"),
            installCommand = "pkg install -y python || apt install -y python",
            uninstallCommand = "pkg uninstall -y python || apt remove -y python",
            runCommandBuilder = { file, _, _ -> "(command -v python3 >/dev/null 2>&1 && python3 $file) || python $file" }
        ),
        TermuxExtensionPkg(
            id = "nodejs",
            displayName = "Node.js & npm",
            pkgName = "nodejs",
            description = "JavaScript runtime (Node.js) and npm registry CLI",
            category = TermuxPkgCategory.WEB_JS,
            language = CodeLanguage.JAVASCRIPT,
            binaries = listOf("node"),
            installCommand = "pkg install -y nodejs || apt install -y nodejs",
            uninstallCommand = "pkg uninstall -y nodejs || apt remove -y nodejs",
            runCommandBuilder = { file, _, _ -> "node $file" }
        ),
        TermuxExtensionPkg(
            id = "typescript",
            displayName = "TypeScript (ts-node)",
            pkgName = "nodejs + typescript",
            description = "TypeScript compiler (tsc) & ts-node execution via npm",
            category = TermuxPkgCategory.WEB_JS,
            language = CodeLanguage.TYPESCRIPT,
            binaries = listOf("ts-node", "tsc"),
            installCommand = "(pkg install -y nodejs || apt install -y nodejs) && npm install -g typescript ts-node",
            uninstallCommand = "npm uninstall -g typescript ts-node",
            runCommandBuilder = { file, _, _ -> "(command -v ts-node >/dev/null 2>&1 && ts-node $file) || (tsc $file && node \"\${$file%.ts}.js\")" }
        ),
        TermuxExtensionPkg(
            id = "clang_c",
            displayName = "C Compiler (Clang / GCC)",
            pkgName = "clang",
            description = "LLVM Clang toolchain for compiling native C programs",
            category = TermuxPkgCategory.COMPILERS,
            language = CodeLanguage.C,
            binaries = listOf("clang", "gcc"),
            installCommand = "pkg install -y clang || apt install -y clang",
            uninstallCommand = "pkg uninstall -y clang || apt remove -y clang",
            runCommandBuilder = { file, _, _ -> "CC=\$(command -v clang || command -v gcc); \$CC $file -o \"\$TMPDIR/ron_c_bin\" && \"\$TMPDIR/ron_c_bin\"" }
        ),
        TermuxExtensionPkg(
            id = "clang_cpp",
            displayName = "C++ Compiler (Clang++ / G++)",
            pkgName = "clang",
            description = "C++17/20 compiler toolchain for native C++ builds",
            category = TermuxPkgCategory.COMPILERS,
            language = CodeLanguage.CPP,
            binaries = listOf("clang++", "g++"),
            installCommand = "pkg install -y clang || apt install -y clang",
            uninstallCommand = "pkg uninstall -y clang || apt remove -y clang",
            runCommandBuilder = { file, _, _ -> "CXX=\$(command -v clang++ || command -v g++); \$CXX -std=c++17 $file -o \"\$TMPDIR/ron_cpp_bin\" && \"\$TMPDIR/ron_cpp_bin\"" }
        ),
        TermuxExtensionPkg(
            id = "openjdk",
            displayName = "Java (OpenJDK 17)",
            pkgName = "openjdk-17",
            description = "OpenJDK compiler (javac) & JVM runtime",
            category = TermuxPkgCategory.COMPILERS,
            language = CodeLanguage.JAVA,
            binaries = listOf("javac", "java"),
            installCommand = "pkg install -y openjdk-17 || apt install -y openjdk-17",
            uninstallCommand = "pkg uninstall -y openjdk-17 || apt remove -y openjdk-17",
            runCommandBuilder = { file, dir, base -> "javac -d \"\$TMPDIR\" $file && java -cp \"\$TMPDIR\":$dir '$base'" }
        ),
        TermuxExtensionPkg(
            id = "kotlin",
            displayName = "Kotlin Compiler",
            pkgName = "kotlin",
            description = "Kotlin CLI compiler (kotlinc) on JVM",
            category = TermuxPkgCategory.COMPILERS,
            language = CodeLanguage.KOTLIN,
            binaries = listOf("kotlinc"),
            installCommand = "pkg install -y kotlin openjdk-17 || apt install -y kotlin openjdk-17",
            uninstallCommand = "pkg uninstall -y kotlin || apt remove -y kotlin",
            runCommandBuilder = { file, _, _ -> "kotlinc $file -include-runtime -d \"\$TMPDIR/ron_kt.jar\" && java -jar \"\$TMPDIR/ron_kt.jar\"" }
        ),
        TermuxExtensionPkg(
            id = "golang",
            displayName = "Go (Golang)",
            pkgName = "golang",
            description = "Go compiler, go run, and Go module toolchain",
            category = TermuxPkgCategory.COMPILERS,
            language = CodeLanguage.GO,
            binaries = listOf("go"),
            installCommand = "pkg install -y golang || apt install -y golang",
            uninstallCommand = "pkg uninstall -y golang || apt remove -y golang",
            runCommandBuilder = { file, _, _ -> "go run $file" }
        ),
        TermuxExtensionPkg(
            id = "rust",
            displayName = "Rust (rustc & Cargo)",
            pkgName = "rust",
            description = "Rust systems compiler and Cargo package manager",
            category = TermuxPkgCategory.COMPILERS,
            language = CodeLanguage.RUST,
            binaries = listOf("rustc"),
            installCommand = "pkg install -y rust || apt install -y rust",
            uninstallCommand = "pkg uninstall -y rust || apt remove -y rust",
            runCommandBuilder = { file, _, _ -> "rustc $file -o \"\$TMPDIR/ron_rs_bin\" && \"\$TMPDIR/ron_rs_bin\"" }
        ),
        TermuxExtensionPkg(
            id = "php",
            displayName = "PHP 8",
            pkgName = "php",
            description = "PHP CLI interpreter & built-in web server",
            category = TermuxPkgCategory.LANGUAGES,
            language = CodeLanguage.PHP,
            binaries = listOf("php"),
            installCommand = "pkg install -y php || apt install -y php",
            uninstallCommand = "pkg uninstall -y php || apt remove -y php",
            runCommandBuilder = { file, _, _ -> "php $file" }
        ),
        TermuxExtensionPkg(
            id = "ruby",
            displayName = "Ruby",
            pkgName = "ruby",
            description = "Ruby interpreter, irb, and gem toolchain",
            category = TermuxPkgCategory.LANGUAGES,
            language = CodeLanguage.RUBY,
            binaries = listOf("ruby"),
            installCommand = "pkg install -y ruby || apt install -y ruby",
            uninstallCommand = "pkg uninstall -y ruby || apt remove -y ruby",
            runCommandBuilder = { file, _, _ -> "ruby $file" }
        ),
        TermuxExtensionPkg(
            id = "lua",
            displayName = "Lua 5.4",
            pkgName = "lua54",
            description = "Lightweight embeddable Lua scripting interpreter",
            category = TermuxPkgCategory.LANGUAGES,
            language = CodeLanguage.LUA,
            binaries = listOf("lua54", "lua"),
            installCommand = "pkg install -y lua54 || apt install -y lua54",
            uninstallCommand = "pkg uninstall -y lua54 || apt remove -y lua54",
            runCommandBuilder = { file, _, _ -> "(command -v lua54 >/dev/null 2>&1 && lua54 $file) || lua $file" }
        ),
        TermuxExtensionPkg(
            id = "swift",
            displayName = "Swift",
            pkgName = "swift",
            description = "Swift compiler & REPL for Linux/Android",
            category = TermuxPkgCategory.COMPILERS,
            language = CodeLanguage.SWIFT,
            binaries = listOf("swift"),
            installCommand = "pkg install -y swift || apt install -y swift",
            uninstallCommand = "pkg uninstall -y swift || apt remove -y swift",
            runCommandBuilder = { file, _, _ -> "swift $file" }
        ),
        TermuxExtensionPkg(
            id = "dart",
            displayName = "Dart SDK",
            pkgName = "dart",
            description = "Dart CLI runtime & pub package manager",
            category = TermuxPkgCategory.LANGUAGES,
            language = CodeLanguage.DART,
            binaries = listOf("dart"),
            installCommand = "pkg install -y dart || apt install -y dart",
            uninstallCommand = "pkg uninstall -y dart || apt remove -y dart",
            runCommandBuilder = { file, _, _ -> "dart run $file" }
        ),
        TermuxExtensionPkg(
            id = "mono_cs",
            displayName = "C# (Mono / .NET)",
            pkgName = "mono",
            description = "C# compiler (mcs) and Mono runtime",
            category = TermuxPkgCategory.COMPILERS,
            language = CodeLanguage.CSHARP,
            binaries = listOf("mcs", "dotnet"),
            installCommand = "pkg install -y mono || apt install -y mono",
            uninstallCommand = "pkg uninstall -y mono || apt remove -y mono",
            runCommandBuilder = { file, _, _ -> "mcs $file -out:\"\$TMPDIR/ron_cs.exe\" && mono \"\$TMPDIR/ron_cs.exe\"" }
        ),
        TermuxExtensionPkg(
            id = "elixir",
            displayName = "Elixir",
            pkgName = "elixir",
            description = "Elixir functional language on Erlang BEAM VM",
            category = TermuxPkgCategory.LANGUAGES,
            language = CodeLanguage.ELIXIR,
            binaries = listOf("elixir"),
            installCommand = "pkg install -y elixir || apt install -y elixir",
            uninstallCommand = "pkg uninstall -y elixir || apt remove -y elixir",
            runCommandBuilder = { file, _, _ -> "elixir $file" }
        ),
        TermuxExtensionPkg(
            id = "scala",
            displayName = "Scala",
            pkgName = "scala",
            description = "Scala compiler and JVM scripting runtime",
            category = TermuxPkgCategory.COMPILERS,
            language = CodeLanguage.SCALA,
            binaries = listOf("scala"),
            installCommand = "pkg install -y scala openjdk-17 || apt install -y scala openjdk-17",
            uninstallCommand = "pkg uninstall -y scala || apt remove -y scala",
            runCommandBuilder = { file, _, _ -> "scala $file" }
        ),
        TermuxExtensionPkg(
            id = "r_lang",
            displayName = "R Language",
            pkgName = "r-base",
            description = "Statistical computing Rscript interpreter",
            category = TermuxPkgCategory.LANGUAGES,
            language = CodeLanguage.R,
            binaries = listOf("Rscript", "R"),
            installCommand = "pkg install -y r-base || apt install -y r-base",
            uninstallCommand = "pkg uninstall -y r-base || apt remove -y r-base",
            runCommandBuilder = { file, _, _ -> "Rscript $file" }
        ),
        TermuxExtensionPkg(
            id = "sqlite",
            displayName = "SQLite 3",
            pkgName = "sqlite",
            description = "SQLite 3 CLI database engine for running .sql scripts",
            category = TermuxPkgCategory.LANGUAGES,
            language = CodeLanguage.SQL,
            binaries = listOf("sqlite3"),
            installCommand = "pkg install -y sqlite || apt install -y sqlite",
            uninstallCommand = "pkg uninstall -y sqlite || apt remove -y sqlite",
            runCommandBuilder = { file, _, _ -> "sqlite3 :memory: < $file" }
        ),
        TermuxExtensionPkg(
            id = "shell_sh",
            displayName = "Linux Shell (sh / bash)",
            pkgName = "bash",
            description = "POSIX /system/bin/sh (built-in) or GNU Bash via pkg",
            category = TermuxPkgCategory.LANGUAGES,
            language = CodeLanguage.SHELL,
            binaries = listOf("bash", "sh"),
            installCommand = "pkg install -y bash || apt install -y bash",
            uninstallCommand = "pkg uninstall -y bash || apt remove -y bash",
            runCommandBuilder = { file, _, _ -> "(command -v bash >/dev/null 2>&1 && bash $file) || sh $file" }
        ),
        // Dev Tools & Linux CLI Extensions
        TermuxExtensionPkg(
            id = "git_cli",
            displayName = "Git CLI",
            pkgName = "git",
            description = "Full native Git command-line version control",
            category = TermuxPkgCategory.DEV_TOOLS,
            binaries = listOf("git"),
            installCommand = "pkg install -y git || apt install -y git",
            uninstallCommand = "pkg uninstall -y git || apt remove -y git"
        ),
        TermuxExtensionPkg(
            id = "curl_cli",
            displayName = "cURL",
            pkgName = "curl",
            description = "HTTP/HTTPS transfer & API testing CLI",
            category = TermuxPkgCategory.DEV_TOOLS,
            binaries = listOf("curl"),
            installCommand = "pkg install -y curl || apt install -y curl",
            uninstallCommand = "pkg uninstall -y curl || apt remove -y curl"
        ),
        TermuxExtensionPkg(
            id = "wget_cli",
            displayName = "GNU Wget",
            pkgName = "wget",
            description = "Command-line file downloader for Linux",
            category = TermuxPkgCategory.DEV_TOOLS,
            binaries = listOf("wget"),
            installCommand = "pkg install -y wget || apt install -y wget",
            uninstallCommand = "pkg uninstall -y wget || apt remove -y wget"
        ),
        TermuxExtensionPkg(
            id = "make_build",
            displayName = "GNU Make & CMake",
            pkgName = "make cmake",
            description = "Build automation tools for C/C++ and multi-file projects",
            category = TermuxPkgCategory.DEV_TOOLS,
            binaries = listOf("make", "cmake"),
            installCommand = "pkg install -y make cmake || apt install -y make cmake",
            uninstallCommand = "pkg uninstall -y make cmake || apt remove -y make cmake"
        ),
        TermuxExtensionPkg(
            id = "openssh",
            displayName = "OpenSSH (ssh / scp)",
            pkgName = "openssh",
            description = "SSH client, ssh-keygen, and secure remote server login",
            category = TermuxPkgCategory.DEV_TOOLS,
            binaries = listOf("ssh"),
            installCommand = "pkg install -y openssh || apt install -y openssh",
            uninstallCommand = "pkg uninstall -y openssh || apt remove -y openssh"
        ),
        TermuxExtensionPkg(
            id = "vim_editor",
            displayName = "Vim & Nano",
            pkgName = "vim nano",
            description = "Terminal-based Linux text editors",
            category = TermuxPkgCategory.DEV_TOOLS,
            binaries = listOf("vim", "nano"),
            installCommand = "pkg install -y vim nano || apt install -y vim nano",
            uninstallCommand = "pkg uninstall -y vim nano || apt remove -y vim nano"
        )
    )

    fun packageForLanguage(language: CodeLanguage): TermuxExtensionPkg? =
        catalog.firstOrNull { it.language == language }

    fun isDirectlyRunnableInTermux(language: CodeLanguage): Boolean =
        packageForLanguage(language)?.runCommandBuilder != null

    /**
     * Checks all candidate binary directories in RonIDE's Termux prefix and Android system PATH
     * to determine whether a binary is installed and executable.
     */
    fun searchBinDirs(appFilesDir: File): List<File> {
        val termuxPrefixBin = com.termux.shared.termux.TermuxConstants.TERMUX_BIN_PREFIX_DIR
        val localPrefixBin = File(appFilesDir, "usr/bin")
        val termuxHomeBin = File(com.termux.shared.termux.TermuxConstants.TERMUX_HOME_DIR, ".local/bin")
        val localNpmBin = File(appFilesDir, "usr/local/bin")
        val systemPaths = (System.getenv("PATH") ?: "/system/bin:/system/xbin:/sbin:/vendor/bin")
            .split(':')
            .filter { it.isNotBlank() }
            .map { File(it) }
        return listOf(termuxPrefixBin, localPrefixBin, termuxHomeBin, localNpmBin).distinctBy { it.absolutePath } + systemPaths
    }

    fun isPackageInstalled(pkg: TermuxExtensionPkg, appFilesDir: File): Boolean {
        val dirs = searchBinDirs(appFilesDir)
        return pkg.binaries.any { bin ->
            dirs.any { dir ->
                val f = File(dir, bin)
                f.exists() && f.isFile && f.canExecute()
            }
        }
    }

    fun detectInstalledIds(appFilesDir: File): Set<String> {
        return catalog.filter { isPackageInstalled(it, appFilesDir) }.map { it.id }.toSet()
    }

    fun buildRunCommand(pkg: TermuxExtensionPkg, file: File): String? {
        val builder = pkg.runCommandBuilder ?: return null
        val quotedPath = shellQuote(file.absolutePath)
        val quotedDir = shellQuote(file.parentFile?.absolutePath ?: ".")
        val baseNoExt = file.name.substringBeforeLast('.')
        return builder(quotedPath, quotedDir, baseNoExt)
    }

    fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
