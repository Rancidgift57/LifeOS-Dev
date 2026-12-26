package com.lifeos.dev.core.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** File layout: magic, 16-byte salt, 12-byte nonce, then gzip data sealed with AES-256-GCM. */
object BackupCrypto {
    private val MAGIC = "LOSB1".toByteArray()
    private const val HEADER = 5 + 16 + 12

    private fun cipher(mode: Int, passphrase: String, header: ByteArray): Cipher {
        val spec = PBEKeySpec(passphrase.toCharArray(), header.copyOfRange(5, 21), 600_000, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, header, 21, 12))
            updateAAD(header)
        }
    }

    fun seal(plain: ByteArray, passphrase: String): ByteArray {
        val random = ByteArray(28).also { SecureRandom().nextBytes(it) } // new salt and nonce
        val header = MAGIC + random
        val zipped = ByteArrayOutputStream()
        GZIPOutputStream(zipped).use { it.write(plain) }
        return header + cipher(Cipher.ENCRYPT_MODE, passphrase, header).doFinal(zipped.toByteArray())
    }

    /** Throws GeneralSecurityException for a wrong passphrase or altered file. */
    fun open(data: ByteArray, passphrase: String): ByteArray {
        require(data.size > HEADER && data.copyOfRange(0, 5).contentEquals(MAGIC)) { "Not a LifeOS backup." }
        val header = data.copyOfRange(0, HEADER)
        val zipped = cipher(Cipher.DECRYPT_MODE, passphrase, header)
            .doFinal(data, HEADER, data.size - HEADER)
        return GZIPInputStream(ByteArrayInputStream(zipped)).use { it.readBytes() }
    }
}
