package com.example.data.terminal

import android.content.Context
import android.os.Build
import com.termux.shared.termux.TermuxConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

enum class TermuxCatalogTab(val label: String) {
    LANGUAGES("Languages"),
    EXTENSIONS("Extensions"),
    LIBS("Libs")
}

enum class TermuxAptRepo(val id: String, val label: String, val shortBadge: String) {
    MAIN("main", "Main", "MAIN"),
    X11("x11", "X11", "X11"),
    TUR("tur", "TUR", "TUR")
}

data class TermuxRepoSyncResult(
    val packages: List<TermuxExtensionPkg>,
    val installedDpkgNames: Set<String>,
    val arch: String,
    val sourceLabel: String,
    val totalRepoCount: Int,
    val mainCount: Int,
    val x11Count: Int,
    val turCount: Int,
    val fromNetwork: Boolean,
    val errorMessage: String? = null
)

/**
 * Fetches, caches, and parses all three official Termux APT repositories in parallel:
 * 1. `termux-main` (Core packages)
 * 2. `x11-repo` (`termux-x11` GUI & desktop packages)
 * 3. `tur-repo` (Termux User Repository — `tur.kcubeterm.com`)
 *
 * Mirrors all three indexes into `$PREFIX/var/lib/apt/lists/` so shell `pkg` / `apt`
 * immediately shares them, reads `$PREFIX/var/lib/dpkg/status` for installed state,
 * and classifies every package into Languages, Extensions, or Libs.
 */
object TermuxRepoCatalogService {

    private const val CACHE_MAX_AGE_MS = 12L * 60L * 60L * 1000L // 12 hours

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private data class RepoEndpoint(
        val repo: TermuxAptRepo,
        val cachePrefix: String,
        val aptListFileName: String,
        val mirrorTemplates: List<Pair<String, String>> // mirrorLabel -> url with {arch}
    )

    private val REPO_ENDPOINTS = listOf(
        RepoEndpoint(
            repo = TermuxAptRepo.MAIN,
            cachePrefix = "termux_packages_main",
            aptListFileName = "termux-main_Packages",
            mirrorTemplates = listOf(
                "packages-cf.termux.dev" to "https://packages-cf.termux.dev/apt/termux-main/dists/stable/main/binary-{arch}/Packages.gz",
                "packages.termux.dev" to "https://packages.termux.dev/apt/termux-main/dists/stable/main/binary-{arch}/Packages.gz",
                "mirror.fcix.net" to "https://mirror.fcix.net/termux/termux-main/dists/stable/main/binary-{arch}/Packages.gz",
                "grimler.se" to "https://grimler.se/termux/termux-main/dists/stable/main/binary-{arch}/Packages.gz"
            )
        ),
        RepoEndpoint(
            repo = TermuxAptRepo.X11,
            cachePrefix = "termux_packages_x11",
            aptListFileName = "termux-x11_Packages",
            mirrorTemplates = listOf(
                "packages-cf.termux.dev" to "https://packages-cf.termux.dev/apt/termux-x11/dists/x11/main/binary-{arch}/Packages.gz",
                "packages.termux.dev" to "https://packages.termux.dev/apt/termux-x11/dists/x11/main/binary-{arch}/Packages.gz",
                "mirror.fcix.net" to "https://mirror.fcix.net/termux/termux-x11/dists/x11/main/binary-{arch}/Packages.gz",
                "grimler.se" to "https://grimler.se/termux/termux-x11/dists/x11/main/binary-{arch}/Packages.gz"
            )
        ),
        RepoEndpoint(
            repo = TermuxAptRepo.TUR,
            cachePrefix = "termux_packages_tur",
            aptListFileName = "termux-tur_Packages",
            mirrorTemplates = listOf(
                "tur.kcubeterm.com" to "https://tur.kcubeterm.com/dists/tur-packages/tur/binary-{arch}/Packages.gz",
                "loli.termux.dev" to "https://loli.termux.dev/tur/dists/tur-packages/tur/binary-{arch}/Packages.gz",
                "tur-on-device" to "https://tur.kcubeterm.com/dists/tur-packages/tur-on-device/binary-{arch}/Packages.gz"
            )
        )
    )

