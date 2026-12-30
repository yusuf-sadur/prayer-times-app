package com.prayertimes.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.prayertimes.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val versionName: String,
    val notes: String,
    val apkDownloadUrl: String,
    val apkName: String,
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object AppUpdateChecker {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdate(repo: String = BuildConfig.GITHUB_REPO): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            if (repo.isBlank() || repo.startsWith("OWNER/")) {
                return@withContext UpdateCheckResult.Error("GitHub repository not configured yet.")
            }
            try {
                val request = Request.Builder()
                    .url("https://api.github.com/repos/$repo/releases?per_page=20")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "PrayerTimesApp/${BuildConfig.VERSION_NAME}")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (response.code == 404) {
                        return@withContext UpdateCheckResult.UpToDate
                    }
                    if (!response.isSuccessful) {
                        return@withContext UpdateCheckResult.Error("HTTP ${response.code}")
                    }
                    val body = response.body?.string()
                        ?: return@withContext UpdateCheckResult.Error("Empty response")
                    val allReleases = json.parseToJsonElement(body).jsonArray

                    val candidates = allReleases.mapNotNull { elem ->
                        val obj = elem.jsonObject
                        val isDraft = obj["draft"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                        val isPre = obj["prerelease"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                        if (isDraft || isPre) return@mapNotNull null

                        val rawTag = obj["tag_name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        val remoteVersion = rawTag.removePrefix("v").removePrefix("V").trim()
                        val notes = obj["body"]?.jsonPrimitive?.content?.trim().orEmpty()
                        val assets = obj["assets"]?.jsonArray.orEmpty()
                        val phoneApkAsset = assets
                            .map { it.jsonObject }
                            .firstOrNull { asset ->
                                val name = asset["name"]?.jsonPrimitive?.content.orEmpty().lowercase()
                                name.endsWith(".apk") && !name.contains("wear")
                            } ?: return@mapNotNull null

                        val url = phoneApkAsset["browser_download_url"]?.jsonPrimitive?.content
                            ?: return@mapNotNull null
                        val apkName = phoneApkAsset["name"]?.jsonPrimitive?.content ?: "app-release.apk"
                        ReleaseInfo(
                            versionName = remoteVersion,
                            notes = notes,
                            apkDownloadUrl = url,
                            apkName = apkName,
                        )
                    }

                    // Always pick the strictly highest semantic version among published releases
                    val newest = candidates.maxWithOrNull { a, b ->
                        compareSemver(a.versionName, b.versionName)
                    } ?: return@withContext UpdateCheckResult.UpToDate

                    if (compareSemver(newest.versionName, BuildConfig.VERSION_NAME) > 0) {
                        UpdateCheckResult.UpdateAvailable(newest)
                    } else {
                        UpdateCheckResult.UpToDate
                    }
                }
            } catch (e: Exception) {
                UpdateCheckResult.Error(e.message ?: "Could not check for updates")
            }
        }

    suspend fun downloadAndInstall(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Int) -> Unit = {},
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { it.delete() }
            val outFile = File(updatesDir, release.apkName)

            val request = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "PrayerTimesApp/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Download failed (HTTP ${response.code})")
                }
                val body = response.body ?: throw IOException("Empty APK download")
                val total = body.contentLength()
                var downloaded = 0L
                body.byteStream().use { input ->
                    outFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0) {
                                onProgress(((downloaded * 100) / total).toInt().coerceIn(0, 100))
                            }
                        }
                    }
                }
            }

            val installed = withContext(Dispatchers.Main) {
                launchInstaller(context, outFile)
            }
            Result.success(installed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        val settingsIntent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(settingsIntent)
    }

    fun launchInstaller(context: Context, apkFile: File): Boolean {
        if (!canInstallPackages(context)) {
            openInstallPermissionSettings(context)
            return false
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }

    private fun compareSemver(a: String, b: String): Int {
        val partsA = a.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val partsB = b.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
