package com.prayertimes.core.update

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
}
