package com.example

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

/**
 * Ensures the default FirebaseApp is initialized from Android resources when google-services
 * metadata isn't already loaded (e.g. unit/Robolectric environments or custom init).
 */
object FirebaseAppBootstrap {
    private const val TAG = "FirebaseAppBootstrap"

    fun initialize(context: Context): Boolean {
        return try {
            val appCtx = context.applicationContext ?: context
            if (FirebaseApp.getApps(appCtx).isNotEmpty()) {
                return true
            }
            val defaultInit = runCatching { FirebaseApp.initializeApp(appCtx) }.getOrNull()
            if (defaultInit != null || FirebaseApp.getApps(appCtx).isNotEmpty()) {
                return true
            }
            val apiKey = runCatching { appCtx.getString(R.string.google_api_key) }.getOrDefault("").trim()
            val appId = runCatching { appCtx.getString(R.string.google_app_id) }.getOrDefault("").trim()
            val projectId = runCatching { appCtx.getString(R.string.firebase_project_id) }.getOrDefault("").trim()
            val storageBucket = runCatching { appCtx.getString(R.string.firebase_storage_bucket) }.getOrDefault("").trim()
            if (apiKey.isBlank() || appId.isBlank() || projectId.isBlank()) {
                return false
            }
            val optionsBuilder = FirebaseOptions.Builder()
                .setApiKey(apiKey)
                .setApplicationId(appId)
                .setProjectId(projectId)
            if (storageBucket.isNotBlank()) {
                optionsBuilder.setStorageBucket(storageBucket)
            }
            FirebaseApp.initializeApp(appCtx, optionsBuilder.build())
            true
        } catch (t: Throwable) {
            Log.w(TAG, "FirebaseApp initialization failed: ${t.message}")
            false
        }
    }
}
