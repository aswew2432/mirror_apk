package com.mirrorstore.app.core.util

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * Streaming cryptographic hash helper (SHA-256 & MD5) for verifying downloaded APK/APKM files
 * without loading large archives into heap memory.
 */
object HashVerifier {

    private const val BUFFER_SIZE = 64 * 1024 // 64 KB buffer

    fun sha256(file: File): String = digestFile(file, "SHA-256")

    fun md5(file: File): String = digestFile(file, "MD5")

    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(bytes).toHexString()
    }

    fun verifyHash(
        file: File,
        expectedSha256: String? = null,
        expectedMd5: String? = null
    ): HashCheckResult {
        if (!file.exists() || !file.isFile) {
            return HashCheckResult.Failed("Downloaded file does not exist on disk.")
        }

        val normalizedSha = expectedSha256?.trim()?.lowercase()?.takeIf { it.length == 64 }
        if (normalizedSha != null) {
            val actualSha = sha256(file).lowercase()
            return if (actualSha == normalizedSha) {
                HashCheckResult.Verified(algorithm = "SHA-256", digest = actualSha)
            } else {
                HashCheckResult.Mismatch(
                    algorithm = "SHA-256",
                    expected = normalizedSha,
                    actual = actualSha
                )
            }
        }

        val normalizedMd5 = expectedMd5?.trim()?.lowercase()?.takeIf { it.length == 32 }
        if (normalizedMd5 != null) {
            val actualMd5 = md5(file).lowercase()
            return if (actualMd5 == normalizedMd5) {
                HashCheckResult.Verified(algorithm = "MD5", digest = actualMd5)
            } else {
                HashCheckResult.Mismatch(
                    algorithm = "MD5",
                    expected = normalizedMd5,
                    actual = actualMd5
                )
            }
        }

        return HashCheckResult.Skipped
    }

    private fun digestFile(file: File, algorithm: String): String {
        val md = MessageDigest.getInstance(algorithm)
        file.inputStream().buffered(BUFFER_SIZE).use { stream ->
            updateDigest(stream, md)
        }
        return md.digest().toHexString()
    }

    private fun updateDigest(stream: InputStream, md: MessageDigest) {
        val buffer = ByteArray(BUFFER_SIZE)
        var read = stream.read(buffer)
        while (read > 0) {
            md.update(buffer, 0, read)
            read = stream.read(buffer)
        }
    }

    private fun ByteArray.toHexString(): String =
        joinToString(separator = "") { byte -> "%02x".format(byte) }
}

sealed interface HashCheckResult {
    data class Verified(val algorithm: String, val digest: String) : HashCheckResult
    data class Mismatch(val algorithm: String, val expected: String, val actual: String) : HashCheckResult
    data object Skipped : HashCheckResult
    data class Failed(val reason: String) : HashCheckResult
}
