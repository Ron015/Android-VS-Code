package com.example.data.terminal

import androidx.compose.runtime.Immutable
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

@Immutable
data class TermuxExtensionPkg(
    val id: String,
    val displayName: String,
    val pkgName: String,
    val description: String,
    val category: TermuxPkgCategory,
    val tab: TermuxCatalogTab = when (category) {
        TermuxPkgCategory.LANGUAGES, TermuxPkgCategory.COMPILERS, TermuxPkgCategory.WEB_JS -> TermuxCatalogTab.LANGUAGES
        TermuxPkgCategory.DEV_TOOLS -> TermuxCatalogTab.EXTENSIONS
        else -> TermuxCatalogTab.EXTENSIONS
    },
    val repo: TermuxAptRepo = TermuxAptRepo.MAIN,
    val version: String = "",
    val installedSizeKb: Long = 0L,
    val section: String = "",
    val homepage: String = "",
    val isFeatured: Boolean = true,
    val language: CodeLanguage? = null,
    val binaries: List<String> = emptyList(),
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
            displayName = "Java (OpenJDK 21)",
            pkgName = "openjdk-21",
            description = "OpenJDK compiler (javac) & JVM runtime",
            category = TermuxPkgCategory.COMPILERS,
            language = CodeLanguage.JAVA,
            binaries = listOf("javac", "java"),
            installCommand = "apt install -y openjdk-21 || apt install -y openjdk-17 || pkg install -y openjdk-21",
            uninstallCommand = "apt remove -y openjdk-21 openjdk-17 || pkg uninstall -y openjdk-21",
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
        ),
        // Optional User Repo & Pre-installed X11 GUI Ecosystem
        TermuxExtensionPkg(
            id = "tur_repo",
            displayName = "TUR Repository (Optional)",
            pkgName = "tur-repo",
            description = "Community user repository (code-server, firefox, chromium, extra runtimes & libs)",
            category = TermuxPkgCategory.DEV_TOOLS,
            tab = TermuxCatalogTab.EXTENSIONS,
            repo = TermuxAptRepo.MAIN,
            binaries = emptyList(),
            installCommand = "apt install -y tur-repo || pkg install -y tur-repo",
            uninstallCommand = "apt remove -y tur-repo || pkg uninstall -y tur-repo"
        ),
        TermuxExtensionPkg(
            id = "x11_repo",
            displayName = "X11 Repository (Pre-installed)",
            pkgName = "x11-repo",
            description = "Official X11 GUI packages repository (XFCE4, Openbox, Tkinter, GTK, Qt)",
            category = TermuxPkgCategory.DEV_TOOLS,
            tab = TermuxCatalogTab.EXTENSIONS,
            repo = TermuxAptRepo.X11,
            binaries = emptyList(),
            installCommand = "apt install -y x11-repo || pkg install -y x11-repo",
            uninstallCommand = "echo 'x11-repo is pre-installed by RonIDE'"
        ),
        TermuxExtensionPkg(
            id = "termux_x11_embedded",
            displayName = "Termux:X11 Multi-Display Server",
            pkgName = "termux-x11-nightly",
            description = "Embedded multi-display X11 GUI server (:0, :1...) built directly into RonIDE",
            category = TermuxPkgCategory.DEV_TOOLS,
            tab = TermuxCatalogTab.EXTENSIONS,
            repo = TermuxAptRepo.X11,
            binaries = listOf("termux-x11"),
            installCommand = "termux-x11 :0",
            uninstallCommand = "termux-x11 --list"
        ),
        TermuxExtensionPkg(
            id = "python_tkinter",
            displayName = "Python Tkinter GUI",
            pkgName = "python-tkinter",
            description = "Tcl/Tk GUI library for building Python desktop apps on Termux:X11",
            category = TermuxPkgCategory.LANGUAGES,
            tab = TermuxCatalogTab.LIBS,
            repo = TermuxAptRepo.X11,
            binaries = emptyList(),
            installCommand = "pkg install -y python-tkinter || apt install -y python-tkinter",
            uninstallCommand = "pkg uninstall -y python-tkinter || apt remove -y python-tkinter"
        ),
        TermuxExtensionPkg(
            id = "xfce4_desktop",
            displayName = "XFCE4 Desktop (X11)",
            pkgName = "xfce4",
            description = "Lightweight Linux desktop environment for Termux:X11 GUI display",
            category = TermuxPkgCategory.DEV_TOOLS,
            tab = TermuxCatalogTab.EXTENSIONS,
            repo = TermuxAptRepo.X11,
            binaries = listOf("xfce4-session", "startxfce4"),
            installCommand = "pkg install -y xfce4 || apt install -y xfce4",
            uninstallCommand = "pkg uninstall -y xfce4 || apt remove -y xfce4"
        ),
        TermuxExtensionPkg(
            id = "openbox_wm",
            displayName = "Openbox Window Manager",
            pkgName = "openbox",
            description = "Fast, lightweight X11 window manager for GUI apps",
            category = TermuxPkgCategory.DEV_TOOLS,
            tab = TermuxCatalogTab.EXTENSIONS,
            repo = TermuxAptRepo.X11,
            binaries = listOf("openbox"),
            installCommand = "pkg install -y openbox || apt install -y openbox",
            uninstallCommand = "pkg uninstall -y openbox || apt remove -y openbox"
        ),
        TermuxExtensionPkg(
            id = "xterm_gui",
            displayName = "XTerm & X11 Apps",
            pkgName = "xterm",
            description = "Classic X11 terminal emulator for testing GUI displays",
            category = TermuxPkgCategory.DEV_TOOLS,
            tab = TermuxCatalogTab.EXTENSIONS,
            repo = TermuxAptRepo.X11,
            binaries = listOf("xterm"),
            installCommand = "pkg install -y xterm || apt install -y xterm",
            uninstallCommand = "pkg uninstall -y xterm || apt remove -y xterm"
        ),
        TermuxExtensionPkg(
            id = "xorg_xclock",
            displayName = "XClock (X11 GUI Test)",
            pkgName = "xorg-xclock",
            description = "Lightweight X11 analog/digital clock to verify DISPLAY=:0 GUI output",
            category = TermuxPkgCategory.DEV_TOOLS,
            tab = TermuxCatalogTab.EXTENSIONS,
            repo = TermuxAptRepo.X11,
            binaries = listOf("xclock"),
            installCommand = "pkg install -y xorg-xclock || apt install -y xorg-xclock",
            uninstallCommand = "pkg uninstall -y xorg-xclock || apt remove -y xorg-xclock"
        ),
        TermuxExtensionPkg(
            id = "code_server_tur",
            displayName = "VS Code Server (TUR)",
            pkgName = "code-server",
            description = "Run VS Code in browser or WebView from Termux User Repository",
            category = TermuxPkgCategory.DEV_TOOLS,
            tab = TermuxCatalogTab.EXTENSIONS,
            repo = TermuxAptRepo.TUR,
            binaries = listOf("code-server"),
            installCommand = "pkg install -y code-server || apt install -y code-server",
            uninstallCommand = "pkg uninstall -y code-server || apt remove -y code-server"
        ),
        TermuxExtensionPkg(
            id = "firefox_tur",
            displayName = "Firefox Browser (X11/TUR)",
            pkgName = "firefox",
            description = "Mozilla Firefox desktop browser for Termux:X11 GUI display",
            category = TermuxPkgCategory.DEV_TOOLS,
            tab = TermuxCatalogTab.EXTENSIONS,
            repo = TermuxAptRepo.X11,
            binaries = listOf("firefox"),
            installCommand = "pkg install -y firefox || apt install -y firefox",
            uninstallCommand = "pkg uninstall -y firefox || apt remove -y firefox"
        ),
        TermuxExtensionPkg(
            id = "chromium_tur",
            displayName = "Chromium Browser (TUR)",
            pkgName = "chromium",
            description = "Chromium desktop browser from Termux User Repository (TUR)",
            category = TermuxPkgCategory.DEV_TOOLS,
            tab = TermuxCatalogTab.EXTENSIONS,
            repo = TermuxAptRepo.TUR,
            binaries = listOf("chromium", "chromium-browser"),
            installCommand = "pkg install -y chromium || apt install -y chromium",
            uninstallCommand = "pkg uninstall -y chromium || apt remove -y chromium"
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

    fun isPackageInstalled(
        pkg: TermuxExtensionPkg,
        appFilesDir: File,
        installedDpkgNames: Set<String> = emptySet()
    ): Boolean {
        val primaryPkg = pkg.pkgName.substringBefore(' ').trim()
        if (primaryPkg.isNotEmpty() && primaryPkg in installedDpkgNames) {
            return true
        }
        val dirs = searchBinDirs(appFilesDir)
        return pkg.binaries.any { bin ->
            dirs.any { dir ->
                val f = File(dir, bin)
                f.exists() && f.isFile && (f.canExecute() || dir.absolutePath.startsWith(appFilesDir.absolutePath))
            }
        }
    }

    fun detectInstalledIds(
        appFilesDir: File,
        packages: List<TermuxExtensionPkg> = catalog,
        installedDpkgNames: Set<String> = TermuxRepoCatalogService.readInstalledDpkgPackages()
    ): Set<String> {
        val dirs = searchBinDirs(appFilesDir)
        val existingBins = HashSet<String>(256)
        dirs.forEach { dir ->
            if (dir.isDirectory) {
                dir.list()?.forEach { existingBins.add(it) }
            }
        }
        val installedIds = HashSet<String>(installedDpkgNames.size + 32)
        packages.forEach { pkg ->
            val primaryPkg = pkg.pkgName.substringBefore(' ').trim()
            val byDpkg = primaryPkg.isNotEmpty() && primaryPkg in installedDpkgNames
            val byBin = pkg.binaries.any { it in existingBins }
            if (byDpkg || byBin) {
                installedIds.add(pkg.id)
            }
        }
        return installedIds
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
