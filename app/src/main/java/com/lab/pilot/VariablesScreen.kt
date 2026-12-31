package com.lab.pilot

import android.widget.Toast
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun VariablesScreen(
    token: String,
    project: GlProject,
    refreshTrigger: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var variables by remember { mutableStateOf<List<GlVariable>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val revealedKeys = remember { mutableStateMapOf<String, Boolean>() }
    var showFormDialog by remember { mutableStateOf(false) }
    var editingVar by remember { mutableStateOf<GlVariable?>(null) }
    var deletingVar by remember { mutableStateOf<GlVariable?>(null) }

    fun loadVariables() {
        scope.launch {
            loading = true
            errorMsg = null
            try {
                variables = GitLabApi.getVariables(token, project.id)
            } catch (e: Exception) {
                errorMsg = e.message
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(project.id, refreshTrigger) {
        loadVariables()
    }

    if (showFormDialog) {
        val target = editingVar
        val isEdit = target != null
        var keyInput by remember(target) { mutableStateOf(target?.key ?: "") }
        var valueInput by remember(target) { mutableStateOf(target?.value ?: "") }
        var envScope by remember(target) { mutableStateOf(target?.environmentScope ?: "*") }
        var isProtected by remember(target) { mutableStateOf(target?.protected ?: false) }
        var isMasked by remember(target) { mutableStateOf(target?.masked ?: false) }

        AlertDialog(
            onDismissRequest = { showFormDialog = false },
            title = { Text(if (isEdit) "Edit Variable" else "Tambah Variable") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text("KEY (misal KEYSTORE_BASE64)") },
                        enabled = !isEdit,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = valueInput,
                        onValueChange = { valueInput = it },
                        label = { Text("Value") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace)
                    )
                    OutlinedTextField(
                        value = envScope,
                        onValueChange = { envScope = it },
                        label = { Text("Environment Scope (default *)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Protected", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = isProtected, onCheckedChange = { isProtected = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Masked (sembunyikan di log)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = isMasked, onCheckedChange = { isMasked = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanKey = keyInput.trim()
                    if (cleanKey.isBlank()) {
                        Toast.makeText(context, "KEY wajib diisi", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val payload = GlVariable(
                        key = cleanKey,
                        value = valueInput,
                        protected = isProtected,
                        masked = isMasked,
                        environmentScope = envScope.trim().ifBlank { "*" }
                    )
                    showFormDialog = false
                    scope.launch {
                        loading = true
                        errorMsg = null
                        try {
                            if (isEdit) {
                                GitLabApi.updateVariable(token, project.id, payload)
                                Toast.makeText(context, "Variable diperbarui", Toast.LENGTH_SHORT).show()
                            } else {
                                GitLabApi.createVariable(token, project.id, payload)
                                Toast.makeText(context, "Variable ditambahkan", Toast.LENGTH_SHORT).show()
                            }
                            loadVariables()
                        } catch (e: Exception) {
                            errorMsg = e.message
                        } finally {
                            loading = false
                        }
                    }
                }) { Text(if (isEdit) "Simpan" else "Tambah") }
            },
            dismissButton = {
                TextButton(onClick = { showFormDialog = false }) { Text("Batal") }
            }
        )
    }

    if (deletingVar != null) {
        val target = deletingVar!!
        AlertDialog(
            onDismissRequest = { deletingVar = null },
            title = { Text("Hapus Variable?") },
            text = {
                Text(
                    "Variable \"${target.key}\" (scope: ${target.environmentScope}) akan dihapus permanen dari proyek ${project.name}.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(onClick = {
                    deletingVar = null
                    scope.launch {
                        loading = true
                        errorMsg = null
                        try {
                            GitLabApi.deleteVariable(token, project.id, target.key)
                            Toast.makeText(context, "Variable dihapus", Toast.LENGTH_SHORT).show()
                            loadVariables()
                        } catch (e: Exception) {
                            errorMsg = e.message
                        } finally {
                            loading = false
                        }
                    }
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deletingVar = null }) { Text("Batal") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        errorMsg?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                editingVar = null
                showFormDialog = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Tambah CI/CD Variable")
        }

        if (!loading && variables.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Belum ada CI/CD Variables di proyek ini.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(variables, key = { "${it.key}_${it.environmentScope}" }) { v ->
                    val isRevealed = revealedKeys[v.key] == true
                    val previewValue = when {
                        isRevealed -> v.value
                        v.value.isEmpty() -> "(kosong)"
                        else -> "••••••••••••"
                    }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    v.key,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    buildString {
                                        append(v.environmentScope)
                                        if (v.protected) append(" • Protected")
                                        if (v.masked) append(" • Masked")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider()
                            Text(
                                text = previewValue,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = if (isRevealed) 6 else 1
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                IconButton(onClick = { revealedKeys[v.key] = !isRevealed }) {
                                    Icon(
                                        if (isRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Lihat/Sembunyikan"
                                    )
                                }
                                IconButton(onClick = {
                                    editingVar = v
                                    showFormDialog = true
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit")
                                }
                                IconButton(onClick = { deletingVar = v }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Hapus")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
