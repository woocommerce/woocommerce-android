package org.wordpress.android.fluxc.network.rest.wpapi.applicationpasswords

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject

internal class ApplicationPasswordsPreferences @Inject constructor(
    private val context: Context,
    private val configuration: ApplicationPasswordsConfiguration
) {
    private val masterKeySpec = MasterKeys.AES256_GCM_SPEC

    private val filename: String
        get() = "${configuration.applicationName}-encrypted-prefs"

    fun open(): SharedPreferences = EncryptedSharedPreferences.create(
        filename,
        MasterKeys.getOrCreate(masterKeySpec),
        context,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun deleteFile() {
        context.deleteSharedPreferences(filename)
    }

    fun deleteFileAndMasterKey() {
        deleteFile()
        deleteKey(masterKeySpec.keystoreAlias)
    }

    /**
     * Creates and uses a temporary key, and throws if the device's Keystore can't do it.
     */
    fun checkKeystoreWorks() {
        val key = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    CHECK_KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_SIZE_BITS)
                    .build()
            )
            generateKey()
        }
        encryptAndDecrypt(key)
        deleteKey(CHECK_KEY_ALIAS)
    }

    private fun encryptAndDecrypt(key: SecretKey) {
        val encryptCipher = Cipher.getInstance(CIPHER_TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
        val encrypted = encryptCipher.doFinal(ByteArray(CHECK_DATA_SIZE_BYTES))

        Cipher.getInstance(CIPHER_TRANSFORMATION).run {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, encryptCipher.iv))
            doFinal(encrypted)
        }
    }

    private fun deleteKey(alias: String) {
        with(KeyStore.getInstance(ANDROID_KEYSTORE)) {
            load(null)
            if (containsAlias(alias)) {
                deleteEntry(alias)
            }
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val CHECK_KEY_ALIAS = "application_passwords_keystore_check"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_SIZE_BITS = 256
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val CHECK_DATA_SIZE_BYTES = 16
    }
}
