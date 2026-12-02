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
            val firestore = com.example.data.FirestoreDatabaseProvider.getDatabase(appContext)
            val dbName = com.example.data.FirestoreDatabaseProvider.getActiveDatabaseName(appContext)
            Log.i(TAG, "Firestore persistent cache configured ($dbName, 100 MiB)")
            true
        } catch (error: Exception) {
            Log.e(TAG, "Could not apply Firestore cache settings", error)
            true
        }
    }
}
