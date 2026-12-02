package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings

/**
 * Resolves and provides the active Firestore database instance with automatic
 * detection and failover between the named database and the project default database.
 */
object FirestoreDatabaseProvider {
    private const val TAG = "FirestoreDbProvider"
    private const val CACHE_SIZE_BYTES = 100L * 1024L * 1024L

    @Volatile
    private var activeInstance: FirebaseFirestore? = null

    @Volatile
    private var activeMode: String = "AUTO" // "AUTO", "DEFAULT", "NAMED"

    @Volatile
    private var isVerifiedLive: Boolean = false

    fun getDatabase(context: Context): FirebaseFirestore {
        activeInstance?.let { return it }
        synchronized(this) {
            activeInstance?.let { return it }
            val app = getFirebaseApp(context)
            val named = getNamedInstance(app, context)
            val default = getDefaultInstance(app)
            val selected = when (activeMode) {
                "DEFAULT" -> default ?: named ?: FirebaseFirestore.getInstance(app)
                "NAMED" -> named ?: default ?: FirebaseFirestore.getInstance(app)
                else -> named ?: default ?: FirebaseFirestore.getInstance(app)
            }
            activeInstance = selected
            return selected
        }
    }

    fun markDatabaseVerified(database: FirebaseFirestore) {
        synchronized(this) {
            activeInstance = database
            isVerifiedLive = true
            Log.i(TAG, "Instancja bazy Firestore potwierdzona z serwera.")
        }
    }

    fun isDatabaseVerified(): Boolean = isVerifiedLive

    fun switchDatabase(context: Context): FirebaseFirestore {
        synchronized(this) {
            val app = getFirebaseApp(context)
            val current = getDatabase(context)
            val named = getNamedInstance(app, context)
            val default = getDefaultInstance(app)
            val next = if (current === named && default != null) {
                activeMode = "DEFAULT"
                default
            } else {
                activeMode = "NAMED"
                named ?: default ?: FirebaseFirestore.getInstance(app)
            }
            activeInstance = next
            isVerifiedLive = false
            Log.i(TAG, "Przełączono aktywną instancję Firestore: mode=$activeMode")
            return next
        }
    }

    fun getActiveDatabaseName(context: Context): String {
        val current = getDatabase(context)
        val named = getNamedInstance(getFirebaseApp(context), context)
        return if (current === named) {
            context.getString(R.string.firestore_database_id).trim().ifBlank { "named" }
        } else {
            "(default)"
        }
    }

    private fun getFirebaseApp(context: Context): FirebaseApp {
        val appContext = context.applicationContext
        return FirebaseApp.getApps(appContext).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: runCatching { FirebaseApp.initializeApp(appContext) }.getOrNull()
            ?: FirebaseApp.getInstance()
    }

    private fun getNamedInstance(app: FirebaseApp, context: Context): FirebaseFirestore? {
        return runCatching {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id).trim()
            if (dbId.isNotBlank() && dbId != "(default)") {
                FirebaseFirestore.getInstance(app, dbId).apply {
                    applySettingsSafely(this)
                }
            } else null
        }.getOrNull()
    }

    private fun getDefaultInstance(app: FirebaseApp): FirebaseFirestore? {
        return runCatching {
            FirebaseFirestore.getInstance(app).apply {
                applySettingsSafely(this)
            }
        }.getOrNull()
    }

    private fun applySettingsSafely(firestore: FirebaseFirestore) {
        runCatching {
            @Suppress("DEPRECATION")
            firestore.firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setPersistenceEnabled(true)
                .setCacheSizeBytes(CACHE_SIZE_BYTES)
                .build()
        }
    }
}
