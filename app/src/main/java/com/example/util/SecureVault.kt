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
 * Legacy plaintext values are only deleted after encrypted copies have been written and verified.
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

    /** Returns true only after the encrypted value has been synchronously persisted. */
    fun putSecret(key: String, value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return vaultPrefs.edit().remove(key).commit()
        return runCatching {
            val encrypted = encrypt(trimmed)
            vaultPrefs.edit().putString(key, encrypted).commit()
        }.getOrDefault(false)
    }

    /**
     * Migrate legacy secrets and retain the source data if encryption or verification fails.
     * Never scrub the plaintext source merely because a migration was attempted.
     */
    fun migrateLegacySecrets(legacyPrefs: SharedPreferences, legacyVaultFile: File?) {
        val legacyFileExists = legacyVaultFile?.isFile == true
        val fileJson = runCatching {
            if (legacyFileExists) JSONObject(legacyVaultFile!!.readText()) else null
        }.getOrNull()

        val secretPairs = listOf(
            KEY_GEMINI_API to "gemini_api_key",
            KEY_OPENAI_API to "openai_api_key",
            KEY_IMAP_PASS to "imap_pass"
        )
        // An unreadable legacy file is still a recovery source: never delete it just
        // because values from SharedPreferences happened to migrate successfully.
        var allSecretsMigrated = !legacyFileExists || fileJson != null

        secretPairs.forEach { (vaultKey, legacyKey) ->
            val fromPrefs = legacyPrefs.getString(legacyKey, "")?.trim().orEmpty()
            val fromFile = fileJson?.optString(legacyKey, "")?.trim().orEmpty()
            val legacyValue = fromPrefs.ifBlank { fromFile }
            val encryptedOnDevice = vaultPrefs.getString(vaultKey, null)?.isNotBlank() == true
            val current = getSecret(vaultKey)

            when {
                // A successfully decrypted current value wins over an older plaintext backup.
                current.isNotBlank() -> Unit
                // Ciphertext exists but its device key is unavailable. Preserve both ciphertext
                // and plaintext recovery sources; do not generate a replacement key or overwrite.
                encryptedOnDevice -> allSecretsMigrated = false
                legacyValue.isNotBlank() -> {
                    val written = putSecret(vaultKey, legacyValue) && getSecret(vaultKey) == legacyValue
                    if (!written) allSecretsMigrated = false
                }
            }
        }

        // Preserve non-secret settings even if encryption is unavailable.
        if (fileJson != null) {
            val prefsEditor = legacyPrefs.edit()
            if (legacyPrefs.getString("imap_host", "").isNullOrBlank()) {
                fileJson.optString("imap_host", "").trim().takeIf { it.isNotBlank() }?.let { prefsEditor.putString("imap_host", it) }
            }
            if (legacyPrefs.getInt("imap_port", 0) <= 0) {
                fileJson.optInt("imap_port", 0).takeIf { it > 0 }?.let { prefsEditor.putInt("imap_port", it) }
            }
            if (legacyPrefs.getString("imap_user", "").isNullOrBlank()) {
                fileJson.optString("imap_user", "").trim().takeIf { it.isNotBlank() }?.let { prefsEditor.putString("imap_user", it) }
            }
            if (legacyPrefs.getString("active_user_email", "").isNullOrBlank()) {
                fileJson.optString("active_user_email", "").trim().takeIf { it.isNotBlank() }?.let { prefsEditor.putString("active_user_email", it) }
            }
            if (!prefsEditor.commit()) allSecretsMigrated = false
        }

        if (allSecretsMigrated) {
            val removed = legacyPrefs.edit()
                .remove("gemini_api_key")
                .remove("openai_api_key")
                .remove("imap_pass")
                .commit()
            if (removed && legacyFileExists) {
                runCatching { legacyVaultFile?.delete() }
            }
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
            // v1 data is tied to the Android Keystore alias. Never create a replacement
            // key during a read: that would make previously stored ciphertext unrecoverable.
            val secretKey = if (mode == PREFIX_V1) {
                getExistingAndroidKey()
            } else {
                getOrCreateSecretKey(fallbackOnly = true)
            }
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        }.getOrDefault("")
    }

    private fun getExistingAndroidKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            ?: throw IllegalStateException("Credential encryption key is unavailable; stored ciphertext was preserved")
    }

    private fun isAndroidKeyStoreKey(key: SecretKey): Boolean = key !is SecretKeySpec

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
            if (keyStoreResult.isSuccess) return keyStoreResult.getOrThrow()
        }
        return getOrCreateJvmTestKey()
    }

    private fun getOrCreateJvmTestKey(): SecretKey {
        val existingB64 = vaultPrefs.getString(KEY_FALLBACK_TEST_SPEC, null)
        val rawBytes = if (!existingB64.isNullOrBlank()) {
            Base64.decode(existingB64, Base64.NO_WRAP)
        } else {
            ByteArray(32).also { SecureRandom().nextBytes(it) }.also { bytes ->
                vaultPrefs.edit().putString(KEY_FALLBACK_TEST_SPEC, b64(bytes)).commit()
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
