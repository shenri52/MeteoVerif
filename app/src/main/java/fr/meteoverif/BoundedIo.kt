package fr.meteoverif

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Bounded I/O helpers for data received from remote services and downloaded APKs.
 * A response exceeding its caller-defined limit is rejected before it is parsed or installed.
 */
internal object BoundedIo {
    fun copy(input: InputStream, output: OutputStream, maxBytes: Long): Long {
        require(maxBytes > 0L) { "La limite doit être positive." }
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count.toLong() > maxBytes - total) {
                throw IOException("Réponse trop volumineuse (limite de $maxBytes octets).")
            }
            output.write(buffer, 0, count)
            total += count
        }
        return total
    }

    /** Copies an APK while calculating its digest in the same pass, avoiding a second full-file read. */
    fun copyAndSha256(input: InputStream, output: OutputStream, maxBytes: Long): Pair<Long, String> {
        require(maxBytes > 0L) { "La limite doit être positive." }
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count.toLong() > maxBytes - total) {
                throw IOException("Réponse trop volumineuse (limite de $maxBytes octets).")
            }
            output.write(buffer, 0, count)
            digest.update(buffer, 0, count)
            total += count
        }
        return total to digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun readText(input: InputStream, maxBytes: Long): String {
        val output = ByteArrayOutputStream()
        copy(input, output, maxBytes)
        return String(output.toByteArray(), Charsets.UTF_8)
    }
}
