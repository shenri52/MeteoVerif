package fr.meteoverif

import java.io.File
import java.security.MessageDigest

/** Pure helpers for the in-app update flow; no Android dependencies. */
internal object UpdateSecurity {
    private val sha256Pattern = Regex("[0-9a-fA-F]{64}")

    fun isNewerVersion(current: String?, candidate: String?): Boolean {
        if (current.isNullOrBlank() || candidate.isNullOrBlank()) return false
        val installedParts = Regex("[0-9]+").findAll(current).mapNotNull { it.value.toIntOrNull() }.toList()
        val candidateParts = Regex("[0-9]+").findAll(candidate).mapNotNull { it.value.toIntOrNull() }.toList()
        if (installedParts.isEmpty() || candidateParts.isEmpty()) return false
        for (index in 0 until maxOf(installedParts.size, candidateParts.size)) {
            val installed = installedParts.getOrElse(index) { 0 }
            val offered = candidateParts.getOrElse(index) { 0 }
            if (installed != offered) return offered > installed
        }
        return false
    }

    fun isAllowedReleaseAssetUrl(candidate: String?): Boolean {
        if (candidate.isNullOrBlank()) return false
        val uri = runCatching { java.net.URI(candidate) }.getOrNull() ?: return false
        if (uri.scheme?.equals("https", ignoreCase = true) != true ||
            uri.host?.equals("github.com", ignoreCase = true) != true ||
            uri.userInfo != null || (uri.port != -1 && uri.port != 443)
        ) return false
        val path = uri.path ?: return false
        return path.startsWith("/shenri52/MeteoVerif/releases/download/")
    }

    fun isValidSha256(value: String?): Boolean = value != null && sha256Pattern.matches(value)

    fun isNewerVersionCode(installed: Long, candidate: Long): Boolean =
        installed >= 0L && candidate > installed

    fun sha256File(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    fun matchesSha256(actual: String?, expected: String?): Boolean {
        if (!isValidSha256(actual) || !isValidSha256(expected)) return false
        val actualBytes = decodeSha256(actual!!)
        val expectedBytes = decodeSha256(expected!!)
        return MessageDigest.isEqual(actualBytes, expectedBytes)
    }

    private fun decodeSha256(value: String): ByteArray = ByteArray(32) { index ->
        value.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
}
