package com.lab.pilot

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

sealed class ArtifactResult {
    data class ReadyToInstall(val apkFiles: List<File>) : ArtifactResult()
    data class NoApkFound(val zipFile: File) : ArtifactResult()
    data class Error(val message: String) : ArtifactResult()
}

object ArtifactInstaller {
    private fun getArtifactsDir(context: Context): File {
        return File(context.cacheDir, "artifacts").apply {
            if (!exists()) mkdirs()
        }
    }

    fun clearOldCache(context: Context) {
        runCatching {
            getArtifactsDir(context).listFiles()?.forEach { it.delete() }
        }
    }

    suspend fun downloadAndExtractApk(
        context: Context,
        token: String,
        project: GlProject,
        job: GlJob,
        onStatus: (String) -> Unit
    ): ArtifactResult = withContext(Dispatchers.IO) {
        try {
            clearOldCache(context)
            val dir = getArtifactsDir(context)
            val zipFile = File(dir, "${project.name}-job${job.id}.zip")
            val urlStr = GitLabApi.getArtifactsUrl(project.id, job.id)

            withContext(Dispatchers.Main) { onStatus("Mengunduh artifact ZIP...") }

            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("PRIVATE-TOKEN", token)
                connectTimeout = 20000
                readTimeout = 60000
                instanceFollowRedirects = true
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                conn.disconnect()
                return@withContext ArtifactResult.Error("HTTP $code: $err")
            }

            conn.inputStream.use { input ->
                FileOutputStream(zipFile).use { output ->
                    input.copyTo(output)
                }
            }
            conn.disconnect()

            withContext(Dispatchers.Main) { onStatus("Mengekstrak file APK...") }

            val extractedApks = mutableListOf<File>()
            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.lowercase().endsWith(".apk")) {
                        val safeName = File(entry.name).name
                        val outFile = File(dir, safeName)
                        FileOutputStream(outFile).use { out ->
                            zis.copyTo(out)
                        }
                        extractedApks.add(outFile)
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            if (extractedApks.isEmpty()) {
                ArtifactResult.NoApkFound(zipFile)
            } else {
                ArtifactResult.ReadyToInstall(extractedApks)
            }
        } catch (e: Exception) {
            ArtifactResult.Error(e.message ?: "Gagal memproses artifact")
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!context.packageManager.canRequestPackageInstalls()) {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                return false
            }
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }
}
