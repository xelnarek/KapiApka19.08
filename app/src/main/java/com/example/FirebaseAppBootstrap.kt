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
            val options = FirebaseOptions.Builder()
                .setApplicationId(appContext.getString(R.string.firebase_app_id))
                .setApiKey(appContext.getString(R.string.firebase_api_key))
                .setProjectId(appContext.getString(R.string.firebase_project_id))
                .setStorageBucket(appContext.getString(R.string.firebase_storage_bucket))
                .setGcmSenderId(appContext.getString(R.string.firebase_messaging_sender_id))
                .build()

            FirebaseApp.initializeApp(appContext, options) != null
        } catch (error: Exception) {
            Log.e(TAG, "Firebase initialization from app configuration failed.", error)
            false
        }
    }
}
