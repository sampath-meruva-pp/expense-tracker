package com.sampathmeruva.expensetracker.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class DatabaseKeyLostException(cause: Throwable? = null) :
    Exception("The key for the saved expenses is missing or unreadable", cause)

/**
 * The database key is 32 random bytes made on the phone. Only a copy encrypted by an
 * Android Keystore key is stored, and the Keystore key cannot be exported.
 */
class DatabaseKey(
    context: Context,
    private val alias: String = "expense_db_master",
    fileName: String = "db_key.bin",
) {
    private val file = AtomicFile(File(context.noBackupFilesDir, fileName))

    /**
     * Loads the key, or creates one if there is no database yet. It never replaces the key
     * of an existing database, because that would make the saved expenses unreadable.
     */
    @Synchronized
    fun getOrCreate(databaseExists: Boolean): ByteArray {
        if (file.baseFile.exists()) {
            return try {
                decrypt(file.readFully())
            } catch (e: Exception) {
                throw DatabaseKeyLostException(e)
            }
        }
        if (databaseExists) throw DatabaseKeyLostException()
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val encrypted = encrypt(key)
        val out = file.startWrite()
        try {
            out.write(encrypted)
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
        return key
    }

    private fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, existingMasterKey() ?: createMasterKey())
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun decrypt(stored: ByteArray): ByteArray {
        val master = existingMasterKey() ?: throw DatabaseKeyLostException()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, master, GCMParameterSpec(128, stored, 0, IV_SIZE))
        return cipher.doFinal(stored, IV_SIZE, stored.size - IV_SIZE)
    }

    private fun existingMasterKey(): SecretKey? =
        KeyStore.getInstance(PROVIDER).apply { load(null) }.getKey(alias, null) as? SecretKey

    private fun createMasterKey(): SecretKey =
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
    }
}
