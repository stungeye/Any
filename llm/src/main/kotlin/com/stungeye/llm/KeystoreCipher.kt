package com.stungeye.llm

import android.security.KeyStoreException
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-256-GCM with keys that never leave Android Keystore. */
internal class KeystoreCipher : KeyCipher {

    /** A new Keystore key loses what the old one encrypted, so that is the last resort. */
    override fun encrypt(alias: String, plain: ByteArray, context: ByteArray): ByteArray =
        encryptUnlessBroken(alias, plain, context)
            ?: encryptUnlessBroken(alias, plain, context)
            ?: encrypt(newKey(alias), plain, context)

    override fun decrypt(alias: String, encrypted: ByteArray, context: ByteArray): ByteArray? {
        if (encrypted.size < IV_BYTES) return null
        val key = findKey(alias) ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, encrypted, 0, IV_BYTES))
        cipher.updateAAD(context)
        return cipher.doFinal(encrypted, IV_BYTES, encrypted.size - IV_BYTES)
    }

    /** Null if the Keystore key looks broken. */
    private fun encryptUnlessBroken(
        alias: String,
        plain: ByteArray,
        context: ByteArray,
    ): ByteArray? =
        try {
            encrypt(findKey(alias) ?: newKey(alias), plain, context)
        } catch (e: GeneralSecurityException) {
            if (e.meansKeyIsBroken()) null else throw e
        }

    private fun encrypt(key: SecretKey, plain: ByteArray, context: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(context)
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun findKey(alias: String): SecretKey? =
        KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(alias, null) as? SecretKey

    /** Replaces any key under this alias. */
    private fun newKey(alias: String): SecretKey {
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        val spec =
            KeyGenParameterSpec.Builder(alias, purposes)
                .setKeySize(KEY_BITS)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(spec)
        return generator.generateKey()
    }

    /** Not if the failure is Keystore's own, may pass, or only needs the phone unlocked. */
    private fun GeneralSecurityException.meansKeyIsBroken(): Boolean {
        val isAboutTheKey = this is InvalidKeyException || this is UnrecoverableKeyException
        if (!isAboutTheKey || this is UserNotAuthenticatedException) return false
        val keystoreError = cause as? KeyStoreException ?: return true
        return !keystoreError.isTransientFailure &&
            !keystoreError.isSystemError &&
            !keystoreError.requiresUserAuthentication()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
