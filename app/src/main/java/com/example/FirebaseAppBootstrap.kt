package com.example

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp

/**
 * Initializes the default Firebase Android app from app/google-services.json.
 *
 * The Google Services Gradle plugin generates Android-specific Firebase resources
 * from this file. Do not initialize the Android process with the Web app ID from
 * firebase-applet-config.json: Google OAuth and App Check require the registered
 * Android app identity and signing certificate.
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
            val initialized = FirebaseApp.initializeApp(appContext)
            if (initialized == null) {
                Log.e(
                    TAG,
                    "Firebase default app is not configured. Check app/google-services.json and the Google Services Gradle task."
                )
                false
            } else {
                Log.i(TAG, "Firebase Android app initialized: ${initialized.options.applicationId}")
                true
            }
        } catch (error: Exception) {
            Log.e(TAG, "Firebase Android initialization failed.", error)
            false
        }
    }
}
