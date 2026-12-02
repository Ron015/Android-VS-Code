package com.example.data.git

import android.util.Base64
import com.example.data.model.DiffLine
import com.example.data.model.DiffLineType
import com.example.data.model.GitCommit
import com.example.data.model.GitFileChange
import com.example.data.model.GitFileStatus
import com.example.data.model.GitRepoState
import com.example.data.repository.ProjectFileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class GitEngine(private val fileRepo: ProjectFileRepository) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun gitDir(projectId: String): File =
        File(fileRepo.getProjectDir(projectId), ProjectFileRepository.GIT_DIR)

    private fun headFile(projectId: String): File = File(gitDir(projectId), "HEAD.json")
    private fun commitsFile(projectId: String): File = File(gitDir(projectId), "commits.json")
    private fun branchesFile(projectId: String): File = File(gitDir(projectId), "branches.json")
    private fun stagedFile(projectId: String): File = File(gitDir(projectId), "staged.json")
    private fun snapshotDir(projectId: String, commitHash: String): File =
        File(File(gitDir(projectId), "snapshots"), commitHash)

    suspend fun loadRepoState(projectId: String): GitRepoState = withContext(Dispatchers.IO) {
        val gDir = gitDir(projectId)
        if (!gDir.exists() || !headFile(projectId).exists()) {
            return@withContext GitRepoState(isInitialized = false)
        }

        val headJson = JSONObject(headFile(projectId).readText())
        val currentBranch = headJson.optString("branch", "main")
        val remoteUrl = headJson.optString("remoteUrl", "")

        val branchesJson = if (branchesFile(projectId).exists()) {
            JSONObject(branchesFile(projectId).readText())
        } else JSONObject().apply { put(currentBranch, "") }

        val branchNames = branchesJson.keys().asSequence().toList().sorted()
        val headCommitHash = branchesJson.optString(currentBranch, "")

        val stagedPaths = readStagedSet(projectId)
        val commits = readCommits(projectId)
        val changes = computeChanges(projectId, headCommitHash, stagedPaths)

        GitRepoState(
            isInitialized = true,
            currentBranch = currentBranch,
            branches = branchNames.ifEmpty { listOf(currentBranch) },
            remoteUrl = remoteUrl,
            changes = changes,
            commits = commits
        )
    }

    suspend fun initRepo(projectId: String, remoteUrl: String = ""): GitRepoState = withContext(Dispatchers.IO) {
        val gDir = gitDir(projectId)
        gDir.mkdirs()
        File(gDir, "snapshots").mkdirs()

        val headJson = JSONObject().apply {
            put("branch", "main")
            put("remoteUrl", remoteUrl.trim())
        }
        headFile(projectId).writeText(headJson.toString())

        if (!branchesFile(projectId).exists()) {
            val branches = JSONObject().apply { put("main", "") }
            branchesFile(projectId).writeText(branches.toString())
        }
        if (!commitsFile(projectId).exists()) {
            commitsFile(projectId).writeText("[]")
        }
        if (!stagedFile(projectId).exists()) {
            stagedFile(projectId).writeText("[]")
        }
        loadRepoState(projectId)
    }

    suspend fun setRemoteUrl(projectId: String, remoteUrl: String): GitRepoState = withContext(Dispatchers.IO) {
        if (!headFile(projectId).exists()) initRepo(projectId, remoteUrl)
        val headJson = JSONObject(headFile(projectId).readText())
        headJson.put("remoteUrl", remoteUrl.trim())
        headFile(projectId).writeText(headJson.toString())
        loadRepoState(projectId)
    }

    suspend fun toggleStage(projectId: String, relativePath: String): GitRepoState = withContext(Dispatchers.IO) {
        val staged = readStagedSet(projectId).toMutableSet()
        if (relativePath in staged) staged.remove(relativePath) else staged.add(relativePath)
        writeStagedSet(projectId, staged)
        loadRepoState(projectId)
    }

    suspend fun stageAll(projectId: String, stage: Boolean): GitRepoState = withContext(Dispatchers.IO) {
        val currentState = loadRepoState(projectId)
        val staged = if (stage) currentState.changes.map { it.relativePath }.toSet() else emptySet()
        writeStagedSet(projectId, staged)
        loadRepoState(projectId)
    }

    suspend fun discardChange(projectId: String, change: GitFileChange): GitRepoState = withContext(Dispatchers.IO) {
        when (change.status) {
            GitFileStatus.ADDED -> fileRepo.deleteFileOrFolder(projectId, change.relativePath)
            GitFileStatus.MODIFIED, GitFileStatus.DELETED -> {
                fileRepo.writeFile(projectId, change.relativePath, change.oldContent)
            }
        }
        val staged = readStagedSet(projectId).toMutableSet()
        staged.remove(change.relativePath)
        writeStagedSet(projectId, staged)
        loadRepoState(projectId)
    }

    suspend fun commit(
        projectId: String,
        message: String,
        authorName: String
    ): Result<GitRepoState> = withContext(Dispatchers.IO) {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Commit message cannot be empty"))

        val state = loadRepoState(projectId)
        if (!state.isInitialized) return@withContext Result.failure(IllegalStateException("Repository not initialized"))

        val toCommit = state.changes.filter { it.isStaged }.ifEmpty { state.changes }
        if (toCommit.isEmpty()) return@withContext Result.failure(IllegalStateException("No changes to commit"))

        val branchesJson = JSONObject(branchesFile(projectId).readText())
        val parentHash = branchesJson.optString(state.currentBranch, "")
        val baseSnapshot = readSnapshotMap(projectId, parentHash).toMutableMap()

        for (change in toCommit) {
            when (change.status) {
                GitFileStatus.DELETED -> baseSnapshot.remove(change.relativePath)
                GitFileStatus.ADDED, GitFileStatus.MODIFIED -> baseSnapshot[change.relativePath] = change.newContent
            }
        }

        val timestamp = System.currentTimeMillis()
        val hash = sha1Short("$parentHash|$trimmed|$authorName|$timestamp|${baseSnapshot.size}")
        writeSnapshotMap(projectId, hash, baseSnapshot)

        branchesJson.put(state.currentBranch, hash)
        branchesFile(projectId).writeText(branchesJson.toString())

        val commit = GitCommit(
            hash = hash,
            message = trimmed,
            author = authorName.ifBlank { "Developer" },
            timestamp = timestamp,
            branch = state.currentBranch,
            changedFilesCount = toCommit.size
        )
        val commits = readCommits(projectId).toMutableList()
        commits.add(0, commit)
        writeCommits(projectId, commits)
        writeStagedSet(projectId, emptySet())

        Result.success(loadRepoState(projectId))
    }

    suspend fun createBranch(projectId: String, branchName: String, switchImmediately: Boolean = true): Result<GitRepoState> = withContext(Dispatchers.IO) {
        val clean = branchName.trim().replace(" ", "-")
        if (clean.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Branch name is required"))
        val headJson = JSONObject(headFile(projectId).readText())
        val currentBranch = headJson.optString("branch", "main")
        val branchesJson = JSONObject(branchesFile(projectId).readText())
        if (branchesJson.has(clean)) {
            return@withContext Result.failure(IllegalArgumentException("Branch '$clean' already exists"))
        }
        val currentHash = branchesJson.optString(currentBranch, "")
        branchesJson.put(clean, currentHash)
        branchesFile(projectId).writeText(branchesJson.toString())
        if (switchImmediately) {
            headJson.put("branch", clean)
            headFile(projectId).writeText(headJson.toString())
        }
        Result.success(loadRepoState(projectId))
    }

    suspend fun checkoutBranch(projectId: String, targetBranch: String): Result<GitRepoState> = withContext(Dispatchers.IO) {
        val branchesJson = JSONObject(branchesFile(projectId).readText())
        if (!branchesJson.has(targetBranch)) {
            return@withContext Result.failure(IllegalArgumentException("Branch not found"))
        }
        val targetHash = branchesJson.optString(targetBranch, "")
        if (targetHash.isNotEmpty()) {
            val targetFiles = readSnapshotMap(projectId, targetHash)
            applySnapshotToWorkingTree(projectId, targetFiles)
        }
        val headJson = JSONObject(headFile(projectId).readText())
        headJson.put("branch", targetBranch)
        headFile(projectId).writeText(headJson.toString())
        writeStagedSet(projectId, emptySet())
        Result.success(loadRepoState(projectId))
    }

    suspend fun mergeBranch(projectId: String, sourceBranch: String, authorName: String): Result<GitRepoState> = withContext(Dispatchers.IO) {
        val headJson = JSONObject(headFile(projectId).readText())
        val currentBranch = headJson.optString("branch", "main")
        if (sourceBranch == currentBranch) {
            return@withContext Result.failure(IllegalArgumentException("Cannot merge a branch into itself"))
        }
        val branchesJson = JSONObject(branchesFile(projectId).readText())
        val sourceHash = branchesJson.optString(sourceBranch, "")
        if (sourceHash.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Source branch has no commits"))
        }
        val sourceFiles = readSnapshotMap(projectId, sourceHash)
        for ((path, content) in sourceFiles) {
            fileRepo.writeFile(projectId, path, content)
        }
        commit(projectId, "Merge branch '$sourceBranch' into $currentBranch", authorName)
    }

    suspend fun cloneRemoteRepository(
        repoUrl: String,
        branch: String,
        token: String,
        authorName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val parsed = parseGitHubUrl(repoUrl)
                ?: return@withContext Result.failure(
                    IllegalArgumentException("Enter a valid GitHub URL (e.g. https://github.com/owner/repo)")
                )
            val (owner, repo) = parsed

            val targetBranch = branch.trim().ifEmpty {
                fetchGitHubDefaultBranch(owner, repo, token) ?: "main"
            }

            val treeUrl = "https://api.github.com/repos/$owner/$repo/git/trees/$targetBranch?recursive=1"
            val treeJson = executeGitHubGet(treeUrl, token)
                ?: return@withContext Result.failure(IllegalStateException("Unable to fetch repository tree for $owner/$repo ($targetBranch). Check URL, branch, or token."))

            val treeArray = treeJson.optJSONArray("tree")
                ?: return@withContext Result.failure(IllegalStateException("Repository tree is empty"))

            val filesMap = linkedMapOf<String, String>()
            var fetchedCount = 0
            for (i in 0 until treeArray.length()) {
                val item = treeArray.getJSONObject(i)
                if (item.optString("type") != "blob") continue
                val path = item.optString("path")
                val size = item.optLong("size", 0)
                if (size > 350_000 || isLikelyBinary(path)) continue
                if (fetchedCount >= 60) break

                val rawContent = fetchGitHubFileContent(owner, repo, targetBranch, path, token)
                if (rawContent != null) {
                    filesMap[path] = rawContent
                    fetchedCount++
                }
            }

            if (filesMap.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("No readable source files found in $owner/$repo"))
            }

            val project = fileRepo.createProjectFromMap(
                name = repo,
                badge = "GIT",
                files = filesMap
            )
            initRepo(project.id, repoUrl.trim())
            val branchesJson = JSONObject().apply { put(targetBranch, "") }
            branchesFile(project.id).writeText(branchesJson.toString())
            val headJson = JSONObject().apply {
                put("branch", targetBranch)
                put("remoteUrl", repoUrl.trim())
            }
            headFile(project.id).writeText(headJson.toString())
            commit(project.id, "Clone $owner/$repo ($targetBranch)", authorName)

            Result.success(project.id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pullFromRemote(projectId: String, token: String, authorName: String): Result<GitRepoState> = withContext(Dispatchers.IO) {
        try {
            val state = loadRepoState(projectId)
            val parsed = parseGitHubUrl(state.remoteUrl)
                ?: return@withContext Result.failure(IllegalArgumentException("Configure a GitHub remote URL first"))
            val (owner, repo) = parsed
            val branch = state.currentBranch

            val treeUrl = "https://api.github.com/repos/$owner/$repo/git/trees/$branch?recursive=1"
            val treeJson = executeGitHubGet(treeUrl, token)
                ?: return@withContext Result.failure(IllegalStateException("Failed to reach GitHub remote ($owner/$repo:$branch)"))

            val treeArray = treeJson.optJSONArray("tree") ?: JSONArray()
            var updated = 0
            for (i in 0 until treeArray.length()) {
                val item = treeArray.getJSONObject(i)
                if (item.optString("type") != "blob") continue
                val path = item.optString("path")
                if (item.optLong("size", 0) > 350_000 || isLikelyBinary(path)) continue
                if (updated >= 60) break
                val raw = fetchGitHubFileContent(owner, repo, branch, path, token)
                if (raw != null) {
                    fileRepo.writeFile(projectId, path, raw)
                    updated++
                }
            }
            val next = loadRepoState(projectId)
            if (next.changes.isNotEmpty()) {
                commit(projectId, "Pull latest from origin/$branch", authorName)
            } else {
                Result.success(next.copy(lastSyncMessage = "Already up to date ($updated files checked)"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushToRemote(projectId: String, token: String, commitMessage: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (token.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Add a GitHub Personal Access Token in Settings to push"))
            }
            val state = loadRepoState(projectId)
            val parsed = parseGitHubUrl(state.remoteUrl)
                ?: return@withContext Result.failure(IllegalArgumentException("Configure a valid GitHub remote URL first"))
            val (owner, repo) = parsed
            val branch = state.currentBranch

            val files = fileRepo.listAllRelativeFiles(projectId).take(30)
            var pushed = 0
            for (path in files) {
                val content = fileRepo.readFile(projectId, path)
                val encoded = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                val apiUrl = "https://api.github.com/repos/$owner/$repo/contents/$path"

                val existing = executeGitHubGet("$apiUrl?ref=$branch", token)
                val existingSha = existing?.optString("sha", "") ?: ""

                val payload = JSONObject().apply {
                    put("message", commitMessage.ifBlank { "Update $path via Spck Studio" })
                    put("content", encoded)
                    put("branch", branch)
                    if (existingSha.isNotEmpty()) put("sha", existingSha)
                }

                val req = Request.Builder()
                    .url(apiUrl)
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/vnd.github+json")
                    .put(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("GitHub push failed on $path (HTTP ${resp.code})"))
                    }
                    pushed++
                }
            }
            Result.success("Pushed $pushed files to $owner/$repo ($branch)")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseGitHubUrl(url: String): Pair<String, String>? {
        val cleaned = url.trim().removeSuffix(".git").removeSuffix("/")
        val regex = Regex("""github\.com[/:]([^/]+)/([^/]+)""")
        val match = regex.find(cleaned) ?: return null
        return match.groupValues[1] to match.groupValues[2]
    }

    private fun fetchGitHubDefaultBranch(owner: String, repo: String, token: String): String? {
        val json = executeGitHubGet("https://api.github.com/repos/$owner/$repo", token) ?: return null
        return json.optString("default_branch", "main").ifBlank { "main" }
    }

    private fun executeGitHubGet(url: String, token: String): JSONObject? {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "SpckStudio-Android")
        if (token.isNotBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        return httpClient.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            runCatching { JSONObject(body) }.getOrNull()
        }
    }

    private fun fetchGitHubFileContent(
        owner: String,
        repo: String,
        branch: String,
        path: String,
        token: String
    ): String? {
        val rawUrl = "https://raw.githubusercontent.com/$owner/$repo/$branch/$path"
        val builder = Request.Builder()
            .url(rawUrl)
            .header("User-Agent", "SpckStudio-Android")
        if (token.isNotBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        return httpClient.newCall(builder.build()).execute().use { resp ->
            if (resp.isSuccessful) resp.body?.string() else null
        }
    }

    private fun isLikelyBinary(path: String): Boolean {
        val ext = path.substringAfterLast('.', "").lowercase()
        return ext in setOf("png", "jpg", "jpeg", "gif", "webp", "ico", "woff", "woff2", "ttf", "otf", "mp4", "mp3", "pdf", "zip", "jar", "apk")
    }

    private suspend fun computeChanges(
        projectId: String,
        headCommitHash: String,
        stagedPaths: Set<String>
    ): List<GitFileChange> {
        val headSnapshot = readSnapshotMap(projectId, headCommitHash)
        val workingFiles = fileRepo.listAllRelativeFiles(projectId)
        val workingMap = workingFiles.associateWith { fileRepo.readFile(projectId, it) }

        val allPaths = (headSnapshot.keys + workingMap.keys).sorted()
        val changes = mutableListOf<GitFileChange>()

        for (path in allPaths) {
            val oldText = headSnapshot[path]
            val newText = workingMap[path]
            when {
                oldText == null && newText != null -> changes.add(
                    GitFileChange(path, GitFileStatus.ADDED, path in stagedPaths, "", newText)
                )
                oldText != null && newText == null -> changes.add(
                    GitFileChange(path, GitFileStatus.DELETED, path in stagedPaths, oldText, "")
                )
                oldText != null && newText != null && oldText != newText -> changes.add(
                    GitFileChange(path, GitFileStatus.MODIFIED, path in stagedPaths, oldText, newText)
                )
            }
        }
        return changes
    }

    private suspend fun applySnapshotToWorkingTree(projectId: String, targetFiles: Map<String, String>) {
        val currentFiles = fileRepo.listAllRelativeFiles(projectId)
        for (existing in currentFiles) {
            if (existing !in targetFiles) {
                fileRepo.deleteFileOrFolder(projectId, existing)
            }
        }
        for ((path, content) in targetFiles) {
            fileRepo.writeFile(projectId, path, content)
        }
    }

    private fun readSnapshotMap(projectId: String, hash: String): Map<String, String> {
        if (hash.isBlank()) return emptyMap()
        val snapFile = File(snapshotDir(projectId, hash), "tree.json")
        if (!snapFile.exists()) return emptyMap()
        val json = JSONObject(snapFile.readText())
        val map = linkedMapOf<String, String>()
        json.keys().forEach { key -> map[key] = json.optString(key, "") }
        return map
    }

    private fun writeSnapshotMap(projectId: String, hash: String, files: Map<String, String>) {
        val dir = snapshotDir(projectId, hash).apply { mkdirs() }
        val json = JSONObject()
        files.forEach { (k, v) -> json.put(k, v) }
        File(dir, "tree.json").writeText(json.toString())
    }

    private fun readCommits(projectId: String): List<GitCommit> {
        val f = commitsFile(projectId)
        if (!f.exists()) return emptyList()
        val arr = runCatching { JSONArray(f.readText()) }.getOrDefault(JSONArray())
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    GitCommit(
                        hash = obj.getString("hash"),
                        message = obj.getString("message"),
                        author = obj.optString("author", "Developer"),
                        timestamp = obj.optLong("timestamp", 0L),
                        branch = obj.optString("branch", "main"),
                        changedFilesCount = obj.optInt("changedFilesCount", 0)
                    )
                )
            }
        }
    }

    private fun writeCommits(projectId: String, commits: List<GitCommit>) {
        val arr = JSONArray()
        commits.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("hash", c.hash)
                    put("message", c.message)
                    put("author", c.author)
                    put("timestamp", c.timestamp)
                    put("branch", c.branch)
                    put("changedFilesCount", c.changedFilesCount)
                }
            )
        }
        commitsFile(projectId).writeText(arr.toString())
    }

    private fun readStagedSet(projectId: String): Set<String> {
        val f = stagedFile(projectId)
        if (!f.exists()) return emptySet()
        val arr = runCatching { JSONArray(f.readText()) }.getOrDefault(JSONArray())
        return buildSet {
            for (i in 0 until arr.length()) add(arr.getString(i))
        }
    }

    private fun writeStagedSet(projectId: String, staged: Set<String>) {
        val arr = JSONArray()
        staged.forEach { arr.put(it) }
        stagedFile(projectId).writeText(arr.toString())
    }

    private fun sha1Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(7)
    }

    companion object {
        fun computeLineDiff(oldText: String, newText: String): List<DiffLine> {
            val oldLines = if (oldText.isEmpty()) emptyList() else oldText.lines()
            val newLines = if (newText.isEmpty()) emptyList() else newText.lines()
            val m = oldLines.size
            val n = newLines.size

            // Guard large files with simple side-by-side fallback to stay instant
            if (m * n > 250_000) {
                val out = mutableListOf<DiffLine>()
                oldLines.forEachIndexed { idx, line ->
                    out.add(DiffLine(DiffLineType.REMOVED, idx + 1, null, line))
                }
                newLines.forEachIndexed { idx, line ->
                    out.add(DiffLine(DiffLineType.ADDED, null, idx + 1, line))
                }
                return out
            }

            val dp = Array(m + 1) { IntArray(n + 1) }
            for (i in m - 1 downTo 0) {
                for (j in n - 1 downTo 0) {
                    dp[i][j] = if (oldLines[i] == newLines[j]) {
                        dp[i + 1][j + 1] + 1
                    } else {
                        maxOf(dp[i + 1][j], dp[i][j + 1])
                    }
                }
            }

            val result = mutableListOf<DiffLine>()
            var i = 0
            var j = 0
            while (i < m && j < n) {
                when {
                    oldLines[i] == newLines[j] -> {
                        result.add(DiffLine(DiffLineType.CONTEXT, i + 1, j + 1, oldLines[i]))
                        i++
                        j++
                    }
                    dp[i + 1][j] >= dp[i][j + 1] -> {
                        result.add(DiffLine(DiffLineType.REMOVED, i + 1, null, oldLines[i]))
                        i++
                    }
                    else -> {
                        result.add(DiffLine(DiffLineType.ADDED, null, j + 1, newLines[j]))
                        j++
                    }
                }
            }
            while (i < m) {
                result.add(DiffLine(DiffLineType.REMOVED, i + 1, null, oldLines[i]))
                i++
            }
            while (j < n) {
                result.add(DiffLine(DiffLineType.ADDED, null, j + 1, newLines[j]))
                j++
            }
            return result
        }
    }
}
