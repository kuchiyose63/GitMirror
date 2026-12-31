package com.lab.pilot

import androidx.compose.ui.graphics.Color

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

data class GlVariable(
    val key: String,
    val value: String,
    val protected: Boolean = false,
    val masked: Boolean = false,
    val environmentScope: String = "*"
)

data class GlMirrorInfo(
    val mirror: Boolean,
    val mirrorTriggerBuilds: Boolean,
    val importUrl: String,
    val importStatus: String,
    val importError: String
)

data class VersionLog(
    val version: String,
    val title: String,
    val detail: String
)

val VERSION_HISTORY = listOf(
    VersionLog(
        version = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
        title = "Import GitHub & Mirroring",
        detail = "Tambah MirrorImportScreen.kt: import repo dari URL GitHub (termasuk opsi repo private & auto-mirror), setting Pull Mirror, dan tombol Sync Now."
    ),
    VersionLog(
        version = "v1.8.0",
        title = "Auto-Extract ZIP & Install APK",
        detail = "Tambah ArtifactInstaller.kt + FileProvider: unduh artifact ZIP, ekstrak file .apk otomatis, dan langsung buka installer Android."
    ),
    VersionLog(
        version = "v1.7.0",
        title = "CI/CD Variables Manager",
        detail = "Tambah layar VariablesScreen.kt untuk lihat, tambah, edit, hapus, serta toggle Protected/Masked CI/CD Variables."
    ),
    VersionLog(
        version = "v1.6.0",
        title = "Modularisasi Kode",
        detail = "Pecah MainActivity.kt menjadi Models.kt, SecureStorage.kt, GitLabApi.kt, LabPilotDialogs.kt, dan LogViewerScreen.kt."
    ),
    VersionLog(
        version = "v1.5.0",
        title = "Log Cleaner",
        detail = "Pisah layar log ke LogViewerScreen.kt: hapus kode ANSI, filter cepat ERROR/FAILED, pencarian di log, serta tombol Ke Atas / Ke Bawah."
    ),
    VersionLog(
        version = "v1.4.0",
        title = "Fix Tombol Back",
        detail = "Navigasi tombol back bertahap antar tab/halaman dan konfirmasi tekan 2 kali dalam 2 detik untuk keluar dari aplikasi."
    ),
    VersionLog(
        version = "v1.3.0",
        title = "Enkripsi Token & PIN Lock",
        detail = "Token GitLab dienkripsi via Android Keystore (AES/GCM), ditambah opsi PIN Lock 4-6 digit dengan SHA-256 salted hash."
    ),
    VersionLog(
        version = "v1.2.0",
        title = "File Manager & Branch Switcher",
        detail = "Tambah dropdown ganti branch, buat file baru, hapus file dengan konfirmasi, serta pembacaan CHANGELOG.md dari assets."
    ),
    VersionLog(
        version = "v1.1.0",
        title = "Jobs Log & Download Artifact",
        detail = "Tambah daftar job per pipeline, viewer log console, tombol Retry/Cancel pipeline, auto-refresh saat build berjalan, serta unduh artifact APK."
    ),
    VersionLog(
        version = "v1.0.0 (Build 1)",
        title = "Inisialisasi Proyek",
        detail = "Setup kerangka Kotlin Jetpack Compose Material 3, adaptive icon vektor, tab Projects/Files/Pipelines/Akun, editor & commit GitLab API v4."
    )
)

fun statusColor(status: String): Color {
    return when (status.lowercase()) {
        "success" -> Color(0xFF4CAF50)
        "failed" -> Color(0xFFF44336)
        "running" -> Color(0xFF2196F3)
        "pending", "created", "preparing" -> Color(0xFFFFB300)
        "canceled" -> Color(0xFF9E9E9E)
        else -> Color(0xFFBDBDBD)
    }
}
