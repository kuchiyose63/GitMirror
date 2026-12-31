package com.lab.pilot

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class GlProject(
    val id: Long,
    val name: String,
    val pathWithNs: String,
    val defaultBranch: String
)

data class GlTreeItem(
    val name: String,
    val path: String,
    val type: String
)

data class GlPipeline(
    val id: Long,
    val status: String,
    val ref: String,
    val webUrl: String
)

data class VersionLog(
    val version: String,
    val title: String,
    val detail: String
)

private val VERSION_HISTORY = listOf(
    VersionLog(
        version = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
        title = "Rilis Berjalan",
        detail = "Adaptive icon vektor, tab Projects/Files/Pipelines/Akun, editor & commit langsung ke GitLab API v4, menu About & Version History."
    ),
    VersionLog(
        version = "v1.0.0 (Build 1)",
        title = "Inisialisasi Proyek",
        detail = "Setup kerangka Kotlin Jetpack Compose Material 3, workflow GitHub Actions auto bump versi, auto release, serta dukungan opsional Keystore + R8."
    )
)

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
            readTimeout = 20000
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

    suspend fun getTree(
        token: String,
        projectId: Long,
        branch: String,
        path: String = ""
    ): List<GlTreeItem> = withContext(Dispatchers.IO) {
        val encPath = URLEncoder.encode(path, "UTF-8")
        val (code, text) = request(
            token,
            "/projects/$projectId/repository/tree?ref=$branch&path=$encPath&per_page=100"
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
        val (code, text) = request(
            token,
            "/projects/$projectId/repository/files/$enc/raw?ref=$branch"
        )
        if (code !in 200..299) throw Exception("HTTP $code: $text")
        text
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
            val (code, text) = request(
                token,
                "/projects/$projectId/pipeline?ref=$branch",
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
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    LabPilotApp()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabPilotApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("labpilot_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    var token by remember { mutableStateOf(prefs.getString("pat", "") ?: "") }
    var activeProject by remember { mutableStateOf<GlProject?>(null) }
    var tabIndex by remember { mutableIntStateOf(0) }
    var showAboutDialog by remember { mutableStateOf(false) }

    var projects by remember { mutableStateOf<List<GlProject>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var currentPath by remember { mutableStateOf("") }
    var treeItems by remember { mutableStateOf<List<GlTreeItem>>(emptyList()) }
    var editingFile by remember { mutableStateOf<String?>(null) }
    var fileContent by remember { mutableStateOf("") }
    var commitMsg by remember { mutableStateOf("Update via LabPilot") }

    var pipelines by remember { mutableStateOf<List<GlPipeline>>(emptyList()) }

    fun loadProjects(pat: String) {
        if (pat.isBlank()) return
        scope.launch {
            loading = true
            errorMsg = null
            try {
                projects = GitLabApi.getProjects(pat)
            } catch (e: Exception) {
                errorMsg = e.message
            } finally {
                loading = false
            }
        }
    }

    fun loadTree(proj: GlProject, path: String) {
        scope.launch {
            loading = true
            errorMsg = null
            try {
                treeItems = GitLabApi.getTree(token, proj.id, proj.defaultBranch, path)
                currentPath = path
            } catch (e: Exception) {
                errorMsg = e.message
            } finally {
                loading = false
            }
        }
    }

    fun loadPipelines(proj: GlProject) {
        scope.launch {
            loading = true
            errorMsg = null
            try {
                pipelines = GitLabApi.getPipelines(token, proj.id)
            } catch (e: Exception) {
                errorMsg = e.message
            } finally {
                loading = false
            }
        }
    }

    BackHandler(enabled = editingFile != null || (tabIndex == 1 && currentPath.isNotBlank())) {
        if (editingFile != null) {
            editingFile = null
        } else if (tabIndex == 1 && currentPath.isNotBlank()) {
            activeProject?.let { proj ->
                val parent = currentPath.substringBeforeLast('/', "")
                loadTree(proj, parent)
            }
        }
    }

    LaunchedEffect(token) {
        if (token.isNotBlank()) loadProjects(token)
    }

    if (showAboutDialog) {
        AboutDialog(onDismiss = { showAboutDialog = false })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(activeProject?.name ?: "LabPilot") },
                actions = {
                    if (activeProject != null && tabIndex == 1 && editingFile == null) {
                        IconButton(onClick = { loadTree(activeProject!!, currentPath) }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Files")
                        }
                    } else if (activeProject != null && tabIndex == 2) {
                        IconButton(onClick = { loadPipelines(activeProject!!) }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Pipelines")
                        }
                    } else if (tabIndex == 0 && token.isNotBlank()) {
                        IconButton(onClick = { loadProjects(token) }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Projects")
                        }
                    }
                    IconButton(onClick = { showAboutDialog = true }) {
                        Icon(Icons.Default.Info, contentDescription = "About & Version History")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    icon = { Icon(Icons.Default.FolderSpecial, null) },
                    label = { Text("Projects") }
                )
                NavigationBarItem(
                    selected = tabIndex == 1,
                    onClick = {
                        tabIndex = 1
                        activeProject?.let { if (treeItems.isEmpty()) loadTree(it, "") }
                    },
                    icon = { Icon(Icons.Default.Code, null) },
                    label = { Text("Files") }
                )
                NavigationBarItem(
                    selected = tabIndex == 2,
                    onClick = {
                        tabIndex = 2
                        activeProject?.let { loadPipelines(it) }
                    },
                    icon = { Icon(Icons.Default.PlayCircle, null) },
                    label = { Text("Pipelines") }
                )
                NavigationBarItem(
                    selected = tabIndex == 3,
                    onClick = { tabIndex = 3 },
                    icon = { Icon(Icons.Default.Key, null) },
                    label = { Text("Akun") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            errorMsg?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(12.dp)
                )
            }

            if (token.isBlank() && tabIndex != 3) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Belum ada token GitLab", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { tabIndex = 3 }) { Text("Masukkan Token") }
                    }
                }
                return@Column
            }

            when (tabIndex) {
                0 -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(projects) { p ->
                            ListItem(
                                headlineContent = { Text(p.name) },
                                supportingContent = { Text("${p.pathWithNs} • ${p.defaultBranch}") },
                                leadingContent = { Icon(Icons.Default.Folder, null) },
                                modifier = Modifier.clickable {
                                    activeProject = p
                                    editingFile = null
                                    currentPath = ""
                                    loadTree(p, "")
                                    tabIndex = 1
                                }
                            )
                            HorizontalDivider()
                        }
                    }
                }

                1 -> {
                    val proj = activeProject
                    if (proj == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Pilih proyek dulu di tab Projects")
                        }
                    } else if (editingFile != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { editingFile = null }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                                }
                                Text(editingFile!!, style = MaterialTheme.typography.titleSmall)
                            }
                            OutlinedTextField(
                                value = fileContent,
                                onValueChange = { fileContent = it },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace)
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = commitMsg,
                                onValueChange = { commitMsg = it },
                                label = { Text("Commit message") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    scope.launch {
                                        loading = true
                                        errorMsg = null
                                        try {
                                            GitLabApi.updateFile(
                                                token,
                                                proj.id,
                                                proj.defaultBranch,
                                                editingFile!!,
                                                fileContent,
                                                commitMsg
                                            )
                                            Toast.makeText(
                                                context,
                                                "Commit berhasil!",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            editingFile = null
                                            loadTree(proj, currentPath)
                                        } catch (e: Exception) {
                                            errorMsg = e.message
                                        } finally {
                                            loading = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Save, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Simpan & Commit")
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            if (currentPath.isNotBlank()) {
                                ListItem(
                                    headlineContent = { Text(".. (kembali)") },
                                    leadingContent = { Icon(Icons.Default.ArrowUpward, null) },
                                    modifier = Modifier.clickable {
                                        val parent = currentPath.substringBeforeLast('/', "")
                                        loadTree(proj, parent)
                                    }
                                )
                                HorizontalDivider()
                            }
                            LazyColumn {
                                items(treeItems) { item ->
                                    ListItem(
                                        headlineContent = { Text(item.name) },
                                        leadingContent = {
                                            Icon(
                                                if (item.type == "tree") Icons.Default.Folder
                                                else Icons.Default.Description,
                                                null
                                            )
                                        },
                                        modifier = Modifier.clickable {
                                            if (item.type == "tree") {
                                                loadTree(proj, item.path)
                                            } else {
                                                scope.launch {
                                                    loading = true
                                                    errorMsg = null
                                                    try {
                                                        fileContent = GitLabApi.getFileRaw(
                                                            token,
                                                            proj.id,
                                                            proj.defaultBranch,
                                                            item.path
                                                        )
                                                        editingFile = item.path
                                                    } catch (e: Exception) {
                                                        errorMsg = e.message
                                                    } finally {
                                                        loading = false
                                                    }
                                                }
                                            }
                                        }
                                    )
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }

                2 -> {
                    val proj = activeProject
                    if (proj == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Pilih proyek dulu di tab Projects")
                        }
                    } else {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                        ) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        loading = true
                                        errorMsg = null
                                        try {
                                            GitLabApi.triggerPipeline(
                                                token,
                                                proj.id,
                                                proj.defaultBranch
                                            )
                                            Toast.makeText(
                                                context,
                                                "Pipeline dimulai!",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            loadPipelines(proj)
                                        } catch (e: Exception) {
                                            errorMsg = e.message
                                        } finally {
                                            loading = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PlayArrow, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Run Pipeline (${proj.defaultBranch})")
                            }
                            Spacer(Modifier.height(12.dp))
                            LazyColumn {
                                items(pipelines) { pl ->
                                    ListItem(
                                        headlineContent = {
                                            Text("#${pl.id} • ${pl.status.uppercase()}")
                                        },
                                        supportingContent = { Text("Branch: ${pl.ref}") },
                                        trailingContent = {
                                            TextButton(onClick = {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(pl.webUrl))
                                                )
                                            }) { Text("Buka") }
                                        }
                                    )
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }

                3 -> {
                    var inputToken by remember(token) { mutableStateOf(token) }
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "GitLab Personal Access Token",
                            style = MaterialTheme.typography.titleMedium
                        )
                        OutlinedTextField(
                            value = inputToken,
                            onValueChange = { inputToken = it },
                            label = { Text("glpat-...") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val cleaned = inputToken.trim()
                                prefs.edit().putString("pat", cleaned).apply()
                                token = cleaned
                                Toast.makeText(context, "Token tersimpan", Toast.LENGTH_SHORT)
                                    .show()
                                tabIndex = 0
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Simpan & Muat Proyek") }
                        if (token.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    prefs.edit().remove("pat").apply()
                                    token = ""
                                    projects = emptyList()
                                    activeProject = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Hapus Token") }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(
                                    "LabPilot v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Build ${BuildConfig.VERSION_CODE} • ${BuildConfig.BUILD_TYPE.uppercase()} • ${BuildConfig.APPLICATION_ID}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = { showAboutDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Info, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("About & Version History")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("About LabPilot") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Client GitLab ringan untuk kelola repo, edit kode, commit, dan pantau pipeline langsung dari HP.",
                    style = MaterialTheme.typography.bodySmall
                )
                HorizontalDivider()
                Text(
                    "Info Build",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Versi: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})\n" +
                        "Package: ${BuildConfig.APPLICATION_ID}\n" +
                        "Tipe Build: ${BuildConfig.BUILD_TYPE.uppercase()}",
                    style = MaterialTheme.typography.bodySmall
                )
                HorizontalDivider()
                Text(
                    "Version History",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                VERSION_HISTORY.forEach { log ->
                    Column {
                        Text(
                            "${log.version} — ${log.title}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(log.detail, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