    private val FEATURED_EXTENSION_NAMES = setOf(
        "git", "gh", "curl", "wget", "openssh", "vim", "neovim", "nano", "tmux",
        "cmake", "make", "ninja", "gradle", "maven", "ant", "ripgrep", "fd", "fzf",
        "jq", "yq", "bat", "eza", "htop", "btop", "fastfetch", "tree", "zip", "unzip",
        "7zip", "tar", "gzip", "rsync", "nmap", "httpie", "nginx", "apache2", "caddy",
        "mariadb", "postgresql", "redis", "ffmpeg", "imagemagick", "pandoc", "lazygit",
        "shellcheck", "ruff", "clang-format", "tree-sitter", "mc", "ranger", "man",
        "less", "grep", "sed", "gawk", "findutils", "diffutils", "patch", "openssl-tool",
        "proot", "proot-distro", "termux-api", "termux-tools",
        // Popular X11 & TUR packages
        "xfce4", "openbox", "fluxbox", "i3", "lxqt", "mate-desktop", "xterm", "xorg-xclock",
        "xorg-xeyes", "tigervnc", "geany", "mousepad", "thunar", "gimp", "inkscape",
        "vlc", "mpv-x", "firefox", "chromium", "code-server", "electron", "godot",
        "blender", "libreoffice", "wireshark-gtk", "mesa-zink", "virglrenderer-android"
    )

    private val LANGUAGE_EXACT_NAMES = setOf(
        "python", "python2", "pypy", "pypy3", "micropython", "cython",
        "nodejs", "nodejs-lts", "deno", "bun", "typescript", "esbuild",
        "clang", "gcc", "gcc-14", "gcc-13", "gcc-12", "gcc-11", "llvm", "lld", "lldb",
        "binutils", "binutils-is-llvm",
        "openjdk-17", "openjdk-21", "ecj", "kotlin", "scala", "groovy", "clojure", "leiningen",
        "golang", "gopls", "tinygo", "rust", "rust-analyzer", "cargo-c",
        "php", "php-fpm", "php-apache", "composer",
        "ruby", "lua51", "lua52", "lua53", "lua54", "luajit", "luarocks",
        "perl", "raku", "zig", "nim", "ocaml", "opam", "ghc", "cabal-install",
        "erlang", "elixir", "gleam", "swift", "dart", "mono", "dotnet", "dotnet8.0", "dotnet9.0",
        "julia", "r-base", "gfortran", "flang", "crystal", "ldc", "fpc",
        "nasm", "yasm", "fasm", "tcl", "tk", "racket", "guile", "chicken",
        "sbcl", "clisp", "ecl", "swi-prolog", "gprolog", "vlang", "odin",
        "gnucobol", "gforth", "gnu-smalltalk", "octave", "maxima", "sqlite",
        "bash", "dash", "zsh", "fish", "nushell", "tcsh", "ksh", "mksh",
        "valac", "haxe", "janet", "wren", "squirrel", "quickjs", "duktape",
        "emscripten", "wasmtime", "wasmer", "wabt", "binaryen", "bc", "dc",
        "awk", "gawk", "mawk", "jq", "perl-rename", "racket-minimal", "codon", "mojo"
    )

    private val LANGUAGE_PREFIXES = listOf(
        "openjdk-", "golang-", "rust-", "clang-", "llvm-", "gcc-", "lua5",
        "php-", "ocaml-", "ghc-", "haskell-", "erlang-", "elixir-", "zig-",
        "nim-", "kotlin-", "scala-", "swift-", "dart-", "mono-", "dotnet",
        "ruby-", "python-pip", "nodejs-"
    )

