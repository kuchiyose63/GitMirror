package com.lab.pilot

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object GitLabApi {
    private const val BASE = "https://gitlab.com/api/v4"

    private fun request(
        token: String,
        endpoint: String,
        method: String = "GET",
        body: String? = null
    ): Pair<Int, String> {
        val conn = (URL("$BASE$endpoint").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            setRequestProperty("PRIVATE-TOKEN", token)
            setRequestProperty("Accept", "application/json")
            connectTimeout = 15000
            readTimeout = 25000
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                OutputStreamWriter(outputStream).use { it.write(body) }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        conn.disconnect()
        return code to text
    }

    suspend fun getProjects(token: String): List<GlProject> = withContext(Dispatchers.IO) {
        val (code, text) = request(token, "/projects?membership=true&simple=true&per_page=50")
        if (code !in 200..299) throw Exception("HTTP $code: $text")
        val arr = JSONArray(text)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            GlProject(
                id = o.getLong("id"),
                name = o.getString("name"),
                pathWithNs = o.getString("path_with_namespace"),
                defaultBranch = o.optString("default_branch", "main").ifBlank { "main" }
            )
        }
    }

    suspend fun importProject(
        token: String,
        name: String,
        importUrl: String,
        visibility: String,
        mirror: Boolean
    ): GlProject = withContext(Dispatchers.IO) {
        val json = JSONObject().apply {
            put("name", name)
            put("import_url", importUrl)
            put("visibility", visibility)
            put("mirror", mirror)
        }.toString()
        val (code, text) = request(token, "/projects", "POST", json)
        if (code !in 200..299) throw Exception("HTTP $code: $text")
        val o = JSONObject(text)
        GlProject(
            id = o.getLong("id"),
            name = o.getString("name"),
            pathWithNs = o.getString("path_with_namespace"),
            defaultBranch = o.optString("default_branch", "main").ifBlank { "main" }
        )
    }

    suspend fun getMirrorInfo(token: String, projectId: Long): GlMirrorInfo =
        withContext(Dispatchers.IO) {
            val (code, text) = request(token, "/projects/$projectId")
            if (code !in 200..299) throw Exception("HTTP $code: $text")
            val o = JSONObject(text)
            GlMirrorInfo(
                mirror = o.optBoolean("mirror", false),
                mirrorTriggerBuilds = o.optBoolean("mirror_trigger_builds", false),
                importUrl = o.optString("import_url", ""),
                importStatus = o.optString("import_status", "none"),
                importError = o.optString("import_error", "").let { if (it == "null") "" else it }
            )
        }

    suspend fun updateMirrorSettings(
        token: String,
        projectId: Long,
        importUrl: String?,
        mirror: Boolean,
        mirrorTriggerBuilds: Boolean
    ): Unit = withContext(Dispatchers.IO) {
        val json = JSONObject().apply {
            if (!importUrl.isNullOrBlank()) put("import_url", importUrl)
            put("mirror", mirror)
            put("mirror_trigger_builds", mirrorTriggerBuilds)
        }.toString()
        val (code, text) = request(token, "/projects/$projectId", "PUT", json)
        if (code !in 200..299) throw Exception("HTTP $code: $text")
    }

    suspend fun triggerMirrorPull(token: String, projectId: Long): Unit =
        withContext(Dispatchers.IO) {
            val (code, text) = request(token, "/projects/$projectId/mirror/pull", "POST", "{}")
            if (code !in 200..299) throw Exception("HTTP $code: $text")
        }

    suspend fun getBranches(token: String, projectId: Long): List<String> =
        withContext(Dispatchers.IO) {
            val (code, text) = request(
                token,
                "/projects/$projectId/repository/branches?per_page=50"
            )
            if (code !in 200..299) throw Exception("HTTP $code: $text")
            val arr = JSONArray(text)
            (0 until arr.length()).map { arr.getJSONObject(it).getString("name") }
        }

    suspend fun getTree(
        token: String,
        projectId: Long,
        branch: String,
        path: String = ""
    ): List<GlTreeItem> = withContext(Dispatchers.IO) {
        val encPath = URLEncoder.encode(path, "UTF-8")
        val encBranch = URLEncoder.encode(branch, "UTF-8")
        val (code, text) = request(
            token,
            "/projects/$projectId/repository/tree?ref=$encBranch&path=$encPath&per_page=100"
        )
        if (code !in 200..299) throw Exception("HTTP $code: $text")
        val arr = JSONArray(text)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            GlTreeItem(o.getString("name"), o.getString("path"), o.getString("type"))
        }
    }

    suspend fun getFileRaw(
        token: String,
        projectId: Long,
        branch: String,
        filePath: String
    ): String = withContext(Dispatchers.IO) {
        val enc = URLEncoder.encode(filePath, "UTF-8")
        val encBranch = URLEncoder.encode(branch, "UTF-8")
        val (code, text) = request(
            token,
            "/projects/$projectId/repository/files/$enc/raw?ref=$encBranch"
        )
        if (code !in 200..299) throw Exception("HTTP $code: $text")
        text
    }

    suspend fun createFile(
        token: String,
        projectId: Long,
        branch: String,
        filePath: String,
        content: String,
        message: String
    ): Unit = withContext(Dispatchers.IO) {
        val enc = URLEncoder.encode(filePath, "UTF-8")
        val json = JSONObject().apply {
            put("branch", branch)
            put("content", content)
            put("commit_message", message)
        }.toString()
        val (code, text) = request(
            token,
            "/projects/$projectId/repository/files/$enc",
            "POST",
            json
        )
        if (code !in 200..299) throw Exception("HTTP $code: $text")
    }

    suspend fun updateFile(
        token: String,
        projectId: Long,
        branch: String,
        filePath: String,
        content: String,
        message: String
    ): Unit = withContext(Dispatchers.IO) {
        val enc = URLEncoder.encode(filePath, "UTF-8")
        val json = JSONObject().apply {
            put("branch", branch)
            put("content", content)
            put("commit_message", message)
        }.toString()
        val (code, text) = request(
            token,
            "/projects/$projectId/repository/files/$enc",
            "PUT",
            json
        )
        if (code !in 200..299) throw Exception("HTTP $code: $text")
    }

    suspend fun deleteFile(
        token: String,
        projectId: Long,
        branch: String,
        filePath: String,
        message: String
    ): Unit = withContext(Dispatchers.IO) {
        val enc = URLEncoder.encode(filePath, "UTF-8")
        val json = JSONObject().apply {
            put("branch", branch)
            put("commit_message", message)
        }.toString()
        val (code, text) = request(
            token,
            "/projects/$projectId/repository/files/$enc",
            "DELETE",
            json
        )
        if (code !in 200..299) throw Exception("HTTP $code: $text")
    }

    suspend fun getPipelines(token: String, projectId: Long): List<GlPipeline> =
        withContext(Dispatchers.IO) {
            val (code, text) = request(token, "/projects/$projectId/pipelines?per_page=20")
            if (code !in 200..299) throw Exception("HTTP $code: $text")
            val arr = JSONArray(text)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                GlPipeline(
                    id = o.getLong("id"),
                    status = o.getString("status"),
                    ref = o.getString("ref"),
                    webUrl = o.getString("web_url")
                )
            }
        }

    suspend fun triggerPipeline(token: String, projectId: Long, branch: String): GlPipeline =
        withContext(Dispatchers.IO) {
            val encBranch = URLEncoder.encode(branch, "UTF-8")
            val (code, text) = request(
                token,
                "/projects/$projectId/pipeline?ref=$encBranch",
                "POST",
                "{}"
            )
            if (code !in 200..299) throw Exception("HTTP $code: $text")
            val o = JSONObject(text)
            GlPipeline(
                o.getLong("id"),
                o.getString("status"),
                o.getString("ref"),
                o.getString("web_url")
            )
        }

    suspend fun retryPipeline(token: String, projectId: Long, pipelineId: Long): Unit =
        withContext(Dispatchers.IO) {
            val (code, text) = request(
                token,
                "/projects/$projectId/pipelines/$pipelineId/retry",
                "POST",
                "{}"
            )
            if (code !in 200..299) throw Exception("HTTP $code: $text")
        }

    suspend fun cancelPipeline(token: String, projectId: Long, pipelineId: Long): Unit =
        withContext(Dispatchers.IO) {
            val (code, text) = request(
                token,
                "/projects/$projectId/pipelines/$pipelineId/cancel",
                "POST",
                "{}"
            )
            if (code !in 200..299) throw Exception("HTTP $code: $text")
        }

    suspend fun getPipelineJobs(
        token: String,
        projectId: Long,
        pipelineId: Long
    ): List<GlJob> = withContext(Dispatchers.IO) {
        val (code, text) = request(
            token,
            "/projects/$projectId/pipelines/$pipelineId/jobs?per_page=50"
        )
        if (code !in 200..299) throw Exception("HTTP $code: $text")
        val arr = JSONArray(text)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val artifactsFile = o.optJSONObject("artifacts_file")
            GlJob(
                id = o.getLong("id"),
                name = o.getString("name"),
                stage = o.optString("stage", "-"),
                status = o.getString("status"),
                hasArtifacts = artifactsFile != null,
                webUrl = o.optString("web_url", "")
            )
        }
    }

    suspend fun getJobTrace(
        token: String,
        projectId: Long,
        jobId: Long
    ): String = withContext(Dispatchers.IO) {
        val (code, text) = request(
            token,
            "/projects/$projectId/jobs/$jobId/trace"
        )
        if (code !in 200..299) throw Exception("HTTP $code: $text")
        text
    }

    suspend fun getVariables(
        token: String,
        projectId: Long
    ): List<GlVariable> = withContext(Dispatchers.IO) {
        val (code, text) = request(token, "/projects/$projectId/variables?per_page=100")
        if (code !in 200..299) throw Exception("HTTP $code: $text")
        val arr = JSONArray(text)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            GlVariable(
                key = o.getString("key"),
                value = o.optString("value", ""),
                protected = o.optBoolean("protected", false),
                masked = o.optBoolean("masked", false),
                environmentScope = o.optString("environment_scope", "*")
            )
        }
    }

    suspend fun createVariable(
        token: String,
        projectId: Long,
        variable: GlVariable
    ): Unit = withContext(Dispatchers.IO) {
        val json = JSONObject().apply {
            put("key", variable.key)
            put("value", variable.value)
            put("protected", variable.protected)
            put("masked", variable.masked)
            put("environment_scope", variable.environmentScope)
        }.toString()
        val (code, text) = request(
            token,
            "/projects/$projectId/variables",
            "POST",
            json
        )
        if (code !in 200..299) throw Exception("HTTP $code: $text")
    }

    suspend fun updateVariable(
        token: String,
        projectId: Long,
        variable: GlVariable
    ): Unit = withContext(Dispatchers.IO) {
        val encKey = URLEncoder.encode(variable.key, "UTF-8")
        val json = JSONObject().apply {
            put("value", variable.value)
            put("protected", variable.protected)
            put("masked", variable.masked)
            put("environment_scope", variable.environmentScope)
        }.toString()
        val (code, text) = request(
            token,
            "/projects/$projectId/variables/$encKey",
            "PUT",
            json
        )
        if (code !in 200..299) throw Exception("HTTP $code: $text")
    }

    suspend fun deleteVariable(
        token: String,
        projectId: Long,
        key: String
    ): Unit = withContext(Dispatchers.IO) {
        val encKey = URLEncoder.encode(key, "UTF-8")
        val (code, text) = request(
            token,
            "/projects/$projectId/variables/$encKey",
            "DELETE"
        )
        if (code !in 200..299) throw Exception("HTTP $code: $text")
    }

    fun getArtifactsUrl(projectId: Long, jobId: Long): String {
        return "$BASE/projects/$projectId/jobs/$jobId/artifacts"
    }
}
