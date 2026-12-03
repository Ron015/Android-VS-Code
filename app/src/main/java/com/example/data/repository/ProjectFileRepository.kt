package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.CodeLanguage
import com.example.data.model.FileNode
import com.example.data.model.GitFileStatus
import com.example.data.model.ProjectInfo
import com.example.data.model.ProjectTemplate
import com.example.data.model.SearchMatch
import com.example.data.templates.ProjectTemplates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ProjectFileRepository(private val context: Context) {

    private val projectsRoot: File
        get() = File(context.filesDir, "spck_projects").apply { if (!exists()) mkdirs() }

    companion object {
        const val META_FILE = ".spck_project.json"
        const val GIT_DIR = ".spck_git"
        const val HISTORY_DIR = ".spck_history"
        private val IGNORED_NAMES = setOf(META_FILE, GIT_DIR, HISTORY_DIR, ".git", "__MACOSX")
        private val HEAVY_SKIP_DIRS = setOf(
            "node_modules", ".gradle", "build", "dist", ".next", ".nuxt",
            "__pycache__", ".venv", "venv", "target", ".idea", ".cache", "Pods"
        )
        private const val MAX_TREE_NODES = 2500
        private const val MAX_TREE_DEPTH = 10
        private const val MAX_COUNT_FILES = 5000
    }

    suspend fun ensureDefaultProject(): ProjectInfo = withContext(Dispatchers.IO) {
        val existing = listProjects()
        if (existing.isNotEmpty()) return@withContext existing.first()
        createProject(
            name = "Starter Web App",
            template = ProjectTemplate.HTML5_STARTER
        )
    }

    suspend fun listProjects(): List<ProjectInfo> = withContext(Dispatchers.IO) {
        val dirs = projectsRoot.listFiles()?.filter { it.isDirectory } ?: emptyList()
        dirs.map { dir -> buildProjectInfo(dir) }
            .sortedByDescending { it.lastModified }
    }

    suspend fun createProject(name: String, template: ProjectTemplate): ProjectInfo = withContext(Dispatchers.IO) {
        val cleanName = name.trim().ifEmpty { "Untitled Project" }
        val folderId = generateUniqueFolderId(cleanName)
        val projectDir = File(projectsRoot, folderId).apply { mkdirs() }

        val files = ProjectTemplates.generateFiles(template, cleanName)
        files.forEach { (relPath, content) ->
            val target = File(projectDir, relPath)
            target.parentFile?.mkdirs()
            target.writeText(content)
        }

        writeProjectMeta(projectDir, cleanName, template.badge)
        buildProjectInfo(projectDir)
    }

    suspend fun createProjectFromMap(
        name: String,
        badge: String,
        files: Map<String, String>
    ): ProjectInfo = withContext(Dispatchers.IO) {
        val cleanName = name.trim().ifEmpty { "Imported Project" }
        val folderId = generateUniqueFolderId(cleanName)
        val projectDir = File(projectsRoot, folderId).apply { mkdirs() }

        files.forEach { (relPath, content) ->
            val safePath = sanitizeRelativePath(relPath)
            if (safePath.isNotEmpty()) {
                val target = File(projectDir, safePath)
                target.parentFile?.mkdirs()
                target.writeText(content)
            }
        }
        writeProjectMeta(projectDir, cleanName, badge)
        buildProjectInfo(projectDir)
    }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        val dir = File(projectsRoot, projectId)
        if (dir.exists() && dir.parentFile == projectsRoot) {
            dir.deleteRecursively()
        }
    }

    suspend fun renameProject(projectId: String, newName: String): ProjectInfo? = withContext(Dispatchers.IO) {
        val dir = File(projectsRoot, projectId)
        if (!dir.exists()) return@withContext null
        val meta = readProjectMeta(dir)
        writeProjectMeta(dir, newName.trim().ifEmpty { dir.name }, meta.optString("badge", "WEB"))
        buildProjectInfo(dir)
    }

    suspend fun buildFileTree(
        projectId: String,
        gitStatusMap: Map<String, GitFileStatus> = emptyMap()
    ): List<FileNode> = withContext(Dispatchers.IO) {
        val root = File(projectsRoot, projectId)
        if (!root.exists()) return@withContext emptyList()
        val counter = intArrayOf(0)
        buildNodesRecursive(root, root, 0, gitStatusMap, counter)
    }

    private fun buildNodesRecursive(
        root: File,
        current: File,
        depth: Int,
        gitStatusMap: Map<String, GitFileStatus>,
        counter: IntArray
    ): List<FileNode> {
        if (depth > MAX_TREE_DEPTH || counter[0] >= MAX_TREE_NODES) return emptyList()
        val children = current.listFiles()
            ?.filter { it.name !in IGNORED_NAMES }
            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            ?: return emptyList()

        val result = ArrayList<FileNode>(children.size.coerceAtMost(256))
        for (file in children) {
            if (counter[0] >= MAX_TREE_NODES) break
            counter[0]++
            val relPath = file.relativeTo(root).path.replace(File.separatorChar, '/')
            if (file.isDirectory) {
                val subChildren = if (file.name in HEAVY_SKIP_DIRS) {
                    emptyList()
                } else {
                    buildNodesRecursive(root, file, depth + 1, gitStatusMap, counter)
                }
                result.add(
                    FileNode(
                        name = file.name,
                        relativePath = relPath,
                        absolutePath = file.absolutePath,
                        isDirectory = true,
                        depth = depth,
                        children = subChildren
                    )
                )
            } else {
                result.add(
                    FileNode(
                        name = file.name,
                        relativePath = relPath,
                        absolutePath = file.absolutePath,
                        isDirectory = false,
                        depth = depth,
                        language = CodeLanguage.fromFileName(file.name),
                        sizeBytes = file.length(),
                        gitStatus = gitStatusMap[relPath]
                    )
                )
            }
        }
        return result
    }

    suspend fun readFile(projectId: String, relativePath: String): String = withContext(Dispatchers.IO) {
        val target = resolveProjectFile(projectId, relativePath) ?: return@withContext ""
        if (target.exists() && target.isFile) target.readText() else ""
    }

    suspend fun writeFile(projectId: String, relativePath: String, content: String): Boolean = withContext(Dispatchers.IO) {
        val target = resolveProjectFile(projectId, relativePath) ?: return@withContext false
        target.parentFile?.mkdirs()
        target.writeText(content)
        true
    }

    suspend fun createFile(projectId: String, relativePath: String, initialContent: String = ""): Boolean = withContext(Dispatchers.IO) {
        val target = resolveProjectFile(projectId, relativePath) ?: return@withContext false
        if (target.exists()) return@withContext false
        target.parentFile?.mkdirs()
        target.writeText(initialContent)
        true
    }

    suspend fun createFolder(projectId: String, relativePath: String): Boolean = withContext(Dispatchers.IO) {
        val target = resolveProjectFile(projectId, relativePath) ?: return@withContext false
        target.mkdirs()
    }

    suspend fun renameFileOrFolder(projectId: String, oldRelativePath: String, newName: String): String? = withContext(Dispatchers.IO) {
        val source = resolveProjectFile(projectId, oldRelativePath) ?: return@withContext null
        val sanitized = newName.trim().replace("/", "").replace("\\", "")
        if (sanitized.isEmpty() || !source.exists()) return@withContext null
        val dest = File(source.parentFile, sanitized)
        if (dest.exists()) return@withContext null
        if (!source.renameTo(dest)) return@withContext null
        val root = File(projectsRoot, projectId)
        dest.relativeTo(root).path.replace(File.separatorChar, '/')
    }

    suspend fun duplicateFile(projectId: String, relativePath: String): String? = withContext(Dispatchers.IO) {
        val source = resolveProjectFile(projectId, relativePath) ?: return@withContext null
        if (!source.exists() || !source.isFile) return@withContext null
        val base = source.nameWithoutExtension
        val ext = source.extension
        var idx = 1
        var dest: File
        do {
            val candidate = if (ext.isNotEmpty()) "${base}_copy$idx.$ext" else "${base}_copy$idx"
            dest = File(source.parentFile, candidate)
            idx++
        } while (dest.exists())
        source.copyTo(dest)
        val root = File(projectsRoot, projectId)
        dest.relativeTo(root).path.replace(File.separatorChar, '/')
    }

    suspend fun deleteFileOrFolder(projectId: String, relativePath: String): Boolean = withContext(Dispatchers.IO) {
        val target = resolveProjectFile(projectId, relativePath) ?: return@withContext false
        if (!target.exists()) return@withContext false
        target.deleteRecursively()
    }

    suspend fun listAllRelativeFiles(projectId: String): List<String> = withContext(Dispatchers.IO) {
        val root = File(projectsRoot, projectId)
        if (!root.exists()) return@withContext emptyList()
        val result = ArrayList<String>(256)
        fun walk(dir: File, depth: Int) {
            if (depth > MAX_TREE_DEPTH || result.size >= MAX_TREE_NODES) return
            dir.listFiles()?.forEach { f ->
                if (result.size >= MAX_TREE_NODES) return
                if (f.name in IGNORED_NAMES) return@forEach
                if (f.isDirectory) {
                    if (f.name !in HEAVY_SKIP_DIRS) walk(f, depth + 1)
                } else {
                    result.add(f.relativeTo(root).path.replace(File.separatorChar, '/'))
                }
            }
        }
        walk(root, 0)
        result.sorted()
    }

    suspend fun searchInProject(
        projectId: String,
        query: String,
        caseSensitive: Boolean,
        useRegex: Boolean
    ): List<SearchMatch> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val files = listAllRelativeFiles(projectId)
        val regex = try {
            val options = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            if (useRegex) Regex(query, options) else Regex(Regex.escape(query), options)
        } catch (_: Exception) {
            return@withContext emptyList()
        }

        val matches = mutableListOf<SearchMatch>()
        for (relPath in files) {
            val file = resolveProjectFile(projectId, relPath) ?: continue
            if (file.length() > 512_000) continue
            val lines = runCatching { file.readLines() }.getOrNull() ?: continue
            lines.forEachIndexed { index, line ->
                val found = regex.find(line)
                if (found != null) {
                    matches.add(
                        SearchMatch(
                            relativePath = relPath,
                            fileName = file.name,
                            lineNumber = index + 1,
                            lineText = line.trim().take(120),
                            matchStart = found.range.first,
                            matchEnd = found.range.last + 1
                        )
                    )
                }
            }
            if (matches.size >= 300) break
        }
        matches
    }

    suspend fun replaceInProject(
        projectId: String,
        query: String,
        replacement: String,
        caseSensitive: Boolean,
        useRegex: Boolean
    ): Int = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext 0
        val regex = try {
            val options = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            if (useRegex) Regex(query, options) else Regex(Regex.escape(query), options)
        } catch (_: Exception) {
            return@withContext 0
        }

        var count = 0
        for (relPath in listAllRelativeFiles(projectId)) {
            val file = resolveProjectFile(projectId, relPath) ?: continue
            if (file.length() > 512_000) continue
            val text = runCatching { file.readText() }.getOrNull() ?: continue
            val foundCount = regex.findAll(text).count()
            if (foundCount > 0) {
                file.writeText(regex.replace(text, replacement))
                count += foundCount
            }
        }
        count
    }

    suspend fun importSingleFile(projectId: String, uri: Uri, targetFolder: String = ""): String? = withContext(Dispatchers.IO) {
        val displayName = resolveUriFileName(uri) ?: "imported_${System.currentTimeMillis()}.txt"
        val relPath = if (targetFolder.isBlank()) displayName else "$targetFolder/$displayName"
        val target = resolveProjectFile(projectId, relPath) ?: return@withContext null
        target.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: return@withContext null
        relPath
    }

    suspend fun importProjectZip(uri: Uri): ProjectInfo? = withContext(Dispatchers.IO) {
        val zipName = resolveUriFileName(uri)?.removeSuffix(".zip") ?: "Imported ZIP"
        val folderId = generateUniqueFolderId(zipName)
        val projectDir = File(projectsRoot, folderId).apply { mkdirs() }
        val canonicalRoot = projectDir.canonicalPath

        var extractedCount = 0
        context.contentResolver.openInputStream(uri)?.use { rawIn ->
            ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val entryName = sanitizeRelativePath(entry.name)
                    if (entryName.isNotEmpty() && !entryName.startsWith("__MACOSX")) {
                        val outFile = File(projectDir, entryName)
                        if (outFile.canonicalPath.startsWith(canonicalRoot)) {
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                outFile.outputStream().use { out -> zis.copyTo(out) }
                                extractedCount++
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        if (extractedCount == 0) {
            projectDir.deleteRecursively()
            return@withContext null
        }

        writeProjectMeta(projectDir, zipName, "ZIP")
        buildProjectInfo(projectDir)
    }

    suspend fun exportProjectZip(projectId: String, destinationUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val root = File(projectsRoot, projectId)
        if (!root.exists()) return@withContext false
        val files = listAllRelativeFiles(projectId)
        context.contentResolver.openOutputStream(destinationUri)?.use { rawOut ->
            ZipOutputStream(BufferedOutputStream(rawOut)).use { zos ->
                for (relPath in files) {
                    val file = File(root, relPath)
                    if (file.isFile) {
                        zos.putNextEntry(ZipEntry(relPath))
                        file.inputStream().use { input -> input.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
        } ?: return@withContext false
        true
    }

    fun resolveProjectFile(projectId: String, relativePath: String): File? {
        val root = File(projectsRoot, projectId)
        val safePath = sanitizeRelativePath(relativePath)
        if (safePath.isEmpty()) return null
        val target = File(root, safePath)
        return if (target.canonicalPath.startsWith(root.canonicalPath)) target else null
    }

    fun getProjectDir(projectId: String): File = File(projectsRoot, projectId)

    private fun resolveUriFileName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    private fun buildProjectInfo(dir: File): ProjectInfo {
        val meta = readProjectMeta(dir)
        val gitDir = File(dir, GIT_DIR)
        var branch = "main"
        var remote = ""
        if (gitDir.exists()) {
            val headFile = File(gitDir, "HEAD.json")
            if (headFile.exists()) {
                runCatching {
                    val json = JSONObject(headFile.readText())
                    branch = json.optString("branch", "main")
                    remote = json.optString("remoteUrl", "")
                }
            }
        }

        var count = 0
        var latest = dir.lastModified()
        fun countFiles(d: File, depth: Int) {
            if (depth > MAX_TREE_DEPTH || count >= MAX_COUNT_FILES) return
            d.listFiles()?.forEach { f ->
                if (count >= MAX_COUNT_FILES) return
                if (f.name in IGNORED_NAMES) return@forEach
                if (f.isDirectory) {
                    if (f.name !in HEAVY_SKIP_DIRS) countFiles(f, depth + 1)
                } else {
                    count++
                    if (f.lastModified() > latest) latest = f.lastModified()
                }
            }
        }
        countFiles(dir, 0)

        return ProjectInfo(
            id = dir.name,
            name = meta.optString("name", dir.name),
            rootPath = dir.absolutePath,
            templateBadge = meta.optString("badge", "WEB"),
            fileCount = count,
            lastModified = latest,
            hasGit = gitDir.exists(),
            currentBranch = branch,
            remoteUrl = remote
        )
    }

    private fun readProjectMeta(dir: File): JSONObject {
        val file = File(dir, META_FILE)
        return if (file.exists()) {
            runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())
        } else JSONObject()
    }

    private fun writeProjectMeta(dir: File, name: String, badge: String) {
        val json = JSONObject().apply {
            put("name", name)
            put("badge", badge)
        }
        File(dir, META_FILE).writeText(json.toString())
    }

    private fun generateUniqueFolderId(name: String): String {
        val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "project" }
        var candidate = slug
        var idx = 1
        while (File(projectsRoot, candidate).exists()) {
            candidate = "$slug-$idx"
            idx++
        }
        return candidate
    }

    private fun sanitizeRelativePath(path: String): String {
        return path.replace('\\', '/')
            .split('/')
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .joinToString("/")
    }
}
