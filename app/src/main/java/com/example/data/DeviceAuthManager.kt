package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Manages silent device authentication for warehouse terminals.
 * Allows multiple physical devices and operator profiles to share the
 * company workspace identity (e.g. Xelnarek@gmail.com) without Google OAuth
 * account conflicts, session collisions, or foreground CredentialManager interruptions.
 */
object DeviceAuthManager {
    private const val TAG = "DeviceAuthManager"
    private val authMutex = Mutex()

    /**
     * Ensures the local terminal has a valid Firebase Auth session.
     * If an existing user (Google account or anonymous device) is already signed in,
     * it is reused immediately. Otherwise, a device session is created silently via signInAnonymously().
     */
    suspend fun ensureDeviceSession(context: Context? = null): String? = withContext(Dispatchers.IO) {
        val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull() ?: return@withContext null
        val existing = auth.currentUser?.takeIf { it.uid.isNotBlank() }?.uid
        if (existing != null) {
            return@withContext existing
        }

        authMutex.withLock {
            val rechecked = auth.currentUser?.takeIf { it.uid.isNotBlank() }?.uid
            if (rechecked != null) {
                return@withLock rechecked
            }

            try {
                val result = auth.signInAnonymously().await()
                val uid = result.user?.uid
                Log.i(TAG, "Ciche uwierzytelnienie urządzenia aktywne: UID=$uid")
                uid
            } catch (e: Exception) {
                Log.w(TAG, "Błąd cichej autoryzacji urządzenia: ${e.message}")
                auth.currentUser?.uid
            }
        }
    }

    /**
     * Returns true if any valid Firebase Auth session exists on this device
     * (either an anonymous terminal session or an explicit Google account).
     */
    fun isDeviceSessionActive(): Boolean {
        val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull() ?: return false
        val user = auth.currentUser ?: return false
        return user.uid.isNotBlank()
    }

    /**
     * Returns the currently active Firebase Auth UID.
     */
    fun currentDeviceUid(): String? {
        val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull() ?: return null
        return auth.currentUser?.takeIf { it.uid.isNotBlank() }?.uid
    }

    /**
     * Returns current user object.
     */
    fun currentUser(): FirebaseUser? {
        return runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
    }

    /**
     * Human-readable diagnostic label of current device session.
     */
    fun currentDiagnosticLabel(): String {
        val user = currentUser() ?: return "Brak sesji Firebase"
        if (user.uid.isBlank()) return "Brak sesji Firebase"
        return if (user.isAnonymous) {
            "Urządzenie magazynowe (sesja: ${user.uid.take(6)})"
        } else {
            "Konto Google: ${user.email ?: user.displayName ?: user.uid}"
        }
    }
}
