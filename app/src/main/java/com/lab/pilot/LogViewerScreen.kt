package com.lab.pilot

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

object LogCleaner {
    private val ANSI_REGEX = Regex("\\u001B\\[[0-?]*[ -/]*[@-~]")
    private val SECTION_REGEX = Regex("section_(start|end):\\d+:[^\\r\\n]*")
    private val ERROR_KEYWORDS = listOf(
        "error:",
        "error ",
        "failed",
        "failure",
        "exception",
        "fatal",
        "unresolved reference",
        "cannot find symbol",
        "build failed",
        "what went wrong"
    )

    fun clean(raw: String, stripAnsi: Boolean): String {
        if (!stripAnsi) return raw
        return raw
            .replace(ANSI_REGEX, "")
            .replace(SECTION_REGEX, "")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
    }

    fun isErrorLine(line: String): Boolean {
        val low = line.lowercase()
        return ERROR_KEYWORDS.any { low.contains(it) }
    }

    fun countErrors(text: String): Int {
        if (text.isBlank()) return 0
        return text.lineSequence().count { isErrorLine(it) }
    }

    fun filterLines(
        text: String,
        onlyErrors: Boolean,
        query: String
    ): String {
        if (text.isBlank()) return "(Log masih kosong)"
        val q = query.trim().lowercase()
        val lines = text.lines()
        val filtered = lines.mapIndexedNotNull { idx, line ->
            val matchError = !onlyErrors || isErrorLine(line)
            val matchQuery = q.isBlank() || line.lowercase().contains(q)
            if (matchError && matchQuery) {
                if (onlyErrors || q.isNotBlank()) "[${idx + 1}]$line" else line
            } else {
                null
            }
        }
        return if (filtered.isEmpty()) {
            when {
                onlyErrors && q.isNotBlank() -> "Tidak ada baris ERROR yang cocok dengan \"$query\"."
                onlyErrors -> "Tidak ditemukan baris ERROR / FAILED di log ini."
                q.isNotBlank() -> "Tidak ditemukan teks \"$query\" di log ini."
                else -> "(Log masih kosong)"
            }
        } else {
            filtered.joinToString("\n")
        }
    }
}

@Composable
fun LogViewerScreen(
    job: GlJob,
    rawLog: String,
    statusColorValue: Color,
    onDownloadArtifact: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    var stripAnsi by remember { mutableStateOf(true) }
    var onlyErrors by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val cleanedLog = remember(rawLog, stripAnsi) {
        LogCleaner.clean(rawLog, stripAnsi)
    }
    val errorCount = remember(cleanedLog) {
        LogCleaner.countErrors(cleanedLog)
    }
    val displayedLog = remember(cleanedLog, onlyErrors, searchQuery) {
        LogCleaner.filterLines(cleanedLog, onlyErrors, searchQuery)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Stage: ${job.stage} •${job.status.uppercase()}",
                color = statusColorValue,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "Error terdeteksi: $errorCount",
                color = if (errorCount > 0) Color(0xFFF44336) else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = onlyErrors,
                onClick = { onlyErrors = !onlyErrors },
                label = { Text("Error/Fail ($errorCount)") }
            )
            FilterChip(
                selected = stripAnsi,
                onClick = { stripAnsi = !stripAnsi },
                label = { Text("Bersihkan ANSI") }
            )
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Cari di log...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Hapus pencarian")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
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
                    .verticalScroll(vScroll)
                    .horizontalScroll(hScroll)
                    .padding(10.dp)
            ) {
                Text(
                    text = displayedLog,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = if (onlyErrors && errorCount > 0) Color(0xFFF38BA8) else Color(0xFFCDD6F4)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    scope.launch { vScroll.animateScrollTo(0) }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.ArrowUpward, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Ke Atas")
            }
            OutlinedButton(
                onClick = {
                    scope.launch { vScroll.animateScrollTo(vScroll.maxValue) }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.ArrowDownward, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Ke Bawah")
            }
        }

        if (job.hasArtifacts) {
            Button(
                onClick = onDownloadArtifact,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Download, null)
                Spacer(Modifier.width(8.dp))
                Text("Unduh Artifact (ZIP/APK)")
            }
        }
    }
}
