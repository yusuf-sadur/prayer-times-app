package com.prayertimes.core.update

import java.util.Locale

object UpdateVersionPolicy {

    fun normalize(version: String): String =
        version.trim().removePrefix("v").removePrefix("V").trim()

    fun compareSemver(a: String, b: String): Int {
        val partsA = normalize(a).split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val partsB = normalize(b).split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean =
        compareSemver(remoteVersion, currentVersion) > 0

    fun shouldNotifyUpdate(
        remoteVersion: String,
        currentVersion: String,
        lastNotifiedVersion: String?,
    ): Boolean {
        if (!isNewerVersion(remoteVersion, currentVersion)) return false
        if (lastNotifiedVersion.isNullOrBlank()) return true
        return compareSemver(remoteVersion, lastNotifiedVersion) > 0
    }

    fun cachedApkFileName(versionName: String): String {
        val safe = normalize(versionName).replace(Regex("[^A-Za-z0-9._-]"), "_")
        return "prayer-companion-v$safe.apk"
    }

    fun formatFileSize(bytes: Long): String? {
        if (bytes <= 0L) return null
        return if (bytes >= 1024L * 1024L) {
            "%.1f MB".format(Locale.US, bytes / (1024.0 * 1024.0))
        } else {
            "${(bytes / 1024L).coerceAtLeast(1L)} KB"
        }
    }
}
