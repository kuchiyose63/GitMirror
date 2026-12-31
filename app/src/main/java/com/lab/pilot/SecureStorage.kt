package com.lab.pilot

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SecureStorage {
    private const val KEY_ALIAS = "labpilot_pat_key"
    private const val PREF_PAT_ENC = "pat_enc"
    private const val PREF_PAT_IV = "pat_iv"
    private const val PREF_PAT_LEGACY = "pat"
    private const val PREF_PIN_HASH = "pin_hash"
    private const val PREF_PIN_SALT = "pin_salt"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    fun saveToken(prefs: SharedPreferences, plainToken: String) {
        if (plainToken.isBlank()) {
            clearToken(prefs)
            return
        }
        runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(plainToken.toByteArray(Charsets.UTF_8))
            val iv = cipher.iv
            prefs.edit()
                .putString(PREF_PAT_ENC, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString(PREF_PAT_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .remove(PREF_PAT_LEGACY)
                .apply()
        }.onFailure {
            prefs.edit().putString(PREF_PAT_LEGACY, plainToken).apply()
        }
    }

    fun loadToken(prefs: SharedPreferences): String {
        val encB64 = prefs.getString(PREF_PAT_ENC, null)
        val ivB64 = prefs.getString(PREF_PAT_IV, null)
        if (!encB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
            return runCatching {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                val iv = Base64.decode(ivB64, Base64.NO_WRAP)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
                val decrypted = cipher.doFinal(Base64.decode(encB64, Base64.NO_WRAP))
                String(decrypted, Charsets.UTF_8)
            }.getOrDefault("")
        }
        val legacy = prefs.getString(PREF_PAT_LEGACY, "") ?: ""
        if (legacy.isNotBlank()) {
            saveToken(prefs, legacy)
        }
        return legacy
    }

    fun clearToken(prefs: SharedPreferences) {
        prefs.edit()
            .remove(PREF_PAT_ENC)
            .remove(PREF_PAT_IV)
            .remove(PREF_PAT_LEGACY)
            .apply()
    }

    private fun hashPin(pin: String, salt: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        val digest = md.digest(pin.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    fun hasPin(prefs: SharedPreferences): Boolean {
        return !prefs.getString(PREF_PIN_HASH, null).isNullOrBlank() &&
            !prefs.getString(PREF_PIN_SALT, null).isNullOrBlank()
    }

    fun setPin(prefs: SharedPreferences, pin: String) {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        prefs.edit()
            .putString(PREF_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(PREF_PIN_HASH, hashPin(pin, salt))
            .apply()
    }

    fun verifyPin(prefs: SharedPreferences, pin: String): Boolean {
        val saltB64 = prefs.getString(PREF_PIN_SALT, null) ?: return false
        val savedHash = prefs.getString(PREF_PIN_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        return hashPin(pin, salt) == savedHash
    }

    fun clearPin(prefs: SharedPreferences) {
        prefs.edit()
            .remove(PREF_PIN_HASH)
            .remove(PREF_PIN_SALT)
            .apply()
    }

    fun resetAll(prefs: SharedPreferences) {
        clearToken(prefs)
        clearPin(prefs)
    }
}
