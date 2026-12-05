package com.example.util

import android.content.Context

class CredentialVault(private val context: Context) {
    private val prefs = context.getSharedPreferences("dta_credential_vault", Context.MODE_PRIVATE)
    fun get(key: String): String? = prefs.getString(key, null)
    fun put(key: String, value: String): Boolean {
        prefs.edit().putString(key, value).apply()
        return true
    }
}

class SecureVault(private val context: Context) {
    private val prefs = context.getSharedPreferences("dta_secure_vault", Context.MODE_PRIVATE)
    fun getSecret(key: String): String? = prefs.getString(key, null)
    fun putSecret(key: String, value: String): Boolean {
        prefs.edit().putString(key, value).apply()
        return true
    }

    companion object {
        const val KEY_GEMINI_API = "gemini_api_key"
        const val KEY_OPENAI_API = "openai_api_key"
        const val KEY_IMAP_PASS = "imap_pass"

        fun getString(k: String): String = ""
        fun putString(k: String, v: String) {}
    }
}

class FileImportHelper
