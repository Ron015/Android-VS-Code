package com.example.data.git

import android.util.Base64
import com.example.data.model.GitHubAccount
import com.example.data.model.GitHubGist
import com.example.data.model.GitHubIssue
import com.example.data.model.GitHubMergeMethod
import com.example.data.model.GitHubPatchFile
import com.example.data.model.GitHubPullRequest
import com.example.data.model.GitHubRelease
import com.example.data.model.GitHubRemoteCommit
import com.example.data.model.GitHubRepoItem
import com.example.data.model.GitHubWorkflow
import com.example.data.model.GitHubWorkflowJob
import com.example.data.model.GitHubWorkflowRun
import com.example.data.model.GitHubWorkflowStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

class GitHubApiClient {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(35, TimeUnit.SECONDS)
            .build()
    }

    // Used for GitHub Actions logs redirect (302 -> signed Azure blob URL without GitHub Auth header)
    private val noRedirectClient: OkHttpClient by lazy {
        client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private data class HttpResult(val code: Int, val body: String) {
        val isSuccess: Boolean get() = code in 200..299
        fun errorMessage(fallback: String): String {
            val parsed = runCatching { JSONObject(body).optString("message", "") }.getOrDefault("")
            return if (parsed.isNotBlank()) "GitHub ($code): $parsed" else "$fallback (HTTP $code)"
        }
    }

    private fun execute(method: String, url: String, token: String, payload: String? = null): HttpResult {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "RonIDE-Android")
        if (token.isNotBlank()) {
            builder.header("Authorization", "Bearer ${token.trim()}")
        }
        val reqBody = payload?.toRequestBody(jsonMedia)
        when (method.uppercase()) {
            "GET" -> builder.get()
            "POST" -> builder.post(reqBody ?: "{}".toRequestBody(jsonMedia))
            "PUT" -> builder.put(reqBody ?: "{}".toRequestBody(jsonMedia))
            "PATCH" -> builder.patch(reqBody ?: "{}".toRequestBody(jsonMedia))
            "DELETE" -> if (reqBody != null) builder.delete(reqBody) else builder.delete()
        }
        return client.newCall(builder.build()).execute().use { resp ->
            HttpResult(resp.code, resp.body?.string().orEmpty())
        }
    }

    suspend fun verifyAccount(token: String, label: String): Result<GitHubAccount> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Enter a GitHub Personal Access Token"))
        runCatching {
            val res = execute("GET", "https://api.github.com/user", cleanToken)
            if (!res.isSuccess) error(res.errorMessage("Token verification failed"))
            val obj = JSONObject(res.body)
            val login = obj.optString("login", "").ifBlank { error("Invalid GitHub account response") }
            val name = obj.optString("name", "").let { if (it.isBlank() || it == "null") login else it }
            val email = obj.optString("email", "").let { if (it.isBlank() || it == "null") "$login@users.noreply.github.com" else it }
            GitHubAccount(
                id = UUID.randomUUID().toString(),
                label = label.trim().ifEmpty { login },
                username = login,
                displayName = name,
                email = email,
                avatarUrl = obj.optString("avatar_url", ""),
                token = cleanToken,
                addedAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun listMyRepos(token: String): Result<List<GitHubRepoItem>> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("Add and select a GitHub account first"))
        runCatching {
            val res = execute(
                "GET",
                "https://api.github.com/user/repos?sort=updated&per_page=50&affiliation=owner,collaborator,organization_member",
                token
            )
            if (!res.isSuccess) error(res.errorMessage("Failed to load repositories"))
            val arr = JSONArray(res.body)
            buildList {
                for (i in 0 until arr.length()) {
                    add(parseRepo(arr.getJSONObject(i)))
                }
            }
        }
    }

    suspend fun createRepository(
        token: String,
        name: String,
        description: String,
        isPrivate: Boolean,
        autoInit: Boolean = false
    ): Result<GitHubRepoItem> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("Add a GitHub account to create repositories"))
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Repository name is required"))
        runCatching {
            val body = JSONObject().apply {
                put("name", cleanName)
                put("description", description.trim())
                put("private", isPrivate)
                put("auto_init", autoInit)
            }
            val res = execute("POST", "https://api.github.com/user/repos", token, body.toString())
            if (!res.isSuccess) error(res.errorMessage("Could not create repository"))
            parseRepo(JSONObject(res.body))
        }
    }

    suspend fun forkRepository(token: String, owner: String, repo: String): Result<GitHubRepoItem> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("Add a GitHub account to fork repositories"))
        runCatching {
            val res = execute("POST", "https://api.github.com/repos/$owner/$repo/forks", token, "{}")
            if (!res.isSuccess) error(res.errorMessage("Fork failed"))
            parseRepo(JSONObject(res.body))
        }
    }

    suspend fun listRemoteBranches(owner: String, repo: String, token: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val res = execute("GET", "https://api.github.com/repos/$owner/$repo/branches?per_page=40", token)
            if (!res.isSuccess) error(res.errorMessage("Failed to load branches"))
            val arr = JSONArray(res.body)
            buildList {
                for (i in 0 until arr.length()) {
                    add(arr.getJSONObject(i).optString("name", ""))
                }
            }.filter { it.isNotBlank() }
        }
    }

    suspend fun fetchBranchHeadSha(owner: String, repo: String, branch: String, token: String): String? = withContext(Dispatchers.IO) {
        val encodedBranch = URLEncoder.encode(branch, "UTF-8").replace("%2F", "/")
        val res = execute("GET", "https://api.github.com/repos/$owner/$repo/git/ref/heads/$encodedBranch", token)
        if (!res.isSuccess) return@withContext null
        runCatching {
            JSONObject(res.body).optJSONObject("object")?.optString("sha", "")?.ifBlank { null }
        }.getOrNull()
    }

    suspend fun listRemoteCommits(
        owner: String,
        repo: String,
        branch: String,
        token: String,
        page: Int = 1,
        perPage: Int = 50
    ): Result<List<GitHubRemoteCommit>> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedBranch = URLEncoder.encode(branch, "UTF-8")
            val query = buildString {
                append("https://api.github.com/repos/$owner/$repo/commits?per_page=$perPage&page=$page")
                if (branch.isNotBlank()) append("&sha=$encodedBranch")
            }
            val res = execute("GET", query, token)
            if (!res.isSuccess) error(res.errorMessage("Failed to load remote commits"))
            val arr = JSONArray(res.body)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val sha = obj.optString("sha", "")
                    val commitObj = obj.optJSONObject("commit")
                    val authorObj = commitObj?.optJSONObject("author")
                    val githubAuthor = obj.optJSONObject("author")?.optString("login", "").orEmpty()
                    val displayAuthor = authorObj?.optString("name", "").orEmpty()
                        .ifBlank { githubAuthor.ifBlank { "Unknown" } }
                    add(
                        GitHubRemoteCommit(
                            sha = sha,
                            shortSha = sha.take(7),
                            message = commitObj?.optString("message", "").orEmpty().lines().firstOrNull().orEmpty(),
                            author = displayAuthor,
                            date = authorObj?.optString("date", "").orEmpty().take(16).replace("T", " "),
                            htmlUrl = obj.optString("html_url", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun getRemoteCommitFiles(
        owner: String,
        repo: String,
        sha: String,
        token: String
    ): Result<List<GitHubPatchFile>> = withContext(Dispatchers.IO) {
        runCatching {
            val res = execute("GET", "https://api.github.com/repos/$owner/$repo/commits/$sha", token)
            if (!res.isSuccess) error(res.errorMessage("Failed to load commit diff"))
            val files = JSONObject(res.body).optJSONArray("files") ?: JSONArray()
            parsePatchFiles(files)
        }
    }

    suspend fun listPullRequests(
        owner: String,
        repo: String,
        state: String,
        token: String
    ): Result<List<GitHubPullRequest>> = withContext(Dispatchers.IO) {
        runCatching {
            val res = execute("GET", "https://api.github.com/repos/$owner/$repo/pulls?state=$state&per_page=30", token)
            if (!res.isSuccess) error(res.errorMessage("Failed to load pull requests"))
            val arr = JSONArray(res.body)
            buildList {
                for (i in 0 until arr.length()) {
                    add(parsePullRequest(arr.getJSONObject(i)))
                }
            }
        }
    }

    suspend fun createPullRequest(
        owner: String,
        repo: String,
        title: String,
        body: String,
        head: String,
        base: String,
        draft: Boolean,
        token: String
    ): Result<GitHubPullRequest> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("GitHub account required to open a PR"))
        runCatching {
            val payload = JSONObject().apply {
                put("title", title.trim())
                put("body", body.trim())
                put("head", head.trim())
                put("base", base.trim())
                put("draft", draft)
            }
            val res = execute("POST", "https://api.github.com/repos/$owner/$repo/pulls", token, payload.toString())
            if (!res.isSuccess) error(res.errorMessage("Failed to create pull request"))
            parsePullRequest(JSONObject(res.body))
        }
    }

    suspend fun getPullRequestFiles(
        owner: String,
        repo: String,
        prNumber: Int,
        token: String
    ): Result<List<GitHubPatchFile>> = withContext(Dispatchers.IO) {
        runCatching {
            val res = execute("GET", "https://api.github.com/repos/$owner/$repo/pulls/$prNumber/files?per_page=50", token)
            if (!res.isSuccess) error(res.errorMessage("Failed to load PR file diffs"))
            parsePatchFiles(JSONArray(res.body))
        }
    }

    suspend fun mergePullRequest(
        owner: String,
        repo: String,
        prNumber: Int,
        method: GitHubMergeMethod,
        commitTitle: String,
        token: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("GitHub account required to merge PRs"))
        runCatching {
            val payload = JSONObject().apply {
                put("merge_method", method.apiValue)
                if (commitTitle.isNotBlank()) put("commit_title", commitTitle.trim())
            }
            val res = execute("PUT", "https://api.github.com/repos/$owner/$repo/pulls/$prNumber/merge", token, payload.toString())
            if (!res.isSuccess) error(res.errorMessage("Merge failed"))
            JSONObject(res.body).optString("message", "Pull Request #$prNumber merged")
        }
    }

    suspend fun updatePullRequestState(
        owner: String,
        repo: String,
        prNumber: Int,
        state: String,
        token: String
    ): Result<GitHubPullRequest> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("GitHub account required"))
        runCatching {
            val payload = JSONObject().apply { put("state", state) }
            val res = execute("PATCH", "https://api.github.com/repos/$owner/$repo/pulls/$prNumber", token, payload.toString())
            if (!res.isSuccess) error(res.errorMessage("Failed to update PR state"))
            parsePullRequest(JSONObject(res.body))
        }
    }

    /**
     * Atomic Git Data API push.
     * Supports normal fast-forward-checked push (force = false) and Force Push (force = true).
     */
    suspend fun pushTreeAtomic(
        owner: String,
        repo: String,
        branch: String,
        files: Map<String, String>,
        commitMessage: String,
        expectedParentSha: String,
        force: Boolean,
        token: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("Select a GitHub account with repo permissions to push"))
        if (files.isEmpty()) return@withContext Result.failure(IllegalArgumentException("No files to push"))

        runCatching {
            val encodedBranch = URLEncoder.encode(branch, "UTF-8").replace("%2F", "/")
            val refUrl = "https://api.github.com/repos/$owner/$repo/git/ref/heads/$encodedBranch"
            val refRes = execute("GET", refUrl, token)

            if (!refRes.isSuccess) {
                // Brand new branch or empty repository
                val repoRes = execute("GET", "https://api.github.com/repos/$owner/$repo", token)
                val defaultBranch = if (repoRes.isSuccess) {
                    JSONObject(repoRes.body).optString("default_branch", "main").ifBlank { "main" }
                } else "main"

                val defaultSha = fetchBranchHeadSha(owner, repo, defaultBranch, token)
                if (defaultSha == null) {
                    // Empty repo: bootstrap first file via Contents API so Git Data API refs exist
                    val firstEntry = files.entries.first()
                    val encoded = Base64.encodeToString(firstEntry.value.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                    val initBody = JSONObject().apply {
                        put("message", commitMessage.ifBlank { "Initial commit from RonIDE" })
                        put("content", encoded)
                        put("branch", branch)
                    }
                    val initRes = execute(
                        "PUT",
                        "https://api.github.com/repos/$owner/$repo/contents/${firstEntry.key}",
                        token,
                        initBody.toString()
                    )
                    if (!initRes.isSuccess) error(initRes.errorMessage("Failed to initialize empty repository"))
                    if (files.size == 1) {
                        val newSha = JSONObject(initRes.body).optJSONObject("commit")?.optString("sha", "") ?: ""
                        return@runCatching newSha
                    }
                    // Continue pushing full tree on top of initial commit
                    val bootstrapSha = fetchBranchHeadSha(owner, repo, branch, token)
                        ?: error("Initialized repo but could not read branch HEAD")
                    return@runCatching createCommitAndUpdateRef(
                        owner, repo, branch, encodedBranch, files, commitMessage, bootstrapSha, createRef = false, force = true, token = token
                    )
                }

                // Create a new remote branch off default branch HEAD
                return@runCatching createCommitAndUpdateRef(
                    owner, repo, branch, encodedBranch, files, commitMessage, defaultSha, createRef = true, force = force, token = token
                )
            }

            val remoteHeadSha = JSONObject(refRes.body).optJSONObject("object")?.optString("sha", "").orEmpty()
            if (remoteHeadSha.isBlank()) error("Could not resolve remote branch SHA")

            if (!force && expectedParentSha.isNotBlank() && expectedParentSha != remoteHeadSha) {
                error("Non-fast-forward rejected: remote '$branch' moved to ${remoteHeadSha.take(7)}. Pull / Fast-Forward first, or use Force Push.")
            }

            createCommitAndUpdateRef(
                owner = owner,
                repo = repo,
                branch = branch,
                encodedBranch = encodedBranch,
                files = files,
                commitMessage = commitMessage,
                parentSha = remoteHeadSha,
                createRef = false,
                force = force,
                token = token
            )
        }
    }

    private fun createCommitAndUpdateRef(
        owner: String,
        repo: String,
        branch: String,
        encodedBranch: String,
        files: Map<String, String>,
        commitMessage: String,
        parentSha: String,
        createRef: Boolean,
        force: Boolean,
        token: String
    ): String {
        val treeArray = JSONArray()
        files.entries.take(80).forEach { (path, content) ->
            treeArray.put(
                JSONObject().apply {
                    put("path", path)
                    put("mode", "100644")
                    put("type", "blob")
                    put("content", content)
                }
            )
        }

        val treePayload = JSONObject().apply {
            put("tree", treeArray)
        }
        val treeRes = execute("POST", "https://api.github.com/repos/$owner/$repo/git/trees", token, treePayload.toString())
        if (!treeRes.isSuccess) error(treeRes.errorMessage("Failed to create Git tree"))
        val treeSha = JSONObject(treeRes.body).optString("sha", "").ifBlank { error("Missing tree SHA") }

        val commitPayload = JSONObject().apply {
            put("message", commitMessage.ifBlank { "Push from RonIDE" })
            put("tree", treeSha)
            if (parentSha.isNotBlank()) {
                put("parents", JSONArray().put(parentSha))
            }
        }
        val commitRes = execute("POST", "https://api.github.com/repos/$owner/$repo/git/commits", token, commitPayload.toString())
        if (!commitRes.isSuccess) error(commitRes.errorMessage("Failed to create remote commit"))
        val newCommitSha = JSONObject(commitRes.body).optString("sha", "").ifBlank { error("Missing commit SHA") }

        if (createRef) {
            val createRefBody = JSONObject().apply {
                put("ref", "refs/heads/$branch")
                put("sha", newCommitSha)
            }
            val createRes = execute("POST", "https://api.github.com/repos/$owner/$repo/git/refs", token, createRefBody.toString())
            if (!createRes.isSuccess) error(createRes.errorMessage("Failed to create remote branch '$branch'"))
        } else {
            val updateRefBody = JSONObject().apply {
                put("sha", newCommitSha)
                put("force", force)
            }
            val patchRes = execute(
                "PATCH",
                "https://api.github.com/repos/$owner/$repo/git/refs/heads/$encodedBranch",
                token,
                updateRefBody.toString()
            )
            if (!patchRes.isSuccess) error(patchRes.errorMessage("Failed to update remote ref"))
        }
        return newCommitSha
    }

    // GitHub Actions Workflows
    suspend fun listWorkflows(owner: String, repo: String, token: String): Result<List<GitHubWorkflow>> = withContext(Dispatchers.IO) {
        runCatching {
            val res = execute("GET", "https://api.github.com/repos/$owner/$repo/actions/workflows", token)
            if (!res.isSuccess) error(res.errorMessage("Failed to load workflows"))
            val arr = JSONObject(res.body).optJSONArray("workflows") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        GitHubWorkflow(
                            id = obj.optLong("id"),
                            name = obj.optString("name", "Workflow"),
                            path = obj.optString("path", ""),
                            state = obj.optString("state", "active"),
                            htmlUrl = obj.optString("html_url", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun listWorkflowRuns(owner: String, repo: String, token: String): Result<List<GitHubWorkflowRun>> = withContext(Dispatchers.IO) {
        runCatching {
            val res = execute("GET", "https://api.github.com/repos/$owner/$repo/actions/runs?per_page=25", token)
            if (!res.isSuccess) error(res.errorMessage("Failed to load workflow runs"))
            val arr = JSONObject(res.body).optJSONArray("workflow_runs") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        GitHubWorkflowRun(
                            id = obj.optLong("id"),
                            name = obj.optString("name", "Run"),
                            workflowId = obj.optLong("workflow_id"),
                            branch = obj.optString("head_branch", ""),
                            event = obj.optString("event", ""),
                            status = obj.optString("status", ""),
                            conclusion = obj.optString("conclusion", "").let { if (it == "null") "" else it },
                            runNumber = obj.optInt("run_number", 0),
                            createdAt = obj.optString("created_at", "").take(16).replace("T", " "),
                            htmlUrl = obj.optString("html_url", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun dispatchWorkflow(
        owner: String,
        repo: String,
        workflowId: Long,
        ref: String,
        token: String
    ): Result<String> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("GitHub account required to trigger workflows"))
        runCatching {
            val payload = JSONObject().apply { put("ref", ref.ifBlank { "main" }) }
            val res = execute(
                "POST",
                "https://api.github.com/repos/$owner/$repo/actions/workflows/$workflowId/dispatches",
                token,
                payload.toString()
            )
            if (!res.isSuccess) error(res.errorMessage("Dispatch failed (ensure workflow has workflow_dispatch trigger)"))
            "Dispatched workflow on '$ref'"
        }
    }

    suspend fun rerunWorkflowRun(owner: String, repo: String, runId: Long, token: String): Result<String> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("GitHub account required"))
        runCatching {
            val res = execute("POST", "https://api.github.com/repos/$owner/$repo/actions/runs/$runId/rerun", token, "{}")
            if (!res.isSuccess) error(res.errorMessage("Re-run failed"))
            "Re-run requested for run #$runId"
        }
    }

    suspend fun cancelWorkflowRun(owner: String, repo: String, runId: Long, token: String): Result<String> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("GitHub account required"))
        runCatching {
            val res = execute("POST", "https://api.github.com/repos/$owner/$repo/actions/runs/$runId/cancel", token, "{}")
            if (!res.isSuccess) error(res.errorMessage("Cancel failed"))
            "Cancellation requested for run #$runId"
        }
    }

    suspend fun listWorkflowRunJobs(
        owner: String,
        repo: String,
        runId: Long,
        token: String
    ): Result<List<GitHubWorkflowJob>> = withContext(Dispatchers.IO) {
        runCatching {
            val res = execute("GET", "https://api.github.com/repos/$owner/$repo/actions/runs/$runId/jobs?per_page=50", token)
            if (!res.isSuccess) error(res.errorMessage("Failed to load workflow jobs"))
            val arr = JSONObject(res.body).optJSONArray("jobs") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
                    val steps = buildList {
                        for (s in 0 until stepsArr.length()) {
                            val st = stepsArr.getJSONObject(s)
                            add(
                                GitHubWorkflowStep(
                                    number = st.optInt("number", s + 1),
                                    name = st.optString("name", "Step ${s + 1}"),
                                    status = st.optString("status", ""),
                                    conclusion = st.optString("conclusion", "").let { if (it == "null") "" else it },
                                    startedAt = st.optString("started_at", "").let { if (it == "null") "" else it.take(19).replace("T", " ") },
                                    completedAt = st.optString("completed_at", "").let { if (it == "null") "" else it.take(19).replace("T", " ") }
                                )
                            )
                        }
                    }
                    add(
                        GitHubWorkflowJob(
                            id = obj.optLong("id"),
                            name = obj.optString("name", "Job"),
                            status = obj.optString("status", ""),
                            conclusion = obj.optString("conclusion", "").let { if (it == "null") "" else it },
                            runnerName = obj.optString("runner_name", "").let { if (it == "null") "" else it },
                            startedAt = obj.optString("started_at", "").let { if (it == "null") "" else it.take(19).replace("T", " ") },
                            completedAt = obj.optString("completed_at", "").let { if (it == "null") "" else it.take(19).replace("T", " ") },
                            steps = steps
                        )
                    )
                }
            }
        }
    }

    suspend fun getWorkflowJobLogs(
        owner: String,
        repo: String,
        jobId: Long,
        token: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val logsEndpoint = "https://api.github.com/repos/$owner/$repo/actions/jobs/$jobId/logs"
            val reqBuilder = Request.Builder()
                .url(logsEndpoint)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "RonIDE-Android")
                .get()
            if (token.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${token.trim()}")
            }

            val rawLogs = noRedirectClient.newCall(reqBuilder.build()).execute().use { resp ->
                when (resp.code) {
                    in 300..399 -> {
                        val redirectUrl = resp.header("Location")
                            ?: error("GitHub returned redirect without log download URL")
                        // Do NOT forward GitHub Authorization header to signed Azure blob URL
                        val downloadReq = Request.Builder()
                            .url(redirectUrl)
                            .header("User-Agent", "RonIDE-Android")
                            .get()
                            .build()
                        client.newCall(downloadReq).execute().use { dlResp ->
                            if (!dlResp.isSuccessful) {
                                error("Failed to download job logs (HTTP ${dlResp.code})")
                            }
                            readBoundedLogText(dlResp.body?.string().orEmpty())
                        }
                    }
                    in 200..299 -> readBoundedLogText(resp.body?.string().orEmpty())
                    404 -> error("Logs are not available yet (job may still be queued or logs expired).")
                    403 -> error("GitHub (403): Ensure your GitHub token has 'repo' or 'actions:read' access to view logs.")
                    else -> {
                        val errBody = resp.body?.string().orEmpty()
                        val msg = runCatching { JSONObject(errBody).optString("message", "") }.getOrDefault("")
                        error(if (msg.isNotBlank()) "GitHub (${resp.code}): $msg" else "Could not fetch job logs (HTTP ${resp.code})")
                    }
                }
            }
            stripAnsi(rawLogs).ifBlank { "No log output recorded for this job." }
        }
    }

    private fun readBoundedLogText(raw: String): String {
        val maxChars = 750_000
        return if (raw.length <= maxChars) raw
        else "... [earlier log output truncated for mobile memory] ...\n" + raw.takeLast(maxChars)
    }

    private fun stripAnsi(input: String): String {
        if ('\u001B' !in input) return input
        return ANSI_REGEX.replace(input, "")
    }

    // GitHub Issues
    suspend fun listIssues(owner: String, repo: String, state: String, token: String): Result<List<GitHubIssue>> = withContext(Dispatchers.IO) {
        runCatching {
            val res = execute("GET", "https://api.github.com/repos/$owner/$repo/issues?state=$state&per_page=30", token)
            if (!res.isSuccess) error(res.errorMessage("Failed to load issues"))
            val arr = JSONArray(res.body)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    if (obj.has("pull_request")) continue
                    val labelsArr = obj.optJSONArray("labels") ?: JSONArray()
                    val labels = buildList {
                        for (j in 0 until labelsArr.length()) {
                            add(labelsArr.getJSONObject(j).optString("name", ""))
                        }
                    }.filter { it.isNotBlank() }
                    add(
                        GitHubIssue(
                            number = obj.optInt("number"),
                            title = obj.optString("title", ""),
                            body = obj.optString("body", "").let { if (it == "null") "" else it },
                            state = obj.optString("state", "open"),
                            author = obj.optJSONObject("user")?.optString("login", "unknown") ?: "unknown",
                            labels = labels,
                            commentsCount = obj.optInt("comments", 0),
                            updatedAt = obj.optString("updated_at", "").take(16).replace("T", " "),
                            htmlUrl = obj.optString("html_url", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun createIssue(owner: String, repo: String, title: String, body: String, token: String): Result<GitHubIssue> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("GitHub account required"))
        runCatching {
            val payload = JSONObject().apply {
                put("title", title.trim())
                put("body", body.trim())
            }
            val res = execute("POST", "https://api.github.com/repos/$owner/$repo/issues", token, payload.toString())
            if (!res.isSuccess) error(res.errorMessage("Failed to create issue"))
            val obj = JSONObject(res.body)
            GitHubIssue(
                number = obj.optInt("number"),
                title = obj.optString("title", ""),
                body = obj.optString("body", ""),
                state = obj.optString("state", "open"),
                author = obj.optJSONObject("user")?.optString("login", "") ?: "",
                labels = emptyList(),
                commentsCount = 0,
                updatedAt = obj.optString("updated_at", "").take(16).replace("T", " "),
                htmlUrl = obj.optString("html_url", "")
            )
        }
    }

    suspend fun updateIssueState(owner: String, repo: String, issueNumber: Int, state: String, token: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("GitHub account required"))
        runCatching {
            val res = execute(
                "PATCH",
                "https://api.github.com/repos/$owner/$repo/issues/$issueNumber",
                token,
                JSONObject().apply { put("state", state) }.toString()
            )
            if (!res.isSuccess) error(res.errorMessage("Failed to update issue"))
        }
    }

    suspend fun commentOnIssue(owner: String, repo: String, issueNumber: Int, comment: String, token: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("GitHub account required"))
        runCatching {
            val res = execute(
                "POST",
                "https://api.github.com/repos/$owner/$repo/issues/$issueNumber/comments",
                token,
                JSONObject().apply { put("body", comment.trim()) }.toString()
            )
            if (!res.isSuccess) error(res.errorMessage("Failed to post comment"))
        }
    }

    // GitHub Releases
    suspend fun listReleases(owner: String, repo: String, token: String): Result<List<GitHubRelease>> = withContext(Dispatchers.IO) {
        runCatching {
            val res = execute("GET", "https://api.github.com/repos/$owner/$repo/releases?per_page=25", token)
            if (!res.isSuccess) error(res.errorMessage("Failed to load releases"))
            val arr = JSONArray(res.body)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        GitHubRelease(
                            id = obj.optLong("id"),
                            tagName = obj.optString("tag_name", ""),
                            name = obj.optString("name", "").ifBlank { obj.optString("tag_name", "") },
                            body = obj.optString("body", "").let { if (it == "null") "" else it },
                            isPrerelease = obj.optBoolean("prerelease", false),
                            isDraft = obj.optBoolean("draft", false),
                            author = obj.optJSONObject("author")?.optString("login", "") ?: "",
                            publishedAt = obj.optString("published_at", "").take(16).replace("T", " "),
                            htmlUrl = obj.optString("html_url", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun createRelease(
        owner: String,
        repo: String,
        tagName: String,
        name: String,
        body: String,
        prerelease: Boolean,
        targetBranch: String,
        token: String
    ): Result<GitHubRelease> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("GitHub account required"))
        runCatching {
            val payload = JSONObject().apply {
                put("tag_name", tagName.trim())
                put("name", name.trim().ifEmpty { tagName.trim() })
                put("body", body.trim())
                put("prerelease", prerelease)
                if (targetBranch.isNotBlank()) put("target_commitish", targetBranch)
            }
            val res = execute("POST", "https://api.github.com/repos/$owner/$repo/releases", token, payload.toString())
            if (!res.isSuccess) error(res.errorMessage("Failed to publish release"))
            val obj = JSONObject(res.body)
            GitHubRelease(
                id = obj.optLong("id"),
                tagName = obj.optString("tag_name", tagName),
                name = obj.optString("name", name),
                body = obj.optString("body", body),
                isPrerelease = obj.optBoolean("prerelease", prerelease),
                isDraft = obj.optBoolean("draft", false),
                author = obj.optJSONObject("author")?.optString("login", "") ?: "",
                publishedAt = obj.optString("published_at", "").take(16).replace("T", " "),
                htmlUrl = obj.optString("html_url", "")
            )
        }
    }

    // GitHub Gists
    suspend fun listGists(token: String): Result<List<GitHubGist>> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("Select a GitHub account to view Gists"))
        runCatching {
            val res = execute("GET", "https://api.github.com/gists?per_page=25", token)
            if (!res.isSuccess) error(res.errorMessage("Failed to load gists"))
            val arr = JSONArray(res.body)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val filesObj = obj.optJSONObject("files") ?: JSONObject()
                    val fileNames = filesObj.keys().asSequence().toList()
                    add(
                        GitHubGist(
                            id = obj.optString("id", ""),
                            description = obj.optString("description", "").let { if (it == "null") "" else it },
                            isPublic = obj.optBoolean("public", false),
                            files = fileNames,
                            updatedAt = obj.optString("updated_at", "").take(16).replace("T", " "),
                            htmlUrl = obj.optString("html_url", "")
                        )
                    )
                }
            }
        }
    }

    suspend fun createGist(
        token: String,
        description: String,
        filename: String,
        content: String,
        isPublic: Boolean
    ): Result<GitHubGist> = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext Result.failure(IllegalArgumentException("Select a GitHub account to publish Gists"))
        runCatching {
            val filesObj = JSONObject().apply {
                put(filename.ifBlank { "snippet.txt" }, JSONObject().apply { put("content", content.ifEmpty { " " }) })
            }
            val payload = JSONObject().apply {
                put("description", description.trim())
                put("public", isPublic)
                put("files", filesObj)
            }
            val res = execute("POST", "https://api.github.com/gists", token, payload.toString())
            if (!res.isSuccess) error(res.errorMessage("Failed to publish Gist"))
            val obj = JSONObject(res.body)
            GitHubGist(
                id = obj.optString("id", ""),
                description = obj.optString("description", ""),
                isPublic = obj.optBoolean("public", isPublic),
                files = listOf(filename),
                updatedAt = obj.optString("updated_at", "").take(16).replace("T", " "),
                htmlUrl = obj.optString("html_url", "")
            )
        }
    }

    private fun parseRepo(obj: JSONObject): GitHubRepoItem {
        val ownerObj = obj.optJSONObject("owner")
        return GitHubRepoItem(
            id = obj.optLong("id"),
            name = obj.optString("name", ""),
            fullName = obj.optString("full_name", ""),
            owner = ownerObj?.optString("login", "") ?: "",
            description = obj.optString("description", "").let { if (it == "null") "" else it },
            htmlUrl = obj.optString("html_url", ""),
            defaultBranch = obj.optString("default_branch", "main").ifBlank { "main" },
            isPrivate = obj.optBoolean("private", false),
            isFork = obj.optBoolean("fork", false),
            stars = obj.optInt("stargazers_count", 0),
            language = obj.optString("language", "").let { if (it == "null") "" else it },
            updatedAt = obj.optString("updated_at", "").take(10)
        )
    }

    private fun parsePullRequest(obj: JSONObject): GitHubPullRequest {
        return GitHubPullRequest(
            number = obj.optInt("number"),
            title = obj.optString("title", ""),
            body = obj.optString("body", "").let { if (it == "null") "" else it },
            state = obj.optString("state", "open"),
            isDraft = obj.optBoolean("draft", false),
            isMerged = !obj.isNull("merged_at"),
            author = obj.optJSONObject("user")?.optString("login", "unknown") ?: "unknown",
            headBranch = obj.optJSONObject("head")?.optString("ref", "") ?: "",
            baseBranch = obj.optJSONObject("base")?.optString("ref", "") ?: "",
            htmlUrl = obj.optString("html_url", ""),
            updatedAt = obj.optString("updated_at", "").take(16).replace("T", " ")
        )
    }

    private fun parsePatchFiles(arr: JSONArray): List<GitHubPatchFile> {
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    GitHubPatchFile(
                        filename = obj.optString("filename", ""),
                        status = obj.optString("status", "modified"),
                        additions = obj.optInt("additions", 0),
                        deletions = obj.optInt("deletions", 0),
                        patch = obj.optString("patch", "")
                    )
                )
            }
        }
    }

    companion object {
        private val ANSI_REGEX = Regex("""\u001B\[[;?\d]*[ -/]*[@-~]""")

        fun parseOwnerRepo(remoteUrl: String): Pair<String, String>? {
            val cleaned = remoteUrl.trim().removeSuffix(".git").removeSuffix("/")
            val match = Regex("""github\.com[/:]([^/]+)/([^/]+)""").find(cleaned) ?: return null
            return match.groupValues[1] to match.groupValues[2]
        }
    }
}
