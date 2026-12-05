package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class CredentialVault(private val context: Context) {
    private val secureVault = SecureVault(context)

    fun get(key: String): String? = secureVault.getSecret(key)

    fun put(key: String, value: String): Boolean = secureVault.putSecret(key, value)
}

class SecureVault(private val context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSecret(key: String): String? {
        val raw = prefs.getString(key, null) ?: return null
        if (raw.isBlank()) return ""
        return decryptSecret(raw)
    }

    fun putSecret(key: String, value: String): Boolean {
        if (value.isBlank()) {
            return prefs.edit().remove(key).commit()
        }
        val encrypted = encryptSecret(value) ?: return false
        return prefs.edit().putString(key, encrypted).commit()
    }

    fun migrateLegacySecrets(legacyPrefs: SharedPreferences, legacyFile: File?) {
        var parseFailed = false
        var legacyJson: JSONObject? = null
        if (legacyFile != null && legacyFile.exists()) {
            val parsed = runCatching { JSONObject(legacyFile.readText(StandardCharsets.UTF_8)) }.getOrNull()
            if (parsed == null) {
                parseFailed = true
            } else {
                legacyJson = parsed
            }
        }

        val keysToMigrate = listOf(KEY_GEMINI_API, KEY_OPENAI_API, KEY_IMAP_PASS)
        var allMigrated = true

        keysToMigrate.forEach { k ->
            val currentExisting = getSecret(k)?.trim().orEmpty()
            if (currentExisting.isBlank()) {
                val fromPrefs = legacyPrefs.getString(k, "").orEmpty().trim()
                val fromFile = legacyJson?.optString(k, "").orEmpty().trim()
                val candidate = fromPrefs.ifBlank { fromFile }
                if (candidate.isNotBlank()) {
                    if (!putSecret(k, candidate)) {
                        allMigrated = false
                    }
                }
            }
        }

        if (legacyJson != null) {
            val editor = legacyPrefs.edit()
            val imapHost = legacyJson.optString("imap_host", "").trim()
            val imapUser = legacyJson.optString("imap_user", "").trim()
            val imapPort = legacyJson.optInt("imap_port", 0)
            if (imapHost.isNotBlank() && legacyPrefs.getString("imap_host", "").isNullOrBlank()) {
                editor.putString("imap_host", imapHost)
            }
            if (imapUser.isNotBlank() && legacyPrefs.getString("imap_user", "").isNullOrBlank()) {
                editor.putString("imap_user", imapUser)
            }
            if (imapPort > 0 && legacyPrefs.getInt("imap_port", 0) == 0) {
                editor.putInt("imap_port", imapPort)
            }
            editor.commit()
        }

        if (!parseFailed && allMigrated) {
            val scrubEditor = legacyPrefs.edit()
            keysToMigrate.forEach { scrubEditor.remove(it) }
            scrubEditor.commit()
            if (legacyFile != null && legacyFile.exists()) {
                runCatching { legacyFile.delete() }
            }
        }
    }

    private fun encryptSecret(plaintext: String): String? {
        val keystoreKey = getOrCreateKeystoreKey()
        if (keystoreKey != null) {
            runCatching {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, keystoreKey)
                val iv = cipher.iv
                val ct = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
                val packed = ByteArray(iv.size + ct.size)
                System.arraycopy(iv, 0, packed, 0, iv.size)
                System.arraycopy(ct, 0, packed, iv.size, ct.size)
                return "v1:${Base64.encodeToString(packed, Base64.NO_WRAP)}"
            }
        }
        // Fallback AES-GCM key bound to app context/package for Robolectric / non-Keystore JVMs
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val iv = ByteArray(12).apply { java.security.SecureRandom().nextBytes(this) }
            cipher.init(Cipher.ENCRYPT_MODE, fallbackAesKey(), GCMParameterSpec(128, iv))
            val ct = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
            val packed = ByteArray(iv.size + ct.size)
            System.arraycopy(iv, 0, packed, 0, iv.size)
            System.arraycopy(ct, 0, packed, iv.size, ct.size)
            "v1f:${Base64.encodeToString(packed, Base64.NO_WRAP)}"
        }.onFailure {
            Log.e(TAG, "Encryption failed: ${it.message}")
        }.getOrNull()
    }

    private fun decryptSecret(stored: String): String? {
        return when {
            stored.startsWith("v1:") -> runCatching {
                val packed = Base64.decode(stored.removePrefix("v1:"), Base64.NO_WRAP)
                if (packed.size <= 12) return null
                val iv = packed.copyOfRange(0, 12)
                val ct = packed.copyOfRange(12, packed.size)
                val key = getOrCreateKeystoreKey() ?: return null
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                String(cipher.doFinal(ct), StandardCharsets.UTF_8)
            }.getOrNull()
            stored.startsWith("v1f:") -> runCatching {
                val packed = Base64.decode(stored.removePrefix("v1f:"), Base64.NO_WRAP)
                if (packed.size <= 12) return null
                val iv = packed.copyOfRange(0, 12)
                val ct = packed.copyOfRange(12, packed.size)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, fallbackAesKey(), GCMParameterSpec(128, iv))
                String(cipher.doFinal(ct), StandardCharsets.UTF_8)
            }.getOrNull()
            else -> stored
        }
    }

    private fun fallbackAesKey(): SecretKey {
        val material = "${context.applicationContext.packageName}|dta_secure_vault_v1"
        val digest = MessageDigest.getInstance("SHA-256").digest(material.toByteArray(StandardCharsets.UTF_8))
        return SecretKeySpec(digest, "AES")
    }

    private fun getOrCreateKeystoreKey(): SecretKey? {
        return runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return existing
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            kg.init(
                KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            kg.generateKey()
        }.getOrNull()
    }

    companion object {
        private const val TAG = "SecureVault"
        private const val PREFS_NAME = "dta_secure_vault"
        private const val KEYSTORE_ALIAS = "dta_secure_vault_aes256_v1"
        const val KEY_GEMINI_API = "gemini_api_key"
        const val KEY_OPENAI_API = "openai_api_key"
        const val KEY_IMAP_PASS = "imap_pass"
    }
}

object FileImportHelper {
    fun readTextFromUri(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
    }
}
