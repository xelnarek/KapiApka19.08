package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings

/**
 * Single source of truth for the warehouse Firestore database.
 * Never silently fall back to (default): that is a different database with a different
 * rules deployment and would split warehouse records between devices.
 */
object FirestoreDatabaseProvider {
    private const val TAG = "FirestoreDbProvider"
    private const val CACHE_SIZE_BYTES = 100L * 1024L * 1024L

    @Volatile
    private var instance: FirebaseFirestore? = null

    fun getDatabase(context: Context): FirebaseFirestore {
        instance?.let { return it }
        synchronized(this) {
            instance?.let { return it }
            val app = getFirebaseApp(context)
            val databaseId = context.applicationContext
                .getString(R.string.firestore_database_id)
                .trim()

            require(databaseId.isNotBlank() && databaseId != "(default)") {
                "Brak poprawnego identyfikatora wspólnej bazy Firestore."
            }

            return FirebaseFirestore.getInstance(app, databaseId).also { database ->
                applySettingsSafely(database)
                instance = database
                Log.i(TAG, "Używana wspólna baza Firestore: $databaseId")
            }
        }
    }

    fun getActiveDatabaseName(context: Context): String =
        context.applicationContext.getString(R.string.firestore_database_id).trim()

    private fun getFirebaseApp(context: Context): FirebaseApp {
        val appContext = context.applicationContext
        return FirebaseApp.getApps(appContext).firstOrNull {
            it.name == FirebaseApp.DEFAULT_APP_NAME
        } ?: runCatching {
            FirebaseApp.initializeApp(appContext)
        }.getOrNull() ?: FirebaseApp.getInstance()
    }

    private fun applySettingsSafely(database: FirebaseFirestore) {
        runCatching {
            @Suppress("DEPRECATION")
            database.firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setPersistenceEnabled(true)
                .setCacheSizeBytes(CACHE_SIZE_BYTES)
                .build()
        }.onFailure {
            Log.w(TAG, "Nie udało się zmienić ustawień cache Firestore; zostawiam ustawienia SDK.", it)
        }
    }
}