    private val LIB_PREFIXES = listOf(
        "lib", "python-", "perl-", "r-", "lua-", "boost", "eigen", "opencv",
        "openssl", "ncurses", "zlib", "zstd", "bzip2", "readline", "glib",
        "gtk", "qt5-", "qt6-", "sdl", "mesa", "vulkan", "freetype", "fontconfig",
        "harfbuzz", "cairo", "pango", "pixman", "expat", "gettext", "pcre",
        "gmp", "mpfr", "icu", "protobuf", "grpc", "abseil", "fmt", "spdlog",
        "nlohmann-json", "c-ares", "nghttp2", "brotli", "lz4", "xxhash",
        "utf8proc", "oniguruma", "jsoncpp", "rapidjson", "yaml-cpp", "tomlplusplus",
        "xorgproto", "xorg-font-", "wayland", "alsa-", "pulseaudio", "openblas",
        "lapack", "fftw", "gsl", "ceres-solver", "suitesparse", "hdf5",
        "netcdf", "gdal", "geos", "proj", "spatialite", "sqlite-tcl",
        "ca-certificates", "termux-exec", "ndk-sysroot", "ndk-multilib"
    )

    private val LIB_SUFFIXES = listOf(
        "-static", "-dev", "-libs", "-lib", "-headers", "-common", "-data", "-gir"
    )

    fun detectTermuxArch(): String {
        val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        return when {
            abi.startsWith("arm64") -> "aarch64"
            abi.startsWith("armeabi") -> "arm"
            abi.startsWith("x86_64") -> "x86_64"
            abi.startsWith("x86") -> "i686"
            else -> "aarch64"
        }
    }

    /**
     * Parses `$PREFIX/var/lib/dpkg/status` to get the exact set of all installed Termux APT package names.
     */
    fun readInstalledDpkgPackages(): Set<String> {
        val statusFile = File(TermuxConstants.TERMUX_PREFIX_DIR, "var/lib/dpkg/status")
        if (!statusFile.exists() || !statusFile.isFile) return emptySet()
        val installed = HashSet<String>(128)
        runCatching {
            BufferedReader(InputStreamReader(FileInputStream(statusFile), Charsets.UTF_8), 16 * 1024).use { reader ->
                var currentPkg: String? = null
                var isInstalled = false
                var line = reader.readLine()
                while (line != null) {
                    if (line.isEmpty()) {
                        if (currentPkg != null && isInstalled) {
                            installed.add(currentPkg)
                        }
                        currentPkg = null
                        isInstalled = false
                    } else if (line.startsWith("Package:")) {
                        currentPkg = line.substring(8).trim()
                    } else if (line.startsWith("Status:")) {
                        isInstalled = line.contains("installed") && !line.contains("deinstall") && !line.contains("not-installed")
                    }
                    line = reader.readLine()
                }
                if (currentPkg != null && isInstalled) {
                    installed.add(currentPkg)
                }
            }
        }
        return installed
    }

    private data class SingleRepoFetch(
        val repo: TermuxAptRepo,
        val packages: List<RawAptPkg>,
        val fromNetwork: Boolean,
        val mirrorLabel: String?,
        val error: String?
    )

