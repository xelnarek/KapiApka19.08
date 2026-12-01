package com.example

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings

object FirebaseAppBootstrap {
    private const val TAG = "FirebaseAppBootstrap"
    private const val CACHE_SIZE_BYTES = 100L * 1024L * 1024L

    @Synchronized
    fun initialize(context: Context): Boolean {
        val appContext = context.applicationContext
        val app = FirebaseApp.getApps(appContext)
            .firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: try { FirebaseApp.initializeApp(appContext) } catch (error: Exception) {
                Log.e(TAG, "Firebase initialization failed", error)
                null
            }
            ?: return false

        return try {
            val databaseId = appContext.getString(R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(app, databaseId)
            firestore.firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setPersistenceEnabled(true)
                .setCacheSizeBytes(CACHE_SIZE_BYTES)
                .build()
            Log.i(TAG, "Firestore persistent cache configured ($databaseId, 100 MiB)")
            true
        } catch (error: Exception) {
            Log.e(TAG, "Could not apply Firestore cache settings", error)
            true
        }
    }
}
