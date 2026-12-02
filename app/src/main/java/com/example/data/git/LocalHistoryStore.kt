package com.example.data.git

import com.example.data.model.LocalFileRevision
import com.example.data.repository.ProjectFileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class LocalHistoryStore(private val fileRepo: ProjectFileRepository) {

    private fun timelineFile(projectId: String): File {
        val dir = File(fileRepo.getProjectDir(projectId), ProjectFileRepository.HISTORY_DIR)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "timeline.json")
    }

    suspend fun recordSnapshot(
        projectId: String,
        relativePath: String,
        content: String,
        label: String
    ): List<LocalFileRevision> = withContext(Dispatchers.IO) {
        val current = readAllInternal(projectId).toMutableList()
        val latestForFile = current.firstOrNull { it.relativePath == relativePath }
        if (latestForFile != null && latestForFile.content == content && label != "Manual Snapshot") {
            return@withContext current
        }

        val rev = LocalFileRevision(
            id = UUID.randomUUID().toString(),
            relativePath = relativePath,
            label = label,
            timestamp = System.currentTimeMillis(),
            sizeBytes = content.toByteArray(Charsets.UTF_8).size,
            content = content
        )
        current.add(0, rev)
        val trimmed = current.take(MAX_REVISIONS_PER_PROJECT)
        writeAllInternal(projectId, trimmed)
        trimmed
    }

    suspend fun listRevisions(projectId: String, filterPath: String? = null): List<LocalFileRevision> =
        withContext(Dispatchers.IO) {
            val all = readAllInternal(projectId)
            if (filterPath.isNullOrBlank()) all else all.filter { it.relativePath == filterPath }
        }

    suspend fun deleteRevision(projectId: String, revisionId: String): List<LocalFileRevision> =
        withContext(Dispatchers.IO) {
            val updated = readAllInternal(projectId).filterNot { it.id == revisionId }
            writeAllInternal(projectId, updated)
            updated
        }

    suspend fun clearHistory(projectId: String): List<LocalFileRevision> = withContext(Dispatchers.IO) {
        writeAllInternal(projectId, emptyList())
        emptyList()
    }

    private fun readAllInternal(projectId: String): List<LocalFileRevision> {
        val file = timelineFile(projectId)
        if (!file.exists()) return emptyList()
        val arr = runCatching { JSONArray(file.readText()) }.getOrDefault(JSONArray())
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    LocalFileRevision(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        relativePath = obj.optString("relativePath", ""),
                        label = obj.optString("label", "Snapshot"),
                        timestamp = obj.optLong("timestamp", 0L),
                        sizeBytes = obj.optInt("sizeBytes", 0),
                        content = obj.optString("content", "")
                    )
                )
            }
        }
    }

    private fun writeAllInternal(projectId: String, revisions: List<LocalFileRevision>) {
        val arr = JSONArray()
        revisions.forEach { rev ->
            arr.put(
                JSONObject().apply {
                    put("id", rev.id)
                    put("relativePath", rev.relativePath)
                    put("label", rev.label)
                    put("timestamp", rev.timestamp)
                    put("sizeBytes", rev.sizeBytes)
                    put("content", rev.content)
                }
            )
        }
        timelineFile(projectId).writeText(arr.toString())
    }

    companion object {
        private const val MAX_REVISIONS_PER_PROJECT = 180
    }
}
