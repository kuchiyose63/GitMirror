package com.lab.pilot

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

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

data class GlJob(
    val id: Long,
    val name: String,
    val stage: String,
    val status: String,
    val hasArtifacts: Boolean,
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
        title = "Fix Tombol Back",
        detail = "Navigasi tombol back bertahap antar tab/halaman dan konfirmasi tekan 2 kali dalam 2 detik untuk keluar dari aplikasi."
    ),
    VersionLog(
        version = "v1.3.0",
        title = "Enkripsi Token & PIN Lock",
        detail = "Token GitLab (glpat-...) kini dienkripsi via Android Keystore (AES/GCM), ditambah opsi PIN Lock 4-6 digit dengan SHA-256 salted hash dan migrasi otomatis dari token lama."
    ),
    VersionLog(
        version = "v1.2.0",
        title = "File Manager & Branch Switcher",
        detail = "Tambah dropdown ganti branch, buat file baru, hapus file dengan konfirmasi, serta pembacaan CHANGELOG.md otomatis dari assets."
    ),
    VersionLog(
        version = "v1.1.0",
        title = "Jobs Log & Download Artifact",
        detail = "Tambah daftar job per pipeline, viewer log console monospace dengan refresh & copy, tombol Retry/Cancel pipeline, auto-refresh saat build berjalan, serta unduh artifact APK."
    ),
    VersionLog(
        version = "v1.0.0 (Build 1)",
        title = "Inisialisasi Proyek",
        detail = "Setup kerangka Kotlin Jetpack Compose Material 3, adaptive icon vektor, tab Projects/Files/Pipelines/Akun, editor & commit GitLab API v4, menu About & Version History."
    )
)

