package com.prayertimes.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.prayertimes.app.BuildConfig
import com.prayertimes.core.update.UpdateVersionPolicy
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
    val apkSizeBytes: Long = 0L,
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

data class UpdateFetchResponse(
    val result: UpdateCheckResult?,
    val etag: String?,
    val notModified: Boolean,
)

object AppUpdateChecker {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    private fun updatesDir(context: Context): File =
        File(context.cacheDir, "updates")

    private fun cachedApkFile(context: Context, release: ReleaseInfo): File =
        File(updatesDir(context), UpdateVersionPolicy.cachedApkFileName(release.versionName))

    private fun isValidCachedApk(context: Context, file: File, release: ReleaseInfo): Boolean {
        if (!file.isFile || file.length() <= 0L) return false
        if (release.apkSizeBytes > 0L && file.length() != release.apkSizeBytes) return false
        val pkgInfo = runCatching {
            context.packageManager.getPackageArchiveInfo(
                file.absolutePath,
                PackageManager.PackageInfoFlags.of(0),
            )
        }.getOrNull() ?: return false
        return pkgInfo.packageName == context.packageName &&
            pkgInfo.longVersionCode > BuildConfig.VERSION_CODE.toLong()
    }

    suspend fun findDownloadedApk(context: Context, release: ReleaseInfo): File? =
        withContext(Dispatchers.IO) {
            val file = cachedApkFile(context, release)
            if (!file.exists()) return@withContext null
            if (isValidCachedApk(context, file, release)) {
                file
            } else {
                file.delete()
                null
            }
        }

    fun clearDownloadedUpdates(context: Context) {
        val dir = updatesDir(context)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    suspend fun checkForUpdate(repo: String = BuildConfig.GITHUB_REPO): UpdateCheckResult =
        checkForUpdateConditional(repo = repo, ifNoneMatch = null).result ?: UpdateCheckResult.UpToDate

    suspend fun checkForUpdateConditional(
        repo: String = BuildConfig.GITHUB_REPO,
        ifNoneMatch: String? = null,
    ): UpdateFetchResponse =
        withContext(Dispatchers.IO) {
            if (repo.isBlank() || repo.startsWith("OWNER/")) {
                return@withContext UpdateFetchResponse(
                    result = UpdateCheckResult.Error("GitHub repository not configured yet."),
                    etag = null,
                    notModified = false,
                )
            }
            try {
                val requestBuilder = Request.Builder()
                    .url("https://api.github.com/repos/$repo/releases?per_page=20")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "PrayerTimesApp/${BuildConfig.VERSION_NAME}")
                if (!ifNoneMatch.isNullOrBlank()) {
                    requestBuilder.header("If-None-Match", ifNoneMatch)
                }
                client.newCall(requestBuilder.build()).execute().use { response ->
                    val responseEtag = response.header("ETag")
                    if (response.code == 304) {
                        return@withContext UpdateFetchResponse(
                            result = null,
                            etag = responseEtag ?: ifNoneMatch,
                            notModified = true,
                        )
                    }
                    if (response.code == 404) {
                        return@withContext UpdateFetchResponse(
                            result = UpdateCheckResult.UpToDate,
                            etag = responseEtag,
                            notModified = false,
                        )
                    }
                    if (!response.isSuccessful) {
                        return@withContext UpdateFetchResponse(
                            result = UpdateCheckResult.Error("HTTP ${response.code}"),
                            etag = null,
                            notModified = false,
                        )
                    }
                    val body = response.body?.string()
                        ?: return@withContext UpdateFetchResponse(
                            result = UpdateCheckResult.Error("Empty response"),
                            etag = null,
                            notModified = false,
                        )
                    val allReleases = json.parseToJsonElement(body).jsonArray

                    val candidates = allReleases.mapNotNull { elem ->
                        val obj = elem.jsonObject
                        val isDraft = obj["draft"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                        val isPre = obj["prerelease"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                        if (isDraft || isPre) return@mapNotNull null

                        val rawTag = obj["tag_name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        val remoteVersion = UpdateVersionPolicy.normalize(rawTag)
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
                        val apkSizeBytes = phoneApkAsset["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                        ReleaseInfo(
                            versionName = remoteVersion,
                            notes = notes,
                            apkDownloadUrl = url,
                            apkName = apkName,
                            apkSizeBytes = apkSizeBytes,
                        )
                    }

                    // Always pick the strictly highest semantic version among published releases
                    val newest = candidates.maxWithOrNull { a, b ->
                        UpdateVersionPolicy.compareSemver(a.versionName, b.versionName)
                    } ?: return@withContext UpdateFetchResponse(
                        result = UpdateCheckResult.UpToDate,
                        etag = responseEtag,
                        notModified = false,
                    )

                    val result = if (UpdateVersionPolicy.isNewerVersion(newest.versionName, BuildConfig.VERSION_NAME)) {
                        UpdateCheckResult.UpdateAvailable(newest)
                    } else {
                        UpdateCheckResult.UpToDate
                    }
                    UpdateFetchResponse(
                        result = result,
                        etag = responseEtag,
                        notModified = false,
                    )
                }
            } catch (e: Exception) {
                UpdateFetchResponse(
                    result = UpdateCheckResult.Error(e.message ?: "Could not check for updates"),
                    etag = null,
                    notModified = false,
                )
            }
        }

    suspend fun downloadUpdate(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Int) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val dir = updatesDir(context).apply { mkdirs() }
            val finalFile = cachedApkFile(context, release)
            if (isValidCachedApk(context, finalFile, release)) {
                onProgress(100)
                return@withContext Result.success(finalFile)
            }

            val partFile = File(dir, "${finalFile.name}.part")
            if (partFile.exists()) partFile.delete()

            val request = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "PrayerTimesApp/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Download failed (HTTP ${response.code})")
                }
                val body = response.body ?: throw IOException("Empty APK download")
                val expectedTotal = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                var downloaded = 0L
                body.byteStream().use { input ->
                    partFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (expectedTotal > 0L) {
                                onProgress(((downloaded * 100L) / expectedTotal).toInt().coerceIn(0, 100))
                            }
                        }
                    }
                }
                if (downloaded <= 0L || (expectedTotal > 0L && downloaded != expectedTotal)) {
                    partFile.delete()
                    throw IOException("Incomplete APK download")
                }
            }

            if (!isValidCachedApk(context, partFile, release)) {
                partFile.delete()
                throw IOException("Downloaded APK failed validation")
            }

            dir.listFiles()?.forEach { existing ->
                if (existing.absolutePath != partFile.absolutePath) {
                    runCatching { existing.delete() }
                }
            }

            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            onProgress(100)
            Result.success(finalFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun installDownloadedApk(
        context: Context,
        release: ReleaseInfo,
    ): Result<Boolean> {
        val apkFile = findDownloadedApk(context, release)
            ?: return Result.failure(IOException("Downloaded update not found. Please download again."))
        return try {
            val launched = withContext(Dispatchers.Main) {
                launchInstaller(context, apkFile)
            }
            Result.success(launched)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Int) -> Unit = {},
    ): Result<Boolean> {
        val apkFile = downloadUpdate(context, release, onProgress)
            .getOrElse { return Result.failure(it) }
        return try {
            val launched = withContext(Dispatchers.Main) {
                launchInstaller(context, apkFile)
            }
            Result.success(launched)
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
}