    suspend fun loadCatalog(context: Context, forceRefresh: Boolean = false): TermuxRepoSyncResult =
        withContext(Dispatchers.IO) {
            val arch = detectTermuxArch()
            val installedDpkg = readInstalledDpkgPackages()
            val aptListsDir = File(TermuxConstants.TERMUX_PREFIX_DIR, "var/lib/apt/lists")

            val fetches = coroutineScope {
                REPO_ENDPOINTS.map { ep ->
                    async { fetchSingleRepo(context, ep, arch, aptListsDir, forceRefresh) }
                }.map { it.await() }
            }

            val mainPkgs = fetches.firstOrNull { it.repo == TermuxAptRepo.MAIN }?.packages.orEmpty()
            val x11Pkgs = fetches.firstOrNull { it.repo == TermuxAptRepo.X11 }?.packages.orEmpty()
            val turPkgs = fetches.firstOrNull { it.repo == TermuxAptRepo.TUR }?.packages.orEmpty()
            val allRaw = mainPkgs + x11Pkgs + turPkgs
            val anyNetwork = fetches.any { it.fromNetwork }
            val errors = fetches.mapNotNull { it.error }

            if (allRaw.isNotEmpty()) {
                val merged = mergeWithCuratedCatalog(allRaw, installedDpkg)
                val syncedRepos = buildList {
                    if (mainPkgs.isNotEmpty()) add("main")
                    if (x11Pkgs.isNotEmpty()) add("x11")
                    if (turPkgs.isNotEmpty()) add("tur")
                }.joinToString(" + ")
                val sourceLabel = "$syncedRepos ($arch)"
                return@withContext TermuxRepoSyncResult(
                    packages = merged,
                    installedDpkgNames = installedDpkg,
                    arch = arch,
                    sourceLabel = sourceLabel,
                    totalRepoCount = allRaw.size,
                    mainCount = mainPkgs.size,
                    x11Count = x11Pkgs.size,
                    turCount = turPkgs.size,
                    fromNetwork = anyNetwork,
                    errorMessage = if (mainPkgs.isEmpty() && errors.isNotEmpty()) errors.first() else null
                )
            }

            TermuxRepoSyncResult(
                packages = TermuxRuntimeRegistry.catalog,
                installedDpkgNames = installedDpkg,
                arch = arch,
                sourceLabel = "Built-in catalog (offline)",
                totalRepoCount = TermuxRuntimeRegistry.catalog.size,
                mainCount = TermuxRuntimeRegistry.catalog.count { it.repo == TermuxAptRepo.MAIN },
                x11Count = TermuxRuntimeRegistry.catalog.count { it.repo == TermuxAptRepo.X11 },
                turCount = TermuxRuntimeRegistry.catalog.count { it.repo == TermuxAptRepo.TUR },
                fromNetwork = false,
                errorMessage = errors.firstOrNull() ?: "Unable to reach Termux APT mirrors"
            )
        }