object SecureStorage {
    private const val KEY_ALIAS = "labpilot_pat_key"
    private const val PREF_PAT_ENC = "pat_enc"
    private const val PREF_PAT_IV = "pat_iv"
    private const val PREF_PAT_LEGACY = "pat"
    private const val PREF_PIN_HASH = "pin_hash"
    private const val PREF_PIN_SALT = "pin_salt"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    fun saveToken(prefs: SharedPreferences, plainToken: String) {
        if (plainToken.isBlank()) {
            clearToken(prefs)
            return
        }
        runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(plainToken.toByteArray(Charsets.UTF_8))
            val iv = cipher.iv
            prefs.edit()
                .putString(PREF_PAT_ENC, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(PREF_PAT_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .remove(PREF_PAT_LEGACY)
                .apply()
        }.onFailure {
            prefs.edit().putString(PREF_PAT_LEGACY, plainToken).apply()
        }
    }

    fun loadToken(prefs: SharedPreferences): String {
        val encB64 = prefs.getString(PREF_PAT_ENC, null)
        val ivB64 = prefs.getString(PREF_PAT_IV, null)
        if (!encB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
            return runCatching {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                val iv = Base64.decode(ivB64, Base64.NO_WRAP)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
                val decrypted = cipher.doFinal(Base64.decode(encB64, Base64.NO_WRAP))
                String(decrypted, Charsets.UTF_8)
            }.getOrDefault("")
        }
        val legacy = prefs.getString(PREF_PAT_LEGACY, "") ?: ""
        if (legacy.isNotBlank()) {
            saveToken(prefs, legacy)
        }
        return legacy
    }

    fun clearToken(prefs: SharedPreferences) {
        prefs.edit()
            .remove(PREF_PAT_ENC)
            .remove(PREF_PAT_IV)
            .remove(PREF_PAT_LEGACY)
            .apply()
    }

    private fun hashPin(pin: String, salt: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        val digest = md.digest(pin.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    fun hasPin(prefs: SharedPreferences): Boolean {
        return !prefs.getString(PREF_PIN_HASH, null).isNullOrBlank() &&
            !prefs.getString(PREF_PIN_SALT, null).isNullOrBlank()
    }

    fun setPin(prefs: SharedPreferences, pin: String) {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        prefs.edit()
            .putString(PREF_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(PREF_PIN_HASH, hashPin(pin, salt))
            .apply()
    }

    fun verifyPin(prefs: SharedPreferences, pin: String): Boolean {
        val saltB64 = prefs.getString(PREF_PIN_SALT, null) ?: return false
        val savedHash = prefs.getString(PREF_PIN_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        return hashPin(pin, salt) == savedHash
    }

    fun clearPin(prefs: SharedPreferences) {
        prefs.edit()
            .remove(PREF_PIN_HASH)
            .remove(PREF_PIN_SALT)
            .apply()
    }

    fun resetAll(prefs: SharedPreferences) {
        clearToken(prefs)
        clearPin(prefs)
    }
}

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

    fun getArtifactsUrl(projectId: Long, jobId: Long): String {
        return "$BASE/projects/$projectId/jobs/$jobId/artifacts"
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

private fun statusColor(status: String): Color {
    return when (status.lowercase()) {
        "success" -> Color(0xFF4CAF50)
        "failed" -> Color(0xFFF44336)
        "running" -> Color(0xFF2196F3)
        "pending", "created", "preparing" -> Color(0xFFFFB300)
        "canceled" -> Color(0xFF9E9E9E)
        else -> Color(0xFFBDBDBD)
    }
}

@Composable
fun PinLockScreen(
    onUnlock: () -> Unit,
    onResetAll: () -> Unit,
    verifyPin: (String) -> Boolean
) {
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset Token & PIN?") },
            text = {
                Text(
                    "Token GitLab dan PIN Lock akan dihapus dari HP. Anda perlu memasukkan ulang token glpat-... nanti.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmReset = false
                    onResetAll()
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Batal") }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text("LabPilot Terkunci", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Masukkan PIN untuk mengakses token & proyek GitLab.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        if (it.length <= 6 && it.all { ch -> ch.isDigit() }) {
                            pinInput = it
                            pinError = null
                        }
                    },
                    label = { Text("PIN (4-6 digit)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    isError = pinError != null,
                    modifier = Modifier.fillMaxWidth()
                )
                pinError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        if (verifyPin(pinInput)) {
                            onUnlock()
                        } else {
                            pinError = "PIN salah"
                            pinInput = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.LockOpen, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Buka Kunci")
                }
                TextButton(onClick = { confirmReset = true }) {
                    Text("Lupa PIN? Reset Data")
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

    var pinEnabled by remember { mutableStateOf(SecureStorage.hasPin(prefs)) }
    var isUnlocked by remember { mutableStateOf(!SecureStorage.hasPin(prefs)) }
    var token by remember { mutableStateOf(SecureStorage.loadToken(prefs)) }

    if (pinEnabled && !isUnlocked) {
        PinLockScreen(
            onUnlock = { isUnlocked = true },
            onResetAll = {
                SecureStorage.resetAll(prefs)
                token = ""
                pinEnabled = false
                isUnlocked = true
                Toast.makeText(context, "Token & PIN direset", Toast.LENGTH_SHORT).show()
            },
            verifyPin = { SecureStorage.verifyPin(prefs, it) }
        )
        return
    }

    var activeProject by remember { mutableStateOf<GlProject?>(null) }
    var activeBranch by remember { mutableStateOf("main") }
    var branches by remember { mutableStateOf<List<String>>(emptyList()) }
    var branchMenuExpanded by remember { mutableStateOf(false) }

    var tabIndex by remember { mutableIntStateOf(0) }
    var lastBackPressTime by remember { mutableLongStateOf(0L) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var fileToDelete by remember { mutableStateOf<GlTreeItem?>(null) }

    var projects by remember { mutableStateOf<List<GlProject>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var currentPath by remember { mutableStateOf("") }
    var treeItems by remember { mutableStateOf<List<GlTreeItem>>(emptyList()) }
    var editingFile by remember { mutableStateOf<String?>(null) }
    var fileContent by remember { mutableStateOf("") }
    var commitMsg by remember { mutableStateOf("Update via LabPilot") }

    var pipelines by remember { mutableStateOf<List<GlPipeline>>(emptyList()) }
    var selectedPipeline by remember { mutableStateOf<GlPipeline?>(null) }
    var pipelineJobs by remember { mutableStateOf<List<GlJob>>(emptyList()) }
    var viewingJob by remember { mutableStateOf<GlJob?>(null) }
    var jobLogText by remember { mutableStateOf("") }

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

    fun loadBranches(proj: GlProject) {
        scope.launch {
            runCatching {
                branches = GitLabApi.getBranches(token, proj.id)
            }
        }
    }

    fun loadTree(proj: GlProject, path: String, branch: String = activeBranch) {
        scope.launch {
            loading = true
            errorMsg = null
            try {
                treeItems = GitLabApi.getTree(token, proj.id, branch, path)
                currentPath = path
            } catch (e: Exception) {
                errorMsg = e.message
            } finally {
                loading = false
            }
        }
    }

    fun loadPipelines(proj: GlProject, silent: Boolean = false) {
        scope.launch {
            if (!silent) loading = true
            errorMsg = null
            try {
                pipelines = GitLabApi.getPipelines(token, proj.id)
            } catch (e: Exception) {
                errorMsg = e.message
            } finally {
                if (!silent) loading = false
            }
        }
    }

    fun loadJobs(proj: GlProject, pl: GlPipeline) {
        scope.launch {
            loading = true
            errorMsg = null
            try {
                pipelineJobs = GitLabApi.getPipelineJobs(token, proj.id, pl.id)
                selectedPipeline = pl
            } catch (e: Exception) {
                errorMsg = e.message
            } finally {
                loading = false
            }
        }
    }

    fun loadJobLog(proj: GlProject, job: GlJob) {
        scope.launch {
            loading = true
            errorMsg = null
            try {
                val trace = GitLabApi.getJobTrace(token, proj.id, job.id)
                jobLogText = trace.ifBlank { "(Log masih kosong)" }
                viewingJob = job
            } catch (e: Exception) {
                errorMsg = e.message
            } finally {
                loading = false
            }
        }
    }

    fun downloadArtifact(proj: GlProject, job: GlJob) {
        try {
            val url = GitLabApi.getArtifactsUrl(proj.id, job.id)
            val fileName = "${proj.name}-job${job.id}-artifacts.zip"
            val req = DownloadManager.Request(Uri.parse(url)).apply {
                addRequestHeader("PRIVATE-TOKEN", token)
                setTitle(fileName)
                setDescription("Mengunduh artifact dari GitLab")
                setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(req)
            Toast.makeText(context, "Unduhan dimulai: $fileName", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal unduh: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    val hasActivePipeline = pipelines.any {
        it.status.lowercase() in listOf("running", "pending", "created", "preparing")
    }
    LaunchedEffect(tabIndex, activeProject, hasActivePipeline) {
        val proj = activeProject
        if (tabIndex == 2 && proj != null && hasActivePipeline) {
            delay(5000)
            loadPipelines(proj, silent = true)
            selectedPipeline?.let { pl ->
                runCatching {
                    pipelineJobs = GitLabApi.getPipelineJobs(token, proj.id, pl.id)
                }
            }
        }
    }

    BackHandler(enabled = true) {
        when {
            branchMenuExpanded -> branchMenuExpanded = false
            tabIndex == 2 && viewingJob != null -> viewingJob = null
            tabIndex == 2 && selectedPipeline != null -> selectedPipeline = null
            tabIndex == 1 && editingFile != null -> editingFile = null
            tabIndex == 1 && currentPath.isNotBlank() -> {
                activeProject?.let { proj ->
                    val parent = currentPath.substringBeforeLast('/', "")
                    loadTree(proj, parent)
                }
            }
            tabIndex != 0 -> tabIndex = 0
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressTime < 2000L) {
                    (context as? ComponentActivity)?.finish()
                } else {
                    lastBackPressTime = now
                    Toast.makeText(
                        context,
                        "Tekan kembali sekali lagi untuk keluar",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    LaunchedEffect(token) {
        if (token.isNotBlank()) loadProjects(token)
    }

    if (showAboutDialog) {
        AboutDialog(onDismiss = { showAboutDialog = false })
    }

    if (showSetPinDialog) {
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var pinDialogError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showSetPinDialog = false },
            title = { Text(if (pinEnabled) "Ganti PIN Lock" else "Aktifkan PIN Lock") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = {
                            if (it.length <= 6 && it.all { ch -> ch.isDigit() }) {
                                newPin = it
                                pinDialogError = null
                            }
                        },
                        label = { Text("PIN Baru (4-6 digit)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = {
                            if (it.length <= 6 && it.all { ch -> ch.isDigit() }) {
                                confirmPin = it
                                pinDialogError = null
                            }
                        },
                        label = { Text("Ulangi PIN Baru") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    pinDialogError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    when {
                        newPin.length < 4 -> pinDialogError = "PIN minimal 4 digit"
                        newPin != confirmPin -> pinDialogError = "Konfirmasi PIN tidak sama"
                        else -> {
                            SecureStorage.setPin(prefs, newPin)
                            pinEnabled = true
                            showSetPinDialog = false
                            Toast.makeText(context, "PIN Lock diaktifkan", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showSetPinDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showNewFileDialog && activeProject != null) {
        val proj = activeProject!!
        var newFileName by remember { mutableStateOf("") }
        var newFileContent by remember { mutableStateOf("") }
        var newCommitMsg by remember { mutableStateOf("feat: add new file via LabPilot") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Buat File Baru") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Folder: /${currentPath.ifBlank { "" }} • Branch: $activeBranch",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = newFileName,
                        onValueChange = { newFileName = it },
                        label = { Text("Nama file (misal notes.txt)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newFileContent,
                        onValueChange = { newFileContent = it },
                        label = { Text("Isi file awal") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace)
                    )
                    OutlinedTextField(
                        value = newCommitMsg,
                        onValueChange = { newCommitMsg = it },
                        label = { Text("Commit message") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = newFileName.trim().trimStart('/')
                    if (trimmed.isBlank()) {
                        Toast.makeText(context, "Nama file wajib diisi", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val fullPath = if (currentPath.isBlank()) trimmed else "$currentPath/$trimmed"
                    showNewFileDialog = false
                    scope.launch {
                        loading = true
                        errorMsg = null
                        try {
                            GitLabApi.createFile(
                                token,
                                proj.id,
                                activeBranch,
                                fullPath,
                                newFileContent,
                                newCommitMsg.ifBlank { "Create $trimmed" }
                            )
                            Toast.makeText(context, "File dibuat: $trimmed", Toast.LENGTH_SHORT).show()
                            loadTree(proj, currentPath)
                        } catch (e: Exception) {
                            errorMsg = e.message
                        } finally {
                            loading = false
                        }
                    }
                }) { Text("Buat & Commit") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Batal") }
            }
        )
    }

    if (fileToDelete != null && activeProject != null) {
        val proj = activeProject!!
        val target = fileToDelete!!
        var delMsg by remember(target) { mutableStateOf("chore: delete ${target.name}") }
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            title = { Text("Hapus File?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "File \"${target.path}\" akan dihapus dari branch \"$activeBranch\".",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = delMsg,
                        onValueChange = { delMsg = it },
                        label = { Text("Commit message") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    fileToDelete = null
                    scope.launch {
                        loading = true
                        errorMsg = null
                        try {
                            GitLabApi.deleteFile(
                                token,
                                proj.id,
                                activeBranch,
                                target.path,
                                delMsg.ifBlank { "Delete ${target.name}" }
                            )
                            Toast.makeText(context, "File dihapus", Toast.LENGTH_SHORT).show()
                            loadTree(proj, currentPath)
                        } catch (e: Exception) {
                            errorMsg = e.message
                        } finally {
                            loading = false
                        }
                    }
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { fileToDelete = null }) { Text("Batal") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val label = when {
                        viewingJob != null && tabIndex == 2 -> "Log: ${viewingJob!!.name}"
                        selectedPipeline != null && tabIndex == 2 -> "Jobs #${selectedPipeline!!.id}"
                        else -> activeProject?.name ?: "LabPilot"
                    }
                    Text(label)
                },
                navigationIcon = {
                    if (viewingJob != null && tabIndex == 2) {
                        IconButton(onClick = { viewingJob = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                        }
                    } else if (selectedPipeline != null && tabIndex == 2) {
                        IconButton(onClick = { selectedPipeline = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                        }
                    }
                },
                actions = {
                    if (activeProject != null && tabIndex == 1 && editingFile == null) {
                        IconButton(onClick = { showNewFileDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Buat File Baru")
                        }
                        IconButton(onClick = { loadTree(activeProject!!, currentPath) }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Files")
                        }
                    } else if (activeProject != null && tabIndex == 2) {
                        if (viewingJob != null) {
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("GitLab Job Log", jobLogText))
                                Toast.makeText(context, "Log disalin", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Salin Log")
                            }
                            IconButton(onClick = { loadJobLog(activeProject!!, viewingJob!!) }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh Log")
                            }
                        } else if (selectedPipeline != null) {
                            IconButton(onClick = { loadJobs(activeProject!!, selectedPipeline!!) }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh Jobs")
                            }
                        } else {
                            IconButton(onClick = { loadPipelines(activeProject!!) }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh Pipelines")
                            }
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
                                    activeBranch = p.defaultBranch
                                    branches = listOf(p.defaultBranch)
                                    editingFile = null
                                    currentPath = ""
                                    selectedPipeline = null
                                    viewingJob = null
                                    loadBranches(p)
                                    loadTree(p, "", p.defaultBranch)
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
                                Text(
                                    "${editingFile!!} ($activeBranch)",
                                    style = MaterialTheme.typography.titleSmall
                                )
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
                                                activeBranch,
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box {
                                    OutlinedButton(onClick = { branchMenuExpanded = true }) {
                                        Text("Branch: $activeBranch")
                                        Icon(Icons.Default.ArrowDropDown, null)
                                    }
                                    DropdownMenu(
                                        expanded = branchMenuExpanded,
                                        onDismissRequest = { branchMenuExpanded = false }
                                    ) {
                                        val list = if (branches.isEmpty()) listOf(activeBranch) else branches
                                        list.forEach { b ->
                                            DropdownMenuItem(
                                                text = { Text(b) },
                                                onClick = {
                                                    branchMenuExpanded = false
                                                    activeBranch = b
                                                    loadTree(proj, "", b)
                                                }
                                            )
                                        }
                                    }
                                }
                                Text(
                                    "/${currentPath.ifBlank { "" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider()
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
                                        trailingContent = {
                                            if (item.type != "tree") {
                                                IconButton(onClick = { fileToDelete = item }) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Hapus file"
                                                    )
                                                }
                                            }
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
                                                            activeBranch,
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
                    } else if (viewingJob != null) {
                        val job = viewingJob!!
                        Column(
                            Modifier
                                .fillMaxSize()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Stage: ${job.stage} • Status: ${job.status.uppercase()}",
                                color = statusColor(job.status),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = Color(0xFF11111B)
                                )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .horizontalScroll(rememberScrollState())
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = jobLogText,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = Color(0xFFCDD6F4)
                                    )
                                }
                            }
                            if (job.hasArtifacts) {
                                Button(
                                    onClick = { downloadArtifact(proj, job) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Download, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Unduh Artifact (ZIP/APK)")
                                }
                            }
                        }
                    } else if (selectedPipeline != null) {
                        val pl = selectedPipeline!!
                        Column(
                            Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Pipeline #${pl.id} • ${pl.status.uppercase()}",
                                    color = statusColor(pl.status),
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(onClick = {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(pl.webUrl))
                                    )
                                }) { Text("Browser") }
                            }
                            Spacer(Modifier.height(6.dp))
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(pipelineJobs) { job ->
                                    Card(modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text(
                                                job.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                "Stage: ${job.stage} • ${job.status.uppercase()}",
                                                color = statusColor(job.status),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = { loadJobLog(proj, job) },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Default.Terminal, null)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Log")
                                                }
                                                if (job.hasArtifacts) {
                                                    Button(
                                                        onClick = { downloadArtifact(proj, job) },
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Icon(Icons.Default.Download, null)
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Unduh")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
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
                                                activeBranch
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
                                Text("Run Pipeline ($activeBranch)")
                            }
                            Spacer(Modifier.height(10.dp))
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(pipelines) { pl ->
                                    val isActive = pl.status.lowercase() in listOf(
                                        "running", "pending", "created", "preparing"
                                    )
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { loadJobs(proj, pl) }
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "#${pl.id} • ${pl.status.uppercase()}",
                                                    color = statusColor(pl.status),
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    "Branch: ${pl.ref}",
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                            Spacer(Modifier.height(6.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                TextButton(onClick = { loadJobs(proj, pl) }) {
                                                    Text("Jobs & Log")
                                                }
                                                if (isActive) {
                                                    TextButton(onClick = {
                                                        scope.launch {
                                                            runCatching {
                                                                GitLabApi.cancelPipeline(token, proj.id, pl.id)
                                                                loadPipelines(proj)
                                                            }.onFailure { errorMsg = it.message }
                                                        }
                                                    }) {
                                                        Icon(Icons.Default.Cancel, null)
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Cancel")
                                                    }
                                                } else {
                                                    TextButton(onClick = {
                                                        scope.launch {
                                                            runCatching {
                                                                GitLabApi.retryPipeline(token, proj.id, pl.id)
                                                                loadPipelines(proj)
                                                            }.onFailure { errorMsg = it.message }
                                                        }
                                                    }) {
                                                        Icon(Icons.Default.Refresh, null)
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Retry")
                                                    }
                                                }
                                                TextButton(onClick = {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(pl.webUrl))
                                                    )
                                                }) { Text("Buka") }
                                            }
                                        }
                                    }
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
                        Text(
                            "Disimpan terenkripsi menggunakan Android Keystore (AES-256-GCM).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                SecureStorage.saveToken(prefs, cleaned)
                                token = cleaned
                                Toast.makeText(context, "Token tersimpan aman", Toast.LENGTH_SHORT)
                                    .show()
                                tabIndex = 0
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Simpan & Muat Proyek") }
                        if (token.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    SecureStorage.clearToken(prefs)
                                    token = ""
                                    projects = emptyList()
                                    activeProject = null
                                    selectedPipeline = null
                                    viewingJob = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Hapus Token") }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Keamanan (PIN Lock)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (pinEnabled) "Status: Aktif — aplikasi terkunci saat dibuka."
                                    else "Status: Nonaktif — siapa pun bisa langsung membuka app.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { showSetPinDialog = true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Lock, null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (pinEnabled) "Ganti PIN" else "Aktifkan PIN")
                                    }
                                    if (pinEnabled) {
                                        OutlinedButton(
                                            onClick = {
                                                SecureStorage.clearPin(prefs)
                                                pinEnabled = false
                                                Toast.makeText(
                                                    context,
                                                    "PIN Lock dimatikan",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Matikan") }
                                    }
                                }
                            }
                        }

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
    val context = LocalContext.current
    val assetChangelog = remember {
        runCatching {
            context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() }
        }.getOrNull()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("About LabPilot") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Client GitLab ringan untuk kelola repo, edit kode, commit, pantau job log, dan unduh artifact langsung dari HP.",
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
                if (!assetChangelog.isNullOrBlank()) {
                    Text(
                        assetChangelog,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                } else {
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
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
