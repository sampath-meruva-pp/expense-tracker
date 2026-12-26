package com.sampathmeruva.expensetracker.backup

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Encrypts an exported file with a password: PBKDF2-SHA256, then AES-256-GCM. */
object PasswordLock {
    const val MIN_PASSWORD = 8
    private val MAGIC = "EXPTOT1\n".toByteArray()
    private const val SALT = 16
    private const val IV = 12
    private const val ITERATIONS = 600_000

    fun lock(text: String, password: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT).also(random::nextBytes)
        val iv = ByteArray(IV).also(random::nextBytes)
        val cipher = cipher(Cipher.ENCRYPT_MODE, password, salt, iv)
        return MAGIC + salt + iv + cipher.doFinal(text.toByteArray())
    }

    /** Null if the password is wrong or the file was damaged. */
    fun unlock(file: ByteArray, password: String): String? {
        val start = MAGIC.size
        if (file.size < start + SALT + IV + 16 || !file.copyOf(start).contentEquals(MAGIC)) {
            throw BadTotalsFileException("Not an Expense Tracker totals file")
        }
        val salt = file.copyOfRange(start, start + SALT)
        val iv = file.copyOfRange(start + SALT, start + SALT + IV)
        return try {
            String(cipher(Cipher.DECRYPT_MODE, password, salt, iv).doFinal(file, start + SALT + IV, file.size - start - SALT - IV))
        } catch (e: GeneralSecurityException) {
            null
        }
    }

    private fun cipher(mode: Int, password: String, salt: ByteArray, iv: ByteArray): Cipher {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            updateAAD(MAGIC)
        }
    }
}