    private fun fetchSingleRepo(
        context: Context,
        ep: RepoEndpoint,
        arch: String,
        aptListsDir: File,
        forceRefresh: Boolean
    ): SingleRepoFetch {
        val cacheFile = File(context.cacheDir, "${ep.cachePrefix}_$arch.txt")
        val localAptFile = File(aptListsDir, ep.aptListFileName)

        // 1. Fast path: fresh local cache or on-device apt index
        if (!forceRefresh) {
            val bestLocal = when {
                localAptFile.exists() && localAptFile.length() > 10_000L -> localAptFile
                cacheFile.exists() && cacheFile.length() > 10_000L &&
                    (System.currentTimeMillis() - cacheFile.lastModified()) < CACHE_MAX_AGE_MS -> cacheFile
                else -> null
            }
            if (bestLocal != null) {
                val parsed = parsePackagesFile(bestLocal, ep.repo)
                if (parsed.isNotEmpty()) {
                    return SingleRepoFetch(ep.repo, parsed, fromNetwork = false, mirrorLabel = "cached", error = null)
                }
            }
        }

        // 2. Live download from official repo mirrors
        var lastError: String? = null
        for ((mirrorName, template) in ep.mirrorTemplates) {
            val url = template.replace("{arch}", arch)
            val downloaded = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "RonIDE-TermuxPkgCatalog/2.0")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("HTTP ${response.code} from $mirrorName")
                    }
                    val body = response.body ?: throw IllegalStateException("Empty body from $mirrorName")
                    val tmpFile = File(context.cacheDir, "${ep.cachePrefix}_${arch}.tmp")
                    GZIPInputStream(body.byteStream()).use { gis ->
                        FileOutputStream(tmpFile).use { fos ->
                            gis.copyTo(fos, 32 * 1024)
                        }
                    }
                    if (tmpFile.length() < 1_024L) {
                        tmpFile.delete()
                        throw IllegalStateException("Incomplete index from $mirrorName")
                    }
                    tmpFile.renameTo(cacheFile)
                    // Mirror to $PREFIX/var/lib/apt/lists so shell `pkg` shares it immediately
                    if (TermuxConstants.TERMUX_PREFIX_DIR.isDirectory) {
                        runCatching {
                            aptListsDir.mkdirs()
                            cacheFile.copyTo(localAptFile, overwrite = true)
                        }
                    }
                    mirrorName
                }
            }
            if (downloaded.isSuccess) {
                val parsed = parsePackagesFile(cacheFile, ep.repo)
                if (parsed.isNotEmpty()) {
                    return SingleRepoFetch(ep.repo, parsed, fromNetwork = true, mirrorLabel = downloaded.getOrNull(), error = null)
                }
            } else {
                lastError = downloaded.exceptionOrNull()?.message
            }
        }

        // 3. Stale cache fallback
        if (cacheFile.exists() && cacheFile.length() > 1_024L) {
            val parsed = parsePackagesFile(cacheFile, ep.repo)
            if (parsed.isNotEmpty()) {
                return SingleRepoFetch(ep.repo, parsed, fromNetwork = false, mirrorLabel = "offline", error = lastError)
            }
        }

        return SingleRepoFetch(ep.repo, emptyList(), fromNetwork = false, mirrorLabel = null, error = lastError)
    }

    private data class RawAptPkg(
        val name: String,
        val repo: TermuxAptRepo,
        val version: String,
        val installedSizeKb: Long,
        val section: String,
        val homepage: String,
        val description: String
    )

    private fun parsePackagesFile(file: File, repo: TermuxAptRepo): List<RawAptPkg> {
        val result = ArrayList<RawAptPkg>(1024)
        val seen = HashSet<String>(1024)
        BufferedReader(InputStreamReader(FileInputStream(file), Charsets.UTF_8), 64 * 1024).use { reader ->
            var name: String? = null
            var version = ""
            var sizeKb = 0L
            var section = ""
            var homepage = ""
            var description = ""

            fun flush() {
                val n = name
                if (!n.isNullOrBlank() && seen.add(n)) {
                    result.add(
                        RawAptPkg(
                            name = n,
                            repo = repo,
                            version = version,
                            installedSizeKb = sizeKb,
                            section = section,
                            homepage = homepage,
                            description = description.ifBlank { "Termux ${repo.label} APT package ($n)" }
                        )
                    )
                }
                name = null
                version = ""
                sizeKb = 0L
                section = ""
                homepage = ""
                description = ""
            }

            var line = reader.readLine()
            while (line != null) {
                if (line.isEmpty()) {
                    flush()
                } else if (line[0] != ' ' && line[0] != '\t') {
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val key = line.substring(0, colon)
                        val value = line.substring(colon + 1).trim()
                        when (key) {
                            "Package" -> name = value
                            "Version" -> version = value
                            "Installed-Size" -> sizeKb = value.toLongOrNull() ?: 0L
                            "Section" -> section = value
                            "Homepage" -> homepage = value
                            "Description" -> description = value
                        }
                    }
                }
                line = reader.readLine()
            }
            flush()
        }
        return result
    }

    private fun mergeWithCuratedCatalog(
        rawList: List<RawAptPkg>,
        installedDpkg: Set<String>
    ): List<TermuxExtensionPkg> {
        val rawByName = HashMap<String, RawAptPkg>(rawList.size)
        rawList.forEach { raw ->
            if (!rawByName.containsKey(raw.name)) {
                rawByName[raw.name] = raw
            }
        }

        val merged = ArrayList<TermuxExtensionPkg>(rawList.size + 48)
        val handledPkgNames = HashSet<String>(64)

        // 1. Add all curated runnable languages, X11 GUI & TUR dev tools enriched with live APT metadata
        TermuxRuntimeRegistry.catalog.forEach { curated ->
            val primaryPkgName = curated.pkgName.substringBefore(' ').trim()
            val live = rawByName[primaryPkgName]
            handledPkgNames.add(primaryPkgName)
            merged.add(
                curated.copy(
                    repo = live?.repo ?: curated.repo,
                    version = live?.version ?: curated.version,
                    installedSizeKb = live?.installedSizeKb ?: curated.installedSizeKb,
                    section = live?.section ?: curated.section,
                    homepage = live?.homepage ?: curated.homepage,
                    isFeatured = true
                )
            )
        }

        // 2. Add every unique package from Main + X11 + TUR repos classified into Languages / Extensions / Libs
        val emitted = HashSet<String>(rawList.size)
        rawList.forEach { raw ->
            if (raw.name in handledPkgNames || !emitted.add(raw.name)) return@forEach
            val tab = classifyPackageTab(raw)
            val isFeatured = tab == TermuxCatalogTab.EXTENSIONS && raw.name in FEATURED_EXTENSION_NAMES
            val category = when (tab) {
                TermuxCatalogTab.LANGUAGES -> TermuxPkgCategory.LANGUAGES
                TermuxCatalogTab.EXTENSIONS -> TermuxPkgCategory.DEV_TOOLS
                TermuxCatalogTab.LIBS -> TermuxPkgCategory.DEV_TOOLS
            }
            merged.add(
                TermuxExtensionPkg(
                    id = "apt_${raw.repo.id}_${raw.name}",
                    displayName = raw.name,
                    pkgName = raw.name,
                    description = raw.description,
                    category = category,
                    tab = tab,
                    repo = raw.repo,
                    version = raw.version,
                    installedSizeKb = raw.installedSizeKb,
                    section = raw.section,
                    homepage = raw.homepage,
                    isFeatured = isFeatured,
                    language = null,
                    binaries = listOf(raw.name),
                    installCommand = "pkg install -y ${raw.name} || apt install -y ${raw.name}",
                    uninstallCommand = "pkg uninstall -y ${raw.name} || apt remove -y ${raw.name}"
                )
            )
        }

        // Sort: featured first, then installed, then alphabetical
        return merged.sortedWith(
            compareByDescending<TermuxExtensionPkg> { it.isFeatured }
                .thenByDescending { it.pkgName.substringBefore(' ') in installedDpkg }
                .thenBy { it.displayName.lowercase() }
        )
    }

    private fun classifyPackageTab(raw: RawAptPkg): TermuxCatalogTab {
        val name = raw.name.lowercase()
        val desc = raw.description.lowercase()
        val sec = raw.section.lowercase()

        if (name in LANGUAGE_EXACT_NAMES) return TermuxCatalogTab.LANGUAGES

        if (LIB_SUFFIXES.any { name.endsWith(it) }) return TermuxCatalogTab.LIBS
        if (name.startsWith("lib") && !name.startsWith("libre")) return TermuxCatalogTab.LIBS
        if (sec.contains("lib")) return TermuxCatalogTab.LIBS

        if (LANGUAGE_PREFIXES.any { name.startsWith(it) } && !name.endsWith("-static")) {
            return TermuxCatalogTab.LANGUAGES
        }

        if (LIB_PREFIXES.any { name.startsWith(it) }) {
            return TermuxCatalogTab.LIBS
        }

        if (desc.contains("programming language") ||
            desc.contains("scripting language") ||
            desc.contains("compiler for ") ||
            desc.contains("interpreter for ") ||
            desc.contains("assembler for ") ||
            desc.contains("language runtime")
        ) {
            return TermuxCatalogTab.LANGUAGES
        }

        if (desc.contains("shared library") ||
            desc.contains("c library") ||
            desc.contains("c++ library") ||
            desc.contains("development files") ||
            desc.contains("header files") ||
            desc.contains("python bindings") ||
            desc.contains("bindings for ") ||
            desc.startsWith("library ") ||
            desc.startsWith("a library ") ||
            desc.endsWith(" library")
        ) {
            return TermuxCatalogTab.LIBS
        }

        return TermuxCatalogTab.EXTENSIONS
    }

    fun formatSizeKb(kb: Long): String {
        if (kb <= 0L) return ""
        return when {
            kb >= 1024L * 1024L -> String.format("%.1f GB", kb / (1024.0 * 1024.0))
            kb >= 1024L -> String.format("%.1f MB", kb / 1024.0)
            else -> "${kb} KB"
        }
    }
}
