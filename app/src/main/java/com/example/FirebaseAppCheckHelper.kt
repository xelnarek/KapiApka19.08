package com.example

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun configureAppCheck(context: Context, intent: Intent? = null) {
    val app = FirebaseApp.getApps(context).firstOrNull() ?: runCatching {
        FirebaseApp.initializeApp(context)
    }.getOrNull()
    if (app == null) {
        Log.w(TAG, "FirebaseApp not initialized; skipping App Check setup.")
        return
    }

    try {
        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim().orEmpty()
        if (debugToken.isNotBlank()) {
            val prefsName = DEBUG_STORE_PREFIX + app.persistenceKey
            context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                .edit()
                .putString(DEBUG_SECRET_KEY, debugToken)
                .apply()
            Log.i(TAG, "App Check debug secret configured successfully.")
        } else {
            Log.d(TAG, "No debug token found in Intent extra.")
        }

        val appCheck = FirebaseAppCheck.getInstance(app)
        if (BuildConfig.DEBUG) {
            appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
            Log.i(TAG, "DebugAppCheckProviderFactory installed.")
            return
        }

        val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
        if (resId != 0) {
            val siteKey = context.getString(resId).trim()
            if (siteKey.isNotBlank()) {
                appCheck.installAppCheckProviderFactory(RecaptchaAppCheckProviderFactory.getInstance(siteKey))
                Log.i(TAG, "RecaptchaAppCheckProviderFactory installed.")
            } else {
                Log.w(TAG, "recaptcha_site_key resource string is blank.")
            }
        } else {
            Log.w(TAG, "recaptcha_site_key string resource not found in package.")
        }
    } catch (e: Throwable) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
