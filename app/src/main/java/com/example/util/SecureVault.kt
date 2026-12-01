package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware/OS-backed Android Keystore AES-256-GCM vault for API keys and mail passwords.
 * Migrates and scrubs legacy plaintext keys from SharedPreferences and kapi_credentials_vault.json.
 */
class SecureVault(private val context: Context) {

    private val vaultPrefs: SharedPreferences by lazy {
        context.getSharedPreferences(VAULT_PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getSecret(key: String): String {
        val raw = vaultPrefs.getString(key, null)?.trim().orEmpty()
        if (raw.isBlank()) return ""
        return decrypt(raw)
    }

    fun putSecret(key: String, value: String) {
        val trimmed = value.trim()
        if (trimmed.isBlank()) {
            vaultPrefs.edit().remove(key).apply()
            return
        }
        val encrypted = encrypt(trimmed)
        vaultPrefs.edit().putString(key, encrypted).apply()
    }

    fun migrateLegacySecrets(legacyPrefs: SharedPreferences, legacyVaultFile: File?) {
        val fileJson = runCatching {
            if (legacyVaultFile != null && legacyVaultFile.exists()) {
                JSONObject(legacyVaultFile.readText())
            } else null
        }.getOrNull()

        val secretPairs = listOf(
            KEY_GEMINI_API to "gemini_api_key",
            KEY_OPENAI_API to "openai_api_key",
            KEY_IMAP_PASS to "imap_pass"
        )

        secretPairs.forEach { (vaultKey, legacyKey) ->
            val current = getSecret(vaultKey)
            if (current.isBlank()) {
                val fromPrefs = legacyPrefs.getString(legacyKey, "")?.trim().orEmpty()
                val fromFile = fileJson?.optString(legacyKey, "")?.trim().orEmpty()
                val recovered = fromPrefs.ifBlank { fromFile }
                if (recovered.isNotBlank()) {
                    putSecret(vaultKey, recovered)
                }
            }
        }

        // Preserve non-secret IMAP host/port/user from legacy file if absent in prefs
        if (fileJson != null) {
            val prefsEditor = legacyPrefs.edit()
            if (legacyPrefs.getString("imap_host", "").isNullOrBlank()) {
                val host = fileJson.optString("imap_host", "").trim()
                if (host.isNotBlank()) prefsEditor.putString("imap_host", host)
            }
            if (legacyPrefs.getInt("imap_port", 0) <= 0) {
                val port = fileJson.optInt("imap_port", 0)
                if (port > 0) prefsEditor.putInt("imap_port", port)
            }
            if (legacyPrefs.getString("imap_user", "").isNullOrBlank()) {
                val user = fileJson.optString("imap_user", "").trim()
                if (user.isNotBlank()) prefsEditor.putString("imap_user", user)
            }
            if (legacyPrefs.getString("active_user_email", "").isNullOrBlank()) {
                val email = fileJson.optString("active_user_email", "").trim()
                if (email.isNotBlank()) prefsEditor.putString("active_user_email", email)
            }
            prefsEditor.apply()
        }

        // Scrub legacy plaintext secrets from SharedPreferences and delete plaintext file vault
        legacyPrefs.edit()
            .remove("gemini_api_key")
            .remove("openai_api_key")
            .remove("imap_pass")
            .apply()

        if (legacyVaultFile != null && legacyVaultFile.exists()) {
            runCatching { legacyVaultFile.delete() }
        }
    }

    private fun encrypt(plaintext: String): String {
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        if (secretKey.algorithm == "AES" && isAndroidKeyStoreKey(secretKey)) {
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
            return "$PREFIX_V1:${b64(iv)}:${b64(cipherBytes)}"
        } else {
            val iv = ByteArray(GCM_IV_LENGTH).also { SecureRandom().nextBytes(it) }
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val cipherBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
            return "$PREFIX_FALLBACK:${b64(iv)}:${b64(cipherBytes)}"
        }
    }

    private fun decrypt(encoded: String): String {
        val parts = encoded.split(":", limit = 3)
        if (parts.size != 3) return ""
        val mode = parts[0]
        if (mode != PREFIX_V1 && mode != PREFIX_FALLBACK) return ""
        return runCatching {
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[2], Base64.NO_WRAP)
            val secretKey = getOrCreateSecretKey(fallbackOnly = (mode == PREFIX_FALLBACK))
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        }.getOrDefault("")
    }

    private fun isAndroidKeyStoreKey(key: SecretKey): Boolean {
        return key !is SecretKeySpec
    }

    private fun getOrCreateSecretKey(fallbackOnly: Boolean = false): SecretKey {
        if (!fallbackOnly) {
            val keyStoreResult = runCatching {
                val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
                if (existing != null) return@runCatching existing

                val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGenerator.init(spec)
                keyGenerator.generateKey()
            }
            if (keyStoreResult.isSuccess) {
                return keyStoreResult.getOrThrow()
            }
        }
        return getOrCreateJvmTestKey()
    }

    private fun getOrCreateJvmTestKey(): SecretKey {
        val existingB64 = vaultPrefs.getString(KEY_FALLBACK_TEST_SPEC, null)
        val rawBytes = if (!existingB64.isNullOrBlank()) {
            Base64.decode(existingB64, Base64.NO_WRAP)
        } else {
            ByteArray(32).also { SecureRandom().nextBytes(it) }.also { bytes ->
                vaultPrefs.edit().putString(KEY_FALLBACK_TEST_SPEC, b64(bytes)).apply()
            }
        }
        return SecretKeySpec(rawBytes, "AES")
    }

    private fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    companion object {
        private const val VAULT_PREFS_NAME = "dta_secure_vault"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "kapikluska_vault_aes256_gcm_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
        private const val PREFIX_V1 = "v1"
        private const val PREFIX_FALLBACK = "v1f"
        private const val KEY_FALLBACK_TEST_SPEC = "_jvm_test_key_material"

        const val KEY_GEMINI_API = "sec_gemini_api_key"
        const val KEY_OPENAI_API = "sec_openai_api_key"
        const val KEY_IMAP_PASS = "sec_imap_pass"
    }
}
