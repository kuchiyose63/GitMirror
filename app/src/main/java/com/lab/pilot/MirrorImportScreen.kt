package com.lab.pilot

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private fun buildAuthImportUrl(rawUrl: String, githubToken: String): String {
    val cleanUrl = rawUrl.trim()
    val cleanTok = githubToken.trim()
    if (cleanTok.isBlank()) return cleanUrl
    return when {
        cleanUrl.startsWith("https://") && !cleanUrl.contains("@") ->
            "https://$cleanTok@" + cleanUrl.removePrefix("https://")
        cleanUrl.startsWith("http://") && !cleanUrl.contains("@") ->
            "http://$cleanTok@" + cleanUrl.removePrefix("http://")
        else -> cleanUrl
    }
}

@Composable
fun MirrorImportScreen(
    token: String,
    activeProject: GlProject?,
    refreshTrigger: Int = 0,
    onImportSuccess: (GlProject) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var infoMsg by remember { mutableStateOf<String?>(null) }

    // State Import Repo baru dari GitHub
    var importName by remember { mutableStateOf("") }
    var importUrl by remember { mutableStateOf("") }
    var importGhToken by remember { mutableStateOf("") }
    var importVisibility by remember { mutableStateOf("private") }
    var importEnableMirror by remember { mutableStateOf(true) }

    // State Setting Mirroring untuk activeProject
    var mirrorInfo by remember { mutableStateOf<GlMirrorInfo?>(null) }
    var mirrorUrlInput by remember { mutableStateOf("") }
    var mirrorGhToken by remember { mutableStateOf("") }
    var mirrorEnabled by remember { mutableStateOf(false) }
    var mirrorTriggerBuilds by remember { mutableStateOf(true) }

    fun loadMirrorInfo() {
        val proj = activeProject ?: return
        scope.launch {
            loading = true
            errorMsg = null
            try {
                val info = GitLabApi.getMirrorInfo(token, proj.id)
                mirrorInfo = info
                mirrorUrlInput = info.importUrl
                mirrorEnabled = info.mirror
                mirrorTriggerBuilds = info.mirrorTriggerBuilds
            } catch (e: Exception) {
                errorMsg = e.message
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(activeProject?.id, refreshTrigger) {
        if (activeProject != null) loadMirrorInfo()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        errorMsg?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        infoMsg?.let {
            Text(it, color = Color(0xFF4CAF50), style = MaterialTheme.typography.bodySmall)
        }

        // === BAGIAN 1: IMPORT REPO DARI GITHUB ===
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Import Repo dari URL (GitHub → GitLab)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Buat proyek backup baru di GitLab langsung dari URL GitHub.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = importUrl,
                    onValueChange = {
                        importUrl = it
                        if (importName.isBlank()) {
                            val guessed = it.trim().trimEnd('/').substringAfterLast('/')
                                .removeSuffix(".git")
                            if (guessed.isNotBlank()) importName = guessed
                        }
                    },
                    label = { Text("URL Repo (https://github.com/user/repo.git)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = importName,
                    onValueChange = { importName = it },
                    label = { Text("Nama Project di GitLab") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = importGhToken,
                    onValueChange = { importGhToken = it },
                    label = { Text("GitHub Token (opsional, untuk repo Private)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = importVisibility == "private",
                        onClick = { importVisibility = "private" },
                        label = { Text("Private") }
                    )
                    FilterChip(
                        selected = importVisibility == "public",
                        onClick = { importVisibility = "public" },
                        label = { Text("Public") }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Aktifkan Pull Mirror otomatis", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = importEnableMirror, onCheckedChange = { importEnableMirror = it })
                }
                Button(
                    onClick = {
                        val name = importName.trim()
                        val rawUrl = importUrl.trim()
                        if (name.isBlank() || rawUrl.isBlank()) {
                            Toast.makeText(context, "URL & Nama Project wajib diisi", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val finalUrl = buildAuthImportUrl(rawUrl, importGhToken)
                        scope.launch {
                            loading = true
                            errorMsg = null
                            infoMsg = null
                            try {
                                val created = GitLabApi.importProject(
                                    token = token,
                                    name = name,
                                    importUrl = finalUrl,
                                    visibility = importVisibility,
                                    mirror = importEnableMirror
                                )
                                infoMsg = "Berhasil mulai import: ${created.pathWithNs}"
                                Toast.makeText(context, "Import dimulai!", Toast.LENGTH_SHORT).show()
                                importName = ""
                                importUrl = ""
                                importGhToken = ""
                                onImportSuccess(created)
                            } catch (e: Exception) {
                                errorMsg = e.message
                            } finally {
                                loading = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CloudDownload, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Import ke GitLab")
                }
            }
        }

        // === BAGIAN 2: SETTING MIRRORING (PROJECT AKTIF) ===
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Setting Mirroring (${activeProject?.name ?: "Belum dipilih"})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (activeProject == null) {
                    Text(
                        "Pilih salah satu proyek di tab Projects dulu untuk mengatur mirroring & sync manual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    mirrorInfo?.let { info ->
                        Text(
                            "Status Import: ${info.importStatus.uppercase()} • Mirror: ${if (info.mirror) "AKTIF" else "NONAKTIF"}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor(
                                when (info.importStatus.lowercase()) {
                                    "finished" -> "success"
                                    "failed" -> "failed"
                                    "started", "scheduled" -> "running"
                                    else -> "pending"
                                }
                            )
                        )
                        if (info.importError.isNotBlank()) {
                            Text(
                                "Error terakhir: ${info.importError}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        HorizontalDivider()
                    }

                    OutlinedTextField(
                        value = mirrorUrlInput,
                        onValueChange = { mirrorUrlInput = it },
                        label = { Text("Mirror Source URL (GitHub)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = mirrorGhToken,
                        onValueChange = { mirrorGhToken = it },
                        label = { Text("GitHub Token (opsional, timpa auth URL)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Aktifkan Pull Mirror", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = mirrorEnabled, onCheckedChange = { mirrorEnabled = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-Trigger Pipeline saat sync", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = mirrorTriggerBuilds, onCheckedChange = { mirrorTriggerBuilds = it })
                    }

                    Spacer(Modifier.height(2.dp))

                    Button(
                        onClick = {
                            val finalUrl = buildAuthImportUrl(mirrorUrlInput, mirrorGhToken)
                            scope.launch {
                                loading = true
                                errorMsg = null
                                infoMsg = null
                                try {
                                    GitLabApi.updateMirrorSettings(
                                        token = token,
                                        projectId = activeProject.id,
                                        importUrl = finalUrl.ifBlank { null },
                                        mirror = mirrorEnabled,
                                        mirrorTriggerBuilds = mirrorTriggerBuilds
                                    )
                                    infoMsg = "Setting mirroring tersimpan!"
                                    Toast.makeText(context, "Setting disimpan", Toast.LENGTH_SHORT).show()
                                    mirrorGhToken = ""
                                    loadMirrorInfo()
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
                        Text("Simpan Setting Mirror")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    loading = true
                                    errorMsg = null
                                    infoMsg = null
                                    try {
                                        GitLabApi.triggerMirrorPull(token, activeProject.id)
                                        infoMsg = "Sync / Pull Mirror dipicu! Cek status beberapa saat lagi."
                                        Toast.makeText(context, "Sync dimulai!", Toast.LENGTH_SHORT).show()
                                        loadMirrorInfo()
                                    } catch (e: Exception) {
                                        errorMsg = e.message
                                    } finally {
                                        loading = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Sync, null)
                            Spacer(Modifier.width(4.dp))
                            Text("Sync Now")
                        }
                        OutlinedButton(
                            onClick = { loadMirrorInfo() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Refresh, null)
                            Spacer(Modifier.width(4.dp))
                            Text("Cek Status")
                        }
                    }
                }
            }
        }
    }
}
