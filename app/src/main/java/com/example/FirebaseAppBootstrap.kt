package com.example

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings

object FirebaseAppBootstrap {
    private const val TAG = "FirebaseAppBootstrap"

    @Synchronized
    fun initialize(context: Context): Boolean {
        val appContext = context.applicationContext
        val existing = FirebaseApp.getApps(appContext)
            .firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
        val app = existing ?: try { FirebaseApp.initializeApp(appContext) } catch (_: Exception) { null }
        if (app == null) return false

        try {
            val dbId = app.applicationContext.getString(R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(app, dbId)
            firestore.firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setPersistenceEnabled(true)
                .setCacheSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                .build()
            Log.i(TAG, "Firestore offline persistence enabled: $dbId")
        } catch (error: Exception) {
            Log.e(TAG, "Firestore offline persistence failed", error)
        }
        return true
    }
}
