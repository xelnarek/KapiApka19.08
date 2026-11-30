package com.example

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp

/**
 * Ensures the default FirebaseApp is initialized from google-services.json resources.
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
            FirebaseApp.initializeApp(appContext) != null
        } catch (error: Exception) {
            Log.e(TAG, "Firebase initialization from google-services.json failed.", error)
            false
        }
    }
}
