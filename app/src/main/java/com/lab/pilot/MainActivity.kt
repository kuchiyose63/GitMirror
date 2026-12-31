package com.lab.pilot

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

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

    var showVariables by remember { mutableStateOf(false) }
    var varsRefreshTick by remember { mutableIntStateOf(0) }
    var showMirrorImport by remember { mutableStateOf(false) }
    var mirrorRefreshTick by remember { mutableIntStateOf(0) }

    var projects by remember { mutableStateOf<List<GlProject>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var apkPickerList by remember { mutableStateOf<List<File>>(emptyList()) }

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
            loading = true; errorMsg = null
            try { projects = GitLabApi.getProjects(pat) }
            catch (e: Exception) { errorMsg = e.message }
            finally { loading = false }
        }
    }

    fun loadBranches(proj: GlProject) {
        scope.launch { runCatching { branches = GitLabApi.getBranches(token, proj.id) } }
    }

    fun loadTree(proj: GlProject, path: String, branch: String = activeBranch) {
        scope.launch {
            loading = true; errorMsg = null
            try {
                treeItems = GitLabApi.getTree(token, proj.id, branch, path)
                currentPath = path
            } catch (e: Exception) { errorMsg = e.message }
            finally { loading = false }
        }
    }

    fun loadPipelines(proj: GlProject, silent: Boolean = false) {
        scope.launch {
            if (!silent) loading = true
            errorMsg = null
            try { pipelines = GitLabApi.getPipelines(token, proj.id) }
            catch (e: Exception) { errorMsg = e.message }
            finally { if (!silent) loading = false }
        }
    }

    fun loadJobs(proj: GlProject, pl: GlPipeline) {
        scope.launch {
            loading = true; errorMsg = null
            try {
                pipelineJobs = GitLabApi.getPipelineJobs(token, proj.id, pl.id)
                selectedPipeline = pl
            } catch (e: Exception) { errorMsg = e.message }
            finally { loading = false }
        }
    }

    fun loadJobLog(proj: GlProject, job: GlJob) {
        scope.launch {
            loading = true; errorMsg = null
            try {
                jobLogText = GitLabApi.getJobTrace(token, proj.id, job.id).ifBlank { "(Log masih kosong)" }
                viewingJob = job
            } catch (e: Exception) { errorMsg = e.message }
            finally { loading = false }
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
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
            Toast.makeText(context, "Unduhan dimulai: $fileName", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal unduh: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun triggerApkInstall(file: File) {
        runCatching {
            val started = ArtifactInstaller.launchApkInstaller(context, file)
            if (!started) {
                Toast.makeText(
                    context,
                    "Izinkan LabPilot untuk menginstal aplikasi tidak dikenal, lalu tekan Install lagi.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }.onFailure {
            Toast.makeText(context, "Gagal buka installer: ${it.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun installArtifact(proj: GlProject, job: GlJob) {
        scope.launch {
            loading = true
            errorMsg = null
            statusBanner = "Menyiapkan artifact..."
            when (val res = ArtifactInstaller.downloadAndExtractApk(
                context = context,
                token = token,
                project = proj,
                job = job,
                onStatus = { statusBanner = it }
            )) {
                is ArtifactResult.ReadyToInstall -> {
                    if (res.apkFiles.size == 1) triggerApkInstall(res.apkFiles.first())
                    else apkPickerList = res.apkFiles
                }
                is ArtifactResult.NoApkFound -> {
                    Toast.makeText(
                        context,
                        "Tidak ada file .apk di dalam ZIP. Gunakan tombol ZIP.",
                        Toast.LENGTH_LONG
                    ).show()
                }
                is ArtifactResult.Error -> errorMsg = res.message
            }
            statusBanner = null
            loading = false
        }
    }

    val hasActivePipeline = pipelines.any {
        it.status.lowercase() in listOf("running", "pending", "created", "preparing")
    }
    LaunchedEffect(tabIndex, activeProject, hasActivePipeline, showVariables) {
        val proj = activeProject
        if (tabIndex == 2 && !showVariables && proj != null && hasActivePipeline) {
            delay(5000)
            loadPipelines(proj, silent = true)
            selectedPipeline?.let { pl ->
                runCatching { pipelineJobs = GitLabApi.getPipelineJobs(token, proj.id, pl.id) }
            }
        }
    }

    BackHandler(enabled = true) {
        when {
            branchMenuExpanded -> branchMenuExpanded = false
            apkPickerList.isNotEmpty() -> apkPickerList = emptyList()
            tabIndex == 0 && showMirrorImport -> showMirrorImport = false
            tabIndex == 2 && showVariables -> showVariables = false
            tabIndex == 2 && viewingJob != null -> viewingJob = null
            tabIndex == 2 && selectedPipeline != null -> selectedPipeline = null
            tabIndex == 1 && editingFile != null -> editingFile = null
            tabIndex == 1 && currentPath.isNotBlank() -> {
                activeProject?.let { proj -> loadTree(proj, currentPath.substringBeforeLast('/', "")) }
            }
            tabIndex != 0 -> tabIndex = 0
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressTime < 2000L) (context as? ComponentActivity)?.finish()
                else {
                    lastBackPressTime = now
                    Toast.makeText(context, "Tekan kembali sekali lagi untuk keluar", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(token) { if (token.isNotBlank()) loadProjects(token) }

    if (showAboutDialog) AboutDialog(onDismiss = { showAboutDialog = false })

    if (apkPickerList.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { apkPickerList = emptyList() },
            title = { Text("Pilih APK untuk Di-install") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    apkPickerList.forEach { file ->
                        OutlinedButton(
                            onClick = { apkPickerList = emptyList(); triggerApkInstall(file) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(file.name) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { apkPickerList = emptyList() }) { Text("Tutup") } }
        )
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
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { newPin = it; pinDialogError = null } },
                        label = { Text("PIN Baru (4-6 digit)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { confirmPin = it; pinDialogError = null } },
                        label = { Text("Ulangi PIN Baru") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    pinDialogError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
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
            dismissButton = { TextButton(onClick = { showSetPinDialog = false }) { Text("Batal") } }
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
                    Text("Folder: /$currentPath • Branch: $activeBranch", style = MaterialTheme.typography.bodySmall)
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
                        modifier = Modifier.fillMaxWidth().height(120.dp),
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
                        loading = true; errorMsg = null
                        try {
                            GitLabApi.createFile(token, proj.id, activeBranch, fullPath, newFileContent, newCommitMsg.ifBlank { "Create $trimmed" })
                            Toast.makeText(context, "File dibuat: $trimmed", Toast.LENGTH_SHORT).show()
                            loadTree(proj, currentPath)
                        } catch (e: Exception) { errorMsg = e.message }
                        finally { loading = false }
                    }
                }) { Text("Buat & Commit") }
            },
            dismissButton = { TextButton(onClick = { showNewFileDialog = false }) { Text("Batal") } }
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
                    Text("File \"${target.path}\" akan dihapus dari branch \"$activeBranch\".", style = MaterialTheme.typography.bodySmall)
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
                        loading = true; errorMsg = null
                        try {
                            GitLabApi.deleteFile(token, proj.id, activeBranch, target.path, delMsg.ifBlank { "Delete ${target.name}" })
                            Toast.makeText(context, "File dihapus", Toast.LENGTH_SHORT).show()
                            loadTree(proj, currentPath)
                        } catch (e: Exception) { errorMsg = e.message }
                        finally { loading = false }
                    }
                }) { Text("Hapus") }
            },
            dismissButton = { TextButton(onClick = { fileToDelete = null }) { Text("Batal") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val label = when {
                        tabIndex == 0 && showMirrorImport -> "Import & Mirror"
                        showVariables && tabIndex == 2 -> "CI/CD Variables"
                        viewingJob != null && tabIndex == 2 -> "Log: ${viewingJob!!.name}"
                        selectedPipeline != null && tabIndex == 2 -> "Jobs #${selectedPipeline!!.id}"
                        else -> activeProject?.name ?: "LabPilot"
                    }
                    Text(label)
                },
                navigationIcon = {
                    if (tabIndex == 0 && showMirrorImport) {
                        IconButton(onClick = { showMirrorImport = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
                    } else if (showVariables && tabIndex == 2) {
                        IconButton(onClick = { showVariables = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
                    } else if (viewingJob != null && tabIndex == 2) {
                        IconButton(onClick = { viewingJob = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
                    } else if (selectedPipeline != null && tabIndex == 2) {
                        IconButton(onClick = { selectedPipeline = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
                    }
                },
                actions = {
                    if (tabIndex == 0 && token.isNotBlank()) {
                        if (showMirrorImport) {
                            IconButton(onClick = { mirrorRefreshTick++ }) { Icon(Icons.Default.Refresh, "Refresh Status") }
                        } else {
                            IconButton(onClick = { showMirrorImport = true }) { Icon(Icons.Default.CloudDownload, "Import & Mirror") }
                            IconButton(onClick = { loadProjects(token) }) { Icon(Icons.Default.Refresh, "Refresh Projects") }
                        }
                    } else if (activeProject != null && tabIndex == 1 && editingFile == null) {
                        IconButton(onClick = { showNewFileDialog = true }) { Icon(Icons.Default.Add, "Buat File Baru") }
                        IconButton(onClick = { loadTree(activeProject!!, currentPath) }) { Icon(Icons.Default.Refresh, "Refresh Files") }
                    } else if (activeProject != null && tabIndex == 2) {
                        if (showVariables) {
                            IconButton(onClick = { varsRefreshTick++ }) { Icon(Icons.Default.Refresh, "Refresh Variables") }
                        } else if (viewingJob != null) {
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("GitLab Job Log", LogCleaner.clean(jobLogText, true)))
                                Toast.makeText(context, "Log bersih disalin", Toast.LENGTH_SHORT).show()
                            }) { Icon(Icons.Default.ContentCopy, "Salin Log") }
                            IconButton(onClick = { loadJobLog(activeProject!!, viewingJob!!) }) { Icon(Icons.Default.Refresh, "Refresh Log") }
                        } else if (selectedPipeline != null) {
                            IconButton(onClick = { loadJobs(activeProject!!, selectedPipeline!!) }) { Icon(Icons.Default.Refresh, "Refresh Jobs") }
                        } else {
                            IconButton(onClick = { loadPipelines(activeProject!!) }) { Icon(Icons.Default.Refresh, "Refresh Pipelines") }
                        }
                    }
                    IconButton(onClick = { showAboutDialog = true }) { Icon(Icons.Default.Info, "About & Version History") }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0; showMirrorImport = false },
                    icon = { Icon(Icons.Default.FolderSpecial, null) },
                    label = { Text("Projects") }
                )
                NavigationBarItem(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1; activeProject?.let { if (treeItems.isEmpty()) loadTree(it, "") } },
                    icon = { Icon(Icons.Default.Code, null) },
                    label = { Text("Files") }
                )
                NavigationBarItem(
                    selected = tabIndex == 2,
                    onClick = { tabIndex = 2; showVariables = false; activeProject?.let { loadPipelines(it) } },
                    icon = { Icon(Icons.Default.PlayCircle, null) },
                    label = { Text("Pipelines") }
                )
                NavigationBarItem(selected = tabIndex == 3, onClick = { tabIndex = 3 }, icon = { Icon(Icons.Default.Key, null) }, label = { Text("Akun") })
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            statusBanner?.let {
                Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            }
            errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp)) }

            if (token.isBlank() && tabIndex != 3) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Belum ada token GitLab", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { tabIndex = 3 }) { Text("Masukkan Token") }
                    }
                }
                return@Column
            }

            when (tabIndex) {
                0 -> if (showMirrorImport) {
                    MirrorImportScreen(
                        token = token,
                        activeProject = activeProject,
                        refreshTrigger = mirrorRefreshTick,
                        onImportSuccess = { created ->
                            activeProject = created
                            activeBranch = created.defaultBranch
                            loadProjects(token)
                        }
                    )
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showMirrorImport = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.CloudDownload, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Import GitHub / Setting Mirroring")
                            }
                        }
                        HorizontalDivider()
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
                                        showVariables = false
                                        loadBranches(p)
                                        loadTree(p, "", p.defaultBranch)
                                        tabIndex = 1
                                    }
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                }

                1 -> {
                    val proj = activeProject
                    if (proj == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Pilih proyek dulu di tab Projects") }
                    } else if (editingFile != null) {
                        Column(Modifier.fillMaxSize().padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { editingFile = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                                Text("${editingFile!!} ($activeBranch)", style = MaterialTheme.typography.titleSmall)
                            }
                            OutlinedTextField(
                                value = fileContent,
                                onValueChange = { fileContent = it },
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace)
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = commitMsg, onValueChange = { commitMsg = it }, label = { Text("Commit message") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    scope.launch {
                                        loading = true; errorMsg = null
                                        try {
                                            GitLabApi.updateFile(token, proj.id, activeBranch, editingFile!!, fileContent, commitMsg)
                                            Toast.makeText(context, "Commit berhasil!", Toast.LENGTH_SHORT).show()
                                            editingFile = null
                                            loadTree(proj, currentPath)
                                        } catch (e: Exception) { errorMsg = e.message }
                                        finally { loading = false }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Icon(Icons.Default.Save, null); Spacer(Modifier.width(8.dp)); Text("Simpan & Commit") }
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box {
                                    OutlinedButton(onClick = { branchMenuExpanded = true }) {
                                        Text("Branch: $activeBranch")
                                        Icon(Icons.Default.ArrowDropDown, null)
                                    }
                                    DropdownMenu(expanded = branchMenuExpanded, onDismissRequest = { branchMenuExpanded = false }) {
                                        (branches.ifEmpty { listOf(activeBranch) }).forEach { b ->
                                            DropdownMenuItem(text = { Text(b) }, onClick = { branchMenuExpanded = false; activeBranch = b; loadTree(proj, "", b) })
                                        }
                                    }
                                }
                                Text("/$currentPath", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider()
                            if (currentPath.isNotBlank()) {
                                ListItem(
                                    headlineContent = { Text(".. (kembali)") },
                                    leadingContent = { Icon(Icons.Default.ArrowUpward, null) },
                                    modifier = Modifier.clickable { loadTree(proj, currentPath.substringBeforeLast('/', "")) }
                                )
                                HorizontalDivider()
                            }
                            LazyColumn {
                                items(treeItems) { item ->
                                    ListItem(
                                        headlineContent = { Text(item.name) },
                                        leadingContent = { Icon(if (item.type == "tree") Icons.Default.Folder else Icons.Default.Description, null) },
                                        trailingContent = {
                                            if (item.type != "tree") {
                                                IconButton(onClick = { fileToDelete = item }) { Icon(Icons.Default.Delete, "Hapus file") }
                                            }
                                        },
                                        modifier = Modifier.clickable {
                                            if (item.type == "tree") loadTree(proj, item.path)
                                            else scope.launch {
                                                loading = true; errorMsg = null
                                                try {
                                                    fileContent = GitLabApi.getFileRaw(token, proj.id, activeBranch, item.path)
                                                    editingFile = item.path
                                                } catch (e: Exception) { errorMsg = e.message }
                                                finally { loading = false }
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
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Pilih proyek dulu di tab Projects") }
                    } else if (showVariables) {
                        VariablesScreen(token = token, project = proj, refreshTrigger = varsRefreshTick)
                    } else if (viewingJob != null) {
                        val job = viewingJob!!
                        LogViewerScreen(
                            job = job,
                            rawLog = jobLogText,
                            statusColorValue = statusColor(job.status),
                            onDownloadArtifact = { installArtifact(proj, job) }
                        )
                    } else if (selectedPipeline != null) {
                        val pl = selectedPipeline!!
                        Column(Modifier.fillMaxSize().padding(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Pipeline #${pl.id} • ${pl.status.uppercase()}", color = statusColor(pl.status), fontWeight = FontWeight.Bold)
                                TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pl.webUrl))) }) { Text("Browser") }
                            }
                            Spacer(Modifier.height(6.dp))
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(pipelineJobs) { job ->
                                    Card(Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text(job.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text("Stage: ${job.stage} • ${job.status.uppercase()}", color = statusColor(job.status), style = MaterialTheme.typography.bodySmall)
                                            Spacer(Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                OutlinedButton(onClick = { loadJobLog(proj, job) }, modifier = Modifier.weight(1f)) {
                                                    Icon(Icons.Default.Terminal, null); Spacer(Modifier.width(4.dp)); Text("Log")
                                                }
                                                if (job.hasArtifacts) {
                                                    OutlinedButton(onClick = { downloadArtifact(proj, job) }) {
                                                        Icon(Icons.Default.Download, null); Spacer(Modifier.width(4.dp)); Text("ZIP")
                                                    }
                                                    Button(onClick = { installArtifact(proj, job) }) {
                                                        Icon(Icons.Default.InstallMobile, null); Spacer(Modifier.width(4.dp)); Text("Install")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxSize().padding(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            loading = true; errorMsg = null
                                            try {
                                                GitLabApi.triggerPipeline(token, proj.id, activeBranch)
                                                Toast.makeText(context, "Pipeline dimulai!", Toast.LENGTH_SHORT).show()
                                                loadPipelines(proj)
                                            } catch (e: Exception) { errorMsg = e.message }
                                            finally { loading = false }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PlayArrow, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Run ($activeBranch)")
                                }
                                OutlinedButton(onClick = { showVariables = true }) {
                                    Icon(Icons.Default.Tune, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Vars")
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(pipelines) { pl ->
                                    val isActive = pl.status.lowercase() in listOf("running", "pending", "created", "preparing")
                                    Card(Modifier.fillMaxWidth().clickable { loadJobs(proj, pl) }) {
                                        Column(Modifier.padding(12.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                Text("#${pl.id} • ${pl.status.uppercase()}", color = statusColor(pl.status), fontWeight = FontWeight.Bold)
                                                Text("Branch: ${pl.ref}", style = MaterialTheme.typography.bodySmall)
                                            }
                                            Spacer(Modifier.height(6.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                TextButton(onClick = { loadJobs(proj, pl) }) { Text("Jobs & Log") }
                                                if (isActive) {
                                                    TextButton(onClick = {
                                                        scope.launch {
                                                            runCatching { GitLabApi.cancelPipeline(token, proj.id, pl.id); loadPipelines(proj) }
                                                                .onFailure { errorMsg = it.message }
                                                        }
                                                    }) { Icon(Icons.Default.Cancel, null); Spacer(Modifier.width(4.dp)); Text("Cancel") }
                                                } else {
                                                    TextButton(onClick = {
                                                        scope.launch {
                                                            runCatching { GitLabApi.retryPipeline(token, proj.id, pl.id); loadPipelines(proj) }
                                                                .onFailure { errorMsg = it.message }
                                                        }
                                                    }) { Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(4.dp)); Text("Retry") }
                                                }
                                                TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pl.webUrl))) }) { Text("Buka") }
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
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("GitLab Personal Access Token", style = MaterialTheme.typography.titleMedium)
                        Text("Disimpan terenkripsi menggunakan Android Keystore (AES-256-GCM).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                Toast.makeText(context, "Token tersimpan aman", Toast.LENGTH_SHORT).show()
                                tabIndex = 0
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Simpan & Muat Proyek") }
                        if (token.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    SecureStorage.clearToken(prefs)
                                    token = ""; projects = emptyList(); activeProject = null
                                    selectedPipeline = null; viewingJob = null
                                    showVariables = false; showMirrorImport = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Hapus Token") }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Keamanan (PIN Lock)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    if (pinEnabled) "Status: Aktif — aplikasi terkunci saat dibuka."
                                    else "Status: Nonaktif — siapa pun bisa langsung membuka app.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { showSetPinDialog = true }, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.Lock, null); Spacer(Modifier.width(6.dp))
                                        Text(if (pinEnabled) "Ganti PIN" else "Aktifkan PIN")
                                    }
                                    if (pinEnabled) {
                                        OutlinedButton(
                                            onClick = {
                                                SecureStorage.clearPin(prefs); pinEnabled = false
                                                Toast.makeText(context, "PIN Lock dimatikan", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Matikan") }
                                    }
                                }
                            }
                        }

                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.padding(14.dp)) {
                                Text("LabPilot v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Build ${BuildConfig.VERSION_CODE} • ${BuildConfig.BUILD_TYPE.uppercase()} • ${BuildConfig.APPLICATION_ID}", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(onClick = { showAboutDialog = true }, modifier = Modifier.fillMaxWidth()) {
                                    Icon(Icons.Default.Info, null); Spacer(Modifier.width(8.dp)); Text("About & Version History")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
