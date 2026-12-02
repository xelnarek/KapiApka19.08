package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings

/**
 * Single source of truth for the warehouse Firestore database.
 *
 * The Firebase project, Storage bucket and named Firestore database are validated
 * before a client is returned. A missing/mismatched configuration is a hard failure;
 * this provider never falls back to the (default) database.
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

            val appContext = context.applicationContext
            val app = getFirebaseApp(appContext)
            val expectedProjectId = appContext.getString(R.string.firebase_project_id).trim()
            val expectedStorageBucket = appContext.getString(R.string.firebase_storage_bucket).trim()
            val databaseId = appContext.getString(R.string.firestore_database_id).trim()

            require(expectedProjectId.isNotBlank() && app.options.projectId == expectedProjectId) {
                "Konfiguracja Firebase wskazuje inny projekt niż kanoniczny projekt magazynu."
            }
            require(expectedStorageBucket.isNotBlank() && app.options.storageBucket == expectedStorageBucket) {
                "Konfiguracja Firebase Storage nie zgadza się z kanonicznym bucketem magazynu."
            }
            require(databaseId.isNotBlank() && databaseId != "(default)") {
                "Brak poprawnego identyfikatora wspólnej nazwanej bazy Firestore."
            }

            return FirebaseFirestore.getInstance(app, databaseId).also { database ->
                applySettingsSafely(database)
                instance = database
                Log.i(TAG, "Używana wspólna baza Firestore: ${app.options.projectId}/$databaseId")
            }
        }
    }

    fun getActiveDatabaseName(context: Context): String =
        context.applicationContext.getString(R.string.firestore_database_id).trim()

    fun getActiveProjectId(context: Context): String =
        context.applicationContext.getString(R.string.firebase_project_id).trim()

    private fun getFirebaseApp(context: Context): FirebaseApp {
        val appContext = context.applicationContext
        return FirebaseApp.getApps(appContext).firstOrNull {
            it.name == FirebaseApp.DEFAULT_APP_NAME
        } ?: FirebaseApp.initializeApp(appContext)
            ?: throw IllegalStateException("Nie udało się zainicjalizować domyślnej aplikacji Firebase.")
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
