package com.example

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

/**
 * Initializes the default Firebase app from the non-secret AI Studio app configuration.
 *
 * The repository intentionally does not commit google-services.json. Without that file,
 * the Google Services Gradle plugin cannot generate Firebase resources or initialize the
 * default app, which would otherwise make FirebaseAuth/Firestore/Storage unavailable.
 */
object FirebaseAppBootstrap {
    private const val TAG = "FirebaseAppBootstrap"

    @Synchronized
    fun initialize(context: Context): Boolean {
        val appContext = context.applicationContext

        val existingDefaultApp = FirebaseApp.getApps(appContext)
            .firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
        if (existingDefaultApp != null) return true

        return try {
            val appId = appContext.getString(R.string.firebase_app_id).trim()
            val apiKey = appContext.getString(R.string.firebase_api_key).trim()
            val projectId = appContext.getString(R.string.firebase_project_id).trim()
            val storageBucket = appContext.getString(R.string.firebase_storage_bucket).trim()
            val senderId = appContext.getString(R.string.firebase_messaging_sender_id).trim()

            require(appId.isNotBlank()) { "Firebase app ID is missing." }
            require(apiKey.isNotBlank()) { "Firebase API key is missing." }
            require(projectId.isNotBlank()) { "Firebase project ID is missing." }

            val options = FirebaseOptions.Builder()
                .setApplicationId(appId)
                .setApiKey(apiKey)
                .setProjectId(projectId)
                .setStorageBucket(storageBucket)
                .setGcmSenderId(senderId)
                .build()

            FirebaseApp.initializeApp(appContext, options) != null
        } catch (error: Exception) {
            Log.e(TAG, "Firebase initialization from app configuration failed.", error)
            false
        }
    }
}
